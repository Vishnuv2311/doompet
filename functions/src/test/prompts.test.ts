import assert from "node:assert/strict";
import { test } from "node:test";
import { STYLES, STYLE_WORDS } from "../prompts";

// The app's KitStyleTest holds its KitStyle names to this same list
test("every style has its words, and nothing else does", () => {
  assert.equal(STYLES.length, 28);
  assert.deepEqual(Object.keys(STYLE_WORDS).sort(), [...STYLES].sort());
  for (const style of STYLES) assert.ok(STYLE_WORDS[style].trim().length > 0, style);
});

test("the four styles old builds send are still known", () => {
  for (const style of ["CARTOON", "CLAY", "PIXEL", "PHOTO"]) assert.ok(Object.prototype.hasOwnProperty.call(STYLE_WORDS, style), style);
  assert.equal(Object.prototype.hasOwnProperty.call(STYLE_WORDS, "NONE"), false);
  assert.equal(Object.prototype.hasOwnProperty.call(STYLE_WORDS, "toString"), false);
});
