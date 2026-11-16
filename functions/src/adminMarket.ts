// The admin website's review queue. Must not load sharp, googleapis or openai: see admin.ts.
import { DocumentData, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import type { Op } from "./admin";
import type { Ok, SubmissionDetail, SubmissionView } from "./adminTypes";
import { decisionProblem, editsProblem, listingView, reportView, submissionView } from "./adminRules";
import { MAX_SETS, parseMarketConfig } from "./marketEdit";

const QUEUE_MAX = 200;
const PAGE = 50;
const LISTED = ["checking", "approved", "refused", "live", "removed", "withdrawn"];
const EDITS = ["name", "idea", "sets", "rank"] as const;
const OK: Ok = { ok: true };

function idOf(input: Record<string, unknown>): string {
  const id = input.id;
  if (typeof id !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(id)) throw new HttpsError("invalid-argument", "That isn't a submission.");
  return id;
}

const shelvesOf = (config: DocumentData | undefined) => new Set(parseMarketConfig(config).collections.map((c) => c.id));

function given(input: Record<string, unknown>, keys: readonly string[]): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const k of keys) if (input[k] !== undefined) out[k] = input[k];
  return out;
}

const queue: Op = {
  write: false,
  async run({ db }) {
    const snap = await db.collection("submissions").where("status", "==", "waiting").orderBy("at", "asc").limit(QUEUE_MAX).get();
    const items = snap.docs.map((d) => submissionView(d.id, d.data()));
    // Array.sort is stable, so each group stays oldest first
    items.sort((a, b) => Number(b.flagged) - Number(a.flagged));
    return { items };
  },
};

const submissions: Op = {
  write: false,
  async run({ db }, input) {
    const status = input.status;
    if (typeof status !== "string" || !LISTED.includes(status)) throw new HttpsError("invalid-argument", "That isn't a list of submissions.");
    let q = db.collection("submissions").where("status", "==", status).orderBy("at", "desc");
    if (input.before !== undefined) {
      if (typeof input.before !== "number" || !Number.isFinite(input.before)) throw new HttpsError("invalid-argument", "That isn't a place in the list.");
      q = q.startAfter(Timestamp.fromMillis(input.before));
    }
    const snap = await q.limit(PAGE).get();
    const items: SubmissionView[] = snap.docs.map((d) => submissionView(d.id, d.data()));
    return { items };
  },
};

const stillNumber = (path: string): number | null => {
  const m = /^s(\d+)\.webp$/.exec(path.split("/").pop() ?? "");
  return m ? Number(m[1]) : null;
};

const submission: Op = {
  write: false,
  async run({ db, bucket }, input) {
    const snap = await db.doc(`submissions/${idOf(input)}`).get();
    if (!snap.exists) throw new HttpsError("not-found", "That submission isn't there.");
    const doc = snap.data()!;
    const files = typeof doc.files === "string" && doc.files.startsWith("submissions/") && doc.files.endsWith("/") ? doc.files : null;
    let stills: string[] = [];
    if (files) {
      const [list] = await bucket.getFiles({ prefix: files });
      stills = list
        .map((f) => f.name)
        .filter((n) => n.slice(files.length) === n.split("/").pop() && stillNumber(n) !== null)
        .sort((a, b) => stillNumber(a)! - stillNumber(b)!);
    }
    let job: SubmissionDetail["job"] = null;
    if (typeof doc.jobId === "string" && doc.jobId) {
      const j = (await db.doc(`sceneJobs/${doc.jobId}`).get()).data();
      if (j && typeof j.description === "string") job = { description: j.description, style: typeof j.style === "string" ? j.style : "", frames: typeof j.frames === "number" ? j.frames : 0 };
    }
    const detail: SubmissionDetail = { ...submissionView(snap.id, doc), pack: files ? `${files}clean.doompet` : null, stills, job };
    return detail;
  },
};

const noLonger = () => new HttpsError("failed-precondition", "No longer waiting");
const bad = (m: string) => new HttpsError("invalid-argument", m);
const NOTHING = "Change something to save.";

// A listing edit: the fields sent, and only those
function sentProblem(edits: Record<string, unknown>, shelves: Set<string>): string | null {
  const { rank, sets } = edits;
  if (rank !== undefined && (typeof rank !== "number" || !Number.isInteger(rank))) return "The rank is a whole number";
  if (sets !== undefined && (!Array.isArray(sets) || sets.length > MAX_SETS || sets.some((x) => typeof x !== "string" || !shelves.has(x)))) return "One of the shelves doesn't exist any more";
  return null;
}

const decide: Op = {
  write: true,
  async run({ db }, input, ctx) {
    const id = idOf(input);
    ctx.target(id);
    const ref = db.doc(`submissions/${id}`);
    const set = await db.runTransaction(async (tx) => {
      const [sub, config] = await Promise.all([tx.get(ref), tx.get(db.doc("config/market"))]);
      if (!sub.exists) throw new HttpsError("not-found", "That submission isn't there.");
      const stored = sub.data()!;
      const stuck = stored.status === "approved" && stored.publishProblem !== undefined;
      if (stored.status !== "waiting" && !(stuck && input.status === "refused")) throw noLonger();
      const problem = decisionProblem(input, stored, shelvesOf(config.data()));
      if (problem) throw bad(problem);
      const fields = { status: input.status, ...given(input, input.status === "refused" ? ["reason", "note"] : ["note", ...EDITS]) };
      tx.update(ref, fields);
      return fields;
    });
    ctx.note({ status: set.status, after: set });
    return OK;
  },
};

const fixSubmission: Op = {
  write: true,
  async run({ db }, input, ctx) {
    const id = idOf(input);
    ctx.target(id);
    const ref = db.doc(`submissions/${id}`);
    const edits = given(input, EDITS);
    if (Object.keys(edits).length === 0) throw bad(NOTHING);
    ctx.note({ after: edits });
    await db.runTransaction(async (tx) => {
      const [sub, config] = await Promise.all([tx.get(ref), tx.get(db.doc("config/market"))]);
      if (!sub.exists) throw new HttpsError("not-found", "That submission isn't there.");
      const stored = sub.data()!;
      if (stored.status !== "approved" || stored.publishProblem === undefined) throw new HttpsError("failed-precondition", "Nothing is stuck on that submission");
      const problem = editsProblem(edits, stored, shelvesOf(config.data()));
      if (problem) throw bad(problem);
      tx.update(ref, edits);
    });
    return OK;
  },
};

const BACK: Record<string, string> = { not_checked: "checking", no_handle: "waiting" };

const requeue: Op = {
  write: true,
  async run({ db }, input, ctx) {
    const id = idOf(input);
    ctx.target(id);
    ctx.note({ after: { status: input.to } });
    const ref = db.doc(`submissions/${id}`);
    await db.runTransaction(async (tx) => {
      const sub = await tx.get(ref);
      if (!sub.exists) throw new HttpsError("not-found", "That submission isn't there.");
      const stored = sub.data()!;
      const wanted = BACK[stored.publishProblem as string];
      if (stored.status !== "approved" || !wanted || input.to !== wanted) throw new HttpsError("failed-precondition", "That can't be sent back that way");
      tx.update(ref, { status: wanted });
    });
    return OK;
  },
};

const LISTING_STATUSES = ["live", "removed", "withdrawn"];
const LISTINGS_MAX = 300;
const REPORTS_MAX = 200;

const listingId = (input: Record<string, unknown>) => {
  const id = input.id;
  if (typeof id !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(id)) throw new HttpsError("invalid-argument", "That isn't a listing.");
  return id;
};
const noListing = () => new HttpsError("not-found", "That listing isn't there.");
const notLive = () => new HttpsError("failed-precondition", "That listing isn't live");

const listings: Op = {
  write: false,
  async run({ db }, input) {
    const status = input.status;
    if (typeof status !== "string" || !LISTING_STATUSES.includes(status)) throw new HttpsError("invalid-argument", "That isn't a list of listings.");
    const snap = await db.collection("listings").where("status", "==", status).orderBy("publishedAt", "desc").limit(LISTINGS_MAX).get();
    return { items: snap.docs.map((d) => listingView(d.id, d.data())) };
  },
};

const editListing: Op = {
  write: true,
  async run({ db }, input, ctx) {
    const id = listingId(input);
    ctx.target(id);
    const ref = db.doc(`listings/${id}`);
    const edits = given(input, ["rank", "sets"]);
    if (Object.keys(edits).length === 0) throw bad(NOTHING);
    ctx.note({ after: edits });
    await db.runTransaction(async (tx) => {
      const [snap, config] = await Promise.all([tx.get(ref), tx.get(db.doc("config/market"))]);
      if (!snap.exists) throw noListing();
      if (snap.get("status") !== "live") throw notLive();
      // Only what was sent is checked: a stored shelf that has since been removed must not block a rank change
      const problem = sentProblem(edits, shelvesOf(config.data()));
      if (problem) throw bad(problem);
      tx.update(ref, edits);
    });
    return OK;
  },
};

const removeListing: Op = {
  write: true,
  async run({ db }, input, ctx) {
    const id = listingId(input);
    ctx.target(id);
    const ref = db.doc(`listings/${id}`);
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) throw noListing();
      if (snap.get("status") !== "live") throw notLive();
      // The onListingUpdated trigger deletes the files and starts goneAt
      tx.update(ref, { status: "removed" });
    });
    return OK;
  },
};

const marketReports: Op = {
  write: false,
  async run({ db }) {
    const snap = await db.collection("marketReports").orderBy("lastAt", "desc").limit(REPORTS_MAX).get();
    const listingDocs = await Promise.all(snap.docs.map((d) => db.doc(`listings/${d.id}`).get()));
    return { items: snap.docs.map((d, i) => reportView(d.id, d.data(), listingDocs[i].data())) };
  },
};

export const marketOps: Record<string, Op> = { queue, submissions, submission, decide, fixSubmission, requeue, listings, editListing, removeListing, marketReports };
