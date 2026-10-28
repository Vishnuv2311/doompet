import assert from "node:assert/strict";
import { test } from "node:test";
import { Kit, parseKit, promptFor, slotsFor, sourceOf } from "../prompts";

const car: Kit = { subject: "my red car", thrown: "stones", style: "CARTOON", middles: 2, blinks: false, life: "OBJECT", alongPath: false };

test("slots run start, in-betweens, final, thrown, mark", () => {
  assert.deepEqual(slotsFor(car), ["START", "MIDDLE_1", "MIDDLE_2", "END", "PROJECTILE", "MARK"]);
  assert.deepEqual(slotsFor({ ...car, middles: 0 }), ["START", "END", "PROJECTILE", "MARK"]);
});

test("blink frames follow their stage, never the final one, and a still scene has none", () => {
  assert.deepEqual(slotsFor({ ...car, middles: 1, blinks: true, life: "CREATURE" }),
    ["START", "START_ALT", "MIDDLE_1", "MIDDLE_1_ALT", "END", "PROJECTILE", "MARK"]);
  assert.ok(!slotsFor({ ...car, blinks: true, life: "STILL" }).some((s) => s.endsWith("_ALT")));
});

test("stages are edits of Start, blinks of their stage, thrown and mark are made fresh", () => {
  assert.equal(sourceOf("START"), "photo");
  assert.equal(sourceOf("MIDDLE_2"), "start");
  assert.equal(sourceOf("END"), "start");
  assert.equal(sourceOf("MIDDLE_1_ALT"), "parent");
  assert.equal(sourceOf("PROJECTILE"), "none");
  assert.equal(sourceOf("MARK"), "none");
});

test("prompts say what is thrown, ask for transparency and keep framing", () => {
  assert.match(promptFor(car, "MIDDLE_1"), /stones/);
  assert.match(promptFor(car, "START"), /Transparent background/);
  assert.match(promptFor(car, "END"), /same camera/);
  assert.match(promptFor({ ...car, life: "CREATURE" }, "START_ALT"), /eyes closed/);
  assert.match(promptFor({ ...car, alongPath: true }, "PROJECTILE"), /pointing straight up/);
  assert.doesNotMatch(promptFor(car, "PROJECTILE"), /pointing straight up/);
});

test("parseKit rejects what the app never sends", () => {
  assert.deepEqual(parseKit({ ...car, subject: "  my red car " }), car);
  assert.throws(() => parseKit({ ...car, subject: "" }));
  assert.throws(() => parseKit({ ...car, thrown: "x".repeat(61) }));
  assert.throws(() => parseKit({ ...car, middles: 4 }));
  assert.throws(() => parseKit({ ...car, style: "EVIL" }));
  assert.throws(() => parseKit(null));
});
