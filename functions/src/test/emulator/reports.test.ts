import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { deleteAccount, SWEEP_AFTER_MS, sweepDeleted } from "../../account";
import { cleanUpReports, fileReport, KEEP_REPORT_MS, MAX_ANON_REPORTS } from "../../reports";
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
  assert.deepEqual(saved.data(), {
    jobId: id, uid, reason: "violent", revision: 2, found: true, at: Timestamp.fromMillis(NOW), count: 1, reasons: { violent: 1 },
  });
});

test("works signed out, tallied apart, because a scene on the phone can still be offensive", async () => {
  const uid = await newUser(1);
  const id = await job(uid);
  await fileReport(deps, undefined, { jobId: id, reason: "sexual" });
  const saved = await report(id);
  assert.equal(saved.get("uid"), uid);
  assert.equal(saved.get("reason"), "sexual");
  assert.equal(saved.get("anonCount"), 1);
  assert.deepEqual(saved.get("anonReasons"), { sexual: 1 });
  assert.equal(saved.get("count"), undefined);
});

test("a job that doesn't exist records nothing, and the caller can't tell", async () => {
  const uid = await newUser(1);
  const id = randomUUID();
  assert.deepEqual(await fileReport(deps, uid, { jobId: id, reason: "other" }), { reported: true });
  assert.deepEqual(await fileReport(deps, undefined, { jobId: id, reason: "other" }), { reported: true });
  assert.equal((await report(id)).exists, false);
});

test("a user counts once per job, others add up, and what a reviewer added stays", async () => {
  const [uid, other] = [await newUser(1), await newUser(1)];
  const id = await job(uid);
  await fileReport(deps, uid, { jobId: id, reason: "hate" });
  await db.collection("sceneReports").doc(id).update({ reviewed: true });
  await fileReport({ db, now: () => NOW + 1000 }, uid, { jobId: id, reason: "copied" });
  let saved = await report(id);
  assert.equal(saved.get("count"), 1);
  assert.equal(saved.get("reason"), "hate");
  assert.equal((saved.get("at") as Timestamp).toMillis(), NOW);
  await fileReport({ db, now: () => NOW + 2000 }, other, { jobId: id, reason: "copied" });
  saved = await report(id);
  assert.equal(saved.get("count"), 2);
  assert.deepEqual(saved.get("reasons"), { hate: 1, copied: 1 });
  assert.equal(saved.get("reason"), "copied");
  assert.equal((saved.get("at") as Timestamp).toMillis(), NOW + 2000);
  assert.equal(saved.get("reviewed"), true);
});

test("signed-out reports stop at the cap and never move the time, so a loop can't keep one alive", async () => {
  const id = await job(await newUser(1));
  for (let i = 0; i < MAX_ANON_REPORTS + 5; i++) await fileReport({ db, now: () => NOW + i }, undefined, { jobId: id, reason: "other" });
  const saved = await report(id);
  assert.equal(saved.get("anonCount"), MAX_ANON_REPORTS);
  assert.equal((saved.get("at") as Timestamp).toMillis(), NOW);
});

test("refuses a bad job id or reason, and saves nothing", async () => {
  const id = randomUUID();
  for (const data of [null, "x", {}, { jobId: id }, { jobId: id, reason: "boring" }, { jobId: "../users/a", reason: "other" }, { jobId: "-".repeat(36), reason: "other" }, { jobId: id, reason: 4 }]) {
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
  assert.equal((await db.collection("sceneReports").doc(oldId).collection("by").get()).size, 0);
  assert.equal((await report(newId)).exists, true);
});

test("deleting the account deletes its reports and nobody else's", async () => {
  const [uid, other] = [await newUser(1), await newUser(1)];
  const [mine, theirs] = [await job(uid), await job(other)];
  await fileReport(deps, uid, { jobId: mine, reason: "other" });
  await fileReport(deps, other, { jobId: theirs, reason: "other" });
  await fileReport(deps, uid, { jobId: theirs, reason: "hate" });
  await deleteAccount({ ...fakeDeps().deps, deleteUser: async () => {} }, uid);
  assert.equal((await report(mine)).exists, false);
  assert.equal((await db.collection("sceneReports").doc(mine).collection("by").get()).size, 0);
  assert.equal((await report(theirs)).exists, true);
  // Their own mark on someone else's report goes; the tally stays
  const marks = await db.collection("sceneReports").doc(theirs).collection("by").get();
  assert.deepEqual(marks.docs.map((d) => d.id), [other]);
  assert.equal((await report(theirs)).get("count"), 2);
});

test("the sweep deletes the mark a stale sign-in left after the deletion", async () => {
  const uid = await newUser(1);
  const fake = fakeDeps();
  await deleteAccount({ ...fake.deps, deleteUser: async () => {} }, uid);
  const theirs = await job(await newUser(1));
  await fileReport(deps, uid, { jobId: theirs, reason: "other" });
  const after = fake.deps.now() + SWEEP_AFTER_MS + 1000;
  await sweepDeleted({ ...fake.deps, now: () => after, deleteUser: async () => {} });
  assert.equal((await db.collection("sceneReports").doc(theirs).collection("by").doc(uid).get()).exists, false);
});
