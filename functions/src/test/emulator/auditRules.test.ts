// Pre-launch audit (2026-11-10): rules the market's rules.test.ts doesn't cover — users/{uid} (credits), sceneJobs,
// purchases and the other closed collections, and the Our AI storage paths (uploads/, results/, sceneData/).

import { randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { after, before, test } from "node:test";
import { assertFails, assertSucceeds, initializeTestEnvironment, RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { collection, deleteDoc, doc, getDoc, getDocs, query, setDoc, updateDoc, where } from "firebase/firestore";
import { getBytes, listAll, ref, uploadBytes } from "firebase/storage";

const root = resolve(__dirname, "../../../../firebase");
let env: RulesTestEnvironment;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-doompet",
    firestore: { rules: readFileSync(resolve(root, "firestore.rules"), "utf8") },
    storage: { rules: readFileSync(resolve(root, "storage.rules"), "utf8") },
  });
});
// Leave nothing behind: the seeded config/feedback and config/pricing would change later files' results (files run one
// after another on the same emulators)
after(async () => {
  await env.clearFirestore();
  await env.clearStorage();
  await env.cleanup();
});

type Any = never;
const fs = (uid: string | null) => (uid === null ? env.unauthenticatedContext() : env.authenticatedContext(uid)).firestore() as Any;
const st = (uid: string | null) => (uid === null ? env.unauthenticatedContext() : env.authenticatedContext(uid)).storage() as Any;
const seed = (docs: Record<string, Record<string, unknown>>) =>
  env.withSecurityRulesDisabled(async (ctx) => {
    for (const [path, data] of Object.entries(docs)) await setDoc(doc(ctx.firestore() as Any, path), data);
  });
const MIB = 1024 * 1024;

test("audit: users/{uid} takes only the push token from its own user", async () => {
  const u = `u-${randomUUID()}`;
  await assertFails(setDoc(doc(fs(u), `users/${u}`), { fcmToken: "t", credits: 999 }));
  await assertFails(setDoc(doc(fs(u), `users/${u}`), { credits: 999 }));
  await assertFails(setDoc(doc(fs("other"), `users/${u}`), { fcmToken: "t" }));
  await assertFails(setDoc(doc(fs(null), `users/${u}`), { fcmToken: "t" }));
  await assertSucceeds(setDoc(doc(fs(u), `users/${u}`), { fcmToken: "t" }));
  await seed({ [`users/${u}`]: { fcmToken: "t", credits: 3, refusals: 4, handle: "moth", marketTerms: 1 } });
  for (const change of [{ credits: 999 }, { refusals: 0 }, { handle: "x" }, { marketTerms: 9 }, { fcmToken: "n", credits: 999 }, { handleReleasing: [] }]) {
    await assertFails(updateDoc(doc(fs(u), `users/${u}`), change));
  }
  await assertFails(setDoc(doc(fs(u), `users/${u}`), { fcmToken: "n" })); // a full overwrite drops credits/refusals
  await assertFails(deleteDoc(doc(fs(u), `users/${u}`)));
  await assertSucceeds(updateDoc(doc(fs(u), `users/${u}`), { fcmToken: "n" }));
  await assertSucceeds(getDoc(doc(fs(u), `users/${u}`)));
  await assertFails(getDoc(doc(fs("other"), `users/${u}`)));
  await assertFails(getDoc(doc(fs(null), `users/${u}`)));
  await assertFails(getDocs(collection(fs(u), "users")));
});

test("audit: sceneJobs are read by their owner only, listed only by own uid, written by nobody", async () => {
  const id = randomUUID();
  await seed({ [`sceneJobs/${id}`]: { uid: "u1", status: "done" } });
  await assertSucceeds(getDoc(doc(fs("u1"), `sceneJobs/${id}`)));
  await assertFails(getDoc(doc(fs("u2"), `sceneJobs/${id}`)));
  await assertFails(getDoc(doc(fs(null), `sceneJobs/${id}`)));
  await assertFails(getDocs(collection(fs("u1"), "sceneJobs")));
  await assertSucceeds(getDocs(query(collection(fs("u1"), "sceneJobs"), where("uid", "==", "u1"))));
  await assertFails(updateDoc(doc(fs("u1"), `sceneJobs/${id}`), { status: "failed" }));
  await assertFails(setDoc(doc(fs("u1"), `sceneJobs/${randomUUID()}`), { uid: "u1" }));
  await assertFails(deleteDoc(doc(fs("u1"), `sceneJobs/${id}`)));
});

test("audit: purchases, deletedAccounts, sceneReports, config/pricing, config/feedback, feedbackStats, jobs of others are closed", async () => {
  await seed({
    "purchases/p1": { uid: "u1" },
    "deletedAccounts/u1": { at: 1 },
    "sceneReports/r1": { uid: "u1" },
    "sceneReports/r1/by/u1": { uid: "u1" },
    "config/pricing": { creditsPerFrame: 1 },
    "config/feedback": { maxNewPerDay: 1 },
    "jobs/j1": { uid: "u2" },
  });
  for (const path of ["purchases/p1", "deletedAccounts/u1", "sceneReports/r1", "sceneReports/r1/by/u1", "config/pricing", "config/feedback", "jobs/j1"]) {
    await assertFails(getDoc(doc(fs("u1"), path)));
    await assertFails(getDoc(doc(fs(null), path)));
    await assertFails(setDoc(doc(fs("u1"), path), { uid: "u1" }));
  }
  await assertFails(setDoc(doc(fs("u1"), "config/app"), { minVersion: 999 }));
  await assertFails(setDoc(doc(fs("u1"), "listings/x"), { status: "live" }));
});

const putFile = (uid: string | null, path: string, size: number, contentType?: string) =>
  uploadBytes(ref(st(uid), path), new Uint8Array(size), contentType ? { contentType } : undefined);

test("audit: uploads/{uid}/{jobId}: own uid, once, image, under 10 MiB, never read back", async () => {
  const path = `uploads/u1/${randomUUID()}`;
  await assertFails(putFile("u2", path, 10, "image/jpeg"));
  await assertFails(putFile(null, path, 10, "image/jpeg"));
  await assertFails(putFile("u1", path, 10, "application/octet-stream"));
  await assertFails(putFile("u1", path, 10 * MIB, "image/jpeg"));
  await assertFails(putFile("u1", `uploads/u1/../u2/${randomUUID()}`, 10, "image/jpeg"));
  await assertFails(putFile("u1", "uploads/u1/not-a-uuid", 10, "image/jpeg"));
  await assertSucceeds(putFile("u1", path, 10, "image/jpeg"));
  // `allow create` alone doesn't stop an overwrite in Storage, so the rule adds `resource == null`: the photo can't be
  // swapped after startSceneJob checked it (the app reads a refused second upload as already uploaded)
  await assertFails(putFile("u1", path, 10, "image/jpeg"));
  await assertFails(getBytes(ref(st("u1"), path)));
});

test("audit: results are read by their owner only; sceneData is closed; nobody writes either", async () => {
  const job = randomUUID();
  await env.withSecurityRulesDisabled(async (ctx) => {
    await uploadBytes(ref(ctx.storage() as Any, `results/u1/${job}/r1.doompet`), new Uint8Array(4));
    await uploadBytes(ref(ctx.storage() as Any, `sceneData/u1/${job}/plan.json`), new Uint8Array(4));
  });
  await assertSucceeds(getBytes(ref(st("u1"), `results/u1/${job}/r1.doompet`)));
  await assertFails(getBytes(ref(st("u2"), `results/u1/${job}/r1.doompet`)));
  await assertFails(getBytes(ref(st(null), `results/u1/${job}/r1.doompet`)));
  await assertFails(listAll(ref(st("u2"), `results/u1/${job}`)));
  await assertFails(putFile("u1", `results/u1/${job}/r2.doompet`, 4));
  await assertFails(getBytes(ref(st("u1"), `sceneData/u1/${job}/plan.json`)));
  await assertFails(putFile("u1", `sceneData/u1/${job}/plan.json`, 4));
});
