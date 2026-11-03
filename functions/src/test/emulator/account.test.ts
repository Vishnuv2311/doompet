import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { deleteAccount, grantPurchase, SWEEP_AFTER_MS, sweepDeleted, voidPurchase } from "../../account";
import { startRedo, startScene } from "../../sceneJobs";
import { bucket, db, drain, fakeDeps, fileExists, newUser, png, setRate, uploadPhoto } from "./fakes";

const deps = (fake = fakeDeps(), deleteUser = async (_uid: string) => {}) => ({ ...fake.deps, deleteUser });

// One of each thing the server keeps under a uid
async function seed(uid: string) {
  await db.collection("sceneJobs").doc(randomUUID()).set({ uid, status: "done" });
  await db.collection("jobs").doc(randomUUID()).set({ uid, status: "done" });
  await uploadPhoto(uid, "a", await png());
  await bucket.file(`results/${uid}/a/r1.doompet`).save(Buffer.from("pack"), { resumable: false });
  await bucket.file(`sceneData/${uid}/a/plan.json`).save(Buffer.from("{}"), { resumable: false });
}

test("deletes the account's documents, files and sign-in, and keeps its purchases", async () => {
  const uid = await newUser(9, { fcmToken: "t", refusals: 2 });
  const other = await newUser(4);
  await seed(uid); await seed(other);
  await db.collection("purchases").doc(`p-${uid}`).set({ uid, productId: "credits_5", credits: 5, orderId: "GPA.1", voided: false });
  const gone: string[] = [];
  assert.deepEqual(await deleteAccount(deps(fakeDeps(), async (u) => { gone.push(u); }), uid), { deleted: true });
  assert.equal((await db.collection("users").doc(uid).get()).exists, false);
  assert.equal((await db.collection("sceneJobs").where("uid", "==", uid).get()).size, 0);
  assert.equal((await db.collection("jobs").where("uid", "==", uid).get()).size, 0);
  for (const p of [`uploads/${uid}/a`, `results/${uid}/a/r1.doompet`, `sceneData/${uid}/a/plan.json`]) assert.equal(await fileExists(p), false);
  assert.deepEqual(gone, [uid]);
  assert.equal((await db.collection("purchases").doc(`p-${uid}`).get()).get("uid"), uid);
  // Nobody else's
  assert.equal((await db.collection("users").doc(other).get()).exists, true);
  assert.equal(await fileExists(`results/${other}/a/r1.doompet`), true);
});

test("a second call succeeds, even once the sign-in is already gone", async () => {
  const uid = await newUser(1);
  await deleteAccount(deps(), uid);
  const notFound = async () => { throw Object.assign(new Error("no user"), { code: "auth/user-not-found" }); };
  assert.deepEqual(await deleteAccount(deps(fakeDeps(), notFound), uid), { deleted: true });
});

test("a failed sign-in delete rejects, and the retry finishes it", async () => {
  const uid = await newUser(1);
  await seed(uid);
  const down = async () => { throw Object.assign(new Error("unavailable"), { code: "auth/internal-error" }); };
  await assert.rejects(deleteAccount(deps(fakeDeps(), down), uid));
  const gone: string[] = [];
  await deleteAccount(deps(fakeDeps(), async (u) => { gone.push(u); }), uid);
  assert.deepEqual(gone, [uid]);
});

test("a scene running when the account goes stops, refunds nothing, and its late files go in the sweep", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const jobId = randomUUID();
  await startScene(fake.deps, uid, { jobId, description: "a pigeon", style: "CARTOON", frames: 8, hasPhoto: false, credits: 1, ultra: true });
  let first = true;
  fake.deps.image = async () => {
    if (first) { first = false; await deleteAccount(deps(fake), uid); }
    return png();
  };
  await drain(fake);
  assert.equal((await db.collection("users").doc(uid).get()).exists, false);   // no refund brought it back
  assert.equal((await db.collection("sceneJobs").doc(jobId).get()).exists, false);
  assert.equal(fake.notes.some((n) => n.status === "done"), false);
  // A frame another call saved just before its heartbeat found the job gone
  const late = `sceneData/${uid}/${jobId}/frames/late.webp`;
  await bucket.file(late).save(await png(), { resumable: false });
  assert.equal(await fileExists(late), true);
  assert.equal(await sweepDeleted(deps(fake)), 0);                             // too soon
  assert.equal(await fileExists(late), true);
  fake.state.now += SWEEP_AFTER_MS + 1000;
  assert.ok((await sweepDeleted(deps(fake))) >= 1);                         // earlier tests' tombstones may go too
  for (const prefix of [`results/${uid}/`, `sceneData/${uid}/`, `uploads/${uid}/`]) assert.equal((await bucket.getFiles({ prefix }))[0].length, 0);
  assert.equal((await db.collection("deletedAccounts").doc(uid).get()).exists, false);
});

test("a voided purchase of a deleted account is marked and makes no balance", async () => {
  const uid = await newUser(5);
  await db.collection("purchases").doc(`v-${uid}`).set({ uid, productId: "credits_5", credits: 5, voided: false });
  await deleteAccount(deps(), uid);
  assert.equal(await voidPurchase(db, `v-${uid}`), 1);
  assert.equal((await db.collection("purchases").doc(`v-${uid}`).get()).get("voided"), true);
  assert.equal((await db.collection("users").doc(uid).get()).exists, false);
  assert.equal(await voidPurchase(db, `v-${uid}`), 0);
});

test("a voided purchase of a live account takes its credits back", async () => {
  const uid = await newUser(5);
  await db.collection("purchases").doc(`w-${uid}`).set({ uid, productId: "credits_5", credits: 5, voided: false });
  assert.equal(await voidPurchase(db, `w-${uid}`), 1);
  assert.equal((await db.collection("users").doc(uid).get()).get("credits"), 0);
});

// A sign-in token outlives the deletion by up to an hour, perhaps on another phone
test("a deleted account can't buy credits, start a scene or fix one, and nothing is made", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  await deleteAccount(deps(fake), uid);
  const signedOut = (e: { code?: string }) => e.code === "unauthenticated";
  await assert.rejects(grantPurchase(db, uid, `g-${uid}`, { productId: "credits_5", credits: 5, orderId: "GPA.2" }), signedOut);
  const jobId = randomUUID();
  await assert.rejects(startScene(fake.deps, uid, { jobId, description: "a pigeon", style: "CARTOON", frames: 8, hasPhoto: false, credits: 1, ultra: true }), signedOut);
  await assert.rejects(startRedo(fake.deps, uid, { jobId, redoId: randomUUID(), frames: [0], credits: 1 }), signedOut);
  assert.equal((await db.collection("purchases").doc(`g-${uid}`).get()).exists, false);
  assert.equal((await db.collection("users").doc(uid).get()).exists, false);
  assert.equal((await db.collection("sceneJobs").doc(jobId).get()).exists, false);
  assert.equal(fake.scenes.length + fake.redos.length, 0);
});

test("a live account's purchase is granted once", async () => {
  const uid = await newUser(1);
  const sale = { productId: "credits_5", credits: 5, orderId: "GPA.3" };
  assert.equal(await grantPurchase(db, uid, `h-${uid}`, sale), 5);
  assert.equal(await grantPurchase(db, uid, `h-${uid}`, sale), 0);
  assert.equal((await db.collection("users").doc(uid).get()).get("credits"), 6);
  assert.equal((await db.collection("purchases").doc(`h-${uid}`).get()).get("orderId"), "GPA.3");
});

test("a job and a push token written after the deletion go in the sweep, and a found job keeps the tombstone for another", async () => {
  const fake = fakeDeps();
  const uid = await newUser(3, { fcmToken: "t" });
  const gone: string[] = [];
  await deleteAccount(deps(fake), uid);
  // What a phone still signed in, or a call that slipped past, could leave
  const jobId = randomUUID();
  await db.collection("sceneJobs").doc(jobId).set({ uid, status: "queued" });
  await db.collection("users").doc(uid).set({ fcmToken: "t" });
  fake.state.now += SWEEP_AFTER_MS + 1000;
  await sweepDeleted(deps(fake, async (u) => { gone.push(u); }));
  assert.equal((await db.collection("sceneJobs").doc(jobId).get()).exists, false);
  assert.equal((await db.collection("users").doc(uid).get()).exists, false);
  assert.ok(gone.includes(uid));
  const stone = await db.collection("deletedAccounts").doc(uid).get();
  assert.equal(stone.exists, true);
  assert.equal((stone.get("at") as Timestamp).toMillis(), fake.state.now);
  fake.state.now += SWEEP_AFTER_MS + 1000;
  await sweepDeleted(deps(fake));
  assert.equal((await db.collection("deletedAccounts").doc(uid).get()).exists, false);
});
