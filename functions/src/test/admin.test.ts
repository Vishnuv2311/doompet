import assert from "node:assert/strict";
import { test } from "node:test";
import { isAdmin } from "../admin";

test("only the admin claim passes", () => {
  assert.equal(isAdmin(undefined), false);
  assert.equal(isAdmin({ uid: "u", token: {} }), false);
  assert.equal(isAdmin({ uid: "u", token: { admin: "true" } }), false);
  assert.equal(isAdmin({ uid: "u", token: { admin: true } }), true);
});
