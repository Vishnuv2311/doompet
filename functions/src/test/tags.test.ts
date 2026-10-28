import assert from "node:assert/strict";
import { test } from "node:test";
import { accountTag } from "../tags";

// The same vector is checked in the app (ShopTest), so both sides tag purchases alike
test("account tag is sha256 of doompet:uid in hex", () => {
  assert.equal(accountTag("abc"), "904be4aa3b30ce5a080d479ef800c14229f363525c8954cfc92f94a0ceb94d6a");
});
