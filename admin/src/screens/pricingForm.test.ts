import { describe, expect, test } from "vitest";
import type { PriceRow, PricingDoc } from "../../../functions/src/adminTypes";
import { changes, differences, fromForm, toForm } from "./pricingForm";

const start: PricingDoc = {
  creditsPerSheetFrame: 0.1,
  creditsPerFrame: 0.2,
  creditsPerRedoFrame: 0.2,
  freeFixFrames: 3,
  frameStops: [10, 20, 30],
  defaultFrames: 20,
  packs: { credits_5: { credits: 5, offered: true }, credits_15: { credits: 15, offered: false } },
  waitMinutes: { 10: [2, 6], 20: [5, 15] },
};

const problemOf = (r: unknown) => (r as { problem?: string }).problem;

describe("pricing form", () => {
  test("the document survives the form", () => expect(fromForm(toForm(start))).toEqual(start));
  test("an empty document is an empty form", () => {
    const f = toForm(null);
    expect(f.packs).toEqual([]);
    expect(f.waits).toEqual([]);
    expect(f.sheet).toBe("");
    expect(f.stops).toBe("");
  });
  test("numbers are read strictly", () => {
    for (const bad of ["0,1", "", "1e", " "]) expect(fromForm({ ...toForm(start), sheet: bad })).toHaveProperty("problem");
  });
  test("a bad number names its field", () => {
    expect(problemOf(fromForm({ ...toForm(start), sheet: "0,1" }))).toMatch(/Ultra Thinking off/);
    expect(problemOf(fromForm({ ...toForm(start), ultra: "x" }))).toMatch(/Ultra Thinking on/);
    expect(problemOf(fromForm({ ...toForm(start), redo: "x" }))).toMatch(/Fix frames/);
    expect(problemOf(fromForm({ ...toForm(start), freeFix: "1.5" }))).toMatch(/free/i);
    expect(problemOf(fromForm({ ...toForm(start), stops: "10, x" }))).toMatch(/Frame counts/);
    expect(problemOf(fromForm({ ...toForm(start), defaultFrames: "" }))).toMatch(/First pick/);
  });
  test("a whole-number field refuses decimals and signs", () => {
    for (const bad of ["1.5", "-1", "+1", "1e3"]) expect(fromForm({ ...toForm(start), freeFix: bad })).toHaveProperty("problem");
  });
  test("pack and wait fields are read strictly too", () => {
    const f = toForm(start);
    expect(fromForm({ ...f, packs: [{ ...f.packs[0], credits: "5,5" }] })).toHaveProperty("problem");
    expect(fromForm({ ...f, waits: [{ frames: "10", fewest: "", most: "6" }] })).toHaveProperty("problem");
    expect(fromForm({ ...f, packs: [{ ...f.packs[0], id: "" }] })).toHaveProperty("problem");
    expect(fromForm({ ...f, packs: [f.packs[0], { ...f.packs[1], id: f.packs[0].id }] })).toHaveProperty("problem");
  });
  test("a blank wait row is skipped", () => {
    const f = toForm(start);
    expect(fromForm({ ...f, waits: [...f.waits, { frames: "", fewest: "", most: "" }] })).toEqual(start);
  });
  test("only the prices that differ are shown", () =>
    expect(changes([{ frames: 10, sheet: 1, ultra: 2 }, { frames: 20, sheet: 2, ultra: 4 }], [{ frames: 10, sheet: 1, ultra: 2 }, { frames: 20, sheet: 3, ultra: 4 }])).toEqual([{ frames: 20, sheet: [2, 3], ultra: [4, 4] }]));
  test("a frame count on only one side is not a price change", () =>
    expect(changes([{ frames: 10, sheet: 1, ultra: 2 }, { frames: 50, sheet: 5, ultra: 10 }], [{ frames: 10, sheet: 1, ultra: 2 }, { frames: 40, sheet: 4, ultra: 8 }])).toEqual([]));
  test("nothing differs means no changes", () => expect(changes([{ frames: 10, sheet: 1, ultra: 2 }], [{ frames: 10, sheet: 1, ultra: 2 }])).toEqual([]));
});

describe("differences", () => {
  const rows: PriceRow[] = [{ frames: 10, sheet: 1, ultra: 2 }, { frames: 20, sheet: 2, ultra: 4 }];
  const diff = (after: PricingDoc, afterRows = rows, before: PricingDoc | null = start, beforeRows = rows) => differences(before, after, beforeRows, afterRows);
  test("the fix rate alone is named", () =>
    expect(diff({ ...start, creditsPerRedoFrame: 0.3 })).toEqual(["Fixing frames: 0.2 → 0.3 credits a frame"]));
  test("the free fix alone is named", () => expect(diff({ ...start, freeFixFrames: 5 })).toEqual(["Free fix: 3 → 5 frames"]));
  test("a first save lists everything as new", () => {
    const lines = diff(start, rows, null, []);
    expect(lines).toContain("10 frames are offered: 1 credit (Ultra Thinking off), 2 credits (Ultra Thinking on).");
    expect(lines).toContain("Fixing frames: 0.2 credits a frame");
    expect(lines).toContain("Free fix: 3 frames");
    expect(lines).toContain("credits_5 (5 credits) starts being offered.");
    expect(lines).toContain("credits_15 (15 credits) is added, not offered.");
  });
  test("an added count shows its price and a removed one is named", () => {
    expect(diff({ ...start, frameStops: [10, 20, 40] }, [...rows, { frames: 40, sheet: 4, ultra: 8 }])).toEqual(["40 frames start offered: 4 credits (Ultra Thinking off), 8 credits (Ultra Thinking on)."]);
    expect(diff(start, [rows[0]])).toEqual(["20 frames stop being offered."]);
  });
  test("pack changes are named", () =>
    expect(diff({ ...start, packs: { credits_5: { credits: 6, offered: false }, credits_15: { credits: 15, offered: false } } })).toEqual(["credits_5 stops being offered.", "credits_5 gives 5 → 6 credits."]));
  test("nothing changed means no lines", () => expect(diff(start)).toEqual([]));
});
