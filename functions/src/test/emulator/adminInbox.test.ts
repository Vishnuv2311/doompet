import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { beforeEach, test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { AdminDeps, runAdmin } from "../../admin";
import { bucket, db } from "./fakes";
import { fileReport } from "../../reports";

const deps: AdminDeps = { db, bucket, now: () => 1_800_000_000_000 };
const boss = { uid: "boss", token: { admin: true } };
const run = (data: Record<string, unknown>) => runAdmin(deps, boss, data) as Promise<any>;
const replyId = "3f2b8c1e-5d4a-4b7e-9c1d-2a6e8f0b1c3d";
const seeded = { secretHash: "SECRET-HASH-VALUE", pushToken: "PUSH-TOKEN-VALUE", dayKey: 5, dayCount: 2, kind: "bug", status: "new", lastFrom: "user", appVersion: "2.0", sdk: 36, model: "Pixel 8", createdAt: Timestamp.fromMillis(1000), lastAt: Timestamp.fromMillis(2000) };

beforeEach(async () => {
  for (const doc of (await db.collection("feedback").get()).docs) await db.recursiveDelete(doc.ref);
  for (const c of ["adminLog"]) await Promise.all((await db.collection(c).get()).docs.map((d) => d.ref.delete()));
  await db.doc("feedback/t1").set(seeded);
  await db.doc("feedback/t1/messages/m1").set({ from: "user", text: "first", at: Timestamp.fromMillis(1000) });
  await db.doc("feedback/t1/messages/m2").set({ from: "user", text: "second", at: Timestamp.fromMillis(2000) });
});

test("a reply is one dev message with a server timestamp", async () => {
  await run({ op: "reply", id: "t1", replyId, text: "  Thanks  " });
  const m = (await db.doc(`feedback/t1/messages/${replyId}`).get()).data()!;
  assert.deepEqual([m.from, m.text, m.at instanceof Timestamp], ["dev", "Thanks", true]);
  assert.deepEqual((await db.doc("feedback/t1").get()).data(), seeded);
});

test("sending the same reply twice leaves one message", async () => {
  await run({ op: "reply", id: "t1", replyId, text: "Thanks" });
  await run({ op: "reply", id: "t1", replyId, text: "Thanks" });
  const dev = await db.collection("feedback/t1/messages").where("from", "==", "dev").get();
  assert.equal(dev.size, 1);
});

test("a reply to a deleted conversation is refused and leaves nothing", async () => {
  await assert.rejects(run({ op: "reply", id: "gone", replyId, text: "Hi" }), { code: "not-found", message: "This conversation was deleted." });
  assert.equal((await db.collection("feedback/gone/messages").get()).size, 0);
  assert.equal((await db.doc("feedback/gone").get()).exists, false);
});

test("an empty reply and one over 2000 characters are refused", async () => {
  await assert.rejects(run({ op: "reply", id: "t1", replyId, text: "   " }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "reply", id: "t1", replyId, text: "x".repeat(2001) }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "reply", id: "t1", replyId: "nope", text: "Hi" }), { code: "invalid-argument" });
  await run({ op: "reply", id: "t1", replyId, text: "x".repeat(2000) });
  assert.equal((await db.collection("feedback/t1/messages").get()).size, 3);
});

test("the status is the only thread field the site writes", async () => {
  await run({ op: "setThreadStatus", id: "t1", status: "done" });
  assert.deepEqual((await db.doc("feedback/t1").get()).data(), { ...seeded, status: "done" });
  await assert.rejects(run({ op: "setThreadStatus", id: "t1", status: "archived" }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "setThreadStatus", id: "gone", status: "read" }), { code: "not-found" });
  assert.equal((await db.doc("feedback/gone").get()).exists, false);
});

test("threads come newest first and thread returns messages oldest first", async () => {
  await db.doc("feedback/t2").set({ ...seeded, lastAt: Timestamp.fromMillis(3000) });
  const { items } = await run({ op: "threads" });
  assert.deepEqual(items.map((t: any) => t.id), ["t2", "t1"]);
  const older = await run({ op: "threads", before: 3000 });
  assert.deepEqual(older.items.map((t: any) => t.id), ["t1"]);
  const { thread, messages } = await run({ op: "thread", id: "t1" });
  assert.equal(thread.id, "t1");
  assert.deepEqual(messages.map((m: any) => [m.id, m.from, m.text, m.at]), [["m1", "user", "first", 1000], ["m2", "user", "second", 2000]]);
  await assert.rejects(run({ op: "thread", id: "gone" }), { code: "not-found" });
});

test("nothing the site returns holds a secret or a token", async () => {
  const out = JSON.stringify([await run({ op: "threads" }), await run({ op: "thread", id: "t1" })]);
  assert.equal(out.includes("SECRET-HASH-VALUE"), false);
  assert.equal(out.includes("PUSH-TOKEN-VALUE"), false);
  assert.equal(out.includes("dayKey"), false);
});

test("the log of a reply has no text", async () => {
  await run({ op: "reply", id: "t1", replyId, text: "private words" });
  const log = (await db.collection("adminLog").get()).docs.map((d) => d.data()).filter((l) => l.op === "reply");
  assert.equal(log.length, 1);
  assert.deepEqual(Object.keys(log[0]).sort(), ["at", "by", "op", "target"]);
  assert.equal(log[0].target, "t1");
});

// Scene reports and the home counts
const J1 = "11111111-2222-4333-8444-555555555555";
const clearReports = async () => {
  for (const c of ["sceneReports", "sceneJobs", "submissions", "marketReports", "feedback"]) {
    for (const doc of (await db.collection(c).get()).docs) await db.recursiveDelete(doc.ref);
  }
};

test("a report whose scene is gone is listed as gone", async () => {
  await clearReports();
  await db.doc("sceneReports/j-gone").set({ jobId: "j-gone", uid: "u1", revision: 1, found: true, reason: "other", count: 1, reasons: { other: 1 }, at: Timestamp.fromMillis(9) });
  const row = (await run({ op: "sceneReports" })).items.find((r: any) => r.jobId === "j-gone")!;
  assert.deepEqual([row.gone, row.description, row.style, row.pack, row.anonCount], [true, null, null, null, 0]);
});

test("a report on a scene that exists carries its words and its pack, never a uid or the reporters", async () => {
  await clearReports();
  await db.doc(`sceneJobs/${J1}`).set({ description: "A cat", style: "CARTOON", uid: "u1" });
  await db.doc(`sceneReports/${J1}`).set({ jobId: J1, uid: "u1", revision: 2, found: true, reason: "violent", count: 2, reasons: { violent: 2 }, anonCount: 1, anonReasons: { other: 1 }, at: Timestamp.fromMillis(50) });
  await db.doc(`sceneReports/${J1}/by/reporter-uid`).set({ uid: "reporter-uid", reason: "violent", at: Timestamp.fromMillis(50) });
  const { items } = await run({ op: "sceneReports" });
  assert.equal(items.length, 1);
  assert.deepEqual(items[0], {
    jobId: J1, reason: "violent", count: 2, reasons: { violent: 2 }, anonCount: 1, anonReasons: { other: 1 },
    at: 50, reviewed: false, newSinceReview: 0, gone: false, description: "A cat", style: "CARTOON", pack: `results/u1/${J1}/r2.doompet`,
  });
  assert.equal(JSON.stringify(items).includes("reporter-uid"), false);
});

test("reports come newest first", async () => {
  await clearReports();
  for (const [id, at] of [["a", 1], ["b", 3], ["c", 2]] as const) await db.doc(`sceneReports/${id}`).set({ jobId: id, reason: "other", at: Timestamp.fromMillis(at) });
  assert.deepEqual((await run({ op: "sceneReports" })).items.map((r: any) => r.jobId), ["b", "c", "a"]);
});

test("marking reviewed keeps the server's fields", async () => {
  await clearReports();
  const seed = { jobId: J1, uid: "u1", revision: 2, found: true, reason: "hate", count: 3, reasons: { hate: 3 }, at: Timestamp.fromMillis(7) };
  await db.doc(`sceneReports/${J1}`).set(seed);
  await run({ op: "markSceneReport", jobId: J1, reviewed: true });
  const d = (await db.doc(`sceneReports/${J1}`).get()).data()!;
  assert.deepEqual([d.count, d.reasons, d.uid, d.revision, d.at.toMillis(), d.reviewed, d.reviewedAt instanceof Timestamp], [3, { hate: 3 }, "u1", 2, 7, true, true]);
  assert.equal((await run({ op: "sceneReports" })).items[0].reviewed, true);
  await run({ op: "markSceneReport", jobId: J1, reviewed: false });
  const u = (await db.doc(`sceneReports/${J1}`).get()).data()!;
  assert.deepEqual([u.reviewed, "reviewedAt" in u, u.count], [false, false, 3]);
});

test("a reviewed report that people report again is open again and counted", async () => {
  await clearReports();
  const reports = { db, now: () => 1_800_000_000_000 };
  await db.doc(`sceneJobs/${J1}`).set({ description: "A cat", style: "CARTOON", uid: "u1", revision: 1 });
  await fileReport(reports, "reporter-a", { jobId: J1, reason: "violent" });
  await fileReport(reports, undefined, { jobId: J1, reason: "other" });
  await run({ op: "markSceneReport", jobId: J1, reviewed: true });
  assert.equal((await db.doc(`sceneReports/${J1}`).get()).get("reviewedTotal"), 2);
  const row = async () => (await run({ op: "sceneReports" })).items.find((r: any) => r.jobId === J1);
  assert.deepEqual([(await row()).reviewed, (await row()).newSinceReview, (await run({ op: "counts" })).sceneReports], [true, 0, 0]);

  // A new signed-in report raises count
  await fileReport(reports, "reporter-b", { jobId: J1, reason: "hate" });
  assert.equal((await db.doc(`sceneReports/${J1}`).get()).get("reviewed"), true);
  assert.deepEqual([(await row()).reviewed, (await row()).newSinceReview, (await run({ op: "counts" })).sceneReports], [false, 1, 1]);
  // and a signed-out one adds to what is new
  await fileReport(reports, undefined, { jobId: J1, reason: "other" });
  assert.deepEqual([(await row()).reviewed, (await row()).newSinceReview], [false, 2]);

  // Reviewing it again takes in the new ones; undoing removes the total
  await run({ op: "markSceneReport", jobId: J1, reviewed: true });
  assert.equal((await db.doc(`sceneReports/${J1}`).get()).get("reviewedTotal"), 4);
  assert.deepEqual([(await row()).reviewed, (await run({ op: "counts" })).sceneReports], [true, 0]);
  await run({ op: "markSceneReport", jobId: J1, reviewed: false });
  const d = (await db.doc(`sceneReports/${J1}`).get()).data()!;
  assert.deepEqual(["reviewedTotal" in d, "reviewedAt" in d, d.reviewed], [false, false, false]);
  assert.equal((await run({ op: "counts" })).sceneReports, 1);
});

test("marking a report that was cleaned up is not-found and creates nothing", async () => {
  await clearReports();
  await assert.rejects(run({ op: "markSceneReport", jobId: "nope", reviewed: true }), { code: "not-found" });
  assert.equal((await db.doc("sceneReports/nope").get()).exists, false);
  await assert.rejects(run({ op: "markSceneReport", jobId: J1, reviewed: "yes" }), { code: "invalid-argument" });
});

test("the counts", async () => {
  await clearReports();
  const sub = (status: string, screening?: unknown) => ({ status, name: "n", idea: "i", style: "CARTOON", at: Timestamp.fromMillis(1), ...(screening ? { screening } : {}) });
  await db.doc("submissions/w1").set(sub("waiting"));
  await db.doc("submissions/w2").set(sub("waiting", { name: false, idea: true, frames: [], copied: { frames: 0, listings: [] } }));
  await db.doc("submissions/a1").set(sub("approved"));
  await db.doc("marketReports/l1").set({ count: 1 });
  await db.doc("sceneReports/s1").set({ jobId: "s1", reason: "other", at: Timestamp.fromMillis(1) });
  await db.doc("sceneReports/s2").set({ jobId: "s2", reason: "other", at: Timestamp.fromMillis(2), reviewed: true });
  for (const [id, status] of [["f1", "new"], ["f2", "new"], ["f3", "read"]]) await db.doc(`feedback/${id}`).set({ status });
  assert.deepEqual(await run({ op: "counts" }), { waiting: 2, flagged: 1, stuck: 1, marketReports: 1, sceneReports: 1, threads: 2 });
});
