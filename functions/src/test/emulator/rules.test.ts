// The market's security rules, run against the repo's own rules files (firebase/firestore.rules, firebase/storage.rules)
// on the emulators. The files are loaded here by path, so the tests cannot pass against some other rules.

import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { after, before, test } from "node:test";
import { assertFails, assertSucceeds, initializeTestEnvironment, RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { collection, collectionGroup, deleteDoc, doc, getDoc, getDocs, setDoc, updateDoc } from "firebase/firestore";
import { getBytes, listAll, ref, uploadBytes } from "firebase/storage";

const root = resolve(__dirname, "../../../../firebase");
let env: RulesTestEnvironment;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-doompet",
    // Host and port come from the running emulators (FIRESTORE_EMULATOR_HOST, FIREBASE_STORAGE_EMULATOR_HOST), so the
    // tests run on whatever ports emulators:exec was given
    firestore: { rules: readFileSync(resolve(root, "firestore.rules"), "utf8") },
    storage: { rules: readFileSync(resolve(root, "storage.rules"), "utf8") },
  });
});
after(() => env.cleanup());

// The SDK types of the web client and the testing package differ by version; the calls are the same
type Any = never;
const asUser = (uid: string) => env.authenticatedContext(uid);
const anon = () => env.unauthenticatedContext();
const seed = (docs: Record<string, Record<string, unknown>>) =>
  env.withSecurityRulesDisabled(async (ctx) => {
    for (const [path, data] of Object.entries(docs)) await setDoc(doc(ctx.firestore() as Any, path), data);
  });

// ---- Firestore ----

test("anyone reads a live listing, nobody a removed one", async () => {
  await seed({ "listings/L1": { status: "live", name: "Pigeon" }, "listings/L2": { status: "removed", name: "Gone" } });
  await assertSucceeds(getDoc(doc(anon().firestore() as Any, "listings/L1")));
  await assertSucceeds(getDoc(doc(asUser("u1").firestore() as Any, "listings/L1")));
  await assertFails(getDoc(doc(anon().firestore() as Any, "listings/L2")));
  await assertFails(getDoc(doc(asUser("u1").firestore() as Any, "listings/L2")));
});

test("a user reads their own submission and nobody else's", async () => {
  await seed({ "submissions/S1": { uid: "u1", status: "waiting" } });
  await assertSucceeds(getDoc(doc(asUser("u1").firestore() as Any, "submissions/S1")));
  await assertFails(getDoc(doc(asUser("u2").firestore() as Any, "submissions/S1")));
  await assertFails(getDoc(doc(anon().firestore() as Any, "submissions/S1")));
});

test("handles, reports, frames and revisions are closed to everyone", async () => {
  const paths = ["handles/moth", "marketReports/L1", "listingFrames/abc", "listingRevisions/L1", "listingUses/L1"];
  await seed(Object.fromEntries(paths.map((p) => [p, { uid: "u1", listingId: "L1" }])));
  for (const path of paths) {
    await assertFails(getDoc(doc(asUser("u1").firestore() as Any, path)));
    await assertFails(getDoc(doc(anon().firestore() as Any, path)));
  }
});

test("feedback, its messages and its daily counts are closed to everyone", async () => {
  const paths = ["feedback/T1", "feedback/T1/messages/M1", "feedbackStats/20000"];
  await seed(Object.fromEntries(paths.map((p) => [p, { secretHash: "h", from: "dev", text: "hi", count: 1 }])));
  for (const ctx of [anon(), asUser("u1")]) {
    for (const path of paths) {
      await assertFails(getDoc(doc(ctx.firestore() as Any, path)));
      await assertFails(setDoc(doc(ctx.firestore() as Any, path), { text: "x" }));
      await assertFails(updateDoc(doc(ctx.firestore() as Any, path), { text: "x" }));
      await assertFails(deleteDoc(doc(ctx.firestore() as Any, path)));
    }
    await assertFails(getDocs(collection(ctx.firestore() as Any, "feedback")));
    await assertFails(getDocs(collection(ctx.firestore() as Any, "feedback/T1/messages")));
    await assertFails(getDocs(collectionGroup(ctx.firestore() as Any, "messages")));
  }
});

test("anyone reads config/market, nobody config/pricing", async () => {
  await seed({ "config/market": { termsVersion: 1 }, "config/pricing": { creditsPerFrame: 0.2 } });
  await assertSucceeds(getDoc(doc(anon().firestore() as Any, "config/market")));
  await assertSucceeds(getDoc(doc(asUser("u1").firestore() as Any, "config/market")));
  await assertFails(getDoc(doc(asUser("u1").firestore() as Any, "config/pricing")));
  await assertFails(getDoc(doc(anon().firestore() as Any, "config/pricing")));
});

test("anyone reads config/app and config/detectors, nobody writes them", async () => {
  await seed({ "config/app": { minVersion: 6 }, "config/detectors": { instagram: { pager: "x" } } });
  for (const path of ["config/app", "config/detectors"]) {
    await assertSucceeds(getDoc(doc(anon().firestore() as Any, path)));
    await assertSucceeds(getDoc(doc(asUser("u1").firestore() as Any, path)));
    await assertFails(setDoc(doc(asUser("u1").firestore() as Any, path), { minVersion: 0 }));
    await assertFails(setDoc(doc(anon().firestore() as Any, path), { minVersion: 0 }));
  }
});

test("anyone reads config/sceneIdeas, nobody writes it", async () => {
  await seed({ "config/sceneIdeas": { ideas: [] } });
  await assertSucceeds(getDoc(doc(anon().firestore() as Any, "config/sceneIdeas")));
  await assertSucceeds(getDoc(doc(asUser("u1").firestore() as Any, "config/sceneIdeas")));
  await assertFails(setDoc(doc(asUser("u1").firestore() as Any, "config/sceneIdeas"), { ideas: [] }));
  await assertFails(setDoc(doc(anon().firestore() as Any, "config/sceneIdeas"), { ideas: [] }));
});

test("no client writes listings, submissions, handles or config/market", async () => {
  await seed({
    "listings/W1": { status: "live" },
    "submissions/W1": { uid: "u1", status: "waiting" },
    "handles/w1handle": { uid: "u1" },
    "config/market": { termsVersion: 1 },
  });
  const db = asUser("u1").firestore() as Any;
  for (const path of ["listings/W1", "listings/new", "submissions/W1", "submissions/new", "handles/w1handle", "handles/new", "config/market"]) {
    await assertFails(setDoc(doc(db, path), { uid: "u1", status: "approved", rank: 1 }));
  }
  await assertFails(updateDoc(doc(db, "submissions/W1"), { status: "approved" }));
  await assertFails(updateDoc(doc(db, "listings/W1"), { status: "removed" }));
  await assertFails(deleteDoc(doc(db, "submissions/W1")));
  await assertFails(deleteDoc(doc(db, "listings/W1")));
  await assertFails(setDoc(doc(anon().firestore() as Any, "config/market"), { termsVersion: 0 }));
});

// ---- Storage ----

const MIB = 1024 * 1024;
const file = (uid: string, name = `${randomUUID()}.doompet`) => `submissions/${uid}/${name}`;
const put = (uid: string | null, path: string, size = 10) => {
  const ctx = uid === null ? anon() : asUser(uid);
  return uploadBytes(ref(ctx.storage() as Any, path), new Uint8Array(size));
};

test("a user creates their own submission file once and never overwrites it", async () => {
  const path = file("u1");
  await assertSucceeds(put("u1", path));
  await assertFails(put("u1", path));
});

test("a submission file is refused for another uid, signed out, over the cap or with a bad name", async () => {
  await assertFails(put("u2", file("u1")));
  await assertFails(put(null, file("u1")));
  await assertSucceeds(put("u1", file("u1"), 32 * MIB - 1));
  await assertFails(put("u1", file("u1"), 32 * MIB));
  await assertFails(put("u1", file("u1"), 32 * MIB + 1));
  for (const bad of ["pack.doompet", `${randomUUID()}.zip`, `${randomUUID()}`, `${randomUUID()}.doompet.exe`, `${randomUUID().toUpperCase()}.doompet`]) {
    await assertFails(put("u1", file("u1", bad)));
  }
});

test("no client writes inside a submission's run folders", async () => {
  await assertFails(put("u1", `submissions/u1/${randomUUID()}/x/clean.doompet`));
  await assertFails(put("u1", `submissions/u1/${randomUUID()}/clean.doompet`));
});

test("anyone reads market files, nobody reads submissions, nobody writes market", async () => {
  const id = randomUUID();
  await env.withSecurityRulesDisabled(async (ctx) => {
    await uploadBytes(ref(ctx.storage() as Any, "market/L1/r1.doompet"), new Uint8Array(4));
    await uploadBytes(ref(ctx.storage() as Any, `submissions/u1/${id}.doompet`), new Uint8Array(4));
    await uploadBytes(ref(ctx.storage() as Any, `submissions/u1/${id}/run/clean.doompet`), new Uint8Array(4));
  });
  await assertSucceeds(getBytes(ref(anon().storage() as Any, "market/L1/r1.doompet")));
  await assertSucceeds(getBytes(ref(asUser("u2").storage() as Any, "market/L1/r1.doompet")));
  for (const path of [`submissions/u1/${id}.doompet`, `submissions/u1/${id}/run/clean.doompet`]) {
    await assertFails(getBytes(ref(asUser("u1").storage() as Any, path)));
    await assertFails(getBytes(ref(anon().storage() as Any, path)));
  }
  await assertFails(put("u1", "market/L1/r2.doompet"));
});

test("market files can be fetched by path but not listed", async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await uploadBytes(ref(ctx.storage() as Any, "market/L9/r1.doompet"), new Uint8Array(4));
  });
  await assertSucceeds(getBytes(ref(anon().storage() as Any, "market/L9/r1.doompet")));
  for (const ctx of [anon(), asUser("u1")]) {
    await assertFails(listAll(ref(ctx.storage() as Any, "market/")));
    await assertFails(listAll(ref(ctx.storage() as Any, "market/L9")));
  }
});

test("the rules loaded are the repo's files", () => {
  assert.match(readFileSync(resolve(root, "firestore.rules"), "utf8"), /service cloud\.firestore/);
  assert.match(readFileSync(resolve(root, "storage.rules"), "utf8"), /service firebase\.storage/);
});
