import { describe, expect, test } from "vitest";
import type { PricingDoc } from "../../../functions/src/adminTypes";
import { changes, fromForm, toForm } from "./pricingForm";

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
