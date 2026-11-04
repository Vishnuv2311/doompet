import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { HttpsError } from "firebase-functions/v2/https";
import { creatorId, joinMarket, MarketDeps } from "../../market";
import { bucket, db, newUser } from "./fakes";

const deps = (flagged: MarketDeps["flagged"] = async () => false): MarketDeps => ({
  db, bucket, now: () => 1_000_000, flagged,
  enqueueCheck: async () => {}, notifyMarket: async () => {},
});

// Handles are unique across the shared emulator database
const handle = (stem = "moth") => `${stem}.${randomUUID().slice(0, 6)}`;
const setTerms = () => db.collection("config").doc("market").set({ termsVersion: 2 });
const code = async (p: Promise<unknown>) => { try { await p; } catch (e) { return (e as HttpsError).code; } return "none"; };

test("a handle is claimed lowercase", async () => {
  await setTerms();
  const uid = await newUser(0);
  const h = handle("moth");
  const got = await joinMarket(deps(), uid, { handle: h.toUpperCase(), termsVersion: 2 });
  assert.deepEqual(got, { handle: h });
  assert.equal((await db.collection("handles").doc(h).get()).get("uid"), uid);
  const user = (await db.collection("users").doc(uid).get()).data()!;
  assert.equal(user.handle, h);
  assert.equal(user.marketTerms, 2);
});

test("a taken handle is refused", async () => {
  await setTerms();
  const h = handle();
  await joinMarket(deps(), await newUser(0), { handle: h, termsVersion: 2 });
  assert.equal(await code(joinMarket(deps(), await newUser(0), { handle: h.toUpperCase(), termsVersion: 2 })), "already-exists");
});

test("claiming the same handle again is fine", async () => {
  await setTerms();
  const uid = await newUser(0);
  const h = handle();
  await joinMarket(deps(), uid, { handle: h, termsVersion: 2 });
  assert.deepEqual(await joinMarket(deps(), uid, { handle: h, termsVersion: 2 }), { handle: h });
  assert.equal((await db.collection("handles").doc(h).get()).get("uid"), uid);
});

test("old terms are refused", async () => {
  await setTerms();
  assert.equal(await code(joinMarket(deps(), await newUser(0), { handle: handle(), termsVersion: 1 })), "failed-precondition");
});

test("a bad pattern is refused", async () => {
  await setTerms();
  const uid = await newUser(0);
  for (const bad of ["ab", "a b c", "x".repeat(21), 5, undefined]) {
    assert.equal(await code(joinMarket(deps(), uid, { handle: bad, termsVersion: 2 })), "invalid-argument", String(bad));
  }
});

test("a flagged handle is refused", async () => {
  await setTerms();
  const uid = await newUser(0);
  const h = handle();
  assert.equal(await code(joinMarket(deps(async () => true), uid, { handle: h, termsVersion: 2 })), "invalid-argument");
  assert.equal((await db.collection("handles").doc(h).get()).exists, false);
  assert.equal((await db.collection("users").doc(uid).get()).get("handle"), undefined);
});

test("changing handle frees the old one and renames live listings", async () => {
  await setTerms();
  const uid = await newUser(0);
  const first = handle("moth"), second = handle("nadia");
  await joinMarket(deps(), uid, { handle: first, termsVersion: 2 });
  const live = randomUUID(), removed = randomUUID();
  await db.collection("listings").doc(live).set({ creator: creatorId(uid), handle: first, status: "live" });
  await db.collection("listings").doc(removed).set({ creator: creatorId(uid), handle: first, status: "removed" });
  await joinMarket(deps(), uid, { handle: second, termsVersion: 2 });
  assert.equal((await db.collection("handles").doc(first).get()).exists, false);
  assert.equal((await db.collection("handles").doc(second).get()).get("uid"), uid);
  assert.equal((await db.collection("listings").doc(live).get()).get("handle"), second);
  assert.equal((await db.collection("listings").doc(removed).get()).get("handle"), first);
});

test("a deleted account can't join", async () => {
  await setTerms();
  const uid = await newUser(0);
  await db.collection("deletedAccounts").doc(uid).set({ at: 1 });
  const h = handle();
  assert.equal(await code(joinMarket(deps(), uid, { handle: h, termsVersion: 2 })), "unauthenticated");
  assert.equal((await db.collection("handles").doc(h).get()).exists, false);
});
