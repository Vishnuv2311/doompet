// The market: scenes people share with each other. This file holds the server's side of it. Creators appear as a
// handle and a `creator` id, never a uid; listings never contain a uid. Everything from the network is untrusted.

import { createHash, randomUUID } from "node:crypto";
import { DocumentData, DocumentReference, FieldValue, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { HttpsError } from "firebase-functions/v2/https";
import { refuseDeleted } from "./account";
import { BATCH, checkedFolder, creatorId, isId, isRemoval, uploadFile } from "./marketIds";
import { cleanScene, cleanUpload, DecodeError, frameHashes, readUpload } from "./marketPack";
import { buildPack } from "./scenePack";
import { STYLE_WORDS } from "./prompts";
import type { Deps } from "./sceneJobs";

export interface MarketDeps extends Pick<Deps, "db" | "bucket" | "now" | "flagged"> {
  enqueueCheck(data: { submissionId: string }): Promise<void>;
  notifyMarket(uid: string, submissionId: string, status: "live" | "refused" | "removed"): Promise<void>;
}

// The admin portal edits config/market
export interface MarketConfig {
  collections: { id: string; label: string; order: number }[];
  termsVersion: number;
  maxWaiting: number;
  maxPerDay: number;
}

const DEFAULTS = { termsVersion: 0, maxWaiting: 3, maxPerDay: 10 };
const RENAME_CHUNK = 400;

const whole = (v: unknown): v is number => typeof v === "number" && Number.isInteger(v) && v >= 0;
const text = (v: unknown): v is string => typeof v === "string" && v.trim().length > 0;

// A bad field takes its default; a bad collection is dropped. A collection's order is a whole number, as the app reads it.
export function parseMarketConfig(raw: unknown): MarketConfig {
  const c = (typeof raw === "object" && raw !== null ? raw : {}) as Record<string, unknown>;
  const collections: MarketConfig["collections"] = [];
  if (Array.isArray(c.collections)) {
    for (const item of c.collections) {
      const o = (typeof item === "object" && item !== null ? item : {}) as Record<string, unknown>;
      if (text(o.id) && text(o.label) && typeof o.order === "number" && Number.isInteger(o.order)) {
        collections.push({ id: o.id, label: o.label, order: o.order });
      }
    }
  }
  return {
    collections,
    termsVersion: whole(c.termsVersion) ? c.termsVersion : DEFAULTS.termsVersion,
    maxWaiting: whole(c.maxWaiting) && c.maxWaiting > 0 ? c.maxWaiting : DEFAULTS.maxWaiting,
    maxPerDay: whole(c.maxPerDay) && c.maxPerDay > 0 ? c.maxPerDay : DEFAULTS.maxPerDay,
  };
}

export const HANDLE = /^[a-z0-9_.]{3,20}$/;

// Words a handle can't contain, so nobody poses as DoomPet or its staff. Dots and underscores are ignored, so
// "doom.pet" counts too.
const RESERVED = ["doompet", "official", "admin", "support", "moderator", "staff", "team"];
export const reservedHandle = (handle: string): boolean => {
  const bare = handle.toLowerCase().replace(/[._]/g, "");
  return RESERVED.some((w) => bare.includes(w));
};

export { creatorId };

// Claims a handle (case doesn't matter, it is stored lowercase) and records the version of the rules the app showed
// (`termsVersion`, the app's RULES_VERSION) as `marketTerms`. A version below config.termsVersion is refused with
// details { reason: "old_rules" }: that app has older rules than the market asks for, and must be updated. A creator who changes
// handle frees the old one, and their live listings show the new one. The order matters: the old claim stays until
// every live listing shows the new handle, because freeing it first would let someone else take a name that listings
// still display (impersonation). So: claim the new handle and remember the old ones in users/{uid}.handleReleasing,
// rename the listings, then free each remembered claim, but only if it is still this uid's. A failure part-way
// leaves the old claim reserved, and a retry (the same call) finishes the rename and the release.
export async function joinMarket(deps: MarketDeps, uid: string, raw: unknown): Promise<{ handle: string }> {
  const data = (typeof raw === "object" && raw !== null ? raw : {}) as Record<string, unknown>;
  if (typeof data.handle !== "string") throw new HttpsError("invalid-argument", "Pick a handle");
  const handle = data.handle.trim().toLowerCase();
  if (!HANDLE.test(handle)) throw new HttpsError("invalid-argument", "Use 3 to 20 letters, numbers, dots or underscores");
  const accepted = data.termsVersion;
  if (!whole(accepted)) throw new HttpsError("invalid-argument", "Accept the terms");
  if (reservedHandle(handle) || (await deps.flagged({ text: handle }))) throw new HttpsError("invalid-argument", "Pick another handle");

  const { db } = deps;
  const userRef = db.collection("users").doc(uid);
  const claim = db.collection("handles").doc(handle);
  const releasing = await db.runTransaction(async (tx) => {
    await refuseDeleted(tx, db, uid);
    const config = parseMarketConfig((await tx.get(db.collection("config").doc("market"))).data());
    if (accepted < config.termsVersion) throw new HttpsError("failed-precondition", "Update DoomPet to read the new market rules", { reason: "old_rules" });
    const taken = await tx.get(claim);
    if (taken.exists && taken.get("uid") !== uid) throw new HttpsError("already-exists", "That handle is taken");
    const user = await tx.get(userRef);
    const old = user.get("handle");
    const pending = user.get("handleReleasing");
    const stale: string[] = (Array.isArray(pending) ? pending.filter((h): h is string => typeof h === "string") : []).filter((h) => h !== handle);
    if (typeof old === "string" && old !== handle && !stale.includes(old)) stale.push(old);
    tx.set(claim, { uid, at: FieldValue.serverTimestamp() });
    // submitScene asks for marketTerms >= config.termsVersion, the same test as above
    tx.set(userRef, { handle, marketTerms: accepted, handleReleasing: stale }, { merge: true });
    return stale;
  });

  // Another call by this user may have run since our claim, so both steps below look at the user as it is now.
  // The rename runs in transactions that read users/{uid} and write the handle found there: a claim change in
  // between conflicts with the read and the transaction runs again, so a listing never gets a handle the user no
  // longer holds. The release keeps any claim a live listing still shows (and leaves it in handleReleasing, so a
  // later join finishes it); that also covers a listing published under the old handle at the same moment.
  const live = await db.collection("listings").where("creator", "==", creatorId(uid)).where("status", "==", "live").get();
  for (let i = 0; i < live.docs.length; i += RENAME_CHUNK) {
    const chunk = live.docs.slice(i, i + RENAME_CHUNK);
    await db.runTransaction(async (tx) => {
      const shown = (await tx.get(userRef)).get("handle");
      if (typeof shown !== "string") return;
      for (const doc of chunk) tx.update(doc.ref, { handle: shown });
    });
  }

  if (releasing.length > 0) {
    await db.runTransaction(async (tx) => {
      const user = await tx.get(userRef);
      const now = user.get("handle");
      const listed = user.get("handleReleasing");
      const due = releasing.filter((h) => h !== now && Array.isArray(listed) && listed.includes(h));
      const refs = due.map((h) => db.collection("handles").doc(h));
      const docs = await Promise.all(refs.map((r) => tx.get(r)));
      const shown = await Promise.all(due.map((h) => tx.get(
        db.collection("listings").where("creator", "==", creatorId(uid)).where("handle", "==", h).where("status", "==", "live").limit(1))));
      const free = due.filter((_, i) => shown[i].empty);
      docs.forEach((d, i) => { if (shown[i].empty && d.exists && d.get("uid") === uid) tx.delete(refs[i]); });
      if (free.length > 0) tx.update(userRef, { handleReleasing: FieldValue.arrayRemove(...free) });
    });
  }
  return { handle };
}

export type SubmissionStatus = "checking" | "waiting" | "approved" | "live" | "refused" | "removed" | "withdrawn";

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const MADE_WITH = ["our_ai", "your_ai", "other"];
const MAX_NAME = 40;
const MAX_IDEA = 500;
const DAY_MS = 24 * 3600_000;
const SCREEN_AT_ONCE = 8;
const COPIED_SHARE = 0.8;
const RETRY_AFTER_MS = 30 * 60_000;
// The note on a pack that can't be read. readUpload's own words can quote the upload's file names, so they stay here.
const UNREADABLE = "A file in the scene couldn't be read.";
const REQUEUE_AFTER_MS = 10 * 60_000;
const GIVE_UP_AFTER_MS = DAY_MS;


interface Submission {
  submissionId: string;
  name: string;
  idea: string;
  style: string;
  madeWith: string;
  jobId?: string;
  replaces?: string;
}

function parseSubmission(raw: unknown): Submission {
  const d = (typeof raw === "object" && raw !== null ? raw : {}) as Record<string, unknown>;
  const bad = (why: string) => new HttpsError("invalid-argument", why);
  if (typeof d.submissionId !== "string" || !UUID.test(d.submissionId)) throw bad("Bad submission id");
  if (typeof d.name !== "string" || d.name.trim().length < 1 || d.name.trim().length > MAX_NAME) throw bad("Name it in up to 40 characters");
  if (typeof d.idea !== "string" || d.idea.trim().length > MAX_IDEA) throw bad("The idea is up to 500 characters");
  if (typeof d.style !== "string" || !Object.prototype.hasOwnProperty.call(STYLE_WORDS, d.style)) throw bad("Bad style");
  if (typeof d.madeWith !== "string" || !MADE_WITH.includes(d.madeWith)) throw bad("Bad maker");
  if ((d.jobId !== undefined) !== (d.madeWith === "our_ai")) throw bad("Only Our AI scenes have a job");
  for (const key of ["jobId", "replaces"] as const) {
    const v = d[key];
    if (v !== undefined && !isId(v)) throw bad(`Bad ${key}`);
  }
  return {
    submissionId: d.submissionId.toLowerCase(),
    name: d.name.trim(),
    idea: d.idea.trim(),
    style: d.style,
    madeWith: d.madeWith,
    ...(typeof d.jobId === "string" ? { jobId: d.jobId } : {}),
    ...(typeof d.replaces === "string" ? { replaces: d.replaces } : {}),
  };
}

// Storage says a file isn't there with 404; any other error is a blip to retry, not an answer
const isNotFound = (e: unknown) => (e as { code?: unknown } | null)?.code === 404;
// The queue already holds a task with this id
const isDuplicateTask = (e: unknown) => {
  const code = (e as { code?: unknown } | null)?.code;
  // firebase-admin's task queue throws a FirebaseFunctionsError with "functions/task-already-exists"
  return code === "functions/task-already-exists" || code === "task-already-exists" || code === "already-exists" || code === 6 || code === 409;
};
async function enqueue(deps: MarketDeps, submissionId: string): Promise<void> {
  try {
    await deps.enqueueCheck({ submissionId });
  } catch (e) {
    if (!isDuplicateTask(e)) throw e;
  }
}

// Takes a scene the creator has uploaded and queues its check. The client makes the id, so a retry finds the first try.
export async function submitScene(deps: MarketDeps, uid: string, raw: unknown): Promise<{ submissionId: string; status: SubmissionStatus }> {
  const req = parseSubmission(raw);
  const { db } = deps;
  const id = req.submissionId;
  const meta = await deps.bucket.file(uploadFile(uid, id)).getMetadata().then(([m]) => m, (e) => {
    if (isNotFound(e)) return null;
    throw e;
  });
  if (!meta) throw new HttpsError("failed-precondition", "Upload the scene first");
  if (typeof meta.md5Hash !== "string") throw new HttpsError("failed-precondition", "The upload isn't ready");

  const ref = db.collection("submissions").doc(id);
  const result = await db.runTransaction(async (tx) => {
    await refuseDeleted(tx, db, uid);
    const existing = await tx.get(ref);
    if (existing.exists) {
      if (existing.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your submission");
      // The first try may have made the document and lost its task; checking is safe to queue twice
      const status = existing.get("status") as SubmissionStatus;
      // A client can't make checks pile up: it queues one again only when the last one is over 10 minutes old
      const queued = existing.get("queuedAt");
      const due = !(queued instanceof Timestamp) || queued.toMillis() <= deps.now() - REQUEUE_AFTER_MS;
      if (status === "checking" && due) tx.update(ref, { queuedAt: Timestamp.fromMillis(deps.now()) });
      return { status, enqueue: status === "checking" && due };
    }
    const userRef = db.collection("users").doc(uid);
    const user = await tx.get(userRef);
    const config = parseMarketConfig((await tx.get(db.collection("config").doc("market"))).data());
    if (typeof user.get("handle") !== "string") throw new HttpsError("failed-precondition", "Pick a handle first");
    const accepted = user.get("marketTerms");
    if (!whole(accepted) || accepted < config.termsVersion) throw new HttpsError("failed-precondition", "Accept the terms first");
    if (req.jobId !== undefined) {
      const job = await tx.get(db.collection("sceneJobs").doc(req.jobId));
      if (!job.exists) throw new HttpsError("invalid-argument", "That scene wasn't made with Our AI");
      if (job.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your scene");
    }
    if (req.replaces !== undefined) {
      const listing = await tx.get(db.collection("listings").doc(req.replaces));
      if (!listing.exists || listing.get("status") !== "live" || listing.get("creator") !== creatorId(uid)) {
        throw new HttpsError("failed-precondition", "That scene can't be replaced");
      }
    }
    const mine = db.collection("submissions").where("uid", "==", uid);
    const waiting = await tx.get(mine.where("status", "in", ["checking", "waiting"]));
    if (waiting.size >= config.maxWaiting) throw new HttpsError("resource-exhausted", "Too many scenes are waiting");
    const today = await tx.get(mine.where("at", ">", Timestamp.fromMillis(deps.now() - DAY_MS)));
    if (today.size >= config.maxPerDay) throw new HttpsError("resource-exhausted", "Too many scenes today");
    // The counts above are queries, and a transaction doesn't lock what a query hasn't found yet: two submits at once
    // would both count the same. Both also write the user document, though, so one of them waits for the other and
    // runs again, and then its queries see the other's submission.
    tx.set(userRef, { submittedAt: Timestamp.fromMillis(deps.now()) }, { merge: true });
    tx.set(ref, {
      uid,
      name: req.name,
      idea: req.idea,
      style: req.style,
      madeWith: req.madeWith,
      ...(req.jobId !== undefined ? { jobId: req.jobId } : {}),
      ...(req.replaces !== undefined ? { replaces: req.replaces } : {}),
      status: "checking",
      uploadMd5: meta.md5Hash,
      at: Timestamp.fromMillis(deps.now()),
      queuedAt: Timestamp.fromMillis(deps.now()),
    });
    return { status: "checking" as SubmissionStatus, enqueue: true };
  });
  if (result.enqueue) {
    try {
      await enqueue(deps, id);
    } catch (e) {
      // Not queued after all: the next try must be allowed to queue it
      await ref.update({ queuedAt: FieldValue.delete() }).catch(() => undefined);
      throw e;
    }
  }
  return { submissionId: id, status: result.status };
}

async function inGroups<T, R>(items: T[], size: number, run: (item: T) => Promise<R>): Promise<R[]> {
  const out: R[] = [];
  for (let i = 0; i < items.length; i += size) out.push(...(await Promise.all(items.slice(i, i + size).map(run))));
  return out;
}

// Each frame on its own: copied when its hash is in a live listing by someone else. The caller's own frames never count.
// A frame has two hashes, of the upload's bytes and of the clean re-encode (what listingFrames holds), and either one
// matching counts: re-saving a market frame changes its bytes but not its pixels, so its clean hash still matches.
async function copiedFrames(deps: MarketDeps, uid: string, raw: string[], clean: string[]): Promise<{ frames: number; listings: string[] }> {
  const { db } = deps;
  const distinct = [...new Set([...raw, ...clean])];
  const owners = new Map<string, { listingId: string; creator: unknown }>();
  for (let i = 0; i < distinct.length; i += BATCH) {
    const got = await db.getAll(...distinct.slice(i, i + BATCH).map((h) => db.collection("listingFrames").doc(h)));
    for (const f of got) if (f.exists && typeof f.get("listingId") === "string") owners.set(f.id, { listingId: f.get("listingId"), creator: f.get("creator") });
  }
  const me = creatorId(uid);
  const others = new Map([...owners].filter(([, o]) => o.creator !== me));
  const ids = [...new Set([...others.values()].map((o) => o.listingId))];
  const live = new Set<string>();
  if (ids.length) {
    for (const l of await db.getAll(...ids.map((l) => db.collection("listings").doc(l)))) {
      if (l.exists && l.get("status") === "live" && l.get("creator") !== me) live.add(l.id);
    }
  }
  const liveOwner = (h: string | undefined) => {
    const id = h === undefined ? undefined : others.get(h)?.listingId;
    return id !== undefined && live.has(id) ? id : null;
  };
  const matched = raw.map((h, i) => liveOwner(h) ?? liveOwner(clean[i])).filter((o): o is string => o !== null);
  return { frames: matched.length, listings: [...new Set(matched)] };
}

type Outcome = "written" | "gone" | "settled";

// Writes the outcome only if the submission is still there and still checking
async function settle(deps: MarketDeps, ref: DocumentReference, fields: Record<string, unknown>): Promise<Outcome> {
  return deps.db.runTransaction(async (tx) => {
    const now = await tx.get(ref);
    if (!now.exists) return "gone";
    if (now.get("status") !== "checking") return "settled";
    tx.update(ref, fields);
    return "written";
  });
}

// Reads the uploaded pack, cleans it and screens it, then leaves it for the owner to review. Screening records what
// it finds and refuses nothing about what a pack shows; a person decides that.
export async function checkSubmission(deps: MarketDeps, submissionId: string): Promise<void> {
  const { db, bucket } = deps;
  const ref = db.collection("submissions").doc(submissionId);
  const snap = await ref.get();
  if (!snap.exists || snap.get("status") !== "checking") return;
  const uid = snap.get("uid") as string;
  const folder = checkedFolder(uid, submissionId);
  // This run's outputs; two runs of one check never share a path
  const runFolder = `${folder}${randomUUID()}/`;

  // An account deletion may have taken the submission while this ran: then every file made for it goes. If another
  // run or a withdrawal settled it first, only this run's own files go.
  // The website shows the creator's handle beside the submission (joinMarket screened it)
  const shown = (await db.collection("users").doc(uid).get()).get("handle");
  const handle = typeof shown === "string" ? { handle: shown } : {};
  const finish = async (fields: Record<string, unknown>): Promise<void> => {
    const out = await settle(deps, ref, { ...fields, ...handle });
    if (out === "gone") await bucket.deleteFiles({ prefix: folder });
    else if (out === "settled") await bucket.deleteFiles({ prefix: runFolder });
  };
  const refuse = (reason: string, note: string, more: Record<string, unknown> = {}) => finish({ status: "refused", reason, note, ...more });

  const bytes = await bucket.file(uploadFile(uid, submissionId)).download().then(([b]) => b, (e) => {
    if (isNotFound(e)) return null;
    throw e;
  });
  if (!bytes) return refuse("broken", "The upload is missing");
  // Storage's md5Hash is base64; the upload must be the one that was submitted
  const recorded = snap.get("uploadMd5");
  if (typeof recorded !== "string" || createHash("md5").update(bytes).digest("base64") !== recorded) return refuse("broken", "The upload changed");
  const up = readUpload(bytes);
  // The creator reads the note, so it is fixed words: the problem can name files from the upload
  if ("problem" in up) return refuse("broken", UNREADABLE);
  const hashes = frameHashes(up);

  // Nothing from the upload's own text or unknown keys reaches a phone: the clean scene is built field by field
  // with the screened name and idea
  const idea = snap.get("idea") as string;
  const scene = cleanScene(up.scene, snap.get("name") as string, idea);
  let clean: Awaited<ReturnType<typeof cleanUpload>>;
  try {
    clean = await cleanUpload({ ...up, scene }, submissionId, 1);
  } catch (e) {
    if (!(e instanceof DecodeError)) throw e;
    logger.warn("A picture can't be decoded", { error: e.cause instanceof Error ? e.cause.name : "unknown" });
    return refuse("broken", "A picture can't be decoded");
  }
  const copied = await copiedFrames(deps, uid, hashes, clean.cleanHashes);
  if (copied.frames >= COPIED_SHARE * hashes.length) {
    return refuse("copied", "Most of the pictures are already in the market", { screening: { copied } });
  }

  const name = await deps.flagged({ text: snap.get("name") });
  const ideaFlag = idea ? await deps.flagged({ text: idea }) : false;
  const results = await inGroups(up.scene.frames, SCREEN_AT_ONCE, async (n) => ({ frame: n, flag: await deps.flagged({ image: up.frames.get(n)! }) }));
  const frames = results.filter((r) => r.flag !== false);

  await bucket.file(`${runFolder}clean.doompet`).save(clean.pack, { contentType: "application/octet-stream", resumable: false });
  await Promise.all(clean.stills.map((s, n) => bucket.file(`${runFolder}s${n}.webp`).save(s, { contentType: "image/webp", resumable: false })));
  // files, screening and cleanHashes describe the same run, so they are written together
  await finish({
    status: "waiting",
    files: runFolder,
    screening: { name, idea: ideaFlag, frames, copied },
    frameHashes: hashes,
    cleanHashes: clean.cleanHashes,
    localName: up.scene.name,
    bytes: clean.bytes,
    frames: up.scene.frames.length,
    // A submission sent back to checking after a not_checked approval starts clean
    publishProblem: FieldValue.delete(),
  });
}

// Hourly: a check that never finished is queued again after 30 minutes, and refused after a day
export async function sweepChecking(deps: MarketDeps, now: number): Promise<void> {
  const { db, bucket } = deps;
  const stale = await db.collection("submissions").where("status", "==", "checking").where("at", "<", Timestamp.fromMillis(now - RETRY_AFTER_MS)).limit(BATCH).get();
  for (const doc of stale.docs) {
    try {
      if ((doc.get("at") as Timestamp).toMillis() < now - GIVE_UP_AFTER_MS) {
        const out = await settle(deps, doc.ref, { status: "refused", reason: "broken", note: "The check didn't finish" });
        if (out !== "settled") await bucket.deleteFiles({ prefix: checkedFolder(doc.get("uid"), doc.id) });
      } else {
        await enqueue(deps, doc.id);
        await doc.ref.update({ queuedAt: Timestamp.fromMillis(now) });
      }
    } catch (e) {
      logger.warn("Sweeping a submission failed", { error: e instanceof Error ? e.name : "unknown" });
    }
  }
}

const marketFile = (listingId: string, revision: number) => `market/${listingId}/r${revision}.doompet`;
const marketStill = (listingId: string, revision: number, n: number) => `market/${listingId}/r${revision}/s${n}.webp`;
const MAX_SETS = 20;
const NOTICE_LEASE_MS = 5 * 60_000;
const GONE = "The scene it replaces isn't in the market any more.";
const NEWER = "A newer version of this scene was published.";

// Tells the creator how their submission ended, at least once: `notifiedAt` is written only after notifyMarket
// returns, so a crash or a throw leaves it unset and a redelivery sends the notice again. A short lease keeps two
// runs at the same moment from both sending it; a failed send gives the lease back.
async function notice(deps: MarketDeps, ref: DocumentReference, status: "live" | "refused" | "removed"): Promise<void> {
  const uid = await deps.db.runTransaction(async (tx) => {
    const s = await tx.get(ref);
    if (!s.exists || s.get("notifiedAt") !== undefined) return null;
    const at = s.get("noticeAt");
    // Another run holds the lease and hasn't finished. Failing makes the platform retry, so a run that crashed
    // after taking the lease can't lose the notice: the retry finds either notifiedAt or an expired lease.
    if (at instanceof Timestamp && at.toMillis() > deps.now() - NOTICE_LEASE_MS) throw new Error("A notice is already being sent");
    tx.update(ref, { noticeAt: Timestamp.fromMillis(deps.now()) });
    return typeof s.get("uid") === "string" ? (s.get("uid") as string) : null;
  });
  if (uid === null) return;
  try {
    await deps.notifyMarket(uid, ref.id, status);
  } catch (e) {
    await ref.update({ noticeAt: FieldValue.delete() }).catch(() => {});
    throw e;
  }
  await ref.update({ notifiedAt: Timestamp.fromMillis(deps.now()) });
}

type Reserved = { listingId: string; revision: number } | "refused" | null;

// Step 1 of publishing: the listing id and revision go on the approved submission once, so a second delivery of
// the same approval uses the same ones. Revisions of a listing come from a private counter (listingRevisions, which
// no client can read), so two replacements approved together never share one; numbers may skip. A replacement whose
// target isn't live is refused here. Null when the submission isn't approved (any more).
async function reserve(deps: MarketDeps, ref: DocumentReference): Promise<Reserved> {
  return deps.db.runTransaction(async (tx) => {
    const sub = await tx.get(ref);
    if (!sub.exists || sub.get("status") !== "approved") return null;
    const had = sub.get("listingId");
    const hadRevision = sub.get("revision");
    if (typeof had === "string" && whole(hadRevision) && hadRevision > 0) return { listingId: had, revision: hadRevision };
    const replaces = sub.get("replaces");
    if (typeof replaces !== "string") {
      const listingId = randomUUID();
      tx.set(deps.db.collection("listingRevisions").doc(listingId), { last: 1 });
      tx.update(ref, { listingId, revision: 1 });
      return { listingId, revision: 1 };
    }
    const target = await tx.get(deps.db.collection("listings").doc(replaces));
    const counter = await tx.get(deps.db.collection("listingRevisions").doc(replaces));
    if (!target.exists || target.get("status") !== "live" || !whole(target.get("revision"))) {
      tx.update(ref, { status: "refused", reason: "other", note: GONE });
      return "refused" as const;
    }
    const last = counter.get("last");
    const revision = Math.max(whole(last) ? last : 0, target.get("revision")) + 1;
    tx.set(counter.ref, { last: revision });
    tx.update(ref, { listingId: replaces, revision });
    return { listingId: replaces, revision };
  });
}

// What a reviewer's edits must satisfy before anything is published
type Problem = "name" | "idea" | "rank" | "sets";
function editProblem(sub: { name: unknown; idea: unknown; rank: unknown; sets: unknown }, collections: Set<string>): Problem | null {
  const { name, idea, rank, sets } = sub;
  if (typeof name !== "string" || name !== name.trim() || name.length < 1 || name.length > MAX_NAME) return "name";
  if (idea !== undefined && (typeof idea !== "string" || idea.length > MAX_IDEA)) return "idea";
  if (rank !== undefined && (typeof rank !== "number" || !Number.isInteger(rank))) return "rank";
  if (sets !== undefined && (!Array.isArray(sets) || sets.length > MAX_SETS || sets.some((x) => typeof x !== "string" || !collections.has(x)))) return "sets";
  return null;
}

// The checked copy a submission's check left (`files` and `cleanHashes`, written together); null when it has none
function checkedFiles(sub: DocumentData | undefined): { folder: string; hashes: unknown[] } | null {
  const folder = sub?.files;
  const hashes = sub?.cleanHashes;
  return typeof folder === "string" && folder.endsWith("/") && Array.isArray(hashes) ? { folder, hashes } : null;
}

// Approval (the owner's website sets `approved`): rebuilds the pack from the checked copy with the approved name and
// idea, writes it and the stills under market/, then makes the listing and marks the submission live in one
// transaction. Safe to run twice for one approval: ids are reserved first, files are overwritten, and only the run
// that finds the submission still approved publishes. Notices are at-least-once (see `notice`).
async function publish(deps: MarketDeps, id: string): Promise<void> {
  const { db, bucket } = deps;
  const ref = db.collection("submissions").doc(id);
  const first = await ref.get();
  if (!first.exists) return;
  // A delivery after the outcome was written: only the notice may be missing
  if (first.get("status") === "live" || first.get("status") === "refused") return notice(deps, ref, first.get("status"));
  if (first.get("status") !== "approved") return;
  const config = parseMarketConfig((await db.collection("config").doc("market").get()).data());
  const problem = editProblem(
    { name: first.get("name"), idea: first.get("idea"), rank: first.get("rank"), sets: first.get("sets") },
    new Set(config.collections.map((c) => c.id)),
  );
  // Left approved with the reason written, so the website can show why nothing went live
  const stuck = async (why: Problem | "not_checked" | "broken", seen: DocumentData | undefined): Promise<void> => {
    if (seen?.publishProblem !== why) await ref.update({ publishProblem: why });
  };
  if (problem) return stuck(problem, first.data());
  // Approved before its check finished (it was never waiting): there is no checked copy to publish
  if (!checkedFiles(first.data())) return stuck("not_checked", first.data());

  const reserved = await reserve(deps, ref);
  if (reserved === "refused") return notice(deps, ref, "refused");
  if (!reserved) return;
  const { listingId, revision } = reserved;
  const snap = await ref.get();
  if (!snap.exists || snap.get("status") !== "approved") return;
  const uid = snap.get("uid") as string;
  const checked = checkedFiles(snap.data());
  if (!checked) {
    logger.error("An approved submission has no checked files", { submission: id });
    return stuck("not_checked", snap.data());
  }
  const { folder, hashes } = checked;
  const name = snap.get("name") as string;
  const idea = typeof snap.get("idea") === "string" ? (snap.get("idea") as string) : "";

  // A missing checked copy is as unreadable as a damaged one; any other storage error is a blip, retried
  const bytes = await bucket.file(`${folder}clean.doompet`).download().then(([b]) => b, (e) => {
    if (isNotFound(e)) return null;
    throw e;
  });
  const up = bytes ? readUpload(bytes) : null;
  if (!up || "problem" in up) {
    logger.error("A checked pack can't be read", { submission: id });
    return stuck("broken", snap.data());
  }
  const scene = cleanScene(up.scene, name, idea);
  const pack = buildPack({ id: listingId, revision, scene, frames: up.frames });
  await bucket.file(marketFile(listingId, revision)).save(pack, { contentType: "application/octet-stream", resumable: false });
  await Promise.all(scene.stages.map((_, n) => bucket.file(`${folder}s${n}.webp`).copy(bucket.file(marketStill(listingId, revision, n)))));

  const creator = creatorId(uid);
  const listingRef = db.collection("listings").doc(listingId);
  const userRef = db.collection("users").doc(uid);
  const distinct = [...new Set(hashes.filter((x): x is string => typeof x === "string"))];
  type Outcome = { kind: "none" | "live" } | { kind: "refused"; ownFiles: boolean };
  const isDeleted = (e: unknown) => e instanceof HttpsError && e.code === "unauthenticated";
  // The deletion writes its tombstone first, so a publish after it makes no listing; the deletion removes the submission
  const outcome = await db.runTransaction(async (tx): Promise<Outcome | "deleted"> => {
    try {
      await refuseDeleted(tx, db, uid);
    } catch (e) {
      if (isDeleted(e)) return "deleted";
      throw e;
    }
    const now = await tx.get(ref);
    if (!now.exists || now.get("status") !== "approved") return { kind: "none" };
    // The handle shown is the one the user holds in this transaction
    const handle = (await tx.get(userRef)).get("handle");
    if (typeof handle !== "string") {
      logger.warn("An approved submission's creator has no handle", { submission: id });
      tx.update(ref, { publishProblem: "no_handle" });
      return { kind: "none" };
    }
    const listing = await tx.get(listingRef);
    const replacing = typeof now.get("replaces") === "string";
    const older = replacing ? await tx.get(db.collection("submissions").where("listingId", "==", listingId).where("status", "==", "live")) : null;
    // Each frame keeps its first owner, unless that listing is gone or the owner is this scene or its creator
    const owned = distinct.length ? await tx.getAll(...distinct.map((h) => db.collection("listingFrames").doc(h))) : [];
    const others = [...new Set(owned.filter((f) => f.exists && f.get("listingId") !== listingId && f.get("creator") !== creator).map((f) => f.get("listingId") as string))];
    const otherListings = others.length ? await tx.getAll(...others.map((l) => db.collection("listings").doc(l))) : [];
    const stillLive = new Set(otherListings.filter((l) => l.exists && l.get("status") === "live").map((l) => l.id));

    if (replacing) {
      // Its files go only if the listing it read doesn't serve this revision
      const refuse = (note: string): Outcome => {
        tx.update(ref, { status: "refused", reason: "other", note });
        return { kind: "refused", ownFiles: !listing.exists || listing.get("revision") !== revision };
      };
      if (!listing.exists || listing.get("status") !== "live") return refuse(GONE);
      if (!(listing.get("revision") < revision)) return refuse(NEWER);
    }
    const setsFrom = Array.isArray(now.get("sets")) ? now.get("sets") : listing.get("sets");
    const sets = (Array.isArray(setsFrom) ? setsFrom : []).filter((s: unknown): s is string => typeof s === "string").slice(0, MAX_SETS);
    const rankFrom = typeof now.get("rank") === "number" ? now.get("rank") : listing.get("rank");
    // A new revision keeps the counts the roll-up wrote: it rewrites only numbers that changed. `set` refuses undefined.
    const counts = replacing
      ? Object.fromEntries((["uses", "week", "lastWeek", "hot"] as const).flatMap((k) => (listing.get(k) === undefined ? [] : [[k, listing.get(k)]])))
      : {};
    tx.set(listingRef, {
      ...counts,
      status: "live",
      name,
      idea,
      style: now.get("style"),
      frames: scene.frames.length,
      bytes: pack.length,
      stages: scene.stages.map((s) => s.from),
      stills: scene.stages.map((_, n) => marketStill(listingId, revision, n)),
      pack: marketFile(listingId, revision),
      revision,
      handle,
      creator,
      sets,
      rank: typeof rankFrom === "number" && Number.isFinite(rankFrom) ? rankFrom : 0,
      publishedAt: Timestamp.fromMillis(deps.now()),
    });
    owned.forEach((f, i) => {
      const other = f.exists && f.get("listingId") !== listingId && f.get("creator") !== creator;
      if (!other || !stillLive.has(f.get("listingId"))) tx.set(db.collection("listingFrames").doc(distinct[i]), { listingId, creator });
    });
    // The earlier version's submission is over; its creator needs no notice
    for (const old of older?.docs ?? []) if (old.id !== id) tx.update(old.ref, { status: "removed", notifiedAt: Timestamp.fromMillis(deps.now()) });
    tx.update(ref, { status: "live", listingId, publishProblem: FieldValue.delete() });
    return { kind: "live" };
  });
  if (outcome === "deleted") return;
  if (outcome.kind === "refused" && outcome.ownFiles) {
    await bucket.deleteFiles({ prefix: `market/${listingId}/r${revision}/` });
    await bucket.file(marketFile(listingId, revision)).delete({ ignoreNotFound: true });
  }
  if (outcome.kind !== "none") await notice(deps, ref, outcome.kind);
}

// The owner's website decides: `approved` publishes, `refused` tells the creator
export async function onSubmissionChanged(deps: MarketDeps, id: string, before: DocumentData | undefined, after: DocumentData | undefined): Promise<void> {
  if (!after) return;
  // A reviewer who fixes the words of an approved submission that couldn't be published asks for another try
  const fixed = before?.status === "approved" && after.status === "approved" && before.publishProblem !== undefined && (["name", "idea", "rank", "sets"] as const).some((k) => JSON.stringify(before[k]) !== JSON.stringify(after[k]));
  if (before?.status === after.status && !fixed) return;
  if (after.status === "approved") await publish(deps, id);
  else if (after.status === "refused") await notice(deps, deps.db.collection("submissions").doc(id), "refused");
}

// A listing the owner's website took down: its submission says so and the creator hears (at least once). The files
// stay for review.
export async function onListingChanged(deps: MarketDeps, id: string, before: DocumentData | undefined, after: DocumentData | undefined): Promise<void> {
  if (!isRemoval(before, after)) return;
  const { db } = deps;
  await db.runTransaction(async (tx) => {
    const subs = await tx.get(db.collection("submissions").where("listingId", "==", id).where("status", "==", "live"));
    // The 30 days before the clean-up start now (never recreating a listing that was deleted meanwhile)
    const listingRef = db.collection("listings").doc(id);
    if (after?.goneAt === undefined && (await tx.get(listingRef)).exists) tx.update(listingRef, { goneAt: Timestamp.fromMillis(deps.now()) });
    for (const s of subs.docs) tx.update(s.ref, { status: "removed", notifiedAt: FieldValue.delete(), noticeAt: FieldValue.delete() });
  });
  // Each ending is its own notice, so the live notice's marks are cleared above. Replaced versions carry a notifiedAt, so only the one taken down is left to tell
  // The files go now, after the status write that stops phones listing it. Deleting again on a redelivery is harmless.
  await deps.bucket.deleteFiles({ prefix: `market/${id}/` });
  const removed = await db.collection("submissions").where("listingId", "==", id).where("status", "==", "removed").get();
  for (const s of removed.docs) await notice(deps, s.ref, "removed");
}

// The creator takes their scene out of the market. Ownership is found through their submissions, because a listing
// holds no uid.
export async function withdrawListing(deps: MarketDeps, uid: string, raw: unknown): Promise<{ withdrawn: true }> {
  const data = (typeof raw === "object" && raw !== null ? raw : {}) as Record<string, unknown>;
  const id = data.listingId;
  if (!isId(id)) throw new HttpsError("invalid-argument", "Bad listing");
  const { db } = deps;
  const ref = db.collection("listings").doc(id);
  await db.runTransaction(async (tx) => {
    const listing = await tx.get(ref);
    if (!listing.exists) throw new HttpsError("not-found", "That scene isn't in the market");
    const mine = await tx.get(db.collection("submissions").where("listingId", "==", id).where("uid", "==", uid));
    if (mine.empty) throw new HttpsError("permission-denied", "Not your scene");
    // A removal by the owner's website stays a removal (its trigger deletes the files)
    if (listing.get("status") !== "live") return;
    tx.update(ref, { status: "withdrawn", goneAt: Timestamp.fromMillis(deps.now()) });
    for (const s of mine.docs) if (s.get("status") === "live") tx.update(s.ref, { status: "withdrawn" });
  });
  // Out of the market now, so its files go too (a repeated call deletes nothing more)
  await deps.bucket.deleteFiles({ prefix: `market/${id}/` });
  return { withdrawn: true };
}
