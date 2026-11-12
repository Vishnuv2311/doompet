import assert from "node:assert/strict";
import { test } from "node:test";
import { creatorId, parseMarketConfig, reservedHandle } from "../market";
import { isId } from "../marketIds";
import { editProblem } from "../marketEdit";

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

test("a collection whose order isn't a whole number is dropped", () => {
  const config = parseMarketConfig({
    collections: [{ id: "a", label: "A", order: 1.5 }, { id: "b", label: "B", order: "2" }, { id: "c", label: "C", order: -3 }, { id: "d", label: "D", order: Infinity }],
  });
  assert.deepEqual(config.collections, [{ id: "c", label: "C", order: -3 }]);
});

test("handles with a reserved word are reserved, whatever the dots and underscores", () => {
  for (const h of ["doompet", "the.doompet.fan", "doom.pet", "d_o_o_m_p_e_t", "official.cat", "admin", "sysadmin", "support_desk", "moderator", "staff.pick", "teamcat", "s.t.e.a.m"]) {
    assert.equal(reservedHandle(h), true, h);
  }
  for (const h of ["moth.ball", "nadia", "doom", "pet.doom", "tame"]) assert.equal(reservedHandle(h), false, h);
});

test("a market id is a lowercase UUID and nothing else", () => {
  assert.equal(isId("5c00c0e0-274b-4468-bac3-62d0cbc8f374"), true);
  for (const bad of ["", "..", "__x__", "a/b", "-".repeat(36), "5C00C0E0-274B-4468-BAC3-62D0CBC8F374", "L-5c00c0e0-274b-4468-bac3-62d0cbc8f374", "5c00c0e0274b4468bac362d0cbc8f374", 5, null, undefined]) {
    assert.equal(isId(bad), false, String(bad));
  }
});

test("a reviewer's edits are checked before publishing", () => {
  const none = new Set<string>();
  assert.equal(editProblem({ name: " A", idea: undefined, rank: undefined, sets: undefined }, none), "name");
  assert.equal(editProblem({ name: "A", idea: undefined, rank: undefined, sets: ["x"] }, none), "sets");
  assert.equal(editProblem({ name: "A", idea: undefined, rank: 1.5, sets: undefined }, none), "rank");
  assert.equal(editProblem({ name: "A", idea: undefined, rank: undefined, sets: undefined }, none), null);
});
