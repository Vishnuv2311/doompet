// The market: scenes people share with each other. This file holds the server's side of it. Creators appear as a
// handle and a `creator` id, never a uid; listings never contain a uid. Everything from the network is untrusted.

import { createHash, randomUUID } from "node:crypto";
import { DocumentReference, FieldValue, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { HttpsError } from "firebase-functions/v2/https";
import { refuseDeleted } from "./account";
import { cleanUpload, DecodeError, frameHashes, readUpload } from "./marketPack";
import { STYLE_WORDS } from "./prompts";
import type { SceneFile } from "./sceneCheck";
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
const BATCH = 500;
const RENAME_CHUNK = 400;

const whole = (v: unknown): v is number => typeof v === "number" && Number.isInteger(v) && v >= 0;
const text = (v: unknown): v is string => typeof v === "string" && v.trim().length > 0;

// A bad field takes its default; a bad collection is dropped.
export function parseMarketConfig(raw: unknown): MarketConfig {
  const c = (typeof raw === "object" && raw !== null ? raw : {}) as Record<string, unknown>;
  const collections: MarketConfig["collections"] = [];
  if (Array.isArray(c.collections)) {
    for (const item of c.collections) {
      const o = (typeof item === "object" && item !== null ? item : {}) as Record<string, unknown>;
      if (text(o.id) && text(o.label) && typeof o.order === "number" && Number.isFinite(o.order)) {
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

// What a listing says about its maker instead of a uid
export function creatorId(uid: string): string {
  return createHash("sha256").update(`doompet-market:${uid}`).digest("hex").slice(0, 16);
}

// Claims a handle (case doesn't matter, it is stored lowercase) and accepts the current terms. A creator who changes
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
  if (await deps.flagged({ text: handle })) throw new HttpsError("invalid-argument", "Pick another handle");

  const { db } = deps;
  const userRef = db.collection("users").doc(uid);
  const claim = db.collection("handles").doc(handle);
  const releasing = await db.runTransaction(async (tx) => {
    await refuseDeleted(tx, db, uid);
    const config = parseMarketConfig((await tx.get(db.collection("config").doc("market"))).data());
    if (accepted < config.termsVersion) throw new HttpsError("failed-precondition", "The terms have changed");
    const taken = await tx.get(claim);
    if (taken.exists && taken.get("uid") !== uid) throw new HttpsError("already-exists", "That handle is taken");
    const user = await tx.get(userRef);
    const old = user.get("handle");
    const pending = user.get("handleReleasing");
    const stale: string[] = (Array.isArray(pending) ? pending.filter((h): h is string => typeof h === "string") : []).filter((h) => h !== handle);
    if (typeof old === "string" && old !== handle && !stale.includes(old)) stale.push(old);
    tx.set(claim, { uid, at: FieldValue.serverTimestamp() });
    tx.set(userRef, { handle, marketTerms: config.termsVersion, handleReleasing: stale }, { merge: true });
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
const MAX_ID = 128;
const DAY_MS = 24 * 3600_000;
const SCREEN_AT_ONCE = 8;
const COPIED_SHARE = 0.8;
const RETRY_AFTER_MS = 30 * 60_000;
const GIVE_UP_AFTER_MS = DAY_MS;

const uploadFile = (uid: string, id: string) => `submissions/${uid}/${id}.doompet`;
const checkedFolder = (uid: string, id: string) => `submissions/${uid}/${id}/`;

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
    if (v !== undefined && (typeof v !== "string" || v.length < 1 || v.length > MAX_ID || v.includes("/"))) throw bad(`Bad ${key}`);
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

  const ref = db.collection("submissions").doc(id);
  const result = await db.runTransaction(async (tx) => {
    await refuseDeleted(tx, db, uid);
    const existing = await tx.get(ref);
    if (existing.exists) {
      if (existing.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your submission");
      // The first try may have made the document and lost its task; checking is safe to queue twice
      const status = existing.get("status") as SubmissionStatus;
      return { status, enqueue: status === "checking" };
    }
    const user = await tx.get(db.collection("users").doc(uid));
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
    tx.set(ref, {
      uid,
      name: req.name,
      idea: req.idea,
      style: req.style,
      madeWith: req.madeWith,
      ...(req.jobId !== undefined ? { jobId: req.jobId } : {}),
      ...(req.replaces !== undefined ? { replaces: req.replaces } : {}),
      status: "checking",
      ...(typeof meta.md5Hash === "string" ? { uploadMd5: meta.md5Hash } : {}),
      at: Timestamp.fromMillis(deps.now()),
    });
    return { status: "checking" as SubmissionStatus, enqueue: true };
  });
  if (result.enqueue) await enqueue(deps, id);
  return { submissionId: id, status: result.status };
}

async function inGroups<T, R>(items: T[], size: number, run: (item: T) => Promise<R>): Promise<R[]> {
  const out: R[] = [];
  for (let i = 0; i < items.length; i += size) out.push(...(await Promise.all(items.slice(i, i + size).map(run))));
  return out;
}

// Each frame on its own: copied when its hash is in a live listing by someone else. The caller's own frames never count.
async function copiedFrames(deps: MarketDeps, uid: string, hashes: string[]): Promise<{ frames: number; listings: string[] }> {
  const { db } = deps;
  const distinct = [...new Set(hashes)];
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
  const matched = hashes.filter((h) => live.has(others.get(h)?.listingId ?? ""));
  const listings = [...new Set(matched.map((h) => others.get(h)!.listingId))];
  return { frames: matched.length, listings };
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
  const finish = async (fields: Record<string, unknown>): Promise<void> => {
    const out = await settle(deps, ref, fields);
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
  if (typeof recorded === "string" && createHash("md5").update(bytes).digest("base64") !== recorded) return refuse("broken", "The upload changed");
  const up = readUpload(bytes);
  if ("problem" in up) return refuse("broken", up.problem);
  const hashes = frameHashes(up);
  const copied = await copiedFrames(deps, uid, hashes);
  if (copied.frames >= COPIED_SHARE * hashes.length) {
    return refuse("copied", "Most of the pictures are already in the market", { screening: { copied } });
  }

  // Nothing from the upload's own text reaches a phone: the clean scene takes the screened name and idea
  const idea = snap.get("idea") as string;
  // and only the fields the format defines are carried over
  const u = up.scene;
  const scene: SceneFile = {
    format: u.format,
    name: snap.get("name") as string,
    frames: u.frames,
    ...(u.weights !== undefined ? { weights: u.weights } : {}),
    clips: u.clips,
    stages: u.stages,
    ...(u.box !== undefined ? { box: u.box } : {}),
    ...(u.throw !== undefined ? { throw: u.throw } : {}),
    ...(idea ? { about: { description: idea } } : {}),
  };
  let clean: Awaited<ReturnType<typeof cleanUpload>>;
  try {
    clean = await cleanUpload({ ...up, scene }, submissionId, 1);
  } catch (e) {
    if (!(e instanceof DecodeError)) throw e;
    logger.warn("A picture can't be decoded", { error: e.cause instanceof Error ? e.cause.name : "unknown" });
    return refuse("broken", "A picture can't be decoded");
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
      }
    } catch (e) {
      logger.warn("Sweeping a submission failed", { error: e instanceof Error ? e.name : "unknown" });
    }
  }
}
