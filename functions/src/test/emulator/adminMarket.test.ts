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
  for (const c of ["submissions", "sceneJobs", "adminLog", "config", "listings", "marketReports"]) {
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
  const flaggedScreen = { name: false, idea: false, frames: [{ frame: "f001.webp", flag: true }], copied: { frames: 0, listings: [] } };
  await seed("clean-new", { at: at(3000) });
  await seed("flagged-new", { at: at(4000), screening: flaggedScreen });
  await seed("clean-old", { at: at(2000) });
  await seed("not-waiting", { at: at(1000), status: "live" });
  const { items } = await run({ op: "queue" });
  assert.deepEqual(items.map((i: any) => i.id), ["flagged-new", "clean-old", "clean-new"]);
  assert.equal(items[0].flagged, true);
  assert.deepEqual(items[0].screening.frames, [{ frame: "f001.webp", flag: "flagged" }]);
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
  // BUG-50: the log says what the decision set, under the id that was checked
  const log = (await db.collection("adminLog").get()).docs.map((d) => d.data()).find((l) => l.op === "decide")!;
  assert.equal(log.target, "s1");
  assert.deepEqual(log.after, { status: "approved", name: "Wet Cat", sets: ["animals"], rank: 3 });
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

// Listings, reports
const listing = (extra: Record<string, unknown> = {}) => ({
  status: "live", name: "Cat", idea: "a cat", style: "CARTOON", handle: "@doompet", creator: "c1", frames: 10, bytes: 1000, revision: 2,
  sets: [], rank: 0, uses: 5, week: 3, lastWeek: 1, hot: 2.5, publishedAt: at(5000), pack: "market/l1/r2.doompet",
  stills: ["market/l1/r2/s0.webp"], stages: [0, 0.5], ...extra,
});

test("listings come newest first by status", async () => {
  await db.doc("listings/a").set(listing({ publishedAt: at(1000) }));
  await db.doc("listings/b").set(listing({ publishedAt: at(3000) }));
  await db.doc("listings/c").set(listing({ status: "removed", goneAt: at(9000) }));
  const { items } = await run({ op: "listings", status: "live" });
  assert.deepEqual(items.map((i: any) => i.id), ["b", "a"]);
  assert.equal(items[0].publishedAt, 3000);
  assert.equal(items[0].pack, "market/l1/r2.doompet");
  assert.equal("creator" in items[0], false);
  const gone = await run({ op: "listings", status: "removed" });
  assert.equal(gone.items[0].goneAt, 9000);
  await assert.rejects(run({ op: "listings", status: "checking" }), { code: "invalid-argument" });
});

test("removing takes a live listing down and only writes its status", async () => {
  await db.doc("listings/l1").set(listing());
  const before = (await db.doc("listings/l1").get()).data()!;
  await run({ op: "removeListing", id: "l1" });
  const after = (await db.doc("listings/l1").get()).data()!;
  assert.deepEqual(after, { ...before, status: "removed" });
  assert.equal((await db.collection("adminLog").get()).size, 1);
});

test("removing a listing that is already gone is refused", async () => {
  await db.doc("listings/l1").set(listing({ status: "withdrawn" }));
  const before = (await db.doc("listings/l1").get()).data()!;
  await assert.rejects(run({ op: "removeListing", id: "l1" }), { code: "failed-precondition" });
  assert.deepEqual((await db.doc("listings/l1").get()).data(), before);
  await assert.rejects(run({ op: "removeListing", id: "nope" }), { code: "not-found" });
});

test("a live listing's rank and shelves can change; a shelf that doesn't exist is refused", async () => {
  await db.doc("config/market").set(shelves);
  await db.doc("listings/l1").set(listing());
  await run({ op: "editListing", id: "l1", rank: 4, sets: ["animals"] });
  const d = (await db.doc("listings/l1").get()).data()!;
  assert.deepEqual([d.rank, d.sets, d.name], [4, ["animals"], "Cat"]);
  const log = (await db.collection("adminLog").get()).docs.map((x) => x.data()).filter((l) => l.op === "editListing");
  assert.deepEqual(log.map((l) => [l.target, l.after]), [["l1", { rank: 4, sets: ["animals"] }]]);
  await assert.rejects(run({ op: "editListing", id: "l1", sets: ["gone"] }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "editListing", id: "l1", rank: 1.5 }), { code: "invalid-argument" });
  assert.equal((await db.doc("listings/l1").get()).get("rank"), 4);
  await db.doc("listings/l2").set(listing({ status: "removed" }));
  await assert.rejects(run({ op: "editListing", id: "l2", rank: 1 }), { code: "failed-precondition" });
});

test("a listing on a shelf that was later removed can still change its rank", async () => {
  await db.doc("config/market").set(shelves);
  await db.doc("listings/l1").set(listing({ sets: ["old-shelf"] }));
  await run({ op: "editListing", id: "l1", rank: 7 });
  const d = (await db.doc("listings/l1").get()).data()!;
  assert.deepEqual([d.rank, d.sets], [7, ["old-shelf"]]);
  await assert.rejects(run({ op: "editListing", id: "l1", sets: ["old-shelf"] }), { code: "invalid-argument" });
  assert.deepEqual((await db.doc("listings/l1").get()).get("sets"), ["old-shelf"]);
});

test("an edit that changes nothing is refused with a sentence", async () => {
  await db.doc("listings/l1").set(listing());
  await assert.rejects(run({ op: "editListing", id: "l1" }), { code: "invalid-argument", message: "Change something to save." });
  await seed("s1", { status: "approved", publishProblem: "no_handle" });
  await assert.rejects(run({ op: "fixSubmission", id: "s1" }), { code: "invalid-argument", message: "Change something to save." });
});

test("reports list their tallies and the listing's name, and nothing from by/", async () => {
  await db.doc("listings/l1").set(listing({ name: "Wet Cat" }));
  await db.doc("marketReports/l1").set({ count: 2, reasons: { sexual: 1, other: 1 }, anonCount: 1, anonReasons: { other: 1 }, lastAt: at(7000) });
  await db.doc("marketReports/l1/by/u1").set({ uid: "u1", at: at(7000) });
  await db.doc("marketReports/l2").set({ count: 1, reasons: { other: 1 }, anonCount: 0, anonReasons: {}, lastAt: at(8000) });
  const result = await run({ op: "marketReports" });
  assert.deepEqual(result.items.map((i: any) => i.listingId), ["l2", "l1"]);
  assert.deepEqual(result.items[1], { listingId: "l1", name: "Wet Cat", status: "live", count: 2, reasons: { sexual: 1, other: 1 }, anonCount: 1, anonReasons: { other: 1 }, lastAt: 7000 });
  assert.equal(result.items[0].name, null);
  assert.equal(JSON.stringify(result).includes("u1"), false);
});
