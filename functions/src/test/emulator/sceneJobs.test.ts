import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { strFromU8, unzipSync } from "fflate";
import { Timestamp } from "firebase-admin/firestore";
import { sceneProblems } from "../../sceneCheck";
import { options, quote, startScene, sweep, runScene, RUN_MS, STALE_RUNNING_MS, STALE_QUEUED_MS } from "../../sceneJobs";
import { goodPlan } from "../planFixture";
import { aborted, bucket, dataFiles, db, drain, fakeDeps, fileExists, flakyBucket, hookedDb, jobOf, newUser, patchy, png, setPricing, setRate, uploadPhoto, userOf } from "./fakes";

const start = (uid: string, over: Record<string, unknown> = {}) => ({ jobId: randomUUID(), description: "a pigeon", style: "CARTOON", frames: 8, hasPhoto: false, credits: 1, ultra: true, ...over });
const rejects = (p: Promise<unknown>, code: string) => assert.rejects(p, (e: { code?: string }) => e.code === code);
const stale = (ms: number, now: number) => Timestamp.fromMillis(now - ms - 1000);

// Starts a job at 0.1 credits a frame (8 frames: 1 credit) and returns everything a test looks at
async function started(frames = 8, balance = 10) {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(balance);
  const credits = Math.ceil(frames * 0.1);
  const req = start(uid, { frames, credits });
  await startScene(fake.deps, uid, req);
  return { fake, uid, jobId: req.jobId, credits, balance };
}

// quote and start

test("a quote uses the current rate; no rate refuses", async () => {
  const { deps } = fakeDeps();
  await setRate(0.1);
  assert.deepEqual(await quote(deps, "u", { frames: 31 }), { frames: 31, credits: 4 });
  await rejects(quote(deps, "u", { frames: 1 }), "invalid-argument");
  await rejects(quote(deps, "u", { frames: 301 }), "invalid-argument");
  await rejects(quote(deps, "u", { frames: 2.5 }), "invalid-argument");
  await setRate("cheap");
  await rejects(quote(deps, "u", { frames: 8 }), "failed-precondition");
  await db.collection("config").doc("pricing").delete();
  await rejects(quote(deps, "u", { frames: 8 }), "failed-precondition");
});

const START_RATES = { creditsPerSheetFrame: 0.05, creditsPerFrame: 0.2, creditsPerRedoFrame: 0.2 };

test("ultra picks the rate, and absent means sheets", async () => {
  await setPricing(START_RATES);
  const { deps } = fakeDeps();
  const credits = async (frames: number, ultra?: boolean) => (await quote(deps, "u", { frames, ultra })).credits;
  assert.deepEqual([await credits(10), await credits(20), await credits(30)], [1, 1, 2]);
  assert.deepEqual([await credits(10, true), await credits(20, true), await credits(30, true)], [2, 4, 6]);
  assert.equal(await credits(30, false), 2);
});

test("changing a rate changes the next quote and makes a stale price refuse", async () => {
  await setPricing(START_RATES);
  const fake = fakeDeps();
  const uid = await newUser(10);
  assert.equal((await quote(fake.deps, uid, { frames: 20 })).credits, 1);
  await setPricing({ ...START_RATES, creditsPerSheetFrame: 0.1 });
  assert.equal((await quote(fake.deps, uid, { frames: 20 })).credits, 2);
  const req = start(uid, { frames: 20, credits: 1, ultra: false });
  await assert.rejects(startScene(fake.deps, uid, req), (e: { code: string; details: { credits: number } }) => e.code === "failed-precondition" && e.details.credits === 2);
  assert.equal((await userOf(uid)).credits, 10);
});

test("a missing rate refuses only the method that needs it", async () => {
  await setPricing({ creditsPerSheetFrame: 0.05 });
  const fake = fakeDeps();
  assert.equal((await quote(fake.deps, "u", { frames: 20 })).credits, 1);
  await rejects(quote(fake.deps, "u", { frames: 20, ultra: true }), "failed-precondition");
  await rejects(startScene(fake.deps, await newUser(10), start("", { frames: 20, credits: 4 })), "failed-precondition");
});

test("a job records its method and no images yet", async () => {
  await setPricing(START_RATES);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const sheets = start(uid, { frames: 20, credits: 1, ultra: undefined });
  const ultra = start(uid, { frames: 20, credits: 4, ultra: true });
  await startScene(fake.deps, uid, sheets);
  await startScene(fake.deps, uid, ultra);
  assert.deepEqual([(await jobOf(sheets.jobId)).ultra, (await jobOf(sheets.jobId)).images], [false, 0]);
  assert.deepEqual([(await jobOf(ultra.jobId)).ultra, (await jobOf(ultra.jobId)).images], [true, 0]);
  assert.equal((await userOf(uid)).credits, 5);
});

test("ultra that isn't a boolean is refused", async () => {
  await setPricing(START_RATES);
  const fake = fakeDeps();
  const uid = await newUser(10);
  await rejects(startScene(fake.deps, uid, start(uid, { ultra: "yes" })), "invalid-argument");
});

test("options offer frame counts and offered packs, and no rates", async () => {
  await setPricing({
    ...START_RATES,
    frameStops: [30, 10, 20],
    defaultFrames: 20,
    packs: { credits_40: { credits: 40, offered: true }, credits_5: { credits: 5, offered: true }, old: { credits: 9, offered: false } },
    freeFixFrames: 3,
    freeSceneFrames: 10,
    waitMinutes: { "10": [2, 6] },
  });
  const answer = await options(fakeDeps().deps);
  assert.deepEqual(answer, {
    frameStops: [10, 20, 30],
    defaultFrames: 20,
    packs: [{ productId: "credits_5", credits: 5 }, { productId: "credits_40", credits: 40 }],
    freeFixFrames: 3,
    freeSceneFrames: 10,
    waitMinutes: { "10": [2, 6] },
  });
});

test("options survive a bad or missing document", async () => {
  const none = { frameStops: [], defaultFrames: null, packs: [], freeFixFrames: 0, freeSceneFrames: 0, waitMinutes: {} };
  await db.collection("config").doc("pricing").delete();
  assert.deepEqual(await options(fakeDeps().deps), none);
  await setPricing({ frameStops: "many", defaultFrames: "some", packs: 3 });
  assert.deepEqual(await options(fakeDeps().deps), none);
});

// The free first scene

const FREE = { creditsPerSheetFrame: 0.1, creditsPerFrame: 0.2, creditsPerRedoFrame: 0.2, freeSceneFrames: 10 };

test("a new account's first scene is free up to its frames, once", async () => {
  await setPricing(FREE);
  const fake = fakeDeps();
  const uid = await newUser(0);
  assert.deepEqual(await quote(fake.deps, uid, { frames: 10 }), { frames: 10, credits: 0, freeFrames: 10 });
  assert.deepEqual(await quote(fake.deps, uid, { frames: 20 }), { frames: 20, credits: 1, freeFrames: 10 });
  const req = start(uid, { frames: 10, credits: 0, ultra: false });
  await startScene(fake.deps, uid, req);
  const job = await jobOf(req.jobId);
  assert.deepEqual([job.price, job.freeFrames, job.status], [0, 10, "queued"]);
  assert.deepEqual(await userOf(uid), { credits: 0, freeSceneJob: req.jobId });
  assert.deepEqual(fake.scenes, [{ jobId: req.jobId, run: 1 }]);
  // Spent: the next scene costs the normal price
  assert.deepEqual(await quote(fake.deps, uid, { frames: 10 }), { frames: 10, credits: 1 });
  await assert.rejects(startScene(fake.deps, uid, start(uid, { frames: 10, credits: 0, ultra: false })),
    (e: { code: string; details: { credits: number } }) => e.code === "failed-precondition" && e.details.credits === 1);
  // The same start sent again is the same job, not a second free one
  await startScene(fake.deps, uid, req);
  assert.equal((await userOf(uid)).freeSceneJob, req.jobId);
});

test("a bigger first scene pays only for the frames past the free ones", async () => {
  await setPricing(FREE);
  const fake = fakeDeps();
  const uid = await newUser(5);
  const req = start(uid, { frames: 30, credits: 4, ultra: true });
  await startScene(fake.deps, uid, req);
  assert.deepEqual(await userOf(uid), { credits: 1, freeSceneJob: req.jobId });
  assert.deepEqual([(await jobOf(req.jobId)).price, (await jobOf(req.jobId)).freeFrames], [4, 10]);
});

test("no free frames in the settings: a first scene costs the normal price and records nothing", async () => {
  await setPricing({ ...FREE, freeSceneFrames: 0 });
  const fake = fakeDeps();
  const uid = await newUser(5);
  assert.deepEqual(await quote(fake.deps, uid, { frames: 10 }), { frames: 10, credits: 1 });
  const req = start(uid, { frames: 10, credits: 1, ultra: false });
  await startScene(fake.deps, uid, req);
  assert.deepEqual(await userOf(uid), { credits: 4 });
  assert.equal((await jobOf(req.jobId)).freeFrames, undefined);
});

test("a free scene that fails with a refund gives the free scene back", async () => {
  await setPricing(FREE);
  const fake = fakeDeps();
  const uid = await newUser(0);
  const req = start(uid, { frames: 10, credits: 0, ultra: false });
  await startScene(fake.deps, uid, req);
  await db.collection("sceneJobs").doc(req.jobId).update({ status: "running", heartbeatAt: stale(STALE_RUNNING_MS, fake.state.now) });
  await sweep(fake.deps);
  assert.equal((await jobOf(req.jobId)).refunded, true);
  assert.deepEqual(await userOf(uid), { credits: 0 });
  assert.equal((await quote(fake.deps, uid, { frames: 10 })).credits, 0);
});

test("a free scene refused after billing stays spent", async () => {
  await setPricing(FREE);
  const fake = fakeDeps();
  const uid = await newUser(0);
  // 8 frames made one at a time, all of them free
  const req = start(uid, { frames: 8, credits: 0 });
  await startScene(fake.deps, uid, req);
  fake.deps.flagged = async (input) => input.image !== undefined;
  await drain(fake);
  const job = await jobOf(req.jobId);
  assert.deepEqual([job.status, job.refunded], ["failed", false]);
  assert.equal((await userOf(uid)).freeSceneJob, req.jobId);
});

test("start charges the quoted price and queues once", async () => {
  const { fake, uid, jobId } = await started(60);
  assert.equal((await userOf(uid)).credits, 4);
  assert.deepEqual(fake.scenes, [{ jobId, run: 1 }]);
  const job = await jobOf(jobId);
  assert.equal(job.status, "queued");
  assert.equal(job.price, 6);
  assert.equal(job.uid, uid);
});

test("the same job id again doesn't charge again", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const req = start(uid, { frames: 60, credits: 6 });
  await startScene(fake.deps, uid, req);
  assert.deepEqual(await startScene(fake.deps, uid, req), { jobId: req.jobId });
  assert.equal((await userOf(uid)).credits, 4);
  // An immediate retry doesn't queue again: the first task was queued under 10 minutes ago
  assert.equal(fake.scenes.length, 1);
  await drain(fake);
  assert.equal(fake.imageCalls.length, 60);
  assert.equal((await userOf(uid)).credits, 4);
});

test("a changed rate refuses with the new price and charges nothing", async () => {
  await setRate(0.2);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const req = start(uid, { frames: 30, credits: 3 });
  await assert.rejects(startScene(fake.deps, uid, req), (e: { code: string; details: { credits: number } }) => e.code === "failed-precondition" && e.details.credits === 6);
  assert.equal((await userOf(uid)).credits, 10);
  assert.equal(fake.scenes.length, 0);
  assert.equal((await db.collection("sceneJobs").doc(req.jobId).get()).exists, false);
});

test("a missing, zero or non-numeric rate refuses and charges nothing", async () => {
  const fake = fakeDeps();
  const uid = await newUser(10);
  for (const rate of [0, -1, "0.1", null]) {
    await setRate(rate);
    await rejects(startScene(fake.deps, uid, start(uid)), "failed-precondition");
  }
  assert.equal((await userOf(uid)).credits, 10);
});

test("not enough credits, a paused account, and another user's job id are refused", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  await rejects(startScene(fake.deps, await newUser(0), start("")), "resource-exhausted");
  await rejects(startScene(fake.deps, await newUser(10, { refusals: 5 }), start("")), "permission-denied");
  const first = await newUser(10);
  const req = start(first);
  await startScene(fake.deps, first, req);
  await rejects(startScene(fake.deps, await newUser(10), req), "permission-denied");
});

test("frames outside 4..300, non-integers, a blank description with no photo, and an unknown style are refused", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(100);
  for (const bad of [{ frames: 3 }, { frames: 301 }, { frames: 8.5 }, { frames: "8" }, { description: "   " }, { description: "x".repeat(501) }, { style: "LASER" }, { style: "toString" }, { jobId: "nope" }, { jobId: "-".repeat(36) }, { hasPhoto: "yes" }, { credits: 1.5 }]) {
    await rejects(startScene(fake.deps, uid, start(uid, bad)), "invalid-argument");
  }
  assert.equal((await userOf(uid)).credits, 100);
});

test("hasPhoto needs the upload to exist, be an image and be under 10 MiB", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(100);
  await rejects(startScene(fake.deps, uid, start(uid, { hasPhoto: true })), "failed-precondition");
  const text = start(uid, { hasPhoto: true });
  await uploadPhoto(uid, text.jobId, Buffer.from("hello"), "text/plain");
  await rejects(startScene(fake.deps, uid, text), "invalid-argument");
  const big = start(uid, { hasPhoto: true });
  await uploadPhoto(uid, big.jobId, Buffer.alloc(10 * 1024 * 1024 + 1));
  await rejects(startScene(fake.deps, uid, big), "invalid-argument");
  const good = start(uid, { hasPhoto: true, description: "" });
  await uploadPhoto(uid, good.jobId, await png());
  await startScene(fake.deps, uid, good);
  assert.equal((await userOf(uid)).credits, 99);
});

// queueing

test("a start whose queueing failed is queued by the retry, and charged once", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const req = start(uid);
  const queue = fake.deps.enqueueScene;
  fake.deps.enqueueScene = async () => {
    throw new Error("queue down");
  };
  await assert.rejects(startScene(fake.deps, uid, req));
  fake.deps.enqueueScene = queue;
  await startScene(fake.deps, uid, req);
  assert.equal((await userOf(uid)).credits, 9);
  assert.deepEqual(fake.scenes, [{ jobId: req.jobId, run: 1 }]);
  await drain(fake);
  assert.equal((await jobOf(req.jobId)).status, "done");
});

test("retries a minute apart queue a start once; one 10 minutes on queues it again", async () => {
  const { fake, uid, jobId, credits } = await started();
  const req = start(uid, { jobId, credits });
  fake.state.now += 60_000;
  await startScene(fake.deps, uid, req);
  await startScene(fake.deps, uid, req);
  assert.equal(fake.scenes.length, 1);
  fake.state.now += 10 * 60_000;
  await startScene(fake.deps, uid, req);
  assert.deepEqual(fake.scenes, [{ jobId, run: 1 }, { jobId, run: 1 }]);
  assert.equal((await userOf(uid)).credits, 10 - credits);
});

test("a retried start doesn't queue a job that has already begun", async () => {
  const { fake, uid, jobId } = await started();
  const req = { jobId, description: "a pigeon", style: "CARTOON", frames: 8, hasPhoto: false, credits: 1 };
  await drain(fake);
  await startScene(fake.deps, uid, req);
  assert.deepEqual(fake.scenes, []);
});

test("a continuation whose queueing blips is queued on a retry", async () => {
  const { fake, jobId } = await started(40);
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    fake.state.now += 6 * 60_000;
    return png();
  };
  const queue = fake.deps.enqueueScene;
  let blips = 1;
  fake.deps.enqueueScene = async (data) => {
    if (blips-- > 0) throw new Error("queue blip");
    return queue(data);
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.length, 40);
});

test("a continuation that can't be queued fails at once with a refund, rather than waiting 6 hours", async () => {
  const { fake, jobId, uid, balance } = await started(40);
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    fake.state.now += 6 * 60_000;
    return png();
  };
  fake.deps.enqueueScene = async () => {
    throw new Error("queue down");
  };
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, true);
  assert.equal((await userOf(uid)).credits, balance);
  assert.deepEqual(fake.notes, [{ uid, jobId, status: "failed" }]);
});

// a good run

test("a run delivers a pack the format accepts, with no prompts in it", async () => {
  const { fake, uid, jobId } = await started();
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  assert.equal(job.revision, 1);
  assert.equal(job.framesDone, 8);
  assert.equal(job.framesTotal, 8);
  assert.equal(job.packPath, `results/${uid}/${jobId}/r1.doompet`);
  assert.deepEqual(fake.notes, [{ uid, jobId, status: "done" }]);
  const [pack] = await bucket.file(job.packPath).download();
  const files = unzipSync(pack);
  const scene = JSON.parse(strFromU8(files["scene.json"]));
  assert.deepEqual(sceneProblems(scene), []);
  for (const name of scene.frames) assert.ok(files[name]?.length > 0, name);
  assert.equal(JSON.parse(strFromU8(files["manifest.json"])).id, jobId);
  assert.equal(scene.about.description, "a pigeon");
  for (const [name, bytes] of Object.entries(files)) assert.ok(!Buffer.from(bytes).includes("PROMPT-"), name);
  assert.equal((await userOf(uid)).credits, 9);
});

test("the plan is kept for redos, where no client path reaches it", async () => {
  const { fake, uid, jobId } = await started();
  await drain(fake);
  const stored = await dataFiles(uid, jobId);
  assert.ok(stored.includes(`sceneData/${uid}/${jobId}/plan.json`));
  assert.ok(stored.includes(`sceneData/${uid}/${jobId}/src/f000.png`));
  assert.ok(stored.includes(`sceneData/${uid}/${jobId}/frames/f007.webp`));
});

test("frame 0 edits the photo when there is one; edits name their from-frame; new frames have no source", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const req = start(uid, { hasPhoto: true });
  const photo = await png(10, 10);
  await uploadPhoto(uid, req.jobId, photo);
  await startScene(fake.deps, uid, req);
  await drain(fake);
  const call = (word: string) => fake.imageCalls.find((c) => c.prompt.includes(word))!;
  assert.deepEqual(call("PROMPT-calm").sources, [photo]);
  assert.equal(call("PROMPT-move 1").sources.length, 1);
  assert.deepEqual(call("PROMPT-move 1").sources[0], await png());
  assert.deepEqual(call("PROMPT-pebble").sources, []);
  assert.equal(call("PROMPT-calm").uid, uid);
});

test("with no photo, frame 0 is made from words", async () => {
  const { fake } = await started();
  await drain(fake);
  assert.deepEqual(fake.imageCalls.find((c) => c.prompt.includes("PROMPT-calm"))!.sources, []);
});

test("the photo stays after the job, for the 7-day clean-up", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const req = start(uid, { hasPhoto: true });
  await uploadPhoto(uid, req.jobId, await png());
  await startScene(fake.deps, uid, req);
  await drain(fake);
  assert.equal(await fileExists(`uploads/${uid}/${req.jobId}`), true);
});

test("each saved frame is lined up with its source", async () => {
  const { fake, uid, jobId } = await started();
  let calls = 0;
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    return calls++ === 0 ? png(90, 90) : png(94, 88);
  };
  await drain(fake);
  const [moved] = await bucket.file(`sceneData/${uid}/${jobId}/src/f001.png`).download();
  const { visibleBox } = await import("../../frameImage");
  assert.deepEqual(await visibleBox(moved), await visibleBox(await png(90, 90)));
});

// retries

test("a frame with a bad border is remade, up to 2 remakes", async () => {
  const { fake, jobId } = await started();
  let bad = 2;
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    return bad-- > 0 ? patchy() : png();
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.length, 10);
});

// A picture that keeps touching the edge after two remakes is what was asked for, or close enough. Failing would
// refund every time, so a scene that fills its square could never be made and could be asked for again for free.
test("a frame still touching the edge after 2 remakes is kept", async () => {
  const { fake, uid, jobId, credits, balance } = await started();
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    return patchy();
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.filter((c) => c.prompt.includes("PROMPT-calm")).length, 3);
  assert.equal(fake.imageCalls.length, 24);
  assert.equal((await userOf(uid)).credits, balance - credits);
});

test("a kept picture is still screened", async () => {
  const { fake, uid, jobId } = await started();
  fake.deps.image = async () => patchy();
  fake.deps.flagged = async (input) => input.image !== undefined;
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "failed");
  assert.equal((await userOf(uid)).refusals, 1);
});

test("a 429 waits and doesn't count as a failure", async () => {
  const { fake, jobId } = await started();
  let fails = 5;
  fake.deps.image = async (req) => {
    if (fails-- > 0) throw Object.assign(new Error("slow down"), { status: 429, headers: new Headers({ "retry-after": "3" }) });
    fake.imageCalls.push(req);
    return png();
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.ok(fake.sleeps.filter((ms) => ms === 3000).length >= 5);
});

test("a 429 with no Retry-After waits 8 to 16 seconds", async () => {
  const { fake } = await started();
  let fails = 1;
  fake.deps.image = async () => {
    if (fails-- > 0) throw Object.assign(new Error("slow down"), { status: 429 });
    return png();
  };
  await drain(fake);
  assert.ok(fake.sleeps[0] >= 8000 && fake.sleeps[0] <= 16000, String(fake.sleeps[0]));
});

test("an account out of quota isn't waited on", async () => {
  const { fake, jobId, uid, balance } = await started();
  let calls = 0;
  fake.deps.image = async (req) => {
    if (req.prompt.includes("PROMPT-calm")) calls++;
    throw Object.assign(new Error("quota"), { status: 429, code: "insufficient_quota" });
  };
  await drain(fake);
  assert.equal(calls, 3);
  assert.equal((await jobOf(jobId)).status, "failed");
  assert.equal((await userOf(uid)).credits, balance);
});

test("another error retries 3 times, then the job fails with a full refund", async () => {
  const { fake, uid, jobId, balance } = await started();
  let good = 3;
  let calls = 0;
  fake.deps.image = async () => {
    if (good-- > 0) return png();
    calls++;
    throw new Error("server error");
  };
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, true);
  assert.equal(job.error, "Something went wrong making the scene");
  assert.ok(calls >= 3);
  assert.equal((await userOf(uid)).credits, balance);
});

test("a storage blip doesn't fail the job or pay for a frame twice", async () => {
  const { fake, uid, jobId, credits, balance } = await started();
  const flaky = flakyBucket(3);
  fake.deps.bucket = flaky.bucket;
  await drain(fake);
  assert.ok(flaky.blips() > 3, String(flaky.blips()));
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.length, 8);
  assert.equal(fake.planCalls.length, 1);
  assert.equal((await userOf(uid)).credits, balance - credits);
});

test("storage that stays down fails the job with a full refund", async () => {
  const { fake, uid, jobId, balance } = await started();
  const flaky = flakyBucket(1);
  fake.deps.bucket = flaky.bucket;
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "failed");
  assert.equal((await userOf(uid)).credits, balance);
  assert.equal(fake.notes.length, 1);
});

test("a failure while tidying up doesn't stop the sweep or the notice", async () => {
  const { fake, uid, jobId, balance } = await started();
  await db.collection("sceneJobs").doc(jobId).update({ status: "running", heartbeatAt: stale(STALE_RUNNING_MS, fake.state.now) });
  fake.deps.bucket = new Proxy(bucket, {
    get(obj, prop) {
      if (prop === "deleteFiles") return async () => { throw new Error("storage down"); };
      const value = Reflect.get(obj, prop);
      return typeof value === "function" ? value.bind(obj) : value;
    },
  });
  await sweep(fake.deps);
  assert.equal((await jobOf(jobId)).status, "failed");
  assert.equal((await userOf(uid)).credits, balance);
  assert.deepEqual(fake.notes, [{ uid, jobId, status: "failed" }]);
});

// planner

test("a bad plan is sent back with its problems, up to 2 times", async () => {
  const { fake, jobId } = await started();
  const answers: unknown[] = [{ nope: 1 }, { ...goodPlan(8), stages: [] }, goodPlan(8)];
  const inputs: string[] = [];
  fake.deps.plan = async (_i, input) => {
    inputs.push(input);
    return answers.shift();
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(inputs.length, 3);
  assert.match(inputs[1], /isn't a plan/);
  assert.match(inputs[2], /stages/);
});

test("a plan still bad after that fails with a refund and no picture paid for", async () => {
  const { fake, uid, jobId, balance } = await started();
  let asked = 0;
  fake.deps.plan = async () => {
    asked++;
    return goodPlan(50);
  };
  await drain(fake);
  assert.equal(asked, 3);
  assert.equal(fake.imageCalls.length, 0);
  assert.equal((await jobOf(jobId)).status, "failed");
  assert.equal((await userOf(uid)).credits, balance);
});

test("a planner that keeps erroring fails with a refund", async () => {
  const { fake, uid, jobId, balance } = await started();
  fake.deps.plan = async () => {
    throw new Error("down");
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "failed");
  assert.equal((await userOf(uid)).credits, balance);
});

// refusals

test("words refused: failed, refunded, refusals +1, nothing made", async () => {
  const { fake, uid, jobId, balance } = await started();
  fake.deps.flagged = async (input) => input.text !== undefined;
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, true);
  assert.match(job.error, /can't be made/);
  const user = await userOf(uid);
  assert.equal(user.refusals, 1);
  assert.equal(user.credits, balance);
  assert.equal(fake.planCalls.length, 0);
  assert.equal(fake.imageCalls.length, 0);
});

test("a photo refused: failed, refunded, refusals +1, nothing made", async () => {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const req = start(uid, { hasPhoto: true });
  await uploadPhoto(uid, req.jobId, await png());
  await startScene(fake.deps, uid, req);
  fake.deps.flagged = async (input) => input.image !== undefined;
  await drain(fake);
  assert.equal((await userOf(uid)).refusals, 1);
  assert.equal((await userOf(uid)).credits, 10);
  assert.equal(fake.imageCalls.length, 0);
});

test("a picture refused after billing: failed, no refund, refusals +1", async () => {
  const { fake, uid, jobId, credits, balance } = await started();
  fake.deps.flagged = async (input) => input.image !== undefined;
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, false);
  assert.match(job.error, /can't be made/);
  const user = await userOf(uid);
  assert.equal(user.refusals, 1);
  assert.equal(user.credits, balance - credits);
});

test("losing races on the job's document doesn't fail the job or pay twice", async () => {
  const { fake, uid, jobId, credits, balance } = await started(8);
  // Past the claim, the next two reports in a row lose
  fake.deps.db = hookedDb(async (call) => {
    if (call === 3 || call === 4) throw aborted();
  });
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  assert.equal(fake.imageCalls.length, 8);
  assert.equal((await userOf(uid)).credits, balance - credits);
});

test("frames counted as they finish add up, whatever order the reports land in", async () => {
  const { fake, jobId } = await started(8);
  // Reports sent together land last-first, far enough apart that no timing evens it out
  fake.deps.db = hookedDb((call) => new Promise((landed) => setTimeout(landed, Math.max(0, 60 - call) * 200)));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  assert.equal(job.framesDone, 8);
});

test("words refused for violence alone: failed, refunded, no strike", async () => {
  const { fake, uid, jobId, balance } = await started();
  fake.deps.flagged = async (input) => (input.text !== undefined ? "violence" : false);
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, true);
  const user = await userOf(uid);
  assert.equal(user.refusals ?? 0, 0);
  assert.equal(user.credits, balance);
  assert.equal(fake.imageCalls.length, 0);
});

test("a picture refused for violence alone after billing: no refund, no strike", async () => {
  const { fake, uid, jobId, credits, balance } = await started();
  fake.deps.flagged = async (input) => (input.image !== undefined ? "violence" : false);
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, false);
  const user = await userOf(uid);
  assert.equal(user.refusals ?? 0, 0);
  assert.equal(user.credits, balance - credits);
});

test("OpenAI's moderation_blocked error counts as a refusal, and isn't retried", async () => {
  const { fake, uid, jobId, balance } = await started();
  let calls = 0;
  fake.deps.image = async (req) => {
    if (req.prompt.includes("PROMPT-calm")) calls++;
    throw Object.assign(new Error("blocked"), { status: 400, code: "moderation_blocked" });
  };
  await drain(fake);
  assert.equal(calls, 1);
  assert.equal((await jobOf(jobId)).status, "failed");
  // Nothing was billed yet, so it refunds
  assert.equal((await userOf(uid)).credits, balance);
  assert.equal((await userOf(uid)).refusals, 1);
});

test("a block after a billed frame doesn't refund", async () => {
  const { fake, uid, credits, balance } = await started();
  let good = 1;
  fake.deps.image = async () => {
    if (good-- > 0) return png();
    throw Object.assign(new Error("blocked"), { status: 400, code: "moderation_blocked" });
  };
  await drain(fake);
  assert.equal((await userOf(uid)).credits, balance - credits);
  assert.equal((await userOf(uid)).refusals, 1);
});

// time limit and duplicates

test("past 25 minutes a run stops starting frames and re-queues with run+1", async () => {
  const { fake, jobId, uid, credits, balance } = await started(40);
  const minutes = 6;
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    fake.state.now += minutes * 60_000;
    return png();
  };
  const first = fake.scenes.shift()!;
  await runScene(fake.deps, first.jobId, first.run);
  const job = await jobOf(jobId);
  assert.equal(job.status, "queued");
  assert.equal(job.run, 2);
  assert.deepEqual(fake.scenes, [{ jobId, run: 2 }]);
  assert.ok(fake.imageCalls.length < 40, String(fake.imageCalls.length));
  assert.equal(job.framesDone, fake.imageCalls.length);
  assert.equal(fake.notes.length, 0);
  assert.equal((await userOf(uid)).credits, balance - credits);
  assert.ok(RUN_MS === 25 * 60_000);
});

test("the next run pays only for frames not yet saved", async () => {
  const { fake, jobId } = await started(40);
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    fake.state.now += 6 * 60_000;
    return png();
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.length, 40);
  assert.equal(new Set(fake.imageCalls.map((c) => c.prompt)).size, 40);
  assert.equal(fake.planCalls.length, 1);
});

test("a run that finishes its frames with no time left delivers in the next run", async () => {
  const { fake, jobId } = await started();
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    if (fake.imageCalls.length === 8) fake.state.now += RUN_MS;
    return png();
  };
  const first = fake.scenes.shift()!;
  await runScene(fake.deps, first.jobId, first.run);
  assert.equal((await jobOf(jobId)).status, "queued");
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.length, 8);
});

// A function is killed at 30 minutes, so nothing paid may begin past the 25
test("a failed call isn't tried again past the time limit; the next run does it", async () => {
  const { fake, jobId } = await started();
  let fails = 1;
  fake.deps.image = async (req) => {
    if (fails-- > 0) {
      fake.state.now += RUN_MS;
      throw new Error("server error");
    }
    fake.imageCalls.push(req);
    return png();
  };
  const first = fake.scenes.shift()!;
  await runScene(fake.deps, first.jobId, first.run);
  assert.equal((await jobOf(jobId)).status, "queued");
  assert.ok(!fake.imageCalls.some((c) => c.prompt.includes("PROMPT-calm")), "frame 0 was tried again in the same run");
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
});

test("a remake isn't begun past the time limit; the next run does it", async () => {
  const { fake, jobId } = await started();
  let bad = 1;
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    if (bad-- > 0) {
      fake.state.now += RUN_MS;
      return patchy();
    }
    return png();
  };
  const first = fake.scenes.shift()!;
  await runScene(fake.deps, first.jobId, first.run);
  assert.equal((await jobOf(jobId)).status, "queued");
  assert.equal(fake.imageCalls.filter((c) => c.prompt.includes("PROMPT-calm")).length, 1);
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
});

test("a picture paid for just before the time limit is still saved", async () => {
  const { fake, jobId } = await started();
  let late = 1;
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    if (late-- > 0) fake.state.now += RUN_MS;
    return png();
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.length, 8);
});

test("a planner call isn't tried again past the time limit, and the plan is made in the next run", async () => {
  const { fake, jobId } = await started();
  const plan = fake.deps.plan;
  let fails = 1;
  let asked = 0;
  fake.deps.plan = async (i, input) => {
    asked++;
    if (fails-- > 0) {
      fake.state.now += RUN_MS;
      throw new Error("server error");
    }
    return plan(i, input);
  };
  const first = fake.scenes.shift()!;
  await runScene(fake.deps, first.jobId, first.run);
  assert.equal(asked, 1);
  assert.equal((await jobOf(jobId)).status, "queued");
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
});

test("a 429 that would outlast the run leaves the frame for the next run", async () => {
  const { fake, jobId } = await started();
  let waits = 1;
  fake.deps.image = async (req) => {
    if (waits-- > 0) {
      fake.state.now += RUN_MS - 1000;
      throw Object.assign(new Error("slow down"), { status: 429, headers: new Headers({ "retry-after": "400" }) });
    }
    fake.imageCalls.push(req);
    return png();
  };
  const first = fake.scenes.shift()!;
  await runScene(fake.deps, first.jobId, first.run);
  assert.equal((await jobOf(jobId)).status, "queued");
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
});

test("a duplicate or stale task does nothing", async () => {
  const { fake, uid, jobId, credits, balance } = await started();
  await runScene(fake.deps, jobId, 2);
  assert.equal((await jobOf(jobId)).status, "queued");
  assert.equal(fake.planCalls.length, 0);
  await drain(fake);
  const calls = fake.imageCalls.length;
  await runScene(fake.deps, jobId, 1);
  assert.equal(fake.imageCalls.length, calls);
  assert.equal((await userOf(uid)).credits, balance - credits);
  assert.equal(fake.notes.length, 1);
});

test("two copies of one task delivered together make one scene", async () => {
  const { fake, jobId } = await started();
  const task = fake.scenes.shift()!;
  await Promise.all([runScene(fake.deps, task.jobId, task.run), runScene(fake.deps, task.jobId, task.run)]);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.length, 8);
});

test("the sweep fails a job with no heartbeat for 45 minutes and refunds once", async () => {
  const { fake, uid, jobId, balance } = await started();
  const ref = db.collection("sceneJobs").doc(jobId);
  await ref.update({ status: "running", heartbeatAt: stale(STALE_RUNNING_MS, fake.state.now) });
  assert.ok(STALE_RUNNING_MS === 45 * 60_000);
  assert.ok((await sweep(fake.deps)) >= 1);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, true);
  assert.equal((await userOf(uid)).credits, balance);
  assert.deepEqual(fake.notes.filter((n) => n.jobId === jobId), [{ uid, jobId, status: "failed" }]);
  await sweep(fake.deps);
  assert.equal((await userOf(uid)).credits, balance);
});

test("the sweep leaves a job with a recent heartbeat, and a queued one until 6 hours", async () => {
  const { fake, jobId } = await started();
  const ref = db.collection("sceneJobs").doc(jobId);
  await sweep(fake.deps);
  assert.equal((await jobOf(jobId)).status, "queued");
  await ref.update({ heartbeatAt: stale(STALE_RUNNING_MS, fake.state.now) });
  await sweep(fake.deps);
  assert.equal((await jobOf(jobId)).status, "queued");
  await ref.update({ heartbeatAt: stale(STALE_QUEUED_MS, fake.state.now) });
  await sweep(fake.deps);
  assert.equal((await jobOf(jobId)).status, "failed");
});

test("a late finisher after the sweep can't deliver or refund again", async () => {
  const { fake, uid, jobId, balance } = await started();
  // Frame 0 finishes, then one call stays out long enough to be swept while the others are held back: a frame
  // still reporting keeps a job alive, which is right, and would make this a race
  let calls = 0;
  let release = () => {};
  const held = new Promise<void>((go) => (release = go));
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    const call = ++calls;
    if (call === 2) {
      while ((await jobOf(jobId)).framesDone < 1) await new Promise((go) => setTimeout(go, 20));
      fake.state.now += STALE_RUNNING_MS + 60_000;
      await sweep(fake.deps);
      release();
    } else if (call > 2) {
      await held;
    }
    return png();
  };
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.packPath, undefined);
  assert.equal((await userOf(uid)).credits, balance);
  assert.deepEqual(await dataFiles(uid, jobId), []);
  assert.equal(await fileExists(`results/${uid}/${jobId}/r1.doompet`), false);
  assert.equal(fake.notes.filter((n) => n.jobId === jobId).length, 1);
});

test("a failed job's stored data is deleted, and its pack never written", async () => {
  const { fake, uid, jobId } = await started();
  let good = 3;
  fake.deps.image = async () => {
    if (good-- > 0) return png();
    throw new Error("server error");
  };
  await drain(fake);
  assert.deepEqual(await dataFiles(uid, jobId), []);
  assert.equal(await fileExists(`results/${uid}/${jobId}/r1.doompet`), false);
});

// make it mine, from a market listing

async function listing(over: Record<string, unknown> = {}) {
  const id = randomUUID();
  await db.collection("listings").doc(id).set({ status: "live", name: "Vase", idea: "a clay vase, arrows hit it", style: "CLAY", creator: "0123456789abcdef", ...over });
  return id;
}

async function mine(listingId: unknown, over: Record<string, unknown> = {}) {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const req = start(uid, { listingId, hasPhoto: true, description: "my own words", style: "PIXEL", credits: 1, ...over });
  await uploadPhoto(uid, req.jobId, await png());
  return { fake, uid, req };
}

test("a job from a listing takes the listing's idea and style", async () => {
  const id = await listing();
  const { fake, uid, req } = await mine(id);
  await startScene(fake.deps, uid, req);
  const job = await jobOf(req.jobId);
  assert.equal(job.description, "a clay vase, arrows hit it");
  assert.equal(job.style, "CLAY");
  assert.equal(job.fromListing, id);
  assert.equal((await userOf(uid)).credits, 9);
});

test("a listing needs a photo", async () => {
  const id = await listing();
  const { fake, uid, req } = await mine(id, { hasPhoto: false });
  await rejects(startScene(fake.deps, uid, req), "invalid-argument");
  assert.equal((await userOf(uid)).credits, 10);
});

test("a malformed listing id is refused", async () => {
  const { fake, uid, req } = await mine("not-a-uuid");
  await rejects(startScene(fake.deps, uid, req), "invalid-argument");
});

test("a listing that isn't live, or is missing, is refused and takes no credit", async () => {
  for (const id of [await listing({ status: "removed" }), randomUUID()]) {
    const { fake, uid, req } = await mine(id);
    await rejects(startScene(fake.deps, uid, req), "not-found");
    assert.equal((await userOf(uid)).credits, 10);
    assert.equal(fake.scenes.length, 0);
  }
});

test("a live listing with no usable idea or style can't be remade", async () => {
  for (const over of [{ idea: null }, { idea: "" }, { idea: 5 }, { idea: "x".repeat(501) }, { style: "NOPE" }, { style: null }]) {
    const { fake, uid, req } = await mine(await listing(over));
    await assert.rejects(
      startScene(fake.deps, uid, req),
      (e: { code?: string; details?: unknown }) => e.code === "failed-precondition" && (e.details as { reason?: string } | undefined)?.reason === "no_idea",
    );
    assert.equal((await userOf(uid)).credits, 10);
  }
});

test("a retried start from a listing charges once", async () => {
  const { fake, uid, req } = await mine(await listing());
  await startScene(fake.deps, uid, req);
  await startScene(fake.deps, uid, req);
  assert.equal((await userOf(uid)).credits, 9);
});
