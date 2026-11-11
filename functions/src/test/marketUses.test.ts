import assert from "node:assert/strict";
import { test } from "node:test";
import { dayKey, sameStats, staleDays, statsOf } from "../marketUses";

test("dayKey is the UTC date", () => {
  assert.equal(dayKey(Date.UTC(2026, 10, 10, 23, 59)), "2026-11-10");
});
test("statsOf splits this week and last week by age in days", () => {
  const s = statsOf(500, { "2026-11-10": 4, "2026-11-04": 3, "2026-11-03": 5, "2026-10-28": 2 }, "2026-11-10");
  assert.deepEqual([s.uses, s.week, s.lastWeek], [500, 7, 7]); // age 0 and 6 | 7 and 13
});
test("hot halves every two days", () => {
  assert.equal(statsOf(0, { "2026-11-10": 8, "2026-11-08": 8 }, "2026-11-10").hot, 12);
});
test("days older than 13 or in the future count for nothing, and bad counts are ignored", () => {
  const s = statsOf(1, { "2026-10-27": 9, "2026-11-11": 9, "2026-11-09": -3, "x": 4 } as Record<string, number>, "2026-11-10");
  assert.deepEqual([s.week, s.lastWeek, s.hot], [0, 0, 0]);
});
test("staleDays lists what falls out of 14 days and junk keys", () => {
  assert.deepEqual(staleDays({ "2026-10-27": 1, "2026-10-28": 1, "bad": 1 }, "2026-11-10").sort(), ["2026-10-27", "bad"]);
});
test("sameStats ignores hot's noise below 0.001", () => {
  assert.ok(sameStats({ uses: 1, week: 1, lastWeek: 0, hot: 1.0004 }, { uses: 1, week: 1, lastWeek: 0, hot: 1 }));
  assert.ok(!sameStats(undefined, { uses: 0, week: 0, lastWeek: 0, hot: 0 }));
});
