import assert from "node:assert/strict";
import { beforeEach, test } from "node:test";
import { AdminDeps, runAdmin } from "../../admin";
import { bucket, db } from "./fakes";

const deps: AdminDeps = { db, bucket, now: () => 1_800_000_000_000 };
const boss = { uid: "boss", token: { admin: true } };
const run = (data: Record<string, unknown>) => runAdmin(deps, boss, data) as Promise<any>;
const good = { termsVersion: 1, maxWaiting: 3, maxPerDay: 10, collections: [{ id: "animals", label: "Animals", order: 1 }] };

beforeEach(async () => {
  for (const c of ["config", "adminLog"]) {
    const snap = await db.collection(c).get();
    await Promise.all(snap.docs.map((d) => d.ref.delete()));
  }
});

test("saving market settings keeps a field the site doesn't know", async () => {
  await db.doc("config/market").set({ ...good, future: 7 });
  const { seen } = await run({ op: "getMarketConfig" });
  await run({ op: "setMarketConfig", seen, config: { ...good, maxPerDay: 5 } });
  assert.deepEqual((await db.doc("config/market").get()).data(), { ...good, maxPerDay: 5, future: 7 });
  const log = (await db.collection("adminLog").get()).docs[0].data();
  assert.equal(log.op, "setMarketConfig");
  assert.equal(log.before.maxPerDay, 10);
  assert.equal(log.after.maxPerDay, 5);
});

test("a save from a stale read is refused", async () => {
  await db.doc("config/market").set(good);
  const { seen } = await run({ op: "getMarketConfig" });
  await db.doc("config/market").update({ maxPerDay: 9 });
  await assert.rejects(run({ op: "setMarketConfig", seen, config: good }), { code: "aborted", message: "Changed somewhere else. Reload and try again." });
  assert.equal((await db.doc("config/market").get()).get("maxPerDay"), 9);
});

test("the first save creates the document", async () => {
  const first = await run({ op: "getMarketConfig" });
  assert.equal(first.seen, null);
  assert.equal(first.config.maxWaiting, 3);
  const { seen } = await run({ op: "setMarketConfig", seen: null, config: good });
  assert.equal(typeof seen, "string");
  assert.deepEqual((await db.doc("config/market").get()).data(), good);
  await assert.rejects(run({ op: "setMarketConfig", seen: null, config: good }), { code: "aborted" });
});

test("saving twice in a row from one tab works with the returned time", async () => {
  await db.doc("config/market").set(good);
  const first = await run({ op: "getMarketConfig" });
  const a = await run({ op: "setMarketConfig", seen: first.seen, config: { ...good, maxPerDay: 4 } });
  const b = await run({ op: "setMarketConfig", seen: a.seen, config: { ...good, maxPerDay: 6 } });
  assert.notEqual(a.seen, first.seen);
  assert.notEqual(b.seen, a.seen);
  assert.equal((await run({ op: "getMarketConfig" })).seen, b.seen);
  assert.equal((await db.doc("config/market").get()).get("maxPerDay"), 6);
  await assert.rejects(run({ op: "setMarketConfig", seen: first.seen, config: good }), { code: "aborted" });
});

test("a document that appeared since a null read is not overwritten", async () => {
  await db.doc("config/market").set({ ...good, maxPerDay: 2 });
  await assert.rejects(run({ op: "setMarketConfig", seen: null, config: good }), { code: "aborted" });
  assert.equal((await db.doc("config/market").get()).get("maxPerDay"), 2);
});

test("a shelf sent with an extra key is stored without it", async () => {
  const config = { ...good, collections: [{ id: "animals", label: "Animals", order: 1, secret: "x" }] };
  await run({ op: "setMarketConfig", seen: null, config });
  assert.deepEqual((await db.doc("config/market").get()).get("collections"), good.collections);
});

test("settings the rules refuse are not saved", async () => {
  await assert.rejects(run({ op: "setMarketConfig", seen: null, config: { ...good, maxWaiting: 0 } }), { code: "invalid-argument" });
  assert.equal((await db.doc("config/market").get()).exists, false);
});

const start = { creditsPerSheetFrame: 0.1, creditsPerFrame: 0.2, creditsPerRedoFrame: 0.2, freeFixFrames: 3, freeSceneFrames: 10, frameStops: [10, 20, 30], defaultFrames: 20,
  packs: { credits_5: { credits: 5, offered: true }, credits_15: { credits: 15, offered: true }, credits_40: { credits: 40, offered: true } },
  waitMinutes: { "10": [2, 6], "20": [5, 15], "30": [20, 45] } };

test("checking shows the prices people would pay", async () => {
  const r = await run({ op: "checkPricing", pricing: start });
  assert.deepEqual(r, { problems: [], prices: [{ frames: 10, sheet: 1, ultra: 2 }, { frames: 20, sheet: 2, ultra: 4 }, { frames: 30, sheet: 3, ultra: 6 }] });
});

test("checking a bad price lists problems and no prices", async () => {
  const r = await run({ op: "checkPricing", pricing: { ...start, creditsPerFrame: 0 } });
  assert.equal(r.problems.length > 0, true);
  assert.deepEqual(r.prices, []);
});

test("a price saved from a stale tab is refused and the newer one stays", async () => {
  await db.doc("config/pricing").set(start);
  const { seen } = await run({ op: "getPricing" });
  await db.doc("config/pricing").update({ creditsPerFrame: 0.3 });
  await assert.rejects(run({ op: "setPricing", seen, pricing: start }), { code: "aborted" });
  assert.equal((await db.doc("config/pricing").get()).get("creditsPerFrame"), 0.3);
});

test("getPricing returns null when there is no document, and the first save creates it", async () => {
  const first = await run({ op: "getPricing" });
  assert.deepEqual(first, { pricing: null, seen: null });
  const { seen } = await run({ op: "setPricing", seen: null, pricing: start });
  assert.equal(typeof seen, "string");
  assert.deepEqual((await db.doc("config/pricing").get()).data(), start);
  assert.deepEqual((await run({ op: "getPricing" })).pricing, start);
});

test("a bad price is refused with its problem and nothing is written", async () => {
  await db.doc("config/pricing").set(start);
  const { seen } = await run({ op: "getPricing" });
  await assert.rejects(run({ op: "setPricing", seen, pricing: { ...start, creditsPerFrame: 0 } }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "setPricing", seen, pricing: { ...start, packs: { credits_5: start.packs.credits_5 } } }), { code: "invalid-argument", message: "A pack can't be deleted. Stop offering it instead." });
  assert.deepEqual((await db.doc("config/pricing").get()).data(), start);
});

test("a saved price is logged with what it was and what it became", async () => {
  await db.doc("config/pricing").set(start);
  const { seen } = await run({ op: "getPricing" });
  await run({ op: "setPricing", seen, pricing: { ...start, creditsPerFrame: 0.25 } });
  const log = (await db.collection("adminLog").get()).docs[0].data();
  assert.equal(log.op, "setPricing");
  assert.equal(log.before.creditsPerFrame, 0.2);
  assert.equal(log.after.creditsPerFrame, 0.25);
});

test("removing a wait time removes it from the document", async () => {
  await db.doc("config/pricing").set(start);
  const { seen } = await run({ op: "getPricing" });
  await run({ op: "setPricing", seen, pricing: { ...start, waitMinutes: { "10": [2, 6], "20": [5, 15] } } });
  assert.deepEqual((await db.doc("config/pricing").get()).get("waitMinutes"), { "10": [2, 6], "20": [5, 15] });
});

test("a stale tab hears it is stale, not a complaint about a pack it never saw", async () => {
  await db.doc("config/pricing").set(start);
  const { seen } = await run({ op: "getPricing" });
  const newer = { ...start.packs, credits_100: { credits: 100, offered: true } };
  await db.doc("config/pricing").update({ packs: newer });
  await assert.rejects(run({ op: "setPricing", seen, pricing: start }), { code: "aborted", message: "Changed somewhere else. Reload and try again." });
  assert.deepEqual((await db.doc("config/pricing").get()).get("packs"), newer);
});

test("stops are saved and checked in order", async () => {
  const pricing = { ...start, frameStops: [30, 10, 20] };
  const r = await run({ op: "checkPricing", pricing });
  assert.deepEqual(r.prices.map((x: { frames: number }) => x.frames), [10, 20, 30]);
  await run({ op: "setPricing", seen: null, pricing });
  assert.deepEqual((await db.doc("config/pricing").get()).get("frameStops"), [10, 20, 30]);
});

test("saving writes only the eight documented fields", async () => {
  await db.doc("config/pricing").set({ ...start, future: 7 });
  const { seen } = await run({ op: "getPricing" });
  await run({ op: "setPricing", seen, pricing: { ...start, extra: 1, creditsPerFrame: 0.3 } });
  const data = (await db.doc("config/pricing").get()).data()!;
  assert.equal(data.extra, undefined);
  assert.equal(data.future, 7);
  assert.equal(data.creditsPerFrame, 0.3);
});

test("raising the floor needs the number typed", async () => {
  await db.doc("config/app").set({ minVersion: 5, nudgeVersion: 6 });
  const { seen } = await run({ op: "getAppConfig" });
  await assert.rejects(run({ op: "setAppConfig", seen, config: { minVersion: 6, nudgeVersion: 6 } }), { code: "failed-precondition", message: "Type the version number to lock out older apps." });
  await assert.rejects(run({ op: "setAppConfig", seen, config: { minVersion: 6, nudgeVersion: 6 }, confirmMin: 7 }), { code: "failed-precondition" });
  await assert.rejects(run({ op: "setAppConfig", seen, config: { minVersion: 6, nudgeVersion: 6 }, confirmMin: "6" }), { code: "failed-precondition" });
  assert.equal((await db.doc("config/app").get()).get("minVersion"), 5);
  await run({ op: "setAppConfig", seen, config: { minVersion: 6, nudgeVersion: 6 }, confirmMin: 6 });
  assert.equal((await db.doc("config/app").get()).get("minVersion"), 6);
});

test("lowering the floor or changing only the nudge needs no typing", async () => {
  await db.doc("config/app").set({ minVersion: 5, nudgeVersion: 6 });
  let { seen } = await run({ op: "getAppConfig" });
  ({ seen } = await run({ op: "setAppConfig", seen, config: { minVersion: 5, nudgeVersion: 9 } }));
  assert.equal((await db.doc("config/app").get()).get("nudgeVersion"), 9);
  ({ seen } = await run({ op: "setAppConfig", seen, config: { minVersion: 3, nudgeVersion: 9 } }));
  assert.equal((await db.doc("config/app").get()).get("minVersion"), 3);
});

test("the first save of the app settings creates the document; a missing one reads as zero", async () => {
  const first = await run({ op: "getAppConfig" });
  assert.deepEqual(first, { config: { minVersion: 0, nudgeVersion: 0 }, seen: null });
  await run({ op: "setAppConfig", seen: null, config: { minVersion: 0, nudgeVersion: 4, repoUrl: "https://github.com/a/b" } });
  assert.deepEqual((await db.doc("config/app").get()).data(), { minVersion: 0, nudgeVersion: 4, repoUrl: "https://github.com/a/b" });
  // raising from a missing document counts as raising from 0
  await db.doc("config/app").delete();
  await assert.rejects(run({ op: "setAppConfig", seen: null, config: { minVersion: 2, nudgeVersion: 0 } }), { code: "failed-precondition" });
});

test("app settings: a stale tab is refused, bad values are refused, unknown fields stay, a cleared address is removed", async () => {
  await db.doc("config/app").set({ minVersion: 1, nudgeVersion: 2, repoUrl: "https://github.com/a/b", future: 7 });
  const { seen } = await run({ op: "getAppConfig" });
  await assert.rejects(run({ op: "setAppConfig", seen, config: { minVersion: 1, nudgeVersion: 2, repoUrl: "http://x" } }), { code: "invalid-argument" });
  await db.doc("config/app").update({ nudgeVersion: 3 });
  await assert.rejects(run({ op: "setAppConfig", seen, config: { minVersion: 1, nudgeVersion: 2 } }), { code: "aborted", message: "Changed somewhere else. Reload and try again." });
  const fresh = await run({ op: "getAppConfig" });
  assert.deepEqual(fresh.config, { minVersion: 1, nudgeVersion: 3, repoUrl: "https://github.com/a/b" });
  await run({ op: "setAppConfig", seen: fresh.seen, config: { minVersion: 1, nudgeVersion: 3 } });
  assert.deepEqual((await db.doc("config/app").get()).data(), { minVersion: 1, nudgeVersion: 3, future: 7 });
  const log = (await db.collection("adminLog").get()).docs.map((d) => d.data()).find((l) => l.op === "setAppConfig" && l.before.repoUrl === "https://github.com/a/b")!;
  assert.equal(log.after.repoUrl, null);
});

const detectors = {
  instagram: { pager: ["new_pager", "clips_viewer_view_pager"], reelBy: ["Reel by "] },
  youtube: { recycler: ["reel_recycler"] },
  snapchat: { viewer: ["opera_viewer"] },
  facebook: { viewer: ["Reels tab details"], author: ["View %s's reels"] },
};

test("saving detectors replaces an app's lists and keeps the other apps", async () => {
  await db.doc("config/detectors").set(detectors);
  const { seen } = await run({ op: "getDetectors" });
  const r = await run({ op: "setDetectors", seen, detectors: { ...detectors, instagram: { pager: ["only_one"] }, youtube: { recycler: ["reel_recycler"] } } });
  assert.ok(r.seen);
  const data = (await db.doc("config/detectors").get()).data()!;
  assert.deepEqual(data.instagram, { pager: ["only_one"] }); // whole: reelBy is gone
  assert.deepEqual(data.snapchat, detectors.snapchat);
  assert.deepEqual(data.facebook, detectors.facebook);
});

test("an app left out of the saved detectors is removed, a field the site doesn't know stays", async () => {
  await db.doc("config/detectors").set({ ...detectors, future: 7 });
  const { seen } = await run({ op: "getDetectors" });
  await run({ op: "setDetectors", seen, detectors: { youtube: { recycler: ["reel_recycler"] } } });
  const data = (await db.doc("config/detectors").get()).data()!;
  assert.deepEqual(Object.keys(data).sort(), ["future", "youtube"]);
  assert.equal(data.future, 7);
});

test("detectors: a missing document reads as {}, the first save creates it, bad ones are refused, a stale tab is told", async () => {
  const first = await run({ op: "getDetectors" });
  assert.deepEqual(first, { detectors: {}, seen: null });
  await assert.rejects(run({ op: "setDetectors", seen: null, detectors: { instagram: { pager: [] } } }), { code: "invalid-argument" });
  assert.equal((await db.doc("config/detectors").get()).exists, false);
  await run({ op: "setDetectors", seen: null, detectors: { instagram: { pager: ["p"] } } });
  assert.deepEqual((await db.doc("config/detectors").get()).data(), { instagram: { pager: ["p"] } });
  await assert.rejects(run({ op: "setDetectors", seen: null, detectors: {} }), { code: "aborted", message: "Changed somewhere else. Reload and try again." });
});

test("checkDetectors lists every problem with its box and writes nothing", async () => {
  const r = await run({ op: "checkDetectors", detectors: { instagram: { pager: [] }, facebook: { author: ["x"] } } });
  assert.deepEqual(r.problems.map((p: { field: string }) => p.field).sort(), ["facebook.author", "instagram.pager"]);
  assert.equal((await db.doc("config/detectors").get()).exists, false);
});

test("a stored floor the app ignores doesn't let the real floor rise untyped", async () => {
  await db.doc("config/app").set({ minVersion: 3000000000, nudgeVersion: 0 });
  const read = await run({ op: "getAppConfig" });
  assert.equal(read.config.minVersion, 0, "the app reads 3e9 as no floor");
  await assert.rejects(run({ op: "setAppConfig", seen: read.seen, config: { minVersion: 10, nudgeVersion: 0 } }), { code: "failed-precondition" });
  await run({ op: "setAppConfig", seen: read.seen, config: { minVersion: 10, nudgeVersion: 0 }, confirmMin: 10 });
  assert.equal((await db.doc("config/app").get()).get("minVersion"), 10);
  // a stored non-integer reads as 0 as well
  await db.doc("config/app").set({ minVersion: 5.5, nudgeVersion: 0 });
  const again = await run({ op: "getAppConfig" });
  await assert.rejects(run({ op: "setAppConfig", seen: again.seen, config: { minVersion: 1, nudgeVersion: 0 } }), { code: "failed-precondition" });
});

test("a stored address the app accepts is shown and kept, whatever the site's stricter rule says", async () => {
  await db.doc("config/app").set({ minVersion: 0, nudgeVersion: 1, repoUrl: "https://github.com//x" });
  const read = await run({ op: "getAppConfig" });
  assert.equal(read.config.repoUrl, "https://github.com//x");
  await run({ op: "setAppConfig", seen: read.seen, config: { ...read.config, nudgeVersion: 2 } });
  assert.deepEqual((await db.doc("config/app").get()).data(), { minVersion: 0, nudgeVersion: 2, repoUrl: "https://github.com//x" });
  // a different bad address is still refused
  const next = await run({ op: "getAppConfig" });
  await assert.rejects(run({ op: "setAppConfig", seen: next.seen, config: { ...next.config, repoUrl: "https://github.com//y" } }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "setAppConfig", seen: next.seen, config: { ...next.config, repoUrl: 5 } }), { code: "invalid-argument" });
  // an address the app would drop isn't shown
  await db.doc("config/app").set({ minVersion: 0, nudgeVersion: 1, repoUrl: "http://github.com/a" });
  assert.equal((await run({ op: "getAppConfig" })).config.repoUrl, undefined);
});

test("snapchat's page saves as a label list", async () => {
  await run({ op: "setDetectors", seen: null, detectors: { snapchat: { page: ["Spotlight snap, ", "a", "b", "c", "d", "e"] } } });
  assert.deepEqual((await db.doc("config/detectors").get()).get("snapchat"), { page: ["Spotlight snap, ", "a", "b", "c", "d", "e"] });
});
