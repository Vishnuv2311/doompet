import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { strFromU8, unzipSync } from "fflate";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { cleanUpScenes, quote, runRedo, startRedo, startScene, STALE_RUNNING_MS, sweep } from "../../sceneJobs";
import { goodPlan } from "../planFixture";
import { redoSources } from "../../scenePlan";
import { aborted, bucket, dataFiles, db, drain, fakeDeps, fileExists, flakyBucket, hookedDb, jobOf, madeScene, newUser, png, repainted, setRate, sheetScene, START_PRICES, uploadPhoto, userOf } from "./fakes";

const DAY = 24 * 3600_000;
const rejects = (p: Promise<unknown>, code: string) => assert.rejects(p, (e: { code?: string }) => e.code === code);
const packOf = async (path: string) => unzipSync((await bucket.file(path).download())[0]);

function ask(jobId: string, over: Record<string, unknown> = {}) {
  return { jobId, redoId: randomUUID(), frames: [1, 2, 3], credits: 1, ...over };
}

test("a redo charges its frames at the rate, and refuses a changed price", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  await startRedo(fake.deps, uid, ask(jobId));
  assert.equal((await userOf(uid)).credits, credits - 1);
  assert.equal(fake.redos.length, 1);
  await drain(fake);
  await setRate(0.5);
  await assert.rejects(startRedo(fake.deps, uid, ask(jobId)), (e: { code: string; details: { credits: number } }) => e.code === "failed-precondition" && e.details.credits === 2);
  assert.equal((await userOf(uid)).credits, credits - 1);
});

test("the same redo id again doesn't charge again", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const req = ask(jobId);
  await startRedo(fake.deps, uid, req);
  assert.deepEqual(await startRedo(fake.deps, uid, req), { redoId: req.redoId });
  assert.equal((await userOf(uid)).credits, credits - 1);
  await drain(fake);
  assert.equal(fake.imageCalls.length, 3);
  await startRedo(fake.deps, uid, req);
  assert.equal((await userOf(uid)).credits, credits - 1);
  assert.equal((await jobOf(jobId)).revision, 2);
});

test("a second redo while one runs is refused", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  await startRedo(fake.deps, uid, ask(jobId));
  await rejects(startRedo(fake.deps, uid, ask(jobId)), "failed-precondition");
  assert.equal((await userOf(uid)).credits, credits - 1);
});

test("empty, duplicate, out-of-range and non-integer frames, and a note over 200 characters, are refused", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  for (const bad of [{ frames: [] }, { frames: [1, 1] }, { frames: [8] }, { frames: [-1] }, { frames: [1.5] }, { frames: "1" }, { note: "x".repeat(201) }, { note: 3 }, { redoId: "nope" }, { redoId: "-".repeat(36) }, { credits: 1.5 }]) {
    await rejects(startRedo(fake.deps, uid, ask(jobId, bad)), "invalid-argument");
  }
  assert.equal((await userOf(uid)).credits, credits);
});

test("a job not done, someone else's job, and a job past 30 days are refused", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  await rejects(startRedo(fake.deps, await newUser(10), ask(jobId)), "permission-denied");
  await rejects(startRedo(fake.deps, uid, ask(randomUUID())), "not-found");
  fake.state.now += 30 * DAY + 1000;
  await rejects(startRedo(fake.deps, uid, ask(jobId)), "failed-precondition");
  assert.equal((await userOf(uid)).credits, credits);

  await setRate(0.1);
  const other = fakeDeps();
  const newcomer = await newUser(10);
  const running = randomUUID();
  await startScene(other.deps, newcomer, { jobId: running, description: "a red car", style: "CLAY", frames: 8, hasPhoto: false, credits: 1, ultra: true });
  await rejects(startRedo(other.deps, newcomer, ask(running)), "failed-precondition");
});

test("a paused account can't start a redo, and too few credits are refused", async () => {
  const { fake, uid, jobId } = await madeScene();
  await db.collection("users").doc(uid).update({ credits: 0 });
  await rejects(startRedo(fake.deps, uid, ask(jobId)), "resource-exhausted");
  await db.collection("users").doc(uid).update({ credits: 10, refusals: 5 });
  await rejects(startRedo(fake.deps, uid, ask(jobId)), "permission-denied");
});

test("a redo remakes only those frames and raises the revision", async () => {
  const { fake, uid, jobId } = await madeScene();
  const before = await packOf((await jobOf(jobId)).packPath);
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    return repainted();
  };
  await startRedo(fake.deps, uid, ask(jobId, { frames: [1, 3], credits: 1 }));
  await drain(fake);
  assert.equal(fake.imageCalls.length, 2);
  const job = await jobOf(jobId);
  assert.equal(job.revision, 2);
  assert.equal(job.packPath, `results/${uid}/${jobId}/r2.doompet`);
  assert.equal(job.redo.status, "done");
  assert.equal(await fileExists(`results/${uid}/${jobId}/r1.doompet`), false);
  const after = await packOf(job.packPath);
  assert.equal(JSON.parse(strFromU8(after["manifest.json"])).id, jobId);
  assert.equal(JSON.parse(strFromU8(after["manifest.json"])).revision, 2);
  assert.deepEqual(after["scene.json"], before["scene.json"]);
  for (let id = 0; id < 8; id++) {
    const name = `f00${id}.webp`;
    assert.equal(Buffer.compare(after[name], before[name]) !== 0, id === 1 || id === 3, name);
  }
  assert.deepEqual(fake.notes, [{ uid, jobId, status: "done" }]);
  assert.deepEqual((await dataFiles(uid, jobId)).filter((f) => f.includes("/redo/")), []);
  // A later redo builds on this one's frames
  await startRedo(fake.deps, uid, ask(jobId, { frames: [2], credits: 1 }));
  await drain(fake);
  const third = await packOf((await jobOf(jobId)).packPath);
  assert.deepEqual(third["f001.webp"], after["f001.webp"]);
});

test("each remade frame edits its sources, guided by its neighbours", async () => {
  const { fake, uid, jobId } = await madeScene();
  await startRedo(fake.deps, uid, ask(jobId, { frames: [2], credits: 1, note: "keep the same face" }));
  await drain(fake);
  const [call] = fake.imageCalls;
  const plan = goodPlan(8);
  const want = await Promise.all(redoSources(plan, 2).map(async (id) => (await bucket.file(`sceneData/${uid}/${jobId}/src/f00${id}.png`).download())[0]));
  assert.deepEqual(call.sources, want);
  assert.equal(call.sources.length, 3);
  assert.match(call.prompt, /keep the same face/);
  assert.match(call.prompt, /PROMPT-move 2/);
  assert.equal(call.uid, uid);
});

test("a refused note: failed, refusals +1, refunded, nothing made", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const before = (await jobOf(jobId)).packPath;
  fake.deps.flagged = async (input) => input.text !== undefined;
  await startRedo(fake.deps, uid, ask(jobId, { note: "something bad" }));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "failed");
  assert.equal(job.redo.refunded, true);
  assert.equal(job.status, "done");
  assert.equal(job.packPath, before);
  assert.equal(fake.imageCalls.length, 0);
  const user = await userOf(uid);
  assert.equal(user.refusals, 1);
  assert.equal(user.credits, credits);
});

test("losing races on the job's document doesn't fail a redo or pay twice", async () => {
  const { fake, uid, jobId } = await madeScene();
  await startRedo(fake.deps, uid, ask(jobId));
  fake.deps.db = hookedDb(async (call) => {
    if (call === 3 || call === 4) throw aborted();
  });
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "done");
  assert.equal(job.revision, 2);
  assert.equal(fake.imageCalls.length, ask(jobId).frames.length);
});

test("a remade picture refused for violence alone: no refund, no strike, the old pack stays", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const before = await jobOf(jobId);
  fake.deps.flagged = async (input) => (input.image !== undefined ? "violence" : false);
  await startRedo(fake.deps, uid, ask(jobId));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "failed");
  assert.equal(job.redo.refunded, false);
  assert.equal(job.packPath, before.packPath);
  const user = await userOf(uid);
  assert.equal(user.refusals ?? 0, 0);
  assert.equal(user.credits, credits - 1);
});

test("a remade picture refused: no refund, refusals +1, the old pack stays", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const before = await jobOf(jobId);
  fake.deps.flagged = async (input) => input.image !== undefined;
  await startRedo(fake.deps, uid, ask(jobId));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "failed");
  assert.equal(job.redo.refunded, false);
  assert.equal(job.packPath, before.packPath);
  assert.equal(job.revision, 1);
  assert.equal(await fileExists(before.packPath), true);
  const user = await userOf(uid);
  assert.equal(user.refusals, 1);
  assert.equal(user.credits, credits - 1);
});

test("a frame that keeps failing: full refund, and the old pack, revision and frames stay", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const before = await jobOf(jobId);
  const [oldFrame] = await bucket.file(`sceneData/${uid}/${jobId}/frames/f001.webp`).download();
  let good = 1;
  fake.deps.image = async () => {
    if (good-- > 0) return repainted();
    throw new Error("server error");
  };
  await startRedo(fake.deps, uid, ask(jobId));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "failed");
  assert.equal(job.redo.refunded, true);
  assert.equal(job.revision, 1);
  assert.equal(job.packPath, before.packPath);
  assert.equal((await userOf(uid)).credits, credits);
  assert.deepEqual((await bucket.file(`sceneData/${uid}/${jobId}/frames/f001.webp`).download())[0], oldFrame);
  assert.deepEqual((await dataFiles(uid, jobId)).filter((f) => f.includes("/redo/")), []);
  assert.deepEqual(fake.notes, [{ uid, jobId, status: "failed" }]);
  // The scene can still be redone afterwards
  fake.deps.image = async () => png();
  await startRedo(fake.deps, uid, ask(jobId));
  await drain(fake);
  assert.equal((await jobOf(jobId)).revision, 2);
});

test("a storage blip doesn't fail a redo or pay for a frame twice", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const flaky = flakyBucket(3);
  fake.deps.bucket = flaky.bucket;
  await startRedo(fake.deps, uid, ask(jobId));
  await drain(fake);
  assert.ok(flaky.blips() > 3, String(flaky.blips()));
  assert.equal((await jobOf(jobId)).revision, 2);
  assert.equal(fake.imageCalls.length, 3);
  assert.equal((await userOf(uid)).credits, credits - 1);
});

test("redo retries a minute apart queue it once; one 10 minutes on queues it again", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const req = ask(jobId);
  await startRedo(fake.deps, uid, req);
  fake.state.now += 60_000;
  await startRedo(fake.deps, uid, req);
  assert.equal(fake.redos.length, 1);
  fake.state.now += 10 * 60_000;
  await startRedo(fake.deps, uid, req);
  assert.equal(fake.redos.length, 2);
  assert.equal((await userOf(uid)).credits, credits - 1);
});

test("a redo whose queueing failed is queued by the retry, and charged once", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const req = ask(jobId);
  const queue = fake.deps.enqueueRedo;
  fake.deps.enqueueRedo = async () => {
    throw new Error("queue down");
  };
  await assert.rejects(startRedo(fake.deps, uid, req));
  fake.deps.enqueueRedo = queue;
  await startRedo(fake.deps, uid, req);
  assert.equal((await userOf(uid)).credits, credits - 1);
  assert.equal(fake.redos.length, 1);
  await drain(fake);
  assert.equal((await jobOf(jobId)).revision, 2);
});

test("a redo's continuation that can't be queued fails at once with a refund", async () => {
  const { fake, uid, jobId, credits } = await madeScene(40);
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    fake.state.now += 9 * 60_000;
    return png();
  };
  const frames = Array.from({ length: 30 }, (_, i) => i + 1);
  await startRedo(fake.deps, uid, ask(jobId, { frames, credits: 3 }));
  fake.deps.enqueueRedo = async () => {
    throw new Error("queue down");
  };
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "failed");
  assert.equal(job.redo.refunded, true);
  assert.equal(job.revision, 1);
  assert.equal((await userOf(uid)).credits, credits);
});

test("a duplicate redo task does nothing", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const req = ask(jobId);
  await startRedo(fake.deps, uid, req);
  await runRedo(fake.deps, jobId, randomUUID());
  assert.equal(fake.imageCalls.length, 0);
  await drain(fake);
  await runRedo(fake.deps, jobId, req.redoId);
  assert.equal(fake.imageCalls.length, 3);
  assert.equal((await jobOf(jobId)).revision, 2);
  assert.equal((await userOf(uid)).credits, credits - 1);
});

test("a redo past the time limit carries on in the next run without paying twice", async () => {
  const { fake, uid, jobId } = await madeScene(40);
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    fake.state.now += 9 * 60_000;
    return png();
  };
  const frames = Array.from({ length: 30 }, (_, i) => i + 1);
  await startRedo(fake.deps, uid, ask(jobId, { frames, credits: 3 }));
  const task = fake.redos.shift()!;
  await runRedo(fake.deps, task.jobId, task.redoId);
  assert.equal((await jobOf(jobId)).redo.status, "queued");
  assert.equal(fake.redos.length, 1);
  await drain(fake);
  assert.equal((await jobOf(jobId)).revision, 2);
  assert.equal(fake.imageCalls.length, 30);
});

test("the sweep fails a stuck redo and refunds once, and a late finisher can't deliver", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  await startRedo(fake.deps, uid, ask(jobId));
  await db.collection("sceneJobs").doc(jobId).update({ "redo.status": "running", "redo.heartbeatAt": Timestamp.fromMillis(fake.state.now - STALE_RUNNING_MS - 1000) });
  await sweep(fake.deps);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  assert.equal(job.redo.status, "failed");
  assert.equal(job.redo.refunded, true);
  assert.equal((await userOf(uid)).credits, credits);
  await sweep(fake.deps);
  assert.equal((await userOf(uid)).credits, credits);
  await drain(fake);
  assert.equal((await jobOf(jobId)).revision, 1);
  assert.equal(fake.imageCalls.length, 0);
});

test("a run the sweep gave up on stops without touching the pack", async () => {
  const { fake, uid, jobId, credits } = await madeScene();
  const packPath = (await jobOf(jobId)).packPath;
  let calls = 0;
  let release = () => {};
  const held = new Promise<void>((go) => (release = go));
  fake.deps.image = async () => {
    if (++calls > 1) {
      await held;
      return png();
    }
    fake.state.now += STALE_RUNNING_MS + 60_000;
    await sweep(fake.deps);
    release();
    return png();
  };
  await startRedo(fake.deps, uid, ask(jobId));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "failed");
  assert.equal(job.packPath, packPath);
  assert.equal(job.revision, 1);
  assert.equal((await userOf(uid)).credits, credits);
  assert.deepEqual((await dataFiles(uid, jobId)).filter((f) => f.includes("/redo/")), []);
});

test("clean-up deletes the photo at 7 days and keeps the rest", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const jobId = randomUUID();
  await uploadPhoto(uid, jobId, await png());
  await startScene(fake.deps, uid, { jobId, description: "", style: "CLAY", frames: 8, hasPhoto: true, credits: 1, ultra: true });
  await drain(fake);
  fake.state.now += 6 * DAY;
  await cleanUpScenes(fake.deps);
  assert.equal(await fileExists(`uploads/${uid}/${jobId}`), true);
  fake.state.now += DAY + 1000;
  await cleanUpScenes(fake.deps);
  assert.equal(await fileExists(`uploads/${uid}/${jobId}`), false);
  const job = await jobOf(jobId);
  assert.equal(await fileExists(job.packPath), true);
  assert.ok((await dataFiles(uid, jobId)).length > 0);
});

test("clean-up deletes the data, the pack and the job at 30 days", async () => {
  const { fake, uid, jobId } = await madeScene();
  const { packPath } = await jobOf(jobId);
  fake.state.now += 30 * DAY - 1000;
  await cleanUpScenes(fake.deps);
  assert.equal(await fileExists(packPath), true);
  fake.state.now += 2000;
  assert.ok((await cleanUpScenes(fake.deps)) >= 1);
  assert.equal(await fileExists(packPath), false);
  assert.deepEqual(await dataFiles(uid, jobId), []);
  assert.equal((await db.collection("sceneJobs").doc(jobId).get()).exists, false);
});

test("clean-up leaves a job that's still running, and one with a redo running", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const jobId = randomUUID();
  await startScene(fake.deps, uid, { jobId, description: "a red car", style: "CLAY", frames: 8, hasPhoto: false, credits: 1, ultra: true });
  await db.collection("sceneJobs").doc(jobId).update({ status: "running" });
  fake.state.now += 31 * DAY;
  await cleanUpScenes(fake.deps);
  assert.equal((await db.collection("sceneJobs").doc(jobId).get()).exists, true);

  const made = await madeScene();
  await startRedo(made.fake.deps, made.uid, ask(made.jobId));
  made.fake.state.now += 31 * DAY;
  await cleanUpScenes(made.fake.deps);
  assert.equal((await db.collection("sceneJobs").doc(made.jobId).get()).exists, true);
});

// The free fix

const refusedWith = (credits: number) => (e: { code: string; details: { credits: number } }) => e.code === "failed-precondition" && e.details.credits === credits;

test("free fix: 2 frames are free and spend it", async () => {
  const { fake, uid, jobId, credits } = await sheetScene();
  assert.equal((await quote(fake.deps, uid, { frames: 2, redo: true, jobId })).credits, 0);
  await startRedo(fake.deps, uid, ask(jobId, { frames: [1, 2], credits: 0 }));
  assert.equal((await userOf(uid)).credits, credits);
  assert.equal((await jobOf(jobId)).freeFixUsed, true);
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "done");
  assert.equal(job.revision, 2);
  assert.equal(fake.imageCalls.length, 2);
});

test("free fix: 5 frames pay for 2", async () => {
  const { fake, uid, jobId, credits } = await sheetScene();
  assert.equal((await quote(fake.deps, uid, { frames: 5, redo: true, jobId })).credits, 1);
  await startRedo(fake.deps, uid, ask(jobId, { frames: [1, 2, 3, 4, 5], credits: 1 }));
  assert.equal((await userOf(uid)).credits, credits - 1);
});

test("free fix: one use spends it, so the next fix pays in full", async () => {
  const { fake, uid, jobId, credits } = await sheetScene();
  await startRedo(fake.deps, uid, ask(jobId, { frames: [1], credits: 0 }));
  await drain(fake);
  assert.equal((await quote(fake.deps, uid, { frames: 1, redo: true, jobId })).credits, 1);
  await assert.rejects(startRedo(fake.deps, uid, ask(jobId, { frames: [2], credits: 0 })), refusedWith(1));
  assert.equal((await userOf(uid)).credits, credits);
  await startRedo(fake.deps, uid, ask(jobId, { frames: [2], credits: 1 }));
  assert.equal((await userOf(uid)).credits, credits - 1);
});

test("free fix: it needs no credits", async () => {
  const { fake, uid, jobId } = await sheetScene(8, 1);
  assert.equal((await userOf(uid)).credits, 0);
  await startRedo(fake.deps, uid, ask(jobId, { frames: [1], credits: 0 }));
  assert.equal((await jobOf(jobId)).redo.status, "queued");
});

test("free fix: the paid part still needs its credits", async () => {
  const { fake, uid, jobId } = await sheetScene(8, 1);
  await rejects(startRedo(fake.deps, uid, ask(jobId, { frames: [1, 2, 3, 4, 5], credits: 1 })), "resource-exhausted");
  assert.notEqual((await jobOf(jobId)).freeFixUsed, true);
});

test("a redo quote needs the job and its owner", async () => {
  const { fake, uid, jobId } = await sheetScene();
  await rejects(quote(fake.deps, uid, { frames: 1, redo: true }), "invalid-argument");
  await rejects(quote(fake.deps, "someone-else", { frames: 1, redo: true, jobId }), "permission-denied");
  await rejects(quote(fake.deps, uid, { frames: 1, redo: true, jobId: randomUUID() }), "not-found");
});

test("free fix: a failed one comes back, with no credits reported returned", async () => {
  const { fake, uid, jobId, credits } = await sheetScene();
  fake.deps.image = async () => {
    throw new Error("server error");
  };
  await startRedo(fake.deps, uid, ask(jobId, { frames: [1], credits: 0 }));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "failed");
  assert.equal(job.redo.refunded, false);
  assert.equal(job.freeFixUsed, false);
  assert.equal((await userOf(uid)).credits, credits);
  assert.equal((await quote(fake.deps, uid, { frames: 1, redo: true, jobId })).credits, 0);
});

test("free fix: a failed part-paid one gives both back", async () => {
  const { fake, uid, jobId, credits } = await sheetScene();
  fake.deps.image = async () => {
    throw new Error("server error");
  };
  await startRedo(fake.deps, uid, ask(jobId, { frames: [1, 2, 3, 4, 5], credits: 1 }));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.refunded, true);
  assert.equal(job.freeFixUsed, false);
  assert.equal((await userOf(uid)).credits, credits);
});

test("free fix: one refused after a billed picture stays spent", async () => {
  const { fake, uid, jobId, credits } = await sheetScene();
  fake.deps.flagged = async (input) => input.image !== undefined;
  await startRedo(fake.deps, uid, ask(jobId, { frames: [1], credits: 0 }));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "failed");
  assert.equal(job.redo.refunded, false);
  assert.equal(job.freeFixUsed, true);
  assert.equal((await userOf(uid)).credits, credits);
});

test("an Ultra scene has no free fix", async () => {
  const { fake, uid, jobId } = await madeScene();
  assert.equal((await quote(fake.deps, uid, { frames: 1, redo: true, jobId })).credits, 1);
  await assert.rejects(startRedo(fake.deps, uid, ask(jobId, { frames: [1], credits: 0 })), refusedWith(1));
});

test("a job made before sheets existed has no free fix", async () => {
  const { fake, uid, jobId } = await sheetScene();
  await db.collection("sceneJobs").doc(jobId).update({ ultra: FieldValue.delete() });
  assert.equal((await quote(fake.deps, uid, { frames: 1, redo: true, jobId })).credits, 1);
});

test("free frames at 0 turn it off", async () => {
  const { freeFixFrames: _, ...noFree } = START_PRICES;
  const { fake, uid, jobId } = await sheetScene(8, 100, noFree);
  assert.equal((await quote(fake.deps, uid, { frames: 1, redo: true, jobId })).credits, 1);
});
