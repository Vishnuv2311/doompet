import assert from "node:assert/strict";
import { beforeEach, test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { AdminDeps, runAdmin } from "../../admin";
import { bucket, db } from "./fakes";

const deps: AdminDeps = { db, bucket, now: () => 1_800_000_000_000 };
const boss = { uid: "boss", token: { admin: true } };
const run = (data: Record<string, unknown>) => runAdmin(deps, boss, data) as Promise<any>;
const at = (n: number) => Timestamp.fromMillis(n);
const shelves = { collections: [{ id: "animals", label: "Animals", order: 1 }] };

async function wipe() {
  for (const c of ["submissions", "sceneJobs", "adminLog", "config"]) {
    const snap = await db.collection(c).get();
    await Promise.all(snap.docs.map((d) => d.ref.delete()));
  }
  await bucket.deleteFiles({ prefix: "submissions/" });
}
beforeEach(wipe);

const seed = (id: string, extra: Record<string, unknown> = {}) =>
  db.doc(`submissions/${id}`).set({ uid: "u1", name: "Cat", idea: "", style: "CARTOON", madeWith: "your_ai", status: "waiting", at: at(1000), ...extra });
const status = async (id: string) => (await db.doc(`submissions/${id}`).get()).get("status");

test("the queue lists waiting submissions, flagged first, then oldest first", async () => {
  const flaggedScreen = { name: false, idea: false, frames: [{ frame: 1, flag: "sexual" }], copied: { frames: 0, listings: [] } };
  await seed("clean-new", { at: at(3000) });
  await seed("flagged-new", { at: at(4000), screening: flaggedScreen });
  await seed("clean-old", { at: at(2000) });
  await seed("not-waiting", { at: at(1000), status: "live" });
  const { items } = await run({ op: "queue" });
  assert.deepEqual(items.map((i: any) => i.id), ["flagged-new", "clean-old", "clean-new"]);
  assert.equal(items[0].flagged, true);
  assert.equal(items[0].screening.frames[0].flag, "sexual");
  assert.equal("uid" in items[0], false);
});

test("a status page is newest first, and before continues it", async () => {
  for (let i = 1; i <= 3; i++) await seed(`r${i}`, { status: "refused", at: at(i * 1000) });
  const first = await run({ op: "submissions", status: "refused" });
  assert.deepEqual(first.items.map((i: any) => i.id), ["r3", "r2", "r1"]);
  const next = await run({ op: "submissions", status: "refused", before: 3000 });
  assert.deepEqual(next.items.map((i: any) => i.id), ["r2", "r1"]);
  await assert.rejects(run({ op: "submissions", status: "waiting" }), { code: "invalid-argument" });
});

test("approving writes the status and the edits in one write", async () => {
  await seed("s1");
  await db.doc("config/market").set(shelves);
  await run({ op: "decide", id: "s1", status: "approved", name: "Wet Cat", sets: ["animals"], rank: 3 });
  const s = (await db.doc("submissions/s1").get()).data()!;
  assert.deepEqual([s.status, s.name, s.sets, s.rank], ["approved", "Wet Cat", ["animals"], 3]);
  assert.equal("reason" in s, false);
});

test("a shelf that doesn't exist stops an approval and changes nothing", async () => {
  await seed("s1");
  await db.doc("config/market").set(shelves);
  await assert.rejects(run({ op: "decide", id: "s1", status: "approved", sets: ["gone"] }), { code: "invalid-argument", message: "One of the shelves doesn't exist any more" });
  assert.equal(await status("s1"), "waiting");
});

test("a second decision is refused and changes nothing", async () => {
  await seed("s1");
  await run({ op: "decide", id: "s1", status: "refused", reason: "other" });
  await assert.rejects(run({ op: "decide", id: "s1", status: "approved" }), { code: "failed-precondition", message: "No longer waiting" });
  assert.equal(await status("s1"), "refused");
});

test("two decisions at once: exactly one wins", async () => {
  await seed("s1");
  const both = await Promise.allSettled([run({ op: "decide", id: "s1", status: "approved" }), run({ op: "decide", id: "s1", status: "refused", reason: "other" })]);
  assert.equal(both.filter((r) => r.status === "fulfilled").length, 1);
});

test("an approved submission that couldn't publish can be refused, fixed or sent back", async () => {
  await seed("n", { status: "approved", publishProblem: "name", name: " Bad" });
  await run({ op: "fixSubmission", id: "n", name: "Ok" });
  const n = (await db.doc("submissions/n").get()).data()!;
  assert.deepEqual([n.name, n.status, n.publishProblem], ["Ok", "approved", "name"]);
  await assert.rejects(run({ op: "fixSubmission", id: "n", name: " Bad" }), { code: "invalid-argument" });
  await run({ op: "decide", id: "n", status: "refused", reason: "broken" });
  assert.equal(await status("n"), "refused");

  await seed("c", { status: "approved", publishProblem: "not_checked" });
  await assert.rejects(run({ op: "requeue", id: "c", to: "waiting" }), { code: "failed-precondition" });
  await run({ op: "requeue", id: "c", to: "checking" });
  assert.equal(await status("c"), "checking");

  await seed("h", { status: "approved", publishProblem: "no_handle" });
  await assert.rejects(run({ op: "requeue", id: "h", to: "checking" }), { code: "failed-precondition" });
  await run({ op: "requeue", id: "h", to: "waiting" });
  assert.equal(await status("h"), "waiting");

  await seed("ok", { status: "approved" });
  await assert.rejects(run({ op: "fixSubmission", id: "ok", name: "X" }), { code: "failed-precondition" });
  await assert.rejects(run({ op: "requeue", id: "ok", to: "checking" }), { code: "failed-precondition" });
  await assert.rejects(run({ op: "decide", id: "ok", status: "refused", reason: "other" }), { code: "failed-precondition", message: "No longer waiting" });
});

test("a submission's detail gives the checked copy, never the upload", async () => {
  const id = "d1";
  const dir = `submissions/u1/${id}/run1/`;
  for (const f of ["clean.doompet", "s0.webp", "s1.webp", "s10.webp", "s2.webp"]) await bucket.file(dir + f).save("x");
  await db.doc("sceneJobs/j1").set({ description: "a wet cat", style: "CLAY", frames: 9, uid: "u1" });
  await seed(id, { files: dir, jobId: "j1", madeWith: "our_ai", uploadMd5: "m", cleanHashes: ["a"] });
  const d = await run({ op: "submission", id });
  assert.equal(d.pack, "submissions/u1/" + id + "/run1/clean.doompet");
  assert.deepEqual(d.stills.map((p: string) => p.split("/").pop()), ["s0.webp", "s1.webp", "s2.webp", "s10.webp"]);
  assert.deepEqual(d.job, { description: "a wet cat", style: "CLAY", frames: 9 });
  for (const key of ["uid", "uploadMd5", "cleanHashes", "frameHashes"]) assert.equal(key in d, false);
  await seed("bare");
  const bare = await run({ op: "submission", id: "bare" });
  assert.deepEqual([bare.pack, bare.stills, bare.job], [null, [], null]);
  await assert.rejects(run({ op: "submission", id: "missing" }), { code: "not-found" });
});
