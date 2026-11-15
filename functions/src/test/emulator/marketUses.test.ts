import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { HttpsError } from "firebase-functions/v2/https";
import { countUse, dayKey, rollUp, statsOf } from "../../marketUses";
import { db } from "./fakes";

const NOW = Date.parse("2026-11-10T12:00:00Z");
const deps = { db, now: () => NOW };
const today = dayKey(NOW);
const daysAgo = (n: number) => dayKey(NOW - n * 86_400_000);
const code = async (p: Promise<unknown>) => { try { await p; } catch (e) { return (e as HttpsError).code; } return "none"; };
const listing = async (status: string) => {
  const id = randomUUID();
  await db.collection("listings").doc(id).set({ status, name: "Moth", uses: 0 });
  return id;
};
const uses = (id: string) => db.collection("listingUses").doc(id);
// The roll-up walks the whole collection, so each test starts it empty
const clearUses = async () => { await db.recursiveDelete(db.collection("listingUses")); };

test("a use is counted for the day and in total", async () => {
  const id = await listing("live");
  assert.deepEqual(await countUse(deps, { listingId: id }), { counted: true });
  await countUse(deps, { listingId: id });
  const doc = (await uses(id).get()).data()!;
  assert.equal(doc.total, 2);
  assert.equal(doc.days[today], 2);
  assert.equal(doc.lastAt.toMillis(), NOW);
});

test("a bad id writes nothing", async () => {
  for (const bad of ["../x", 42, undefined]) {
    assert.equal(await code(countUse(deps, { listingId: bad })), "invalid-argument");
  }
  assert.equal(await code(countUse(deps, undefined)), "invalid-argument");
});

test("a listing that isn't live is not counted", async () => {
  const gone = [await listing("removed"), await listing("withdrawn"), randomUUID()];
  for (const id of gone) {
    assert.equal(await code(countUse(deps, { listingId: id })), "not-found");
    assert.equal((await uses(id).get()).exists, false);
  }
});

test("a roll-up puts the stats on the listing and keeps a copy", async () => {
  await clearUses();
  const a = await listing("live");
  const b = await listing("live");
  await db.collection("listings").doc(a).update({ name: "Keep me" });
  const days = { [today]: 30, [daysAgo(8)]: 3 };
  await uses(a).set({ total: 100, days });
  await uses(b).set({ total: 5, days: { [today]: 5 } });
  assert.equal(await rollUp(deps), 2);
  const want = statsOf(100, days, today);
  assert.equal(want.week, 30);
  assert.equal(want.lastWeek, 3);
  const got = (await db.collection("listings").doc(a).get()).data()!;
  assert.deepEqual({ uses: got.uses, week: got.week, lastWeek: got.lastWeek, hot: got.hot }, want);
  assert.equal(got.name, "Keep me");
  assert.equal(got.status, "live");
  assert.deepEqual((await uses(a).get()).get("rolled"), want);
});

test("a second roll-up with nothing new writes nothing", async () => {
  await clearUses();
  const a = await listing("live");
  await uses(a).set({ total: 4, days: { [today]: 4 } });
  assert.equal(await rollUp(deps), 1);
  const before = (await db.collection("listings").doc(a).get()).updateTime!.toMillis();
  assert.equal(await rollUp(deps), 0);
  assert.equal((await db.collection("listings").doc(a).get()).updateTime!.toMillis(), before);
});

test("a roll-up drops days 14 or more old", async () => {
  await clearUses();
  const a = await listing("live");
  await uses(a).set({ total: 9, days: { [today]: 2, [daysAgo(13)]: 3, [daysAgo(14)]: 4 } });
  await rollUp(deps);
  const days = (await uses(a).get()).get("days");
  assert.deepEqual(Object.keys(days).sort(), [daysAgo(13), today].sort());
});

test("a capped burst stays capped in the roll-up that drops its day", async () => {
  await clearUses();
  const a = await listing("live");
  // 5000 uses in one day counted as 100; that day is 14 days old now, so this roll-up drops it
  await uses(a).set({ total: 5010, days: { [today]: 10, [daysAgo(14)]: 5000 }, excess: { [daysAgo(14)]: 4900 } });
  await rollUp(deps);
  assert.equal((await db.collection("listings").doc(a).get()).get("uses"), 110);
  assert.equal((await uses(a).get()).get("trimmed"), 4900);
  // The next roll-up says the same, from trimmed alone
  await rollUp(deps);
  assert.equal((await db.collection("listings").doc(a).get()).get("uses"), 110);
});

test("a listing that isn't live gets nothing written, and one that isn't there loses its counts", async () => {
  await clearUses();
  const removed = await listing("removed");
  const missing = randomUUID();
  await uses(removed).set({ total: 7, days: { [today]: 7 } });
  await uses(missing).set({ total: 7, days: { [today]: 7 } });
  await rollUp(deps);
  assert.equal((await db.collection("listings").doc(removed).get()).get("uses"), 0);
  assert.equal((await uses(removed).get()).exists, true);
  assert.equal((await db.collection("listings").doc(missing).get()).exists, false);
  assert.equal((await uses(missing).get()).exists, false);
});
