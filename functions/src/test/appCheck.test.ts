import assert from "node:assert/strict";
import { test } from "node:test";
import { HttpsError } from "firebase-functions/v2/https";
import { refuseUsedToken } from "../appCheck";

test("a token used before is refused", () => {
  assert.throws(() => refuseUsedToken({ alreadyConsumed: true }), (e) => e instanceof HttpsError && e.code === "unauthenticated");
});

test("a fresh token passes", () => {
  refuseUsedToken({ alreadyConsumed: false });
  refuseUsedToken({});
  // enforceAppCheck refuses a call with no token before the handler runs
  refuseUsedToken(undefined);
});
