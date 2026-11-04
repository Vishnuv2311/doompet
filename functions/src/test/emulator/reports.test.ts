import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { deleteAccount, SWEEP_AFTER_MS, sweepDeleted } from "../../account";
import { cleanUpReports, fileReport, KEEP_REPORT_MS } from "../../reports";
import { db, fakeDeps, newUser } from "./fakes";

const NOW = 1_800_000_000_000;
const deps = { db, now: () => NOW };
const report = (jobId: string) => db.collection("sceneReports").doc(jobId).get();

async function job(uid: string): Promise<string> {
  const id = randomUUID();
  await db.collection("sceneJobs").doc(id).set({ uid, status: "done", revision: 2, description: "a vase" });
  return id;
}

test("a report points at the job, under the job's owner", async () => {
  const uid = await newUser(1);
  const id = await job(uid);
  assert.deepEqual(await fileReport(deps, uid, { jobId: id, reason: "violent" }), { reported: true });
  const saved = await report(id);
  assert.deepEqual(saved.data(), { jobId: id, uid, reason: "violent", revision: 2, found: true, at: Timestamp.fromMillis(NOW) });
});

test("works signed out, because a scene on the phone can still be offensive", async () => {
  const uid = await newUser(1);
  const id = await job(uid);
  await fileReport(deps, undefined, { jobId: id, reason: "sexual" });
  assert.equal((await report(id)).get("uid"), uid);
});

test("a job already cleaned up is still recorded, marked as not found", async () => {
  const uid = await newUser(1);
  const id = randomUUID();
  await fileReport(deps, uid, { jobId: id, reason: "other" });
  const saved = await report(id);
  assert.equal(saved.get("found"), false);
  assert.equal(saved.get("uid"), uid);
  assert.equal(saved.get("revision"), null);
});

test("reporting again changes the reason and keeps what a reviewer added", async () => {
  const uid = await newUser(1);
  const id = await job(uid);
  await fileReport(deps, uid, { jobId: id, reason: "hate" });
  await db.collection("sceneReports").doc(id).update({ reviewed: true });
  await fileReport(deps, uid, { jobId: id, reason: "copied" });
  const saved = await report(id);
  assert.equal(saved.get("reason"), "copied");
  assert.equal(saved.get("reviewed"), true);
});

test("refuses a bad job id or reason, and saves nothing", async () => {
  const id = randomUUID();
  for (const data of [null, "x", {}, { jobId: id }, { jobId: id, reason: "boring" }, { jobId: "../users/a", reason: "other" }, { jobId: id, reason: 4 }]) {
    await assert.rejects(fileReport(deps, "u", data), (e: { code?: string }) => e.code === "invalid-argument");
  }
  assert.equal((await report(id)).exists, false);
});

test("clean-up removes only reports past their time", async () => {
  const uid = await newUser(1);
  const [oldId, newId] = [await job(uid), await job(uid)];
  await fileReport({ db, now: () => NOW - KEEP_REPORT_MS - 1 }, uid, { jobId: oldId, reason: "other" });
  await fileReport({ db, now: () => NOW - KEEP_REPORT_MS + 1000 }, uid, { jobId: newId, reason: "other" });
  assert.ok((await cleanUpReports(deps)) >= 1);
  assert.equal((await report(oldId)).exists, false);
  assert.equal((await report(newId)).exists, true);
});

test("deleting the account deletes its reports and nobody else's", async () => {
  const [uid, other] = [await newUser(1), await newUser(1)];
  const [mine, theirs] = [await job(uid), await job(other)];
  await fileReport(deps, uid, { jobId: mine, reason: "other" });
  await fileReport(deps, other, { jobId: theirs, reason: "other" });
  await deleteAccount({ ...fakeDeps().deps, deleteUser: async () => {} }, uid);
  assert.equal((await report(mine)).exists, false);
  assert.equal((await report(theirs)).exists, true);
});

test("the sweep deletes a report a stale sign-in filed after the deletion", async () => {
  const uid = await newUser(1);
  const fake = fakeDeps();
  await deleteAccount({ ...fake.deps, deleteUser: async () => {} }, uid);
  const late = randomUUID();
  await fileReport(deps, uid, { jobId: late, reason: "other" });
  const after = fake.deps.now() + SWEEP_AFTER_MS + 1000;
  await sweepDeleted({ ...fake.deps, now: () => after, deleteUser: async () => {} });
  assert.equal((await report(late)).exists, false);
});
