// Pre-launch audit (2026-11-10): a photo uploaded for a start the server refused has no job. The app uploads the photo
// first (OurAi.startScene), then calls startSceneJob; the privacy page promises the photo goes 7 days after the scene
// is started, so cleanUpScenes also removes photos that have had no job for a day.

import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { cleanUpScenes, startScene } from "../../sceneJobs";
import { fakeDeps, fileExists, newUser, png, setRate, uploadPhoto } from "./fakes";

const DAY = 24 * 3600_000;

test("a refused start's photo is removed by the clean-up", async () => {
  const fake = fakeDeps();
  await setRate(0.1);
  const uid = await newUser(0);
  const jobId = randomUUID();
  await uploadPhoto(uid, jobId, await png(), "image/png");
  await assert.rejects(
    startScene(fake.deps, uid, { jobId, description: "", style: "CARTOON", frames: 10, hasPhoto: true, credits: 1, ultra: true }),
    (e: { code?: string }) => e.code === "resource-exhausted",
  );
  fake.state.now = Date.now() + 2 * DAY;
  await cleanUpScenes(fake.deps);
  assert.equal(await fileExists(`uploads/${uid}/${jobId}`), false);
});

test("a photo uploaded with no start at all is removed after a day, not before", async () => {
  const fake = fakeDeps();
  const uid = await newUser(0);
  const jobId = randomUUID();
  await uploadPhoto(uid, jobId, await png(), "image/png");
  // Still on its way to startSceneJob
  fake.state.now = Date.now() + DAY / 2;
  await cleanUpScenes(fake.deps);
  assert.equal(await fileExists(`uploads/${uid}/${jobId}`), true);
  fake.state.now = Date.now() + 2 * DAY;
  await cleanUpScenes(fake.deps);
  assert.equal(await fileExists(`uploads/${uid}/${jobId}`), false);
});

test("a started job's photo stays until its own 7 days", async () => {
  const fake = fakeDeps();
  await setRate(0.1);
  const uid = await newUser(10);
  const jobId = randomUUID();
  await uploadPhoto(uid, jobId, await png(), "image/png");
  fake.state.now = Date.now();
  await startScene(fake.deps, uid, { jobId, description: "", style: "CARTOON", frames: 10, hasPhoto: true, credits: 1, ultra: true });
  fake.state.now = Date.now() + 2 * DAY;
  await cleanUpScenes(fake.deps);
  assert.equal(await fileExists(`uploads/${uid}/${jobId}`), true);
});
