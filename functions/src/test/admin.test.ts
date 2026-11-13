import assert from "node:assert/strict";
import { test } from "node:test";
import { isAdmin, verifiedAuth } from "../admin";

const revoked = async () => { throw new Error("auth/id-token-revoked"); };

test("a missing or malformed header gives no auth, and the verifier isn't asked", async () => {
  let asked = 0;
  const verify = async () => { asked++; return { uid: "u", admin: true }; };
  for (const h of [undefined, "", "abc", "Basic abc", "Bearer", "Bearer ", "bearer abc"]) assert.equal(await verifiedAuth(h, verify), undefined);
  assert.equal(asked, 0);
});

test("a revoked or bad token gives no auth", async () => {
  assert.equal(await verifiedAuth("Bearer abc", revoked), undefined);
});

test("a verified token gives the caller's auth, admin or not", async () => {
  const seen: string[] = [];
  const auth = await verifiedAuth("Bearer abc", async (t) => { seen.push(t); return { uid: "boss", admin: true }; });
  assert.deepEqual(seen, ["abc"]);
  assert.equal(auth?.uid, "boss");
  assert.equal(isAdmin(auth), true);
  assert.equal(isAdmin(await verifiedAuth("Bearer abc", async () => ({ uid: "u" }))), false);
  assert.equal(await verifiedAuth("Bearer abc", async () => ({ admin: true })), undefined);
});

test("only the admin claim passes", () => {
  assert.equal(isAdmin(undefined), false);
  assert.equal(isAdmin({ uid: "u", token: {} }), false);
  assert.equal(isAdmin({ uid: "u", token: { admin: "true" } }), false);
  assert.equal(isAdmin({ uid: "u", token: { admin: true } }), true);
});
