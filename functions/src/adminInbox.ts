// The admin website's inbox for Talk to DoomPet (docs/feedback.md). Must not load sharp, googleapis or openai: see admin.ts.
// The site writes a thread's `status` and new `dev` messages only; the onFeedbackMessage trigger sets lastAt and lastFrom and pushes.
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import type { Op } from "./admin";
import { flagged, messageView, reportTotal, sceneReportOpen, sceneReportView, threadView } from "./adminRules";
import { MAX_TEXT } from "./adminTypes";
import type { Counts, MarkSceneReportInput, Ok, ReplyInput, SceneReportsResult, ThreadResult, ThreadsResult } from "./adminTypes";
import { isId } from "./marketIds";

const PAGE = 100;
const STATUSES = ["new", "read", "done"];
const bad = (m = "That isn't a valid request.") => new HttpsError("invalid-argument", m);
const gone = () => new HttpsError("not-found", "This conversation was deleted.");
const threadId = (v: unknown): string => {
  if (typeof v !== "string" || v.length < 1 || v.length > 128 || v.includes("/")) throw bad();
  return v;
};

const threads: Op = {
  write: false,
  async run({ db }, input) {
    const before = input.before;
    if (before !== undefined && before !== null && (typeof before !== "number" || !Number.isFinite(before))) throw bad();
    let q = db.collection("feedback").orderBy("lastAt", "desc");
    if (typeof before === "number") q = q.where("lastAt", "<", Timestamp.fromMillis(before));
    const snap = await q.limit(PAGE).get();
    const result: ThreadsResult = { items: snap.docs.map((d) => threadView(d.id, d.data())) };
    return result;
  },
};

const thread: Op = {
  write: false,
  async run({ db }, input) {
    const ref = db.collection("feedback").doc(threadId(input.id));
    const [t, msgs] = await Promise.all([ref.get(), ref.collection("messages").orderBy("at").get()]);
    if (!t.exists) throw gone();
    const result: ThreadResult = { thread: threadView(t.id, t.data()!), messages: msgs.docs.map((m) => messageView(m.id, m.data())) };
    return result;
  },
};

const reply: Op = {
  write: true,
  async run({ db }, input, ctx) {
    const { id, replyId, text } = input as Partial<ReplyInput>;
    const tid = threadId(id);
    // The reply's text isn't logged: it is in the thread
    ctx.target(tid);
    if (typeof replyId !== "string" || !isId(replyId)) throw bad();
    if (typeof text !== "string") throw bad();
    const trimmed = text.trim();
    if (trimmed.length < 1 || trimmed.length > MAX_TEXT) throw bad(`A reply is 1 to ${MAX_TEXT} characters.`);
    const ref = db.collection("feedback").doc(tid);
    const message = ref.collection("messages").doc(replyId);
    await db.runTransaction(async (tx) => {
      const [t, m] = await Promise.all([tx.get(ref), tx.get(message)]);
      if (!t.exists) throw gone();
      if (m.exists) return;
      tx.create(message, { from: "dev", text: trimmed, at: FieldValue.serverTimestamp() });
    });
    const ok: Ok = { ok: true };
    return ok;
  },
};

const setThreadStatus: Op = {
  write: true,
  async run({ db }, input, ctx) {
    const tid = threadId(input.id);
    ctx.target(tid);
    const ref = db.collection("feedback").doc(tid);
    const status = input.status;
    if (typeof status !== "string" || !STATUSES.includes(status)) throw bad();
    ctx.note({ after: { status } });
    try {
      await ref.update({ status });
    } catch (e) {
      if ((e as { code?: unknown }).code === 5) throw gone();
      throw e;
    }
    const ok: Ok = { ok: true };
    return ok;
  },
};

const REPORTS = 200;

// docs/scene-reports.md. Reads the report documents only: never `by/` (the reporters) or sceneData.
const sceneReports: Op = {
  write: false,
  async run({ db }) {
    const snap = await db.collection("sceneReports").orderBy("at", "desc").limit(REPORTS).get();
    const jobs = await Promise.all(snap.docs.map((d) => db.collection("sceneJobs").doc(d.id).get()));
    const result: SceneReportsResult = { items: snap.docs.map((d, i) => sceneReportView(d.id, d.data(), jobs[i].exists ? jobs[i].data() : undefined)) };
    return result;
  },
};

const markSceneReport: Op = {
  write: true,
  async run({ db }, input, ctx) {
    const { jobId, reviewed } = input as Partial<MarkSceneReportInput>;
    if (typeof jobId !== "string" || jobId.length < 1 || jobId.length > 128 || jobId.includes("/")) throw bad();
    if (typeof reviewed !== "boolean") throw bad();
    ctx.target(jobId);
    ctx.note({ after: { reviewed } });
    const ref = db.collection("sceneReports").doc(jobId);
    // Read and marked together, so a report filed meanwhile is either in reviewedTotal or opens the report again
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) throw new HttpsError("not-found", "This report was cleaned up.");
      tx.update(
        ref,
        reviewed
          ? { reviewed: true, reviewedAt: FieldValue.serverTimestamp(), reviewedTotal: reportTotal(snap.data()!) }
          : { reviewed: false, reviewedAt: FieldValue.delete(), reviewedTotal: FieldValue.delete() },
      );
    });
    const ok: Ok = { ok: true };
    return ok;
  },
};

const counts: Op = {
  write: false,
  async run({ db }) {
    const n = async (q: { count(): { get(): Promise<{ data(): { count: number } }> } }) => (await q.count().get()).data().count;
    const waitingQuery = db.collection("submissions").where("status", "==", "waiting");
    // A reviewed report opens again when reported again, which no query can tell: the open ones are counted from the
    // documents, the same newest REPORTS the list shows
    const [waitingDocs, stuck, marketReports, sceneDocs, threadsNew] = await Promise.all([
      waitingQuery.get(),
      n(db.collection("submissions").where("status", "==", "approved")),
      n(db.collection("marketReports")),
      db.collection("sceneReports").orderBy("at", "desc").limit(REPORTS).get(),
      n(db.collection("feedback").where("status", "==", "new")),
    ]);
    const result: Counts = {
      waiting: waitingDocs.size,
      flagged: waitingDocs.docs.filter((d) => flagged(d.get("screening"))).length,
      stuck,
      marketReports,
      sceneReports: sceneDocs.docs.filter((d) => sceneReportOpen(d.data())).length,
      threads: threadsNew,
    };
    return result;
  },
};

export const inboxOps: Record<string, Op> = { threads, thread, reply, setThreadStatus, sceneReports, markSceneReport, counts };
