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

const start = { creditsPerSheetFrame: 0.1, creditsPerFrame: 0.2, creditsPerRedoFrame: 0.2, freeFixFrames: 3, frameStops: [10, 20, 30], defaultFrames: 20,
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
