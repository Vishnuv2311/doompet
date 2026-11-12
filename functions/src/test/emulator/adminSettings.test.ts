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
