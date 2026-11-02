import assert from "node:assert/strict";
import { test } from "node:test";
import { STYLE_WORDS } from "../prompts";
import { ScenePlan } from "../scenePlan";
import { imageCeiling, imagesFor, maxImages, packSheets, sheetPrompt } from "../sheetPlan";

// A plan from each frame's `from` and the clips, with a prompt naming each frame
function planOf(from: (number | null)[], clips: number[][]): ScenePlan {
  return {
    name: "Test",
    frames: from.map((f, i) => ({ prompt: `PROMPT-${i}`, from: f, weight: 50, align: f === null ? "none" : "box" })),
    clips: clips.map((frames, i) => ({ name: `c${i}`, frames, fps: 8 })),
    stages: [],
    box: null,
    throw: null,
  };
}

// One main pose (frame 0) with `count` cells, all in one clip
const cellsOf = (count: number): (number | null)[] => [null, ...Array.from({ length: count }, () => 0)];
const ids = (first: number, count: number) => Array.from({ length: count }, (_, i) => first + i);

test("the budget and the ceiling", () => {
  assert.deepEqual([4, 10, 20, 30].map(maxImages), [5, 7, 11, 15]);
  assert.deepEqual([10, 20, 30].map(imageCeiling), [11, 17, 23]);
});

test("a frame others edit is a main pose, and so is a new subject", () => {
  // 0 is new; 1 and 2 edit 0; 3 edits 1, which makes 1 a main pose; 4 is new
  const p = packSheets(planOf([null, 0, 0, 1, null], [[0, 1, 2, 3, 4]]));
  assert.deepEqual(p.mains, [0, 1, 4]);
});

test("a main pose with one cell is a single edit, not a sheet", () => {
  const p = packSheets(planOf([null, 0], [[0, 1]]));
  assert.deepEqual(p.singles, [1]);
  assert.deepEqual(p.sheets, []);
});

test("2 to 4 cells use 2x2, 5 to 9 use 3x3, and spare cells are null", () => {
  const two = packSheets(planOf(cellsOf(2), [ids(0, 3)])).sheets[0];
  assert.equal(two.grid, 2);
  assert.deepEqual(two.cells, [1, 2, null, null]);
  assert.deepEqual(packSheets(planOf(cellsOf(4), [ids(0, 5)])).sheets[0].cells, [1, 2, 3, 4]);
  const five = packSheets(planOf(cellsOf(5), [ids(0, 6)])).sheets[0];
  assert.equal(five.grid, 3);
  assert.deepEqual(five.cells, [1, 2, 3, 4, 5, null, null, null, null]);
});

test("cells keep the order their clips first show them", () => {
  const p = packSheets(planOf(cellsOf(4), [[0, 3, 1], [2, 4, 1]]));
  assert.deepEqual(p.sheets[0].cells, [3, 1, 2, 4]);
});

test("a clip stays together: one that doesn't fit starts a new sheet", () => {
  const p = packSheets(planOf(cellsOf(11), [[0, ...ids(1, 5)], ids(6, 6)]));
  assert.deepEqual(p.sheets.map((s) => s.cells.filter((c) => c !== null)), [ids(1, 5), ids(6, 6)]);
});

test("clips that fit share a sheet", () => {
  const p = packSheets(planOf(cellsOf(9), [[0, ...ids(1, 5)], ids(6, 4)]));
  assert.deepEqual(p.sheets.map((s) => s.cells), [ids(1, 9)]);
});

test("a clip over 9 cells splits", () => {
  const p = packSheets(planOf(cellsOf(11), [[0, ...ids(1, 11)]]));
  assert.deepEqual(p.sheets.map((s) => s.cells.filter((c) => c !== null)), [ids(1, 9), [10, 11]]);
});

test("a leftover single cell is a single edit", () => {
  const p = packSheets(planOf(cellsOf(10), [[0, ...ids(1, 10)]]));
  assert.deepEqual(p.sheets.map((s) => s.cells), [ids(1, 9)]);
  assert.deepEqual(p.singles, [10]);
});

test("each main pose's cells go on its own sheets, under stable keys", () => {
  // Mains 0 and 1; 2 and 3 edit 0; 4 and 5 edit 1, all in one clip
  const p = packSheets(planOf([null, 0, 0, 0, 1, 1], [ids(0, 6)]));
  assert.deepEqual(p.sheets.map((s) => [s.key, s.main, s.cells]), [["0-0", 0, [2, 3, null, null]], ["1-0", 1, [4, 5, null, null]]]);
});

test("every frame ends up in exactly one place, and images add up", () => {
  const plan = planOf([null, 0, 0, 0, 1, 1, 1, 1, 1, 1, null, 10], [ids(0, 5), ids(5, 7)]);
  const p = packSheets(plan);
  const placed = [...p.mains, ...p.singles, ...p.sheets.flatMap((s) => s.cells.filter((c) => c !== null))] as number[];
  assert.deepEqual(placed.sort((a, b) => a - b), ids(0, 12));
  assert.equal(imagesFor(p), p.mains.length + p.singles.length + p.sheets.length);
});

test("the same plan packs the same way twice", () => {
  const plan = planOf(cellsOf(11), [[0, ...ids(1, 5)], ids(6, 6)]);
  assert.deepEqual(packSheets(plan), packSheets(plan));
});

test("the prompt asks for the grid, each cell's words, the facing rule and the style", () => {
  const plan = planOf(cellsOf(5), [ids(0, 6)]);
  const text = sheetPrompt(plan, packSheets(plan).sheets[0], "CARTOON");
  assert.match(text, /9 copies of one picture/);
  assert.match(text, /3 columns and 3 rows/);
  assert.match(text, /Cell 1: PROMPT-1\./);
  assert.match(text, /Cell 5: PROMPT-5\./);
  assert.match(text, /Cell 6: no change at all\./);
  assert.match(text, /keeps facing the same way/);
  assert.ok(text.includes(STYLE_WORDS.CARTOON));
  assert.match(text, /Transparent background/);
});
