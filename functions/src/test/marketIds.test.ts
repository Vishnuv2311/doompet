import assert from "node:assert/strict";
import { test } from "node:test";
import { isRemoval } from "../marketIds";

test("only a live listing turning removed is a removal", () => {
  assert.equal(isRemoval({ status: "live" }, { status: "removed" }), true);
  // A roll-up write
  assert.equal(isRemoval({ status: "live", uses: 1 }, { status: "live", uses: 2 }), false);
  assert.equal(isRemoval({ status: "live" }, { status: "withdrawn" }), false);
  assert.equal(isRemoval({ status: "removed" }, { status: "removed" }), false);
  assert.equal(isRemoval(undefined, { status: "removed" }), false);
  assert.equal(isRemoval({ status: "live" }, undefined), false);
});
