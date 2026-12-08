import assert from "node:assert/strict";
import { test } from "node:test";
import { creditsFor, freeFixLeft, freeSceneLeft, packCredits, paidCredits, parsePricing, parseRate } from "../pricing";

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

test("wait times are whole minutes, low to high, keyed by a frame count", () => {
  const raw = { "10": [2, 6], "20": [15, 5], "x": [1, 2], "30": [20, 45.5], "40": [3] };
  assert.deepEqual(parsePricing({ waitMinutes: raw }).waitMinutes, { 10: [2, 6] });
  assert.deepEqual(parsePricing({}).waitMinutes, {});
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

test("the free frames come off the count; nothing left is free", () => {
  assert.equal(paidCredits(2, 0.2, 3), 0);
  assert.equal(paidCredits(3, 0.2, 3), 0);
  assert.equal(paidCredits(5, 0.2, 3), 1);
  assert.equal(paidCredits(9, 0.2, 3), 2);
  assert.equal(paidCredits(5, 0.2, 0), 1);
  assert.equal(paidCredits(6, 0.2, 0), 2);
});

test("only a sheet job with its fix unused has free frames", () => {
  const p = parsePricing({ freeFixFrames: 3 });
  assert.equal(freeFixLeft({ ultra: false }, p), 3);
  assert.equal(freeFixLeft({ ultra: false, freeFixUsed: false }, p), 3);
  assert.equal(freeFixLeft({ ultra: false, freeFixUsed: true }, p), 0);
  assert.equal(freeFixLeft({ ultra: true }, p), 0);
  assert.equal(freeFixLeft({}, p), 0); // a job made before sheets existed
  assert.equal(freeFixLeft({ ultra: false }, parsePricing({})), 0);
});

test("a free first scene is a whole number of frames, or there is none", () => {
  assert.equal(parsePricing({ ...GOOD, freeSceneFrames: 10 }).freeSceneFrames, 10);
  assert.equal(parsePricing(GOOD).freeSceneFrames, 0);
  for (const bad of [-1, 0, 2.5, "10", null]) assert.equal(parsePricing({ ...GOOD, freeSceneFrames: bad }).freeSceneFrames, 0, String(bad));
});

test("only an account that hasn't had its free scene gets one", () => {
  const p = parsePricing({ freeSceneFrames: 10 });
  assert.equal(freeSceneLeft(undefined, p), 10); // no account document yet
  assert.equal(freeSceneLeft({ credits: 0 }, p), 10);
  assert.equal(freeSceneLeft({ freeSceneJob: "a-job" }, p), 0);
  assert.equal(freeSceneLeft({}, parsePricing({})), 0);
});

test("a scene with free frames pays only for the frames past them", () => {
  assert.equal(paidCredits(10, 0.1, 10), 0);
  assert.equal(paidCredits(20, 0.1, 10), 1);
  assert.equal(paidCredits(30, 0.2, 10), 4);
});
