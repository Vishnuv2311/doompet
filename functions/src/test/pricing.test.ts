import assert from "node:assert/strict";
import { test } from "node:test";
import { creditsFor, packCredits, parsePricing, parseRate } from "../pricing";

test("credits round up, with no float error", () => {
  assert.equal(creditsFor(30, 0.1), 3);
  assert.equal(creditsFor(31, 0.1), 4);
  assert.equal(creditsFor(1, 0.001), 1);
  assert.equal(creditsFor(64, 0.08), 6);
  assert.equal(creditsFor(300, 0.07), 21);
});

test("a rate must be a positive finite number", () => {
  assert.equal(parseRate(0.1), 0.1);
  for (const bad of [0, -1, "0.1", NaN, Infinity, null, undefined, {}]) assert.equal(parseRate(bad), null, String(bad));
});

const GOOD = {
  creditsPerSheetFrame: 0.05,
  creditsPerFrame: 0.2,
  creditsPerRedoFrame: 0.2,
  freeFixFrames: 3,
  frameStops: [10, 20, 30],
  defaultFrames: 20,
  packs: { credits_5: { credits: 5, offered: true }, old: { credits: 9, offered: false } },
};

test("settings parse", () => {
  const p = parsePricing(GOOD);
  assert.deepEqual([p.sheetRate, p.ultraRate, p.redoRate, p.freeFixFrames, p.defaultFrames], [0.05, 0.2, 0.2, 3, 20]);
  assert.deepEqual(p.frameStops, [10, 20, 30]);
  assert.deepEqual(p.packs, GOOD.packs);
});

test("a missing or malformed document gives no prices", () => {
  for (const raw of [undefined, null, "x", 7, []]) {
    const none = parsePricing(raw);
    assert.deepEqual([none.sheetRate, none.ultraRate, none.redoRate, none.freeFixFrames, none.defaultFrames], [null, null, null, 0, null], String(raw));
    assert.deepEqual(none.frameStops, []);
    assert.deepEqual(none.packs, {});
  }
});

test("one bad rate doesn't take the others with it", () => {
  const p = parsePricing({ ...GOOD, creditsPerFrame: "cheap" });
  assert.equal(p.ultraRate, null);
  assert.equal(p.sheetRate, 0.05);
});

test("a free fix must be a whole number of frames, or there is none", () => {
  for (const bad of [-1, 1.5, "3", null]) assert.equal(parsePricing({ ...GOOD, freeFixFrames: bad }).freeFixFrames, 0, String(bad));
});

test("frame stops are whole numbers from 4 to 300, sorted, or there are none", () => {
  assert.deepEqual(parsePricing({ ...GOOD, frameStops: [30, 10, 10] }).frameStops, [10, 30]);
  for (const bad of [[2, 20], [301], [10.5], ["10"], [], "10"]) assert.deepEqual(parsePricing({ ...GOOD, frameStops: bad }).frameStops, [], JSON.stringify(bad));
});

test("a default not among the stops is no default", () => {
  assert.equal(parsePricing({ ...GOOD, defaultFrames: 25 }).defaultFrames, null);
  assert.equal(parsePricing({ ...GOOD, frameStops: [] }).defaultFrames, null);
});

test("a pack needs positive whole credits and an offered flag", () => {
  const packs = { good: { credits: 5, offered: true }, zero: { credits: 0, offered: true }, half: { credits: 1.5, offered: true }, noFlag: { credits: 5 }, number: 3 };
  assert.deepEqual(Object.keys(parsePricing({ packs }).packs), ["good"]);
});

test("a pack gives its credits whether offered or not; one not listed gives none", () => {
  const p = parsePricing(GOOD);
  assert.equal(packCredits(p, "credits_5"), 5);
  assert.equal(packCredits(p, "old"), 9);
  assert.equal(packCredits(p, "gone"), null);
  assert.equal(packCredits(p, "constructor"), null);
});
