import assert from "node:assert/strict";
import { test } from "node:test";
import { creatorId, parseMarketConfig } from "../market";

test("an empty config takes the defaults", () => {
  assert.deepEqual(parseMarketConfig({}), { collections: [], termsVersion: 0, maxWaiting: 3, maxPerDay: 10 });
  assert.deepEqual(parseMarketConfig(null), { collections: [], termsVersion: 0, maxWaiting: 3, maxPerDay: 10 });
});

test("a bad field takes its default and a bad collection is dropped", () => {
  const config = parseMarketConfig({
    maxWaiting: -1,
    maxPerDay: "many",
    termsVersion: 4,
    collections: [{ id: "cats", order: 1 }, { id: "pets", label: "Pets", order: 2 }, "x", null],
  });
  assert.equal(config.maxWaiting, 3);
  assert.equal(config.maxPerDay, 10);
  assert.equal(config.termsVersion, 4);
  assert.deepEqual(config.collections, [{ id: "pets", label: "Pets", order: 2 }]);
});

test("a creator id is 16 hex characters and stable", () => {
  const id = creatorId("abc");
  assert.match(id, /^[0-9a-f]{16}$/);
  assert.equal(creatorId("abc"), id);
  assert.notEqual(creatorId("abd"), id);
});
