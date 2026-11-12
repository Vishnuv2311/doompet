import assert from "node:assert/strict";
import { test } from "node:test";
import { HttpsError } from "firebase-functions/v2/https";
import { checkPurchase, playFailure } from "../playPurchase";

const good = { purchaseState: 0, obfuscatedExternalAccountId: "tag", productId: "credits_5" };
const refused = (code: string) => (e: unknown) => e instanceof HttpsError && e.code === code;

test("a complete purchase of this pack by this account passes", () => {
  checkPurchase(good, "credits_5", "tag");
});

test("an incomplete purchase or another account's is refused", () => {
  assert.throws(() => checkPurchase({ ...good, purchaseState: 1 }, "credits_5", "tag"), refused("failed-precondition"));
  assert.throws(() => checkPurchase({ ...good, purchaseState: undefined }, "credits_5", "tag"), refused("failed-precondition"));
  assert.throws(() => checkPurchase({ ...good, obfuscatedExternalAccountId: "other" }, "credits_5", "tag"), refused("permission-denied"));
  assert.throws(() => checkPurchase({ ...good, obfuscatedExternalAccountId: null }, "credits_5", "tag"), refused("permission-denied"));
});

test("Play's answer must name the pack asked about", () => {
  assert.throws(() => checkPurchase({ ...good, productId: "credits_40" }, "credits_5", "tag"), refused("permission-denied"));
  assert.throws(() => checkPurchase({ ...good, productId: undefined }, "credits_5", "tag"), refused("permission-denied"));
  assert.throws(() => checkPurchase({ ...good, productId: null }, "credits_5", "tag"), refused("permission-denied"));
  assert.throws(() => checkPurchase({ ...good, productId: "" }, "credits_5", "tag"), refused("permission-denied"));
});

// Shaped as googleapis' GaxiosError: the message and config carry the URL with the token
function playError(status: number | undefined, reason?: string) {
  return Object.assign(new Error("GET https://androidpublisher.googleapis.com/.../tokens/SECRET-TOKEN failed"), {
    name: "GaxiosError",
    status,
    config: { url: "https://androidpublisher.googleapis.com/.../tokens/SECRET-TOKEN" },
    response: { status, data: { error: { errors: reason ? [{ reason }] : [] } } },
  });
}

test("a 4xx from Play is a fixed refusal that doesn't carry the token", () => {
  for (const status of [400, 404, 410]) {
    const e = playFailure(playError(status, "purchaseTokenDoesNotMatchProductId"));
    assert.equal(e.code, "failed-precondition");
    assert.doesNotMatch(e.message, /SECRET/);
    assert.equal(e.details, undefined);
  }
});

test("anything else from Play can be tried again", () => {
  assert.equal(playFailure(playError(503)).code, "unavailable");
  assert.equal(playFailure(playError(undefined)).code, "unavailable");
  assert.equal(playFailure(new Error("socket hang up")).code, "unavailable");
  assert.equal(playFailure("odd").code, "unavailable");
});

test("a status only on the response is read too", () => {
  const e = playError(undefined);
  (e.response as { status?: number }).status = 410;
  assert.equal(playFailure(e).code, "failed-precondition");
});
