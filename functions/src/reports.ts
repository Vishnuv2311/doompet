// Reports of scenes Our AI made. Play requires an app that makes AI content to let people report it from inside the
// app. A report only points at its job: whoever reviews it reads the job's words and frames there, until the job's own
// clean-up at 30 days. No client rule matches sceneReports, so only the server and the admin portal see them. See
// docs/scene-reports.md.

import { FieldValue, Firestore, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { eachPage } from "./pages";

export type ReportDeps = { db: Firestore; now(): number };

export const KEEP_REPORT_MS = 30 * 24 * 60 * 60_000;
// Signed-out reports a job's tally takes. Anyone with the app can send them, so past this they add nothing.
export const MAX_ANON_REPORTS = 50;

// The market's reportListing takes the same six (the app's ReportReason)
export const REASONS = new Set(["sexual", "violent", "hate", "real_person", "copied", "other"]);
const JOB_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

// One report document per job, tallying reasons; merged, so what a reviewer added stays. uid is the job's owner, which
// is what deleting an account looks for. A signed-in user counts once per job (sceneReports/{jobId}/by/{uid}); a
// signed-out report is tallied apart in anonCount / anonReasons, up to MAX_ANON_REPORTS, and never moves `at`, so it
// can't keep a report alive past its 30 days. A job that doesn't exist (cleaned up, or made up) records nothing, and
// the caller hears the same answer either way.
export async function fileReport(deps: ReportDeps, uid: string | undefined, data: unknown): Promise<{ reported: true }> {
  const { jobId, reason } = (data ?? {}) as { jobId?: unknown; reason?: unknown };
  if (typeof jobId !== "string" || !JOB_ID.test(jobId)) throw new HttpsError("invalid-argument", "Bad job id");
  if (typeof reason !== "string" || !REASONS.has(reason)) throw new HttpsError("invalid-argument", "Bad reason");
  const { db } = deps;
  const ref = db.collection("sceneReports").doc(jobId);
  const by = uid ? ref.collection("by").doc(uid) : null;
  await db.runTransaction(async (tx) => {
    const job = await tx.get(db.collection("sceneJobs").doc(jobId));
    if (!job.exists) return;
    const report = await tx.get(ref);
    if (by && (await tx.get(by)).exists) return;
    if (!by && (report.get("anonCount") ?? 0) >= MAX_ANON_REPORTS) return;
    const at = Timestamp.fromMillis(deps.now());
    const about = { jobId, uid: job.get("uid") ?? null, revision: job.get("revision") ?? null, found: true };
    if (by) {
      tx.set(by, { uid, reason, at });
      tx.set(ref, { ...about, reason, at, count: FieldValue.increment(1), reasons: { [reason]: FieldValue.increment(1) } }, { merge: true });
    } else {
      tx.set(ref, {
        ...(report.exists ? {} : { ...about, reason, at }),
        anonCount: FieldValue.increment(1),
        anonReasons: { [reason]: FieldValue.increment(1) },
      }, { merge: true });
    }
  });
  return { reported: true };
}

// Daily. Returns how many went. A report goes with its `by` marks.
export async function cleanUpReports(deps: ReportDeps): Promise<number> {
  let removed = 0;
  await eachPage(deps.db.collection("sceneReports").where("at", "<=", Timestamp.fromMillis(deps.now() - KEEP_REPORT_MS)), async (docs) => {
    for (const doc of docs) await deps.db.recursiveDelete(doc.ref);
    removed += docs.length;
  });
  return removed;
}
