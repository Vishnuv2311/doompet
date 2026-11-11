import assert from "node:assert/strict";
import { test } from "node:test";
import { DAY_FLOOR, dayKey, excessOf, sameStats, SPIKE, staleDays, statsOf } from "../marketUses";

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
const over = (e: Record<string, number>) => Object.fromEntries(Object.entries(e).filter(([, n]) => n > 0));

test("a day counts at most DAY_FLOOR uses while the listing has no earlier days", () => {
  assert.deepEqual(excessOf({ "2026-11-10": DAY_FLOOR + 40 }, "2026-11-10"), { "2026-11-10": 40 });
  const s = statsOf(DAY_FLOOR + 40, { "2026-11-10": DAY_FLOOR + 40 }, "2026-11-10");
  assert.deepEqual([s.uses, s.week, s.hot], [DAY_FLOOR, DAY_FLOOR, DAY_FLOOR]);
});
test("a day counts at most SPIKE times the median of the 7 days before it, a day with no uses at 0", () => {
  const days: Record<string, number> = { "2026-11-10": 5000 };
  for (let d = 3; d <= 9; d++) days[`2026-11-0${d}`] = 50;
  assert.deepEqual(over(excessOf(days, "2026-11-10")), { "2026-11-10": 5000 - SPIKE * 50 });
  // Only two earlier days: the median of 40, 60 and five empty days is 0, so the floor holds
  assert.deepEqual(over(excessOf({ "2026-11-10": 5000, "2026-11-09": 40, "2026-11-08": 60 }, "2026-11-10")), { "2026-11-10": 5000 - DAY_FLOOR });
});
test("ordinary growth isn't capped", () => {
  const days: Record<string, number> = { "2026-11-10": 300 };
  for (let d = 3; d <= 9; d++) days[`2026-11-0${d}`] = 30 + d;
  assert.deepEqual(over(excessOf(days, "2026-11-10")), {});
});
test("a new listing's burst days stay at the floor", () => {
  const days = { "2026-11-10": 5000, "2026-11-09": 5000, "2026-11-08": 5000 };
  assert.deepEqual(excessOf(days, "2026-11-10"), { "2026-11-08": 4900, "2026-11-09": 4900, "2026-11-10": 4900 });
  assert.equal(statsOf(15000, days, "2026-11-10").uses, 3 * DAY_FLOOR);
});
test("a burst kept up every day only lets the cap grow tenfold every four days or so", () => {
  const days: Record<string, number> = {};
  for (let d = 1; d <= 9; d++) days[`2026-11-0${d}`] = 100_000;
  days["2026-11-10"] = 100_000;
  // Capped counts: 100 for four days, then 1000 once most of the week is at 100, then 10000 the same way
  const e = excessOf(days, "2026-11-10");
  assert.equal(e["2026-11-04"], 100_000 - DAY_FLOOR);
  assert.equal(e["2026-11-05"], 100_000 - SPIKE * DAY_FLOOR);
  assert.equal(e["2026-11-10"], 100_000 - SPIKE * SPIKE * DAY_FLOOR);
  assert.ok(statsOf(1_000_000, days, "2026-11-10").uses < 30_000);
});
test("later days can't lift an earlier day's cap", () => {
  // Two made-up days in a row: the first is judged by the quiet days before it only
  const days = { "2026-11-10": 5000, "2026-11-09": 5000, "2026-11-08": 5, "2026-11-07": 5, "2026-11-06": 5 };
  assert.equal(excessOf(days, "2026-11-10")["2026-11-09"], 5000 - DAY_FLOOR);
});
test("one earlier burst doesn't lift the cap", () => {
  const days = { "2026-11-10": 5000, "2026-11-09": 5000, "2026-11-08": 5, "2026-11-07": 5, "2026-11-06": 5 };
  // The median of 5000, 5, 5, 5 is 5, so today's cap stays at the floor
  assert.equal(excessOf(days, "2026-11-10")["2026-11-10"], 5000 - DAY_FLOOR);
});
test("a frozen day keeps its stored excess", () => {
  assert.equal(excessOf({ "2026-11-09": 900 }, "2026-11-10", { "2026-11-09": 300 })["2026-11-09"], 300);
  assert.equal(statsOf(900, { "2026-11-09": 900 }, "2026-11-10", 0, { "2026-11-09": 300 }).uses, 600);
});
test("the excess of days already dropped stays off the total", () => {
  assert.equal(statsOf(700, { "2026-11-10": 10 }, "2026-11-10", 400).uses, 300);
  assert.equal(statsOf(5, {}, "2026-11-10", 400).uses, 0);
});
