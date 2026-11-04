// Reports of scenes Our AI made. Play requires an app that makes AI content to let people report it from inside the
// app. A report only points at its job: whoever reviews it reads the job's words and frames there, until the job's own
// clean-up at 30 days. No client rule matches sceneReports, so only the server and the admin portal see them. See
// docs/scene-reports.md.

import { Firestore, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";

export type ReportDeps = { db: Firestore; now(): number };

export const KEEP_REPORT_MS = 30 * 24 * 60 * 60_000;

// The market's reportListing takes the same six (the app's ReportReason)
export const REASONS = new Set(["sexual", "violent", "hate", "real_person", "copied", "other"]);
const JOB_ID = /^[0-9a-f-]{36}$/;
const BATCH = 500;

// One report per job, so a retry or a second report can't pile up; merged, so what a reviewer added stays. uid is the
// job's owner, which is what deleting an account looks for. Signed out is allowed: the scene is still on the phone,
// and App Check has already said this is the real app. A job past its clean-up is recorded with found: false.
export async function fileReport(deps: ReportDeps, uid: string | undefined, data: unknown): Promise<{ reported: true }> {
  const { jobId, reason } = (data ?? {}) as { jobId?: unknown; reason?: unknown };
  if (typeof jobId !== "string" || !JOB_ID.test(jobId)) throw new HttpsError("invalid-argument", "Bad job id");
  if (typeof reason !== "string" || !REASONS.has(reason)) throw new HttpsError("invalid-argument", "Bad reason");
  const job = await deps.db.collection("sceneJobs").doc(jobId).get();
  await deps.db.collection("sceneReports").doc(jobId).set({
    jobId,
    uid: job.get("uid") ?? uid ?? null,
    reason,
    revision: job.get("revision") ?? null,
    found: job.exists,
    at: Timestamp.fromMillis(deps.now()),
  }, { merge: true });
  return { reported: true };
}

// Daily. Returns how many went.
export async function cleanUpReports(deps: ReportDeps): Promise<number> {
  const old = await deps.db.collection("sceneReports").where("at", "<=", Timestamp.fromMillis(deps.now() - KEEP_REPORT_MS)).limit(BATCH).get();
  if (old.empty) return 0;
  const batch = deps.db.batch();
  for (const doc of old.docs) batch.delete(doc.ref);
  await batch.commit();
  return old.size;
}
