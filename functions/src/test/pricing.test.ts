import assert from "node:assert/strict";
import { test } from "node:test";
import { creditsFor, parseRate } from "../pricing";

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
