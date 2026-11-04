import assert from "node:assert/strict";
import { createHash, randomUUID } from "node:crypto";
import { test } from "node:test";
import { strToU8, zipSync } from "fflate";
import { Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import sharp from "sharp";
import { checkSubmission, creatorId, joinMarket, MarketDeps, submitScene } from "../../market";
import { frameHashes, readUpload, Upload } from "../../marketPack";
import { SceneFile } from "../../sceneCheck";
import { bucket, db, fileExists, hookedDb, newUser, uploadPack } from "./fakes";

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
  // The rename fails once
  const flaky = hookedDb(async (call) => { if (call === 2) throw new Error("blip"); });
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
  const slow = hookedDb(async (call) => { if (call === 2) { reached(); await gate; } });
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
  // Calls: 1 claim, 2 rename, 3 release. A listing under the old handle appears just before the release.
  const late = randomUUID();
  const hooked = hookedDb(async (call) => {
    if (call === 3) await db.collection("listings").doc(late).set({ creator: creatorId(uid), handle: a, status: "live" });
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
  const slow = hookedDb(async (call) => { if (call === 2) { reached(); await gate; } });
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
  frames: ["f000.webp", "f001.webp", "f002.webp", "f003.webp"],
  clips: { calm: { frames: [0, 1], fps: 2 }, hurt: { frames: [2, 1], fps: 2 }, dead: { frames: [3], fps: 1 } },
  stages: [{ from: 0, idle: "calm" }, { from: 0.5, idle: "hurt" }, { from: 1, idle: "dead" }],
};
const image = (shade: number) =>
  sharp({ create: { width: 64, height: 48, channels: 4, background: { r: shade, g: 40, b: 40, alpha: 0.5 } } }).webp({ lossless: true }).toBuffer();
// Distinct pictures for each test, so copy checks never meet another test's frames
const freshShades = () => {
  const base = Math.floor(Math.random() * 200);
  return [base, base + 10, base + 20, base + 30];
};

// A pack as the phone exports it; `swap` replaces a frame's bytes (the manifest still hashes them)
async function pack(swap: Record<string, Buffer> = {}, shades = freshShades()): Promise<Uint8Array> {
  const files: Record<string, Uint8Array> = { "scene.json": strToU8(JSON.stringify(scene)) };
  for (const [i, n] of scene.frames.entries()) files[n] = swap[n] ?? (await image(shades[i]));
  const hashes = Object.fromEntries(Object.entries(files).map(([n, b]) => [n, sha(b)]));
  const manifest = { format: "doompet", schema: 2, minRenderer: 1, id: "market-test-0001", revision: 1, files: hashes };
  return zipSync({ "manifest.json": strToU8(JSON.stringify(manifest)), ...files }, { level: 1 });
}

const fields = (over: Record<string, unknown> = {}) => ({
  submissionId: randomUUID(), name: "Pigeon", idea: "A pigeon that takes it", style: "CARTOON", madeWith: "our_ai", ...over,
});
const sub = async (id: string) => (await db.collection("submissions").doc(id).get()).data();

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
  assert.deepEqual([doc.name, doc.idea, doc.style, doc.madeWith], ["Pigeon", "A pigeon that takes it", "CARTOON", "our_ai"]);
  assert.ok(doc.at instanceof Timestamp);
  assert.deepEqual(queued, [f.submissionId]);
});

test("a retry returns the same submission", async () => {
  const { uid, f } = await maker({}, { maxPerDay: 1 });
  const { d, queued } = market();
  const first = await submitScene(d, uid, f);
  const at = (await sub(f.submissionId))!.at;
  assert.deepEqual(await submitScene(d, uid, f), first);
  assert.deepEqual(queued, [f.submissionId]);
  assert.deepEqual((await sub(f.submissionId))!.at, at);
  assert.equal((await db.collection("submissions").where("uid", "==", uid).get()).size, 1);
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

test("a day-old submission doesn't count toward the day", async () => {
  const old = await maker({}, { maxPerDay: 1 });
  const d: MarketDeps = { ...deps(), now: () => 2 * 24 * 3600_000 };
  await db.collection("submissions").doc(randomUUID()).set({ uid: old.uid, status: "refused", at: Timestamp.fromMillis(24 * 3600_000 - 1) });
  assert.equal((await submitScene(d, old.uid, old.f)).status, "checking");
});

test("replacing someone else's listing is refused", async () => {
  const { uid, f } = await maker();
  const other = await newUser(0);
  const listingId = randomUUID();
  await db.collection("submissions").doc(randomUUID()).set({ uid: other, status: "live", listingId });
  assert.equal(await code(submitScene(market().d, uid, { ...f, replaces: listingId })), "permission-denied");
  assert.equal(await code(submitScene(market().d, uid, { ...f, replaces: randomUUID() })), "permission-denied");
  assert.equal(await sub(f.submissionId), undefined);

  const mine = `mine-${listingId}`;
  await db.collection("submissions").doc(randomUUID()).set({ uid, status: "live", listingId: mine });
  assert.equal((await submitScene(market().d, uid, { ...f, replaces: mine })).status, "checking");
  assert.equal((await sub(f.submissionId))!.replaces, mine);
});

test("missing upload is refused", async () => {
  const { uid, f } = await maker({ upload: false });
  assert.equal(await code(submitScene(market().d, uid, f)), "failed-precondition");
});

test("bad fields are refused", async () => {
  const { uid } = await maker({ upload: false });
  const bad: Record<string, unknown>[] = [
    { name: "" }, { name: "  " }, { name: "x".repeat(41) }, { idea: "x".repeat(501) }, { idea: 5 },
    { style: "WATERCOLOUR" }, { madeWith: "magic" }, { submissionId: "not-a-uuid" }, { jobId: 5 }, { replaces: 5 },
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
  assert.ok(await fileExists(`${base}/clean.doompet`));
  for (let n = 0; n < scene.stages.length; n++) assert.ok(await fileExists(`${base}/s${n}.webp`), `s${n}`);
  assert.equal(await fileExists(`${base}/s3.webp`), false);
  const up = readUpload(Buffer.from((await bucket.file(`${base}.doompet`).download())[0])) as Upload;
  assert.deepEqual(doc.frameHashes, frameHashes(up));
});

test("a broken pack is refused as broken", async () => {
  const m = await maker({ pack: strToU8("this is not a pack") });
  const doc = await checked(m);
  assert.equal(doc.status, "refused");
  assert.equal(doc.reason, "broken");
  assert.equal(await fileExists(`submissions/${m.uid}/${m.f.submissionId}/clean.doompet`), false);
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

test("a repost of another creator's live listing is refused as copied", async () => {
  const shades = freshShades();
  const seed = async (creator: string) => {
    const listingId = randomUUID();
    await db.collection("listings").doc(listingId).set({ status: "live", creator });
    for (const s of shades) await db.collection("listingFrames").doc(sha(await image(s))).set({ listingId, creator });
  };
  await seed("someone-else");
  const copied = await maker({ pack: await pack({}, shades) });
  const doc = await checked(copied);
  assert.equal(doc.status, "refused");
  assert.equal(doc.reason, "copied");

  // The same frames under the caller's own creator id are theirs to repost
  const own = await maker({ pack: await pack({}, shades) });
  await seed(creatorId(own.uid));
  assert.equal((await checked(own)).status, "waiting");
});

test("a check for a deleted submission writes nothing", async () => {
  const m = await maker();
  const { d } = market();
  await submitScene(d, m.uid, m.f);
  await db.collection("submissions").doc(m.f.submissionId).delete();
  await checkSubmission(d, m.f.submissionId);
  assert.equal(await sub(m.f.submissionId), undefined);
  assert.equal(await fileExists(`submissions/${m.uid}/${m.f.submissionId}/clean.doompet`), false);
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
  assert.equal(await fileExists(`submissions/${m.uid}/${m.f.submissionId}/clean.doompet`), false);
  assert.equal(await fileExists(`submissions/${m.uid}/${m.f.submissionId}/s0.webp`), false);
});

test("a check on a submission no longer checking changes nothing", async () => {
  const m = await maker();
  const done = await checked(m);
  await checkSubmission(market().d, m.f.submissionId);
  assert.deepEqual((await sub(m.f.submissionId))!.screening, done.screening);
});
