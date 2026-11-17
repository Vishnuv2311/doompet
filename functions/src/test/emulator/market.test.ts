import assert from "node:assert/strict";
import { createHash, randomUUID } from "node:crypto";
import { test } from "node:test";
import { strToU8, unzipSync, zipSync } from "fflate";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import sharp from "sharp";
import { checkSubmission, creatorId, joinMarket, MarketDeps, onListingChanged, onSubmissionChanged, submitScene, sweepChecking, withdrawListing } from "../../market";
import { cleanScene, frameHashes, readUpload, Upload } from "../../marketPack";
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { SceneFile, sceneProblems } from "../../sceneCheck";
import { cleanUpMarket, deleteMarketAccount, reportListing } from "../../marketCleanUp";
import { MAX_ANON_REPORTS } from "../../reports";
import { dayKey, rollUp, statsOf } from "../../marketUses";
import { bucket, db, fileExists, hookedDb, newUser, uploadPack } from "./fakes";
import { submissionView } from "../../adminRules";

const deps = (flagged: MarketDeps["flagged"] = async () => false): MarketDeps => ({
  db, bucket, now: () => 1_000_000, flagged,
  enqueueCheck: async () => {}, notifyMarket: async () => {},
});

// Handles are unique across the shared emulator database
const handle = (stem = "moth") => `${stem}.${randomUUID().slice(0, 6)}`;
const setTerms = () => db.collection("config").doc("market").set({ termsVersion: 2 });
const code = async (p: Promise<unknown>) => { try { await p; } catch (e) { return (e as HttpsError).code; } return "none"; };

test("a handle is claimed lowercase", async () => {
  await setTerms();
  const uid = await newUser(0);
  const h = handle("moth");
  const got = await joinMarket(deps(), uid, { handle: h.toUpperCase(), termsVersion: 2 });
  assert.deepEqual(got, { handle: h });
  assert.equal((await db.collection("handles").doc(h).get()).get("uid"), uid);
  const user = (await db.collection("users").doc(uid).get()).data()!;
  assert.equal(user.handle, h);
  assert.equal(user.marketTerms, 2);
});

test("a taken handle is refused", async () => {
  await setTerms();
  const h = handle();
  await joinMarket(deps(), await newUser(0), { handle: h, termsVersion: 2 });
  assert.equal(await code(joinMarket(deps(), await newUser(0), { handle: h.toUpperCase(), termsVersion: 2 })), "already-exists");
});

test("claiming the same handle again is fine", async () => {
  await setTerms();
  const uid = await newUser(0);
  const h = handle();
  await joinMarket(deps(), uid, { handle: h, termsVersion: 2 });
  assert.deepEqual(await joinMarket(deps(), uid, { handle: h, termsVersion: 2 }), { handle: h });
  assert.equal((await db.collection("handles").doc(h).get()).get("uid"), uid);
});

test("old terms are refused", async () => {
  await setTerms();
  assert.equal(await code(joinMarket(deps(), await newUser(0), { handle: handle(), termsVersion: 1 })), "failed-precondition");
});

test("rules older than the market's are refused as old_rules, and the version the app showed is kept", async () => {
  await setTerms();
  const uid = await newUser(0);
  const err = await joinMarket(deps(), uid, { handle: handle(), termsVersion: 1 }).then(() => null, (e: HttpsError) => e);
  assert.equal(err?.code, "failed-precondition");
  assert.deepEqual(err?.details, { reason: "old_rules" });
  assert.equal((await db.collection("users").doc(uid).get()).get("handle"), undefined);
  // A newer app's rules are recorded as the version it showed, not the market's
  await joinMarket(deps(), uid, { handle: handle(), termsVersion: 3 });
  assert.equal((await db.collection("users").doc(uid).get()).get("marketTerms"), 3);
});

test("a handle with a reserved word is refused like a blocked one", async () => {
  await setTerms();
  const uid = await newUser(0);
  for (const bad of ["doom.pet", "official.moth", "the_admin", "staff.123"]) {
    const err = await joinMarket(deps(), uid, { handle: bad, termsVersion: 2 }).then(() => null, (e: HttpsError) => e);
    assert.equal(err?.code, "invalid-argument", bad);
    assert.equal(err?.message, "Pick another handle", bad);
    assert.equal((await db.collection("handles").doc(bad).get()).exists, false);
  }
});

test("a bad pattern is refused", async () => {
  await setTerms();
  const uid = await newUser(0);
  for (const bad of ["ab", "a b c", "x".repeat(21), 5, undefined]) {
    assert.equal(await code(joinMarket(deps(), uid, { handle: bad, termsVersion: 2 })), "invalid-argument", String(bad));
  }
});

test("a flagged handle is refused", async () => {
  await setTerms();
  const uid = await newUser(0);
  const h = handle();
  assert.equal(await code(joinMarket(deps(async () => true), uid, { handle: h, termsVersion: 2 })), "invalid-argument");
  assert.equal((await db.collection("handles").doc(h).get()).exists, false);
  assert.equal((await db.collection("users").doc(uid).get()).get("handle"), undefined);
});

// BUG-51: moderation ran first on every call, so one account could loop it
test("moderation isn't asked for a handle someone holds, nor for the caller's own again", async () => {
  await setTerms();
  let asked = 0;
  const counting = deps(async () => { asked++; return false; });
  const uid = await newUser(0);
  const h = handle();
  await joinMarket(counting, uid, { handle: h, termsVersion: 2 });
  assert.equal(asked, 1);
  assert.equal(await code(joinMarket(counting, await newUser(0), { handle: h, termsVersion: 2 })), "already-exists");
  assert.deepEqual(await joinMarket(counting, uid, { handle: h, termsVersion: 2 }), { handle: h });
  assert.equal(asked, 1);
});

// BUG-51: one account trying new handles in a loop spent a moderation call each time
test("an account gets 5 handle screenings per 10 minutes", async () => {
  await setTerms();
  let asked = 0;
  let now = 5_000_000;
  const timed: MarketDeps = { ...deps(async () => { asked++; return true; }), now: () => now };
  const uid = await newUser(0);
  for (let i = 0; i < 5; i++) assert.equal(await code(joinMarket(timed, uid, { handle: handle(), termsVersion: 2 })), "invalid-argument");
  assert.equal(asked, 5);
  const err = await joinMarket(timed, uid, { handle: handle(), termsVersion: 2 }).then(() => null, (e: HttpsError) => e);
  assert.equal(err?.code, "resource-exhausted");
  assert.deepEqual(err?.details, { reason: "join_spacing" });
  assert.equal(asked, 5);
  // Another account isn't held up, and the caller's own handle needs no screening
  assert.equal(await code(joinMarket(timed, await newUser(0), { handle: handle(), termsVersion: 2 })), "invalid-argument");
  assert.equal(asked, 6);
  now += 10 * 60_000;
  assert.equal(await code(joinMarket(timed, uid, { handle: handle(), termsVersion: 2 })), "invalid-argument");
  assert.equal(asked, 7);
});

test("re-joining with the handle you hold isn't counted against the screenings", async () => {
  await setTerms();
  let now = 9_000_000;
  const timed: MarketDeps = { ...deps(), now: () => now };
  const uid = await newUser(0);
  const h = handle();
  await joinMarket(timed, uid, { handle: h, termsVersion: 2 });
  for (let i = 0; i < 8; i++) assert.deepEqual(await joinMarket(timed, uid, { handle: h, termsVersion: 2 }), { handle: h });
});

test("changing handle frees the old one and renames live listings", async () => {
  await setTerms();
  const uid = await newUser(0);
  const first = handle("moth"), second = handle("nadia");
  await joinMarket(deps(), uid, { handle: first, termsVersion: 2 });
  const live = randomUUID(), removed = randomUUID();
  await db.collection("listings").doc(live).set({ creator: creatorId(uid), handle: first, status: "live" });
  await db.collection("listings").doc(removed).set({ creator: creatorId(uid), handle: first, status: "removed" });
  await joinMarket(deps(), uid, { handle: second, termsVersion: 2 });
  assert.equal((await db.collection("handles").doc(first).get()).exists, false);
  assert.equal((await db.collection("handles").doc(second).get()).get("uid"), uid);
  assert.equal((await db.collection("listings").doc(live).get()).get("handle"), second);
  assert.equal((await db.collection("listings").doc(removed).get()).get("handle"), first);
});

test("the old handle stays reserved until listings are renamed", async () => {
  await setTerms();
  const uid = await newUser(0);
  const first = handle("moth"), second = handle("nadia");
  await joinMarket(deps(), uid, { handle: first, termsVersion: 2 });
  const live = randomUUID();
  await db.collection("listings").doc(live).set({ creator: creatorId(uid), handle: first, status: "live" });
  // The rename fails once (calls: 1 screening the new handle, 2 claim, 3 rename)
  const flaky = hookedDb(async (call) => { if (call === 3) throw new Error("blip"); });
  await assert.rejects(joinMarket({ ...deps(), db: flaky }, uid, { handle: second, termsVersion: 2 }), /blip/);
  assert.equal(await code(joinMarket(deps(), await newUser(0), { handle: first, termsVersion: 2 })), "already-exists");
  assert.equal((await db.collection("listings").doc(live).get()).get("handle"), first);
  // The retry finishes the job
  await joinMarket(deps(), uid, { handle: second, termsVersion: 2 });
  assert.equal((await db.collection("listings").doc(live).get()).get("handle"), second);
  assert.equal((await db.collection("handles").doc(first).get()).exists, false);
  const other = await newUser(0);
  assert.deepEqual(await joinMarket(deps(), other, { handle: first, termsVersion: 2 }), { handle: first });
  // Releasing again must not free what another creator now holds
  await joinMarket(deps(), uid, { handle: second, termsVersion: 2 });
  assert.equal((await db.collection("handles").doc(first).get()).get("uid"), other);
});

test("an older call can't release or rename over a newer one", async () => {
  await setTerms();
  const uid = await newUser(0);
  const a = handle("moth"), b = handle("nadia");
  await joinMarket(deps(), uid, { handle: a, termsVersion: 2 });
  const live = randomUUID();
  await db.collection("listings").doc(live).set({ creator: creatorId(uid), handle: a, status: "live" });
  // Call 1 (A to B) stops before its release; call 2 (B to A) runs to the end; then call 1 finishes
  let open!: () => void;
  const gate = new Promise<void>((r) => { open = r; });
  let reached!: () => void;
  const paused = new Promise<void>((r) => { reached = r; });
  const slow = hookedDb(async (call) => { if (call === 3) { reached(); await gate; } });
  const first = joinMarket({ ...deps(), db: slow }, uid, { handle: b, termsVersion: 2 });
  await paused;
  await joinMarket(deps(), uid, { handle: a, termsVersion: 2 });
  open();
  await first;
  assert.equal((await db.collection("handles").doc(a).get()).get("uid"), uid);
  assert.equal((await db.collection("users").doc(uid).get()).get("handle"), a);
  assert.equal((await db.collection("listings").doc(live).get()).get("handle"), a);
  assert.equal(await code(joinMarket(deps(), await newUser(0), { handle: a, termsVersion: 2 })), "already-exists");
});

test("a handle a live listing still shows is not released", async () => {
  await setTerms();
  const uid = await newUser(0);
  const a = handle("moth"), b = handle("nadia");
  await joinMarket(deps(), uid, { handle: a, termsVersion: 2 });
  await db.collection("listings").doc(randomUUID()).set({ creator: creatorId(uid), handle: a, status: "live" });
  // Calls: 1 screening the new handle, 2 claim, 3 rename, 4 release. A listing under the old handle appears just before the release.
  const late = randomUUID();
  const hooked = hookedDb(async (call) => {
    if (call === 4) await db.collection("listings").doc(late).set({ creator: creatorId(uid), handle: a, status: "live" });
  });
  await joinMarket({ ...deps(), db: hooked }, uid, { handle: b, termsVersion: 2 });
  assert.equal((await db.collection("handles").doc(a).get()).get("uid"), uid);
  assert.deepEqual((await db.collection("users").doc(uid).get()).get("handleReleasing"), [a]);
  assert.equal(await code(joinMarket(deps(), await newUser(0), { handle: a, termsVersion: 2 })), "already-exists");
  // A later join renames it and finishes the release
  await joinMarket(deps(), uid, { handle: b, termsVersion: 2 });
  assert.equal((await db.collection("listings").doc(late).get()).get("handle"), b);
  assert.equal((await db.collection("handles").doc(a).get()).exists, false);
});

test("a rename that read an old handle can't put it on listings", async () => {
  await setTerms();
  const uid = await newUser(0);
  const a = handle("moth"), b = handle("nadia");
  await joinMarket(deps(), uid, { handle: a, termsVersion: 2 });
  const ids = [randomUUID(), randomUUID()];
  for (const id of ids) await db.collection("listings").doc(id).set({ creator: creatorId(uid), handle: a, status: "live" });
  // Call 1 (A to B) has its listings in hand and stops before its rename; call 2 (B to A) finishes; call 1 resumes
  let open!: () => void;
  const gate = new Promise<void>((r) => { open = r; });
  let reached!: () => void;
  const paused = new Promise<void>((r) => { reached = r; });
  const slow = hookedDb(async (call) => { if (call === 3) { reached(); await gate; } });
  const first = joinMarket({ ...deps(), db: slow }, uid, { handle: b, termsVersion: 2 });
  await paused;
  await joinMarket(deps(), uid, { handle: a, termsVersion: 2 });
  open();
  await first;
  for (const id of ids) {
    const shown = (await db.collection("listings").doc(id).get()).get("handle");
    assert.equal(shown, a);
    assert.equal((await db.collection("handles").doc(shown).get()).get("uid"), uid);
  }
  assert.equal((await db.collection("users").doc(uid).get()).get("handle"), a);
  assert.equal(await code(joinMarket(deps(), await newUser(0), { handle: b, termsVersion: 2 })), "none");
});

test("a deleted account can't join", async () => {
  await setTerms();
  const uid = await newUser(0);
  await db.collection("deletedAccounts").doc(uid).set({ at: 1 });
  const h = handle();
  assert.equal(await code(joinMarket(deps(), uid, { handle: h, termsVersion: 2 })), "unauthenticated");
  assert.equal((await db.collection("handles").doc(h).get()).exists, false);
});

// ---- submitting and checking ----

const sha = (b: Uint8Array) => createHash("sha256").update(b).digest("hex");
const scene: SceneFile = {
  format: 1,
  name: "Market test",
  frames: ["f000.webp", "f001.webp", "f002.webp", "f003.webp", "f004.webp"],
  clips: { calm: { frames: [0, 1], fps: 2 }, hurt: { frames: [2, 1], fps: 2 }, dead: { frames: [3, 4], fps: 1 } },
  stages: [{ from: 0, idle: "calm" }, { from: 0.5, idle: "hurt" }, { from: 1, idle: "dead" }],
};
// A shade is a colour (4 bits a channel, 16 levels apart, so the server's lossy re-encode can't merge two shades)
// on a picture size drawn once per run. Shades never repeat within a run; a leftover from an earlier run on a
// reused emulator would need the same size too.
const family = { width: 32 + Math.floor(Math.random() * 256), height: 24 + Math.floor(Math.random() * 64) };
const image = (shade: number) => {
  const level = (shift: number) => ((shade >> shift) & 15) * 16 + 8;
  return sharp({
    create: { ...family, channels: 4, background: { r: level(0), g: level(4), b: level(8), alpha: 0.5 } },
  }).webp({ lossless: true }).toBuffer();
};
// Distinct pictures for each test, so copy checks never meet another test's frames
let nextShade = Math.floor(Math.random() * 4096);
let shadesUsed = 0;
const freshShades = () => {
  shadesUsed += 5;
  if (shadesUsed > 4096) throw new Error("test shades ran out in one run");
  const base = nextShade;
  nextShade += 5;
  return [0, 1, 2, 3, 4].map((i) => (base + i) % 4096);
};

// A pack as the phone exports it; `swap` replaces a frame's bytes (the manifest still hashes them)
async function pack(swap: Record<string, Buffer> = {}, shades = freshShades(), sc: SceneFile = scene): Promise<Uint8Array> {
  const files: Record<string, Uint8Array> = { "scene.json": strToU8(JSON.stringify(sc)) };
  for (const [i, n] of scene.frames.entries()) files[n] = swap[n] ?? (await image(shades[i]));
  const hashes = Object.fromEntries(Object.entries(files).map(([n, b]) => [n, sha(b)]));
  const manifest = { format: "doompet", schema: 2, minRenderer: 1, id: "market-test-0001", revision: 1, files: hashes };
  return zipSync({ "manifest.json": strToU8(JSON.stringify(manifest)), ...files }, { level: 1 });
}

const fields = (over: Record<string, unknown> = {}) => ({
  submissionId: randomUUID(), name: "Pigeon", idea: "A pigeon that takes it", style: "CARTOON", madeWith: "your_ai", ...over,
});
const sub = async (id: string) => (await db.collection("submissions").doc(id).get()).data();
const filesUnder = async (uid: string, id: string) => (await bucket.getFiles({ prefix: `submissions/${uid}/${id}/` }))[0].map((f) => f.name);

function market() {
  const queued: string[] = [];
  const d: MarketDeps = { ...deps(), enqueueCheck: async (data) => { queued.push(data.submissionId); } };
  return { d, queued };
}

// A user who can submit, with the pack uploaded
async function maker(over: { pack?: Uint8Array; upload?: boolean } = {}, config: Record<string, unknown> = {}) {
  await db.collection("config").doc("market").set({ termsVersion: 2, maxWaiting: 50, maxPerDay: 50, ...config });
  const uid = await newUser(0, { handle: handle(), marketTerms: 2 });
  const f = fields();
  if (over.upload !== false) await uploadPack(uid, f.submissionId, over.pack ?? (await pack()));
  return { uid, f };
}

test("a submission starts checking and queues its check", async () => {
  const { uid, f } = await maker();
  const { d, queued } = market();
  assert.deepEqual(await submitScene(d, uid, f), { submissionId: f.submissionId, status: "checking" });
  const doc = (await sub(f.submissionId))!;
  assert.equal(doc.uid, uid);
  assert.equal(doc.status, "checking");
  assert.deepEqual([doc.name, doc.idea, doc.style, doc.madeWith], ["Pigeon", "A pigeon that takes it", "CARTOON", "your_ai"]);
  assert.ok(doc.at instanceof Timestamp);
  assert.deepEqual(queued, [f.submissionId]);
});

test("a retry returns the same submission", async () => {
  const { uid, f } = await maker({}, { maxPerDay: 1 });
  const { d, queued } = market();
  const first = await submitScene(d, uid, f);
  const at = (await sub(f.submissionId))!.at;
  // Still checking and just queued: the retry writes and spends nothing, and queues nothing
  assert.deepEqual(await submitScene(d, uid, f), first);
  assert.deepEqual(queued, [f.submissionId]);
  assert.deepEqual((await sub(f.submissionId))!.at, at);
  assert.equal((await db.collection("submissions").where("uid", "==", uid).get()).size, 1);
  // Settled: a retry only reports it
  await checkSubmission(d, f.submissionId);
  assert.deepEqual(await submitScene(d, uid, f), { submissionId: f.submissionId, status: "waiting" });
  assert.equal(queued.length, 1);
});

test("retries a minute apart queue the check once; one 10 minutes on queues it again", async () => {
  const { uid, f } = await maker();
  const queued: string[] = [];
  let now = 1_000_000;
  const d: MarketDeps = { ...deps(), now: () => now, enqueueCheck: async (data) => { queued.push(data.submissionId); } };
  await submitScene(d, uid, f);
  now += 60_000;
  await submitScene(d, uid, f);
  now += 60_000;
  await submitScene(d, uid, f);
  assert.equal(queued.length, 1);
  assert.equal((await sub(f.submissionId))!.queuedAt.toMillis(), 1_000_000);
  now = 1_000_000 + 10 * 60_000 + 1;
  await submitScene(d, uid, f);
  assert.equal(queued.length, 2);
  assert.equal((await sub(f.submissionId))!.queuedAt.toMillis(), now);
  // a submission from before queuedAt existed is queued once, then spaced
  await db.collection("submissions").doc(f.submissionId).update({ queuedAt: FieldValue.delete() });
  await submitScene(d, uid, f);
  await submitScene(d, uid, f);
  assert.equal(queued.length, 3);
});

test("someone else's submission id is refused", async () => {
  const { uid, f } = await maker();
  await submitScene(market().d, uid, f);
  const other = await newUser(0, { handle: handle(), marketTerms: 2 });
  await uploadPack(other, f.submissionId, await pack());
  assert.equal(await code(submitScene(market().d, other, f)), "permission-denied");
});

test("no handle, old terms, or a tombstone are refused", async () => {
  await db.collection("config").doc("market").set({ termsVersion: 2, maxWaiting: 50, maxPerDay: 50 });
  const refused = async (uid: string) => {
    const f = fields();
    await uploadPack(uid, f.submissionId, await pack());
    return { f, got: await code(submitScene(market().d, uid, f)) };
  };
  assert.equal((await refused(await newUser(0))).got, "failed-precondition");
  assert.equal((await refused(await newUser(0, { handle: handle(), marketTerms: 1 }))).got, "failed-precondition");
  // Joined under version 2, then the market raised its rules to 3: submitting needs the new rules first
  const joined = await newUser(0);
  await joinMarket(deps(), joined, { handle: handle(), termsVersion: 2 });
  await db.collection("config").doc("market").set({ termsVersion: 3, maxWaiting: 50, maxPerDay: 50 });
  assert.equal((await refused(joined)).got, "failed-precondition");
  await db.collection("config").doc("market").set({ termsVersion: 2, maxWaiting: 50, maxPerDay: 50 });
  const gone = await newUser(0, { handle: handle(), marketTerms: 2 });
  await db.collection("deletedAccounts").doc(gone).set({ at: 1 });
  const r = await refused(gone);
  assert.equal(r.got, "unauthenticated");
  assert.equal(await sub(r.f.submissionId), undefined);
});

test("too many waiting or too many today are refused", async () => {
  const waiting = await maker({}, { maxWaiting: 1 });
  await db.collection("submissions").doc(randomUUID()).set({ uid: waiting.uid, status: "waiting", at: Timestamp.fromMillis(0) });
  assert.equal(await code(submitScene(market().d, waiting.uid, waiting.f)), "resource-exhausted");

  // The clock reads 1,000,000 ms
  const today = await maker({}, { maxPerDay: 1 });
  await db.collection("submissions").doc(randomUUID()).set({ uid: today.uid, status: "refused", at: Timestamp.fromMillis(500_000) });
  assert.equal(await code(submitScene(market().d, today.uid, today.f)), "resource-exhausted");
});

test("submits sent at once can't pass the limits together", async () => {
  const { uid } = await maker({}, { maxWaiting: 1 });
  const many = await Promise.all(Array.from({ length: 3 }, async () => {
    const f = fields();
    await uploadPack(uid, f.submissionId, await pack());
    return f;
  }));
  const got = await Promise.all(many.map((f) => code(submitScene(market().d, uid, f))));
  assert.deepEqual(got.sort(), ["none", "resource-exhausted", "resource-exhausted"]);
  assert.equal((await db.collection("submissions").where("uid", "==", uid).get()).size, 1);
});

test("a day-old submission doesn't count toward the day", async () => {
  const old = await maker({}, { maxPerDay: 1 });
  const d: MarketDeps = { ...deps(), now: () => 2 * 24 * 3600_000 };
  await db.collection("submissions").doc(randomUUID()).set({ uid: old.uid, status: "refused", at: Timestamp.fromMillis(24 * 3600_000 - 1) });
  assert.equal((await submitScene(d, old.uid, old.f)).status, "checking");
});

test("only the caller's live listing can be replaced", async () => {
  const { uid, f } = await maker();
  const listing = async (creator: string, status = "live") => {
    const id = randomUUID();
    await db.collection("listings").doc(id).set({ creator, status });
    return id;
  };
  assert.equal(await code(submitScene(market().d, uid, { ...f, replaces: await listing("someone-else") })), "failed-precondition");
  assert.equal(await code(submitScene(market().d, uid, { ...f, replaces: await listing(creatorId(uid), "removed") })), "failed-precondition");
  assert.equal(await code(submitScene(market().d, uid, { ...f, replaces: randomUUID() })), "failed-precondition");
  assert.equal(await sub(f.submissionId), undefined);
  const mine = await listing(creatorId(uid));
  assert.equal((await submitScene(market().d, uid, { ...f, replaces: mine })).status, "checking");
  assert.equal((await sub(f.submissionId))!.replaces, mine);
});

test("a job must be the caller's, and only Our AI scenes have one", async () => {
  const { uid, f } = await maker();
  const job = async (owner: string) => {
    const id = randomUUID();
    await db.collection("sceneJobs").doc(id).set({ uid: owner });
    return id;
  };
  const ours = { ...f, madeWith: "our_ai" };
  assert.equal(await code(submitScene(market().d, uid, { ...ours, jobId: await job("someone-else") })), "permission-denied");
  assert.equal(await code(submitScene(market().d, uid, { ...ours, jobId: randomUUID() })), "invalid-argument");
  assert.equal(await code(submitScene(market().d, uid, ours)), "invalid-argument");
  assert.equal(await code(submitScene(market().d, uid, { ...f, jobId: await job(uid) })), "invalid-argument");
  assert.equal(await sub(f.submissionId), undefined);
  const jobId = await job(uid);
  assert.equal((await submitScene(market().d, uid, { ...ours, jobId })).status, "checking");
  assert.equal((await sub(f.submissionId))!.jobId, jobId);
});

test("a retry after a failed enqueue queues the check again", async () => {
  const { uid, f } = await maker();
  const queued: string[] = [];
  let calls = 0;
  const d: MarketDeps = { ...deps(), enqueueCheck: async (data) => { if (++calls === 1) throw new Error("queue down"); queued.push(data.submissionId); } };
  await assert.rejects(submitScene(d, uid, f));
  assert.equal((await sub(f.submissionId))!.status, "checking");
  assert.deepEqual(await submitScene(d, uid, f), { submissionId: f.submissionId, status: "checking" });
  assert.deepEqual(queued, [f.submissionId]);
  // A queue that already holds the task counts as queued
  // firebase-admin's FirebaseFunctionsError shape
  const dup: MarketDeps = { ...deps(), enqueueCheck: async () => { throw Object.assign(new Error("exists"), { code: "functions/task-already-exists" }); } };
  assert.equal((await submitScene(dup, uid, f)).status, "checking");
});

test("a failed enqueue gives back the queued mark, so a retry within 10 minutes queues", async () => {
  const { uid, f } = await maker();
  const queued: string[] = [];
  let calls = 0;
  const d: MarketDeps = { ...deps(), now: () => 1_000_000, enqueueCheck: async (data) => { if (++calls === 1) throw new Error("queue down"); queued.push(data.submissionId); } };
  await assert.rejects(submitScene(d, uid, f), /queue down/);
  assert.equal((await sub(f.submissionId))!.queuedAt, undefined);
  await submitScene({ ...d, now: () => 1_000_000 + 60_000 }, uid, f);
  assert.deepEqual(queued, [f.submissionId]);
  assert.equal((await sub(f.submissionId))!.queuedAt.toMillis(), 1_060_000);
});

test("a storage blip at submit is an error, not a missing upload", async () => {
  const { uid, f } = await maker();
  const blip = new Proxy(bucket, {
    get(t, prop) {
      if (prop === "file") return () => ({ getMetadata: () => Promise.reject(Object.assign(new Error("socket hang up"), { code: "ECONNRESET" })) });
      return Reflect.get(t, prop);
    },
  });
  await assert.rejects(submitScene({ ...deps(), bucket: blip as typeof bucket }, uid, f), /socket hang up/);
});

test("missing upload is refused", async () => {
  const { uid, f } = await maker({ upload: false });
  assert.equal(await code(submitScene(market().d, uid, f)), "failed-precondition");
});

test("bad fields are refused", async () => {
  const { uid } = await maker({ upload: false });
  const bad: Record<string, unknown>[] = [
    { name: "" }, { name: "  " }, { name: "x".repeat(41) }, { idea: "x".repeat(501) }, { idea: 5 },
    { style: "LASER" }, { madeWith: "magic" }, { submissionId: "not-a-uuid" }, { jobId: 5 }, { replaces: 5 }, { replaces: "-".repeat(36) }, { madeWith: "our_ai", jobId: "a".repeat(36) },
  ];
  for (const over of bad) assert.equal(await code(submitScene(market().d, uid, fields(over))), "invalid-argument", JSON.stringify(over));
  assert.equal(await code(submitScene(market().d, uid, null)), "invalid-argument");
});

// Submits, then runs the check
async function checked(m: Awaited<ReturnType<typeof maker>>, d: MarketDeps = market().d) {
  await submitScene(d, m.uid, m.f);
  await checkSubmission(d, m.f.submissionId);
  return (await sub(m.f.submissionId))!;
}

test("a good pack ends up waiting, cleaned, with screening recorded", async () => {
  const m = await maker();
  const doc = await checked(m);
  assert.equal(doc.status, "waiting");
  assert.ok(doc.screening);
  assert.equal(doc.frameHashes.length, scene.frames.length);
  assert.equal(doc.cleanHashes.length, scene.frames.length);
  assert.equal(doc.localName, "Market test");
  const base = `submissions/${m.uid}/${m.f.submissionId}`;
  assert.match(doc.files, new RegExp(`^${base}/[0-9a-f-]{36}/$`));
  assert.deepEqual(
    (await filesUnder(m.uid, m.f.submissionId)).sort(),
    ["clean.doompet", ...scene.stages.map((_, n) => `s${n}.webp`)].map((n) => doc.files + n).sort(),
  );
  const up = readUpload(Buffer.from((await bucket.file(`${base}.doompet`).download())[0])) as Upload;
  assert.deepEqual(doc.frameHashes, frameHashes(up));
});

test("a broken pack is refused as broken", async () => {
  const m = await maker({ pack: strToU8("this is not a pack") });
  const doc = await checked(m);
  assert.equal(doc.status, "refused");
  assert.equal(doc.reason, "broken");
  assert.deepEqual(await filesUnder(m.uid, m.f.submissionId), []);
  assert.equal(doc.files, undefined);
});

test("a broken pack's note never quotes the upload's file names", async () => {
  const sc: SceneFile = { ...scene, clips: { ...scene.clips, "secret-clip-name": { frames: [0], fps: 99999 } } };
  const extra = zipSync({ "manifest.json": strToU8("{}"), "my-holiday-photo.webp": strToU8("x") });
  const hashed = await pack({ "f002.webp": Buffer.from("not a webp at all") });
  for (const bytes of [extra, await pack({}, freshShades(), sc), hashed]) {
    const doc = await checked(await maker({ pack: bytes }));
    assert.deepEqual([doc.status, doc.reason, doc.note], ["refused", "broken", "A file in the scene couldn't be read."]);
  }
});

test("the check copies the creator's handle onto the submission", async () => {
  const m = await maker();
  const doc = await checked(m);
  assert.equal(doc.status, "waiting");
  assert.equal(doc.handle, (await db.collection("users").doc(m.uid).get()).get("handle"));
});

test("a frame that won't decode is refused as broken", async () => {
  // A header that passes the size check over pixel data that is noise
  const good = await image(40);
  const garbage = Buffer.concat([good.subarray(0, 30), Buffer.alloc(good.length - 30, 0xa7)]);
  const m = await maker({ pack: await pack({ "f001.webp": garbage }) });
  const doc = await checked(m);
  assert.equal(doc.status, "refused");
  assert.equal(doc.reason, "broken");
  assert.match(doc.note, /decoded/);
});

test("a flagged frame is recorded, not refused", async () => {
  const m = await maker();
  const doc = await checked(m, { ...market().d, flagged: async (i) => i.image !== undefined });
  assert.equal(doc.status, "waiting");
  assert.equal(doc.screening.frames.length, scene.frames.length);
  assert.equal(doc.screening.name, false);
});

test("the admin view of a real check names the flagged frames by file", async () => {
  const shades = freshShades();
  const pictures = await Promise.all(shades.map(image));
  const m = await maker({ pack: await pack({}, shades) });
  const verdict = async (i: { text?: string; image?: Buffer }) =>
    i.image?.equals(pictures[1]) ? true : i.image?.equals(pictures[3]) ? ("violence" as const) : false;
  const doc = await checked(m, { ...market().d, flagged: verdict });
  assert.equal(doc.status, "waiting");
  const v = submissionView(m.f.submissionId, doc);
  assert.deepEqual(v.screening!.frames, [{ frame: "f001.webp", flag: "flagged" }, { frame: "f003.webp", flag: "violence" }]);
  assert.equal(v.flagged, true);
});

// Seeds listing frames for the first `count` shades under `creator`; returns the listing id
async function seedListing(shades: number[], count: number, creator: string, status = "live") {
  const listingId = randomUUID();
  await db.collection("listings").doc(listingId).set({ status, creator });
  for (const s of shades.slice(0, count)) await db.collection("listingFrames").doc(sha(await image(s))).set({ listingId, creator });
  return listingId;
}

test("a repost of most of another creator's live listing is refused as copied", async () => {
  const shades = freshShades();
  const listingId = await seedListing(shades, 4, "someone-else");
  const doc = await checked(await maker({ pack: await pack({}, shades) }));
  assert.equal(doc.status, "refused");
  assert.equal(doc.reason, "copied");
  assert.deepEqual(doc.screening.copied, { frames: 4, listings: [listingId] });
});

test("re-saved frames whose bytes changed still count as copied by their clean hashes", async () => {
  const shades = freshShades();
  // What the market holds: the clean re-encode of each picture
  const listingId = randomUUID();
  await db.collection("listings").doc(listingId).set({ status: "live", creator: "someone-else" });
  for (const s of shades) {
    const clean = await sharp(await image(s)).webp({ quality: 90, alphaQuality: 100 }).toBuffer();
    await db.collection("listingFrames").doc(sha(clean)).set({ listingId, creator: "someone-else" });
  }
  // The same pixels saved again with other settings: other bytes
  const resaved: Record<string, Buffer> = {};
  for (const [i, n] of scene.frames.entries()) {
    const original = await image(shades[i]);
    resaved[n] = await sharp(original).webp({ lossless: true, effort: 0 }).toBuffer();
    assert.notEqual(sha(resaved[n]), sha(original));
  }
  const doc = await checked(await maker({ pack: await pack(resaved, shades) }));
  // No upload hash is in the market: only the clean hashes match
  for (const b of Object.values(resaved)) assert.equal((await db.collection("listingFrames").doc(sha(b)).get()).exists, false);
  assert.deepEqual([doc.status, doc.reason], ["refused", "copied"]);
  assert.deepEqual(doc.screening.copied, { frames: 5, listings: [listingId] });
});

test("a partial copy goes to review with the matches recorded", async () => {
  const shades = freshShades();
  const listingId = await seedListing(shades, 3, "someone-else");
  const doc = await checked(await maker({ pack: await pack({}, shades) }));
  assert.equal(doc.status, "waiting");
  assert.deepEqual(doc.screening.copied, { frames: 3, listings: [listingId] });
});

test("the caller's own frames and removed listings never count as copied", async () => {
  const shades = freshShades();
  const own = await maker({ pack: await pack({}, shades) });
  await seedListing(shades, 5, creatorId(own.uid));
  assert.equal((await checked(own)).status, "waiting");
  const more = freshShades();
  await seedListing(more, 5, "someone-else", "removed");
  const doc = await checked(await maker({ pack: await pack({}, more) }));
  assert.equal(doc.status, "waiting");
  assert.equal(doc.screening.copied.frames, 0);
});

test("the clean pack carries the screened name and idea, not the upload's", async () => {
  const sc: SceneFile = { ...scene, name: "Bad", about: { description: "Unscreened words", madeBy: "Somebody" } };
  const m = await maker({ pack: await pack({}, freshShades(), sc) });
  const doc = await checked(m);
  assert.equal(doc.status, "waiting");
  const bytes = (await bucket.file(`${doc.files}clean.doompet`).download())[0];
  const clean = JSON.parse(Buffer.from(unzipSync(bytes)["scene.json"]).toString("utf8"));
  assert.equal(clean.name, "Pigeon");
  assert.deepEqual(clean.about, { description: "A pigeon that takes it" });
});

test("unknown keys of the uploaded scene.json don't reach the clean pack", async () => {
  const sc = { ...scene, x: "bad" } as SceneFile;
  const m = await maker({ pack: await pack({}, freshShades(), sc) });
  const doc = await checked(m);
  assert.equal(doc.status, "waiting");
  const bytes = (await bucket.file(`${doc.files}clean.doompet`).download())[0];
  const clean = JSON.parse(Buffer.from(unzipSync(bytes)["scene.json"]).toString("utf8"));
  assert.equal("x" in clean, false);
  assert.deepEqual(clean.clips, scene.clips);
  assert.deepEqual(clean.stages, scene.stages);
});

test("an upload that changed after it was submitted is refused", async () => {
  const m = await maker();
  const d = market().d;
  await submitScene(d, m.uid, m.f);
  assert.equal(typeof (await sub(m.f.submissionId))!.uploadMd5, "string");
  await uploadPack(m.uid, m.f.submissionId, await pack());
  await checkSubmission(d, m.f.submissionId);
  const doc = (await sub(m.f.submissionId))!;
  assert.deepEqual([doc.status, doc.reason, doc.note], ["refused", "broken", "The upload changed"]);
  assert.deepEqual(await filesUnder(m.uid, m.f.submissionId), []);
});

test("a failing download leaves the submission checking, and only a missing file refuses", async () => {
  const m = await maker();
  const d = market().d;
  await submitScene(d, m.uid, m.f);
  const blip = new Proxy(bucket, {
    get(t, prop) {
      if (prop === "file") return () => ({ download: () => Promise.reject(Object.assign(new Error("socket hang up"), { code: "ECONNRESET" })) });
      return Reflect.get(t, prop);
    },
  });
  await assert.rejects(checkSubmission({ ...d, bucket: blip as typeof bucket }, m.f.submissionId), /socket hang up/);
  assert.equal((await sub(m.f.submissionId))!.status, "checking");

  const none = await maker({ upload: false });
  await db.collection("submissions").doc(none.f.submissionId).set({ uid: none.uid, status: "checking", name: "x", idea: "", at: Timestamp.fromMillis(1) });
  await checkSubmission(d, none.f.submissionId);
  assert.equal((await sub(none.f.submissionId))!.reason, "broken");
});

test("a second check leaves a settled submission's files alone", async () => {
  const m = await maker();
  const d = market().d;
  await submitScene(d, m.uid, m.f);
  await Promise.all([checkSubmission(d, m.f.submissionId), checkSubmission(d, m.f.submissionId)]);
  await checkSubmission(d, m.f.submissionId);
  const doc = (await sub(m.f.submissionId))!;
  assert.equal(doc.status, "waiting");
  // Exactly the winner's files: the loser's run folder is gone
  assert.deepEqual(
    (await filesUnder(m.uid, m.f.submissionId)).sort(),
    ["clean.doompet", ...scene.stages.map((_, n) => `s${n}.webp`)].map((n) => doc.files + n).sort(),
  );
});

test("a run that loses to a withdrawal deletes its own files", async () => {
  const m = await maker();
  const d = market().d;
  await submitScene(d, m.uid, m.f);
  const late: MarketDeps = {
    ...d,
    flagged: async () => {
      await db.collection("submissions").doc(m.f.submissionId).update({ status: "withdrawn" });
      return false;
    },
  };
  await checkSubmission(late, m.f.submissionId);
  assert.equal((await sub(m.f.submissionId))!.status, "withdrawn");
  assert.equal((await sub(m.f.submissionId))!.files, undefined);
  assert.deepEqual(await filesUnder(m.uid, m.f.submissionId), []);
});

test("an error that isn't a decode failure is not a refusal", async () => {
  const m = await maker();
  const d = market().d;
  await submitScene(d, m.uid, m.f);
  const broken = new Proxy(bucket, {
    get(t, prop) {
      if (prop === "file") return (name: string) => (name.endsWith("clean.doompet") ? { save: () => Promise.reject(new Error("disk full")) } : t.file(name));
      return Reflect.get(t, prop);
    },
  });
  await assert.rejects(checkSubmission({ ...d, bucket: broken as typeof bucket }, m.f.submissionId), /disk full/);
  assert.equal((await sub(m.f.submissionId))!.status, "checking");
});

// ---- the sweep ----

const NOW = 2_000_000_000_000;
const stuck = async (ageMs: number) => {
  const m = await maker();
  await db.collection("submissions").doc(m.f.submissionId).set({ uid: m.uid, name: "Pigeon", idea: "", status: "checking", at: Timestamp.fromMillis(NOW - ageMs) });
  await bucket.file(`submissions/${m.uid}/${m.f.submissionId}/clean.doompet`).save(Buffer.from("x"), { resumable: false });
  return m;
};

test("the sweep queues old checks again, refuses day-old ones and leaves fresh ones", async () => {
  const mid = await stuck(40 * 60_000);
  const old = await stuck(25 * 3600_000);
  const fresh = await stuck(5 * 60_000);
  const { d, queued } = market();
  await sweepChecking(d, NOW);
  assert.ok(queued.includes(mid.f.submissionId));
  assert.equal((await sub(mid.f.submissionId))!.queuedAt.toMillis(), NOW);
  assert.ok(!queued.includes(old.f.submissionId));
  assert.ok(!queued.includes(fresh.f.submissionId));
  assert.equal((await sub(mid.f.submissionId))!.status, "checking");
  const gone = (await sub(old.f.submissionId))!;
  assert.deepEqual([gone.status, gone.reason, gone.note], ["refused", "broken", "The check didn't finish"]);
  assert.equal(await fileExists(`submissions/${old.uid}/${old.f.submissionId}/clean.doompet`), false);
  assert.ok(await fileExists(`submissions/${old.uid}/${old.f.submissionId}.doompet`));
  assert.equal((await sub(fresh.f.submissionId))!.status, "checking");
  assert.ok(await fileExists(`submissions/${fresh.uid}/${fresh.f.submissionId}/clean.doompet`));
});

test("a check for a deleted submission writes nothing", async () => {
  const m = await maker();
  const { d } = market();
  await submitScene(d, m.uid, m.f);
  await db.collection("submissions").doc(m.f.submissionId).delete();
  await checkSubmission(d, m.f.submissionId);
  assert.equal(await sub(m.f.submissionId), undefined);
  assert.deepEqual(await filesUnder(m.uid, m.f.submissionId), []);
});

test("a submission deleted during its check leaves nothing behind", async () => {
  const m = await maker();
  const { d } = market();
  await submitScene(d, m.uid, m.f);
  const slow: MarketDeps = {
    ...d,
    flagged: async () => {
      await db.collection("submissions").doc(m.f.submissionId).delete();
      return false;
    },
  };
  await checkSubmission(slow, m.f.submissionId);
  assert.equal(await sub(m.f.submissionId), undefined);
  assert.deepEqual(await filesUnder(m.uid, m.f.submissionId), []);
});

test("a check on a submission no longer checking changes nothing", async () => {
  const m = await maker();
  const done = await checked(m);
  await checkSubmission(market().d, m.f.submissionId);
  assert.deepEqual((await sub(m.f.submissionId))!.screening, done.screening);
});

// ---- approving, refusing, removing, withdrawing ----

// A checked (waiting) submission, plus a log of what the fake notifier heard. `again`: another submission by a creator
// who already has a listing.
async function waiting(over: { pack?: Uint8Array; again?: { uid: string; replaces: string } } = {}) {
  const m = over.again
    ? { uid: over.again.uid, f: { ...fields(), replaces: over.again.replaces } }
    : await maker({ pack: over.pack });
  if (over.again) await uploadPack(m.uid, m.f.submissionId, over.pack ?? (await pack()));
  const heard: string[][] = [];
  const d: MarketDeps = { ...market().d, notifyMarket: async (uid, id, status) => { heard.push([uid, id, status]); } };
  await submitScene(d, m.uid, m.f);
  await checkSubmission(d, m.f.submissionId);
  return { ...m, d, heard };
}
// What the owner's website does, then what the trigger sees
async function decide(w: Awaited<ReturnType<typeof waiting>>, set: Record<string, unknown>) {
  const ref = db.collection("submissions").doc(w.f.submissionId);
  const before = (await ref.get()).data();
  await ref.update(set);
  await onSubmissionChanged(w.d, w.f.submissionId, before, (await ref.get()).data());
}
const listingOf = async (id: string) => (await db.collection("listings").doc(id).get()).data()!;
const packScene = async (path: string) => {
  const bytes = (await bucket.file(path).download())[0];
  return JSON.parse(Buffer.from(unzipSync(bytes)["scene.json"]).toString("utf8"));
};

test("approving publishes a listing", async () => {
  const w = await waiting();
  await db.collection("config").doc("market").set({ termsVersion: 2, maxWaiting: 50, maxPerDay: 50, collections: [{ id: "cry", label: "Cry", order: 1 }] });
  await decide(w, { status: "approved", sets: ["cry"], rank: 5 });
  const s = (await sub(w.f.submissionId))!;
  assert.equal(s.status, "live");
  assert.equal(typeof s.listingId, "string");
  const l = await listingOf(s.listingId);
  const user = (await db.collection("users").doc(w.uid).get()).data()!;
  assert.deepEqual([l.status, l.revision, l.handle, l.creator, l.sets, l.rank], ["live", 1, user.handle, creatorId(w.uid), ["cry"], 5]);
  assert.deepEqual(l.stages, [0, 0.5, 1]);
  assert.equal(l.stills.length, l.stages.length);
  assert.ok(l.publishedAt instanceof Timestamp);
  assert.equal("uid" in l, false);
  assert.equal(l.pack, `market/${s.listingId}/r1.doompet`);
  assert.ok(await fileExists(l.pack));
  for (const still of l.stills) assert.ok(await fileExists(still));
  for (const h of s.cleanHashes) assert.equal((await db.collection("listingFrames").doc(h).get()).get("listingId"), s.listingId);
  assert.deepEqual(w.heard, [[w.uid, w.f.submissionId, "live"]]);
});

test("edited name and idea from the reviewer win", async () => {
  const w = await waiting();
  await decide(w, { status: "approved", name: "Fixed", idea: "Better words" });
  const l = await listingOf((await sub(w.f.submissionId))!.listingId);
  assert.deepEqual([l.name, l.idea], ["Fixed", "Better words"]);
  const published = await packScene(l.pack);
  assert.equal(published.name, "Fixed");
  assert.deepEqual(published.about, { description: "Better words" });
});

test("approving a replacement makes a new revision of the same listing", async () => {
  const first = await waiting();
  await decide(first, { status: "approved" });
  const l1 = (await sub(first.f.submissionId))!.listingId;
  const second = await waiting({ again: { uid: first.uid, replaces: l1 } });
  await decide(second, { status: "approved" });
  assert.equal((await sub(second.f.submissionId))!.listingId, l1);
  const l = await listingOf(l1);
  assert.equal(l.revision, 2);
  assert.equal(l.pack, `market/${l1}/r2.doompet`);
  assert.ok(await fileExists(`market/${l1}/r2.doompet`));
  assert.ok(await fileExists(`market/${l1}/r2/s0.webp`));
  assert.equal((await sub(first.f.submissionId))!.status, "removed");
  assert.equal((await sub(second.f.submissionId))!.status, "live");
});

test("a new revision keeps the listing's use counts", async () => {
  const first = await waiting();
  await decide(first, { status: "approved" });
  const l1 = (await sub(first.f.submissionId))!.listingId;
  const now = Date.parse("2026-11-10T12:00:00Z");
  const days = { [dayKey(now)]: 12, [dayKey(now - 8 * 86_400_000)]: 3 };
  await db.collection("listingUses").doc(l1).set({ total: 60, days });
  await rollUp({ db, now: () => now });
  const want = statsOf(60, days, dayKey(now));
  const counts = (l: Record<string, unknown>) => ({ uses: l.uses, week: l.week, lastWeek: l.lastWeek, hot: l.hot });
  assert.deepEqual(counts(await listingOf(l1)), want);
  const second = await waiting({ again: { uid: first.uid, replaces: l1 } });
  await decide(second, { status: "approved" });
  assert.equal((await listingOf(l1)).revision, 2);
  assert.deepEqual(counts(await listingOf(l1)), want);
  await rollUp({ db, now: () => now });
  assert.deepEqual(counts(await listingOf(l1)), want);
});

test("refusing notifies the creator", async () => {
  const w = await waiting();
  await decide(w, { status: "refused", reason: "copied" });
  assert.deepEqual(w.heard, [[w.uid, w.f.submissionId, "refused"]]);
  assert.equal((await db.collection("listings").where("creator", "==", creatorId(w.uid)).get()).size, 0);
});

test("only the approved transition publishes", async () => {
  const w = await waiting();
  await decide(w, { status: "approved" });
  const s = (await sub(w.f.submissionId))!;
  // Already live: an approved event for it does nothing
  await onSubmissionChanged(w.d, w.f.submissionId, { ...s, status: "waiting" }, { ...s, status: "approved" });
  assert.equal((await sub(w.f.submissionId))!.status, "live");
  assert.equal(w.heard.length, 1);
  assert.equal((await db.collection("listings").where("creator", "==", creatorId(w.uid)).get()).size, 1);
});

test("a second delivery of one approval publishes once", async () => {
  const w = await waiting();
  const ref = db.collection("submissions").doc(w.f.submissionId);
  const before = (await ref.get()).data();
  await ref.update({ status: "approved" });
  const after = (await ref.get()).data();
  // A run that meets the other's unfinished notice fails so the platform retries it
  await Promise.allSettled([onSubmissionChanged(w.d, w.f.submissionId, before, after), onSubmissionChanged(w.d, w.f.submissionId, before, after)]);
  await onSubmissionChanged(w.d, w.f.submissionId, before, after);
  const mine = await db.collection("listings").where("creator", "==", creatorId(w.uid)).get();
  assert.equal(mine.size, 1);
  assert.equal(mine.docs[0].get("revision"), 1);
  assert.equal(w.heard.filter((h) => h[2] === "live").length, 1);
});

test("a creator with no handle at publish time isn't published", async () => {
  const w = await waiting();
  await db.collection("users").doc(w.uid).update({ handle: FieldValue.delete() });
  await decide(w, { status: "approved" });
  const doc = (await sub(w.f.submissionId))!;
  assert.deepEqual([doc.status, doc.publishProblem], ["approved", "no_handle"]);
  assert.equal(w.heard.length, 0);
  // Once they have one, the same approval publishes and the problem is cleared
  await db.collection("users").doc(w.uid).update({ handle: handle() });
  await onSubmissionChanged(w.d, w.f.submissionId, { status: "waiting" }, { status: "approved" });
  const done = (await sub(w.f.submissionId))!;
  assert.deepEqual([done.status, done.publishProblem], ["live", undefined]);
});

test("an approval with no checked copy, or an unreadable one, says why and publishes nothing", async () => {
  // Approved while still checking: no files
  const early = await maker();
  const d: MarketDeps = { ...market().d };
  await submitScene(d, early.uid, early.f);
  const ref = db.collection("submissions").doc(early.f.submissionId);
  const before = (await ref.get()).data();
  await ref.update({ status: "approved" });
  await onSubmissionChanged(d, early.f.submissionId, before, (await ref.get()).data());
  assert.deepEqual([(await sub(early.f.submissionId))!.status, (await sub(early.f.submissionId))!.publishProblem], ["approved", "not_checked"]);

  // Checked, then its clean pack was damaged or deleted
  for (const damage of ["overwrite", "delete"] as const) {
    const w = await waiting();
    const files = (await sub(w.f.submissionId))!.files as string;
    if (damage === "overwrite") await bucket.file(`${files}clean.doompet`).save(Buffer.from("not a pack"));
    else await bucket.file(`${files}clean.doompet`).delete();
    await decide(w, { status: "approved" });
    const doc = (await sub(w.f.submissionId))!;
    assert.deepEqual([doc.status, doc.publishProblem], ["approved", "broken"], damage);
    assert.equal(w.heard.length, 0);
    assert.equal((await db.collection("listings").where("creator", "==", creatorId(w.uid)).get()).size, 0);
  }
});

test("clean and published packs carry only the schema's keys", async () => {
  const sc = {
    ...scene,
    clips: { ...scene.clips, calm: { ...scene.clips.calm, extra: "x" } },
    stages: scene.stages.map((s) => ({ ...s, extra: "x" })),
    box: { size: 1.5, extra: "x" },
    throw: { thrown: { clip: "hurt", size: 0.5, to: { x: 0.5, y: 0.5, extra: "x" }, ms: 500, extra: "x" }, extra: "x" },
  } as unknown as SceneFile;
  const w = await waiting({ pack: await pack({}, freshShades(), sc) });
  const keys = (o: unknown): string[] => (typeof o === "object" && o !== null ? Object.entries(o).flatMap(([k, v]) => [k, ...keys(v)]) : []);
  const clean = await packScene(`${(await sub(w.f.submissionId))!.files}clean.doompet`);
  assert.equal(keys(clean).includes("extra"), false);
  assert.deepEqual(clean.clips, scene.clips);
  assert.deepEqual(clean.stages, scene.stages);
  assert.deepEqual(clean.box, { size: 1.5 });
  assert.deepEqual(clean.throw, { thrown: { clip: "hurt", size: 0.5, to: { x: 0.5, y: 0.5 }, ms: 500 } });
  await decide(w, { status: "approved" });
  const published = await packScene((await listingOf((await sub(w.f.submissionId))!.listingId)).pack);
  assert.equal(keys(published).includes("extra"), false);
  assert.deepEqual(published.clips, scene.clips);
  assert.deepEqual(published.stages, scene.stages);
  assert.deepEqual(published.throw, clean.throw);
});

test("removing a listing marks its submission and notifies", async () => {
  const w = await waiting();
  await decide(w, { status: "approved" });
  const listingId = (await sub(w.f.submissionId))!.listingId;
  await db.collection("listings").doc(listingId).update({ status: "removed" });
  await onListingChanged(w.d, listingId, { status: "live" }, { status: "removed" });
  assert.equal((await sub(w.f.submissionId))!.status, "removed");
  assert.deepEqual(w.heard.at(-1), [w.uid, w.f.submissionId, "removed"]);
  assert.ok((await listingOf(listingId)).goneAt instanceof Timestamp);
  // A listing deleted meanwhile isn't brought back
  const ghost = randomUUID();
  await onListingChanged(w.d, ghost, { status: "live" }, { status: "removed" });
  assert.equal((await db.collection("listings").doc(ghost).get()).exists, false);
});

test("a removed listing's files go at once, and again on a redelivery", async () => {
  const w = await waiting();
  await decide(w, { status: "approved" });
  const listingId = (await sub(w.f.submissionId))!.listingId;
  assert.ok((await bucket.getFiles({ prefix: `market/${listingId}/` }))[0].length > 0);
  await db.collection("listings").doc(listingId).update({ status: "removed" });
  await onListingChanged(w.d, listingId, { status: "live" }, { status: "removed" });
  assert.equal((await bucket.getFiles({ prefix: `market/${listingId}/` }))[0].length, 0);
  // the checked copy stays for review
  assert.ok((await filesUnder(w.uid, w.f.submissionId)).length > 0);
  await onListingChanged(w.d, listingId, { status: "live" }, { status: "removed" });
  assert.equal((await bucket.getFiles({ prefix: `market/${listingId}/` }))[0].length, 0);
});

test("a withdrawn listing's files go at once", async () => {
  const w = await waiting();
  await decide(w, { status: "approved" });
  const listingId = (await sub(w.f.submissionId))!.listingId;
  assert.ok((await bucket.getFiles({ prefix: `market/${listingId}/` }))[0].length > 0);
  await withdrawListing(w.d, w.uid, { listingId });
  assert.equal((await bucket.getFiles({ prefix: `market/${listingId}/` }))[0].length, 0);
  await withdrawListing(w.d, w.uid, { listingId });
});

test("a rank that isn't a whole number, or sets that aren't offered, aren't published", async () => {
  const w = await waiting();
  await db.collection("config").doc("market").set({ termsVersion: 2, maxWaiting: 50, maxPerDay: 50, collections: [{ id: "cry", label: "Cry", order: 1 }] });
  await decide(w, { status: "approved", rank: 1.5 });
  let doc = (await sub(w.f.submissionId))!;
  assert.deepEqual([doc.status, doc.publishProblem], ["approved", "rank"]);
  await decide(w, { rank: 2, sets: ["nope"] });
  doc = (await sub(w.f.submissionId))!;
  assert.deepEqual([doc.status, doc.publishProblem], ["approved", "sets"]);
  await decide(w, { sets: ["cry"] });
  doc = (await sub(w.f.submissionId))!;
  assert.deepEqual([doc.status, doc.publishProblem], ["live", undefined]);
  const l = await listingOf(doc.listingId);
  assert.deepEqual([l.rank, l.sets], [2, ["cry"]]);
  const many = await waiting();
  await db.collection("config").doc("market").set({ termsVersion: 2, maxWaiting: 50, maxPerDay: 50, collections: [{ id: "cry", label: "Cry", order: 1 }] });
  await decide(many, { status: "approved", sets: Array.from({ length: 21 }, () => "cry") });
  assert.equal((await sub(many.f.submissionId))!.publishProblem, "sets");
});

test("the creator can withdraw, nobody else can", async () => {
  const w = await waiting();
  await decide(w, { status: "approved" });
  const listingId = (await sub(w.f.submissionId))!.listingId;
  assert.equal(await code(withdrawListing(w.d, await newUser(0), { listingId })), "permission-denied");
  assert.equal(await code(withdrawListing(w.d, w.uid, { listingId: randomUUID() })), "not-found");
  assert.equal((await listingOf(listingId)).status, "live");
  assert.deepEqual(await withdrawListing(w.d, w.uid, { listingId }), { withdrawn: true });
  assert.equal((await listingOf(listingId)).status, "withdrawn");
  assert.equal((await sub(w.f.submissionId))!.status, "withdrawn");
  assert.equal((await listingOf(listingId)).goneAt.toMillis(), 1_000_000);
});

test("an upload with no recorded md5 is refused, and a row without one is broken", async () => {
  const m = await maker();
  const noMd5 = new Proxy(bucket, {
    get(t, prop) {
      if (prop === "file") return () => ({ getMetadata: () => Promise.resolve([{}]) });
      return Reflect.get(t, prop);
    },
  });
  assert.equal(await code(submitScene({ ...deps(), bucket: noMd5 as typeof bucket }, m.uid, m.f)), "failed-precondition");
  assert.equal(await sub(m.f.submissionId), undefined);
  await db.collection("submissions").doc(m.f.submissionId).set({ uid: m.uid, status: "checking", name: "x", idea: "", at: Timestamp.fromMillis(1) });
  await checkSubmission(deps(), m.f.submissionId);
  const doc = (await sub(m.f.submissionId))!;
  assert.deepEqual([doc.status, doc.reason], ["refused", "broken"]);
});

test("a reviewer's name or idea that is out of bounds isn't published", async () => {
  for (const [edit, problem] of [[{ name: "x".repeat(41) }, "name"], [{ name: " padded " }, "name"], [{ name: "" }, "name"], [{ idea: "y".repeat(501) }, "idea"]] as const) {
    const w = await waiting();
    await decide(w, { status: "approved", ...edit });
    const doc = (await sub(w.f.submissionId))!;
    assert.deepEqual([doc.status, doc.publishProblem, doc.listingId], ["approved", problem, undefined]);
    assert.equal(w.heard.length, 0);
  }
});

// A scene approved with its ids already reserved (a run that stopped after reserving)
async function reserved(w: Awaited<ReturnType<typeof waiting>>, listingId: string, revision: number) {
  const ref = db.collection("submissions").doc(w.f.submissionId);
  const before = (await ref.get()).data();
  await ref.update({ status: "approved", listingId, revision });
  return { before, after: (await ref.get()).data() };
}
async function publishedListing() {
  const first = await waiting();
  await decide(first, { status: "approved" });
  return { first, l1: (await sub(first.f.submissionId))!.listingId as string };
}

test("a replacement approved after the listing was withdrawn or removed doesn't bring it back", async () => {
  for (const status of ["withdrawn", "removed"]) {
    const { first, l1 } = await publishedListing();
    const second = await waiting({ again: { uid: first.uid, replaces: l1 } });
    const { before, after } = await reserved(second, l1, 2);
    await db.collection("listings").doc(l1).update({ status });
    await onSubmissionChanged(second.d, second.f.submissionId, before, after);
    assert.equal((await listingOf(l1)).status, status);
    const doc = (await sub(second.f.submissionId))!;
    assert.deepEqual([doc.status, doc.reason], ["refused", "other"]);
    assert.equal(await fileExists(`market/${l1}/r2.doompet`), false);
    assert.deepEqual(second.heard, [[second.uid, second.f.submissionId, "refused"]]);
  }
});

test("a replacement whose target went away before it reserved is refused", async () => {
  const { first, l1 } = await publishedListing();
  const second = await waiting({ again: { uid: first.uid, replaces: l1 } });
  await db.collection("listings").doc(l1).update({ status: "withdrawn" });
  await decide(second, { status: "approved" });
  assert.equal((await sub(second.f.submissionId))!.status, "refused");
  assert.equal((await listingOf(l1)).status, "withdrawn");
  assert.equal(second.heard.length, 1);
});

test("two replacements approved together get their own revisions and the newer one wins", async () => {
  const { first, l1 } = await publishedListing();
  const a = await waiting({ again: { uid: first.uid, replaces: l1 } });
  const b = await waiting({ again: { uid: first.uid, replaces: l1 } });
  await Promise.all([decide(a, { status: "approved" }), decide(b, { status: "approved" })]);
  const docs = [(await sub(a.f.submissionId))!, (await sub(b.f.submissionId))!];
  const revisions = docs.map((d) => d.revision);
  assert.equal(new Set(revisions).size, 2);
  const top = Math.max(...revisions);
  const l = await listingOf(l1);
  assert.equal(l.revision, top);
  assert.equal(l.pack, `market/${l1}/r${top}.doompet`);
  assert.equal(docs.filter((d) => d.status === "live").length, 1);
  assert.equal(docs.find((d) => d.revision === top)!.status, "live");
  assert.notEqual(docs.find((d) => d.revision !== top)!.status, "live");
});

test("a replacement that lost to a newer revision is refused and its files go", async () => {
  const { first, l1 } = await publishedListing();
  const second = await waiting({ again: { uid: first.uid, replaces: l1 } });
  const { before, after } = await reserved(second, l1, 2);
  await db.collection("listings").doc(l1).update({ revision: 5 });
  await onSubmissionChanged(second.d, second.f.submissionId, before, after);
  const doc = (await sub(second.f.submissionId))!;
  assert.deepEqual([doc.status, doc.reason, doc.note], ["refused", "other", "A newer version of this scene was published."]);
  assert.equal((await listingOf(l1)).revision, 5);
  assert.equal(await fileExists(`market/${l1}/r2.doompet`), false);
  assert.equal(await fileExists(`market/${l1}/r2/s0.webp`), false);
});

test("a notice that failed is sent again on redelivery, once", async () => {
  const w = await waiting();
  let calls = 0;
  const flaky: MarketDeps = { ...w.d, notifyMarket: async (uid, id, status) => { if (++calls === 1) throw new Error("push down"); w.heard.push([uid, id, status]); } };
  const ref = db.collection("submissions").doc(w.f.submissionId);
  const before = (await ref.get()).data();
  await ref.update({ status: "approved" });
  const after = (await ref.get()).data();
  await assert.rejects(onSubmissionChanged(flaky, w.f.submissionId, before, after), /push down/);
  const mid = (await sub(w.f.submissionId))!;
  assert.deepEqual([mid.status, mid.notifiedAt], ["live", undefined]);
  await onSubmissionChanged(flaky, w.f.submissionId, before, after);
  await onSubmissionChanged(flaky, w.f.submissionId, before, after);
  assert.deepEqual(w.heard, [[w.uid, w.f.submissionId, "live"]]);
  assert.ok((await sub(w.f.submissionId))!.notifiedAt instanceof Timestamp);
});

test("a published frame keeps its first owner until that listing is gone", async () => {
  const shared = freshShades();
  const a = await waiting({ pack: await pack({}, shared) });
  await decide(a, { status: "approved" });
  const la = (await sub(a.f.submissionId))!;
  const h = la.cleanHashes[0];
  // B shares one picture with A's live listing (under the copy threshold)
  const bShades = [...freshShades().slice(0, 4), shared[0]];
  const b = await waiting({ pack: await pack({}, bShades) });
  const bHashes = (await sub(b.f.submissionId))!.cleanHashes as string[];
  assert.equal(bHashes.length, 5);
  // Make the shared picture the same hash on both: B's clean hash for it equals A's
  await db.collection("submissions").doc(b.f.submissionId).update({ cleanHashes: [...bHashes.slice(0, 4), h] });
  await decide(b, { status: "approved" });
  assert.equal((await db.collection("listingFrames").doc(h).get()).get("listingId"), la.listingId);
  assert.equal((await db.collection("listingFrames").doc(h).get()).get("creator"), creatorId(a.uid));
  const bListing = (await sub(b.f.submissionId))!.listingId;
  for (const own of bHashes.slice(0, 4)) {
    const f = (await db.collection("listingFrames").doc(own).get()).data();
    assert.deepEqual([f?.listingId, f?.creator], [bListing, creatorId(b.uid)]);
  }
  // Once A's listing is removed, a later publish by B takes the picture over
  await db.collection("listings").doc(la.listingId).update({ status: "removed" });
  const c = await waiting({ pack: await pack({}, freshShades()) });
  await db.collection("submissions").doc(c.f.submissionId).update({ uid: b.uid });
  const cHashes = (await sub(c.f.submissionId))!.cleanHashes as string[];
  await db.collection("submissions").doc(c.f.submissionId).update({ cleanHashes: [h, ...cHashes.slice(1)] });
  await decide({ ...c, uid: b.uid }, { status: "approved" });
  const cListing = (await sub(c.f.submissionId))!.listingId;
  assert.equal((await db.collection("listingFrames").doc(h).get()).get("listingId"), cListing);
});

const examples = join(__dirname, "../../../../docs/scene-format/examples/valid");

test("cleanScene leaves every valid example as it was, apart from name and about", () => {
  for (const file of readdirSync(examples)) {
    const raw = JSON.parse(readFileSync(join(examples, file), "utf8"));
    const idea = raw.about?.description ?? "";
    const out = cleanScene(raw, raw.name, idea);
    assert.deepEqual(sceneProblems(out), [], file);
    if (file === "extra-fields.json") {
      const known = ["format", "name", "frames", "weights", "clips", "stages", "box", "throw", "about"];
      assert.ok(Object.keys(out).every((k) => known.includes(k)), file);
      continue;
    }
    const { about, ...want } = raw;
    const { about: gotAbout, ...got } = out as unknown as Record<string, unknown>;
    assert.deepEqual(got, want, file);
    assert.deepEqual(gotAbout, idea ? { description: idea } : undefined, file);
  }
});

test("cleanScene drops unknown keys inside a thrower and a stage", () => {
  const raw = JSON.parse(readFileSync(join(examples, "throw.json"), "utf8"));
  const dirty = JSON.parse(JSON.stringify(raw));
  if (dirty.throw.thrower) dirty.throw.thrower.extra = "x";
  dirty.throw.after && (dirty.throw.after.extra = "x");
  for (const st of dirty.stages) st.extra = "x";
  const out = cleanScene(dirty, raw.name, "");
  assert.equal(JSON.stringify(out).includes("extra"), false);
  const { about: _a, ...want } = raw;
  assert.deepEqual(out, want);
});

test("a held notice fails the run until the lease ends, then one notice goes out", async () => {
  const w = await waiting();
  const ref = db.collection("submissions").doc(w.f.submissionId);
  const before = (await ref.get()).data();
  await ref.update({ status: "refused", reason: "other", noticeAt: Timestamp.fromMillis(1_000_000) });
  const after = (await ref.get()).data();
  await assert.rejects(onSubmissionChanged(w.d, w.f.submissionId, before, after), /already being sent/);
  assert.equal(w.heard.length, 0);
  const later: MarketDeps = { ...w.d, now: () => 1_000_000 + 6 * 60_000 };
  await onSubmissionChanged(later, w.f.submissionId, before, after);
  await onSubmissionChanged(later, w.f.submissionId, before, after);
  assert.deepEqual(w.heard, [[w.uid, w.f.submissionId, "refused"]]);
});

test("a refusal leaves files the live listing serves", async () => {
  const { first, l1 } = await publishedListing();
  const second = await waiting({ again: { uid: first.uid, replaces: l1 } });
  // Forced: the reserved revision is the one the listing serves, and the listing is no longer live
  const { before, after } = await reserved(second, l1, 1);
  await db.collection("listings").doc(l1).update({ status: "withdrawn" });
  await onSubmissionChanged(second.d, second.f.submissionId, before, after);
  assert.equal((await sub(second.f.submissionId))!.status, "refused");
  assert.ok(await fileExists(`market/${l1}/r1.doompet`));
  assert.ok(await fileExists(`market/${l1}/r1/s0.webp`));
});

test("fixing the name of an approved scene publishes it", async () => {
  const w = await waiting();
  await decide(w, { status: "approved", name: "x".repeat(41) });
  assert.equal((await sub(w.f.submissionId))!.publishProblem, "name");
  await decide(w, { name: "Ten chars!" });
  const doc = (await sub(w.f.submissionId))!;
  assert.deepEqual([doc.status, doc.publishProblem], ["live", undefined]);
  assert.equal((await listingOf(doc.listingId)).name, "Ten chars!");
});

const save = (path: string, body = "x") => bucket.file(path).save(Buffer.from(body), { resumable: false });
const DAY = 24 * 3600_000;
const CLEAN_NOW = Date.now();
const ago = (days: number) => Timestamp.fromMillis(CLEAN_NOW - days * DAY);
const cleanDeps = (): MarketDeps => ({ ...deps(), now: () => CLEAN_NOW });

const liveListing = async (status = "live") => {
  const id = randomUUID();
  await db.collection("listings").doc(id).set({ status, creator: "c", revision: 1 });
  return id;
};

test("a signed-in user's report counts once per listing, and different users add up", async () => {
  const id = await liveListing();
  const d = { db, now: () => CLEAN_NOW };
  assert.deepEqual(await reportListing(d, { listingId: id, reason: "violent" }, "u-a"), { reported: true });
  assert.deepEqual(await reportListing(d, { listingId: id, reason: "copied" }, "u-a"), { reported: true });
  let r = (await db.collection("marketReports").doc(id).get()).data()!;
  assert.equal(r.count, 1);
  assert.deepEqual(r.reasons, { violent: 1 });
  assert.equal((r.lastAt as Timestamp).toMillis(), CLEAN_NOW);
  await reportListing(d, { listingId: id, reason: "violent" }, "u-b");
  r = (await db.collection("marketReports").doc(id).get()).data()!;
  assert.equal(r.count, 2);
  assert.deepEqual(r.reasons, { violent: 2 });
  assert.equal((await db.collection("marketReports").doc(id).collection("by").get()).size, 2);
});

test("a signed-out report is tallied apart", async () => {
  const id = await liveListing();
  const d = { db, now: () => CLEAN_NOW };
  await reportListing(d, { listingId: id, reason: "hate" });
  await reportListing(d, { listingId: id, reason: "hate" });
  const r = (await db.collection("marketReports").doc(id).get()).data()!;
  assert.deepEqual([r.anonCount, r.anonReasons, r.count, r.reasons], [2, { hate: 2 }, undefined, undefined]);
  assert.equal((await db.collection("marketReports").doc(id).collection("by").get()).size, 0);
});

test("signed-out reports stop at the cap and never move lastAt, so a loop can't keep a report alive", async () => {
  const id = await liveListing();
  let now = CLEAN_NOW;
  const d = { db, now: () => now };
  for (let i = 0; i < MAX_ANON_REPORTS + 5; i++) {
    await reportListing(d, { listingId: id, reason: "other" });
    now += 1000;
  }
  let r = (await db.collection("marketReports").doc(id).get()).data()!;
  assert.equal(r.anonCount, MAX_ANON_REPORTS);
  assert.equal((r.lastAt as Timestamp).toMillis(), CLEAN_NOW);
  // A signed-in report still counts and moves it
  await reportListing(d, { listingId: id, reason: "other" }, "u-real");
  r = (await db.collection("marketReports").doc(id).get()).data()!;
  assert.equal(r.count, 1);
  assert.equal((r.lastAt as Timestamp).toMillis(), now);
});

test("a report needs a live listing and a good reason", async () => {
  const d = { db, now: () => CLEAN_NOW };
  const id = await liveListing();
  for (const missing of [randomUUID(), await liveListing("removed"), await liveListing("withdrawn")]) {
    assert.equal(await code(reportListing(d, { listingId: missing, reason: "other" }, "u-a")), "not-found");
    assert.equal(await code(reportListing(d, { listingId: missing, reason: "other" })), "not-found");
    assert.equal((await db.collection("marketReports").doc(missing).get()).exists, false);
  }
  for (const bad of [{ listingId: id, reason: "rude" }, { listingId: id }, { listingId: "", reason: "other" }, { listingId: "a/b", reason: "other" }, { listingId: "..", reason: "other" }, { listingId: "__x__", reason: "other" }, { listingId: `L-${randomUUID()}`, reason: "other" }, { listingId: randomUUID().toUpperCase(), reason: "other" }, { listingId: 5, reason: "other" }, null]) {
    assert.equal(await code(reportListing(d, bad)), "invalid-argument", JSON.stringify(bad));
  }
});

test("clean-up and account deletion take a report's per-user marks too", async () => {
  const id = await liveListing();
  const d = { db, now: () => CLEAN_NOW };
  await reportListing(d, { listingId: id, reason: "other" }, "u-gone");
  await reportListing(d, { listingId: id, reason: "other" }, "u-stays");
  await deleteMarketAccount({ db, bucket }, "u-gone");
  const by = await db.collection("marketReports").doc(id).collection("by").get();
  assert.deepEqual(by.docs.map((x) => x.id), ["u-stays"]);
  assert.equal((await db.collection("marketReports").doc(id).get()).get("count"), 2);
  await db.collection("marketReports").doc(id).update({ lastAt: ago(31) });
  await cleanUpMarket(cleanDeps());
  assert.equal((await db.collection("marketReports").doc(id).get()).exists, false);
  assert.equal((await db.collection("marketReports").doc(id).collection("by").get()).size, 0);
});

test("clean-up keeps live listings and removes what is 30 days gone", async () => {
  const uid = await newUser(0);
  const old = randomUUID(), fresh = randomUUID();
  for (const [id, days] of [[old, 31], [fresh, 29]] as const) {
    await save(`submissions/${uid}/${id}.doompet`);
    await save(`submissions/${uid}/${id}/run1/clean.doompet`);
    // A check that crashed left a second run folder
    await save(`submissions/${uid}/${id}/run2/s0.webp`);
    await db.collection("submissions").doc(id).set({ uid, status: "refused", at: ago(days), files: `submissions/${uid}/${id}/run1/` });
  }
  const gone = randomUUID(), withdrawn = randomUUID(), live = randomUUID(), soon = randomUUID();
  for (const [id, status, goneAt] of [[gone, "removed", 31], [withdrawn, "withdrawn", 40], [live, "live", undefined], [soon, "removed", 5]] as const) {
    await db.collection("listings").doc(id).set({ status, creator: "c", revision: 1, ...(goneAt ? { goneAt: ago(goneAt) } : {}), publishedAt: ago(100) });
    await save(`market/${id}/r1.doompet`);
    await save(`market/${id}/r1/s0.webp`);
    await db.collection("listingFrames").doc(`f-${id}`).set({ listingId: id, creator: "c" });
    await db.collection("marketReports").doc(id).set({ count: 1, reasons: { other: 1 }, lastAt: ago(1) });
    await db.collection("listingRevisions").doc(id).set({ last: 1 });
    await db.collection("listingUses").doc(id).set({ total: 3, days: { "2026-11-10": 3 }, lastAt: ago(1), rolled: ago(1) });
  }
  await cleanUpMarket(cleanDeps());
  for (const id of [old]) {
    assert.equal((await db.collection("submissions").doc(id).get()).exists, false);
    assert.equal((await bucket.getFiles({ prefix: `submissions/${uid}/${id}` }))[0].length, 0);
  }
  assert.equal((await db.collection("submissions").doc(fresh).get()).exists, true);
  assert.equal((await bucket.getFiles({ prefix: `submissions/${uid}/${fresh}` }))[0].length, 3);
  for (const id of [gone, withdrawn]) {
    const l = (await db.collection("listings").doc(id).get()).data()!;
    assert.ok(l.cleanedAt instanceof Timestamp);
    assert.equal(l.goneAt, undefined);
    assert.equal((await bucket.getFiles({ prefix: `market/${id}/` }))[0].length, 0);
    assert.equal((await db.collection("listingFrames").doc(`f-${id}`).get()).exists, false);
    assert.equal((await db.collection("marketReports").doc(id).get()).exists, false);
    assert.equal((await db.collection("listingRevisions").doc(id).get()).exists, false);
    assert.equal((await db.collection("listingUses").doc(id).get()).exists, false);
  }
  for (const id of [live, soon]) {
    assert.equal(await fileExists(`market/${id}/r1.doompet`), true);
    assert.equal((await db.collection("listingFrames").doc(`f-${id}`).get()).exists, true);
    assert.equal((await db.collection("marketReports").doc(id).get()).exists, true);
    assert.equal((await db.collection("listingRevisions").doc(id).get()).exists, true);
    assert.equal((await db.collection("listingUses").doc(id).get()).exists, true);
  }
});

test("a cleaned listing isn't touched again, and one that fails doesn't stop the others", async () => {
  const bad = randomUUID(), good = randomUUID();
  for (const id of [bad, good]) {
    await db.collection("listings").doc(id).set({ status: "removed", creator: "c", revision: 1, goneAt: ago(31) });
    await save(`market/${id}/r1.doompet`);
  }
  const flaky = new Proxy(bucket, {
    get(target, name) {
      if (name === "deleteFiles") return async (q: { prefix: string }) => { if (q.prefix.includes(bad)) throw new Error("blip"); return target.deleteFiles(q); };
      const v = Reflect.get(target, name);
      return typeof v === "function" ? v.bind(target) : v;
    },
  });
  await cleanUpMarket({ ...cleanDeps(), bucket: flaky });
  assert.equal(await fileExists(`market/${good}/r1.doompet`), false);
  assert.equal(await fileExists(`market/${bad}/r1.doompet`), true);
  const done = (await db.collection("listings").doc(good).get()).data()!;
  assert.ok(done.cleanedAt instanceof Timestamp);
  assert.equal(done.goneAt, undefined);
  assert.equal((await db.collection("listings").doc(bad).get()).get("cleanedAt"), undefined);
  // The next run finishes the one that failed and leaves the cleaned one alone
  const stamp = done.cleanedAt.toMillis();
  await cleanUpMarket({ ...cleanDeps(), now: () => CLEAN_NOW + 5000 });
  assert.equal(await fileExists(`market/${bad}/r1.doompet`), false);
  assert.equal((await db.collection("listings").doc(good).get()).get("cleanedAt").toMillis(), stamp);
});

test("clean-up keeps the files of a submission still on its way", async () => {
  const uid = await newUser(0);
  const gone = randomUUID(), repl = randomUUID(), done = randomUUID();
  await db.collection("listings").doc(gone).set({ status: "removed", creator: "c", revision: 1, goneAt: ago(31) });
  await db.collection("submissions").doc(repl).set({ uid, status: "approved", listingId: gone, publishProblem: "name", at: ago(2) });
  await db.collection("submissions").doc(done).set({ uid, status: "removed", listingId: gone, at: ago(50) });
  for (const id of [repl, done]) {
    await save(`submissions/${uid}/${id}.doompet`);
    await save(`submissions/${uid}/${id}/run/clean.doompet`);
  }
  await cleanUpMarket(cleanDeps());
  assert.equal(await fileExists(`submissions/${uid}/${repl}.doompet`), true);
  assert.equal(await fileExists(`submissions/${uid}/${repl}/run/clean.doompet`), true);
  assert.equal(await fileExists(`submissions/${uid}/${done}.doompet`), false);
  assert.equal(await fileExists(`submissions/${uid}/${done}/run/clean.doompet`), false);
});

test("an approval that lands after the account was deleted makes no listing and no notice", async () => {
  const w = await waiting();
  await db.collection("deletedAccounts").doc(w.uid).set({ at: Timestamp.fromMillis(1) });
  await decide(w, { status: "approved" });
  const doc = (await sub(w.f.submissionId))!;
  assert.equal(doc.status, "approved");
  assert.equal(typeof doc.listingId, "string");
  assert.equal((await db.collection("listings").doc(doc.listingId).get()).exists, false);
  assert.equal(w.heard.length, 0);
});

test("an upload with no submission is deleted after a day, one with a submission is kept", async () => {
  const uid = await newUser(0);
  const orphan = randomUUID(), kept = randomUUID();
  for (const id of [orphan, kept]) await save(`submissions/${uid}/${id}.doompet`);
  await db.collection("submissions").doc(kept).set({ uid, status: "waiting", at: ago(0) });
  const later = { ...cleanDeps(), now: () => Date.now() + 2 * DAY };
  await cleanUpMarket({ ...cleanDeps(), now: () => Date.now() });
  assert.equal(await fileExists(`submissions/${uid}/${orphan}.doompet`), true);
  await cleanUpMarket(later);
  assert.equal(await fileExists(`submissions/${uid}/${orphan}.doompet`), false);
  assert.equal(await fileExists(`submissions/${uid}/${kept}.doompet`), true);
});

test("old reports go 30 days after the last one", async () => {
  const old = randomUUID(), recent = randomUUID();
  await db.collection("marketReports").doc(old).set({ count: 1, reasons: { other: 1 }, lastAt: ago(31) });
  await db.collection("marketReports").doc(recent).set({ count: 1, reasons: { other: 1 }, lastAt: ago(29) });
  await cleanUpMarket(cleanDeps());
  assert.equal((await db.collection("marketReports").doc(old).get()).exists, false);
  assert.equal((await db.collection("marketReports").doc(recent).get()).exists, true);
});

test("a live listing loses revision files over 30 days old, never the current revision's", async () => {
  const id = randomUUID();
  await db.collection("listings").doc(id).set({ status: "live", creator: "c", revision: 3 });
  const names = [1, 2, 3].flatMap((n) => [`market/${id}/r${n}.doompet`, `market/${id}/r${n}/s0.webp`]);
  for (const n of names) await save(n);
  // Files are as old as the clock says: the clean-up runs 31 days later
  const later = { ...cleanDeps(), now: () => Date.now() + 31 * DAY };
  await cleanUpMarket(later);
  assert.deepEqual(await Promise.all(names.map(fileExists)), [false, false, false, false, true, true]);
  // A file from a reservation that never published anything
  const orphan = randomUUID();
  await save(`market/${orphan}/r1.doompet`);
  await cleanUpMarket({ ...cleanDeps(), now: () => Date.now() });
  assert.equal(await fileExists(`market/${orphan}/r1.doompet`), true);
  await cleanUpMarket(later);
  assert.equal(await fileExists(`market/${orphan}/r1.doompet`), false);
});
