import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { strFromU8, unzipSync } from "fflate";
import sharp from "sharp";
import { sceneProblems } from "../../sceneCheck";
import { runScene, RUN_MS, startRedo, startScene } from "../../sceneJobs";
import { imageCeiling } from "../../sheetPlan";
import { goodPlan } from "../planFixture";
import { bucket, db, drain, fakeDeps, jobOf, madeScene, newUser, patchy, repainted, setPricing, sheetPng, sheetScene, START_PRICES, userOf } from "./fakes";
import { FieldValue } from "firebase-admin/firestore";

const isSheet = (prompt: string) => prompt.startsWith("The given image is a sprite sheet");
const webpOf = (uid: string, jobId: string, id: number) => bucket.file(`sceneData/${uid}/${jobId}/frames/f${String(id).padStart(3, "0")}.webp`).download().then(([b]) => b);

// How wide what's drawn in a picture is
async function widthOf(picture: Buffer) {
  const { data, info } = await sharp(picture).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  let left = info.width;
  let right = -1;
  for (let y = 0; y < info.height; y++) {
    for (let x = 0; x < info.width; x++) {
      if (data[(y * info.width + x) * 4 + 3] <= 96) continue;
      left = Math.min(left, x);
      right = Math.max(right, x);
    }
  }
  return right - left + 1;
}

// A sheet job at the starting prices, started and not yet run
async function startedSheetJob(frames = 8, balance = 10) {
  await setPricing(START_PRICES);
  const fake = fakeDeps();
  const uid = await newUser(balance);
  const jobId = randomUUID();
  await startScene(fake.deps, uid, { jobId, description: "a pigeon", style: "CARTOON", frames, hasPhoto: false, credits: Math.ceil(frames * 0.05) });
  return { fake, uid, jobId, balance };
}

// Makes every sheet come back as `sheet`, with main poses as usual
function sheetsReturn(fake: ReturnType<typeof fakeDeps>, sheet: () => Promise<Buffer>) {
  const usual = fake.deps.image;
  fake.deps.image = async (req) => {
    if (!isSheet(req.prompt)) return usual(req);
    fake.imageCalls.push(req);
    return sheet();
  };
}

test("a sheet job makes its main poses, then a sheet, and delivers a normal pack", async () => {
  const { fake, uid, jobId, balance } = await startedSheetJob();
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  // goodPlan(8): frames 0 and 7 are main poses, and the other six share one sheet
  assert.equal(fake.imageCalls.length, 3);
  assert.equal(fake.imageCalls.filter((c) => isSheet(c.prompt)).length, 1);
  assert.equal(job.images, 3);
  assert.equal(job.framesDone, 8);
  assert.equal(job.framesTotal, 8);
  assert.equal((await userOf(uid)).credits, balance - 1);
  const files = unzipSync((await bucket.file(job.packPath).download())[0]);
  const scene = JSON.parse(strFromU8(files["scene.json"]));
  assert.deepEqual(sceneProblems(scene), []);
  assert.equal(scene.frames.length, 8);
  for (const name of scene.frames) assert.ok(files[name], name);
});

test("a sheet's source is its main pose in every cell", async () => {
  const { fake } = await startedSheetJob();
  await drain(fake);
  const call = fake.imageCalls.find((c) => isSheet(c.prompt))!;
  assert.equal(call.sources.length, 1);
  const { data, info } = await sharp(call.sources[0]).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  assert.deepEqual([info.width, info.height], [1024, 1024]);
  for (const x of [170, 512, 853]) for (const y of [170, 512, 853]) assert.ok(data[(y * 1024 + x) * 4 + 3] > 250, `${x},${y}`);
});

test("every frame shows its drawing at 87%, main poses and cells alike", async () => {
  const { fake, uid, jobId } = await startedSheetJob();
  await drain(fake);
  // png()'s figure is 80 px of 256, so 120 px of 384, and 104 px fitted
  for (const id of [0, 1, 6]) assert.ok(Math.abs((await widthOf(await webpOf(uid, jobId, id))) - 104) <= 3, String(id));
});

test("a sheet job's plan is told the budget, and sent back when it's over", async () => {
  const { fake, jobId } = await startedSheetJob();
  const plan = fake.deps.plan;
  let calls = 0;
  fake.deps.plan = async (instructions, input) => {
    if (++calls > 1) return plan(instructions, input);
    assert.match(instructions, /main pose/);
    assert.match(input, /at most 7 pictures/);
    const chain = goodPlan(8);
    chain.frames.forEach((f, i) => {
      if (i > 0 && f.from !== null) f.from = i - 1;
    });
    return chain;
  };
  await drain(fake);
  assert.equal(calls, 2);
  assert.equal((await jobOf(jobId)).status, "done");
});

test("a re-queue after a sheet was saved pays nothing more", async () => {
  const { fake, jobId } = await startedSheetJob();
  const usual = fake.deps.image;
  fake.deps.image = async (req) => {
    if (isSheet(req.prompt)) fake.state.now += RUN_MS;
    return usual(req);
  };
  await drain(fake);
  assert.equal(fake.imageCalls.length, 3);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  assert.equal(job.run, 2);
  assert.equal(job.images, 3);
});

test("a sheet saved but not screened is screened on the next run", async () => {
  const { fake, uid, jobId, balance } = await startedSheetJob();
  const usual = fake.deps.image;
  fake.deps.image = async (req) => {
    if (isSheet(req.prompt)) fake.state.now += RUN_MS;
    return usual(req);
  };
  fake.deps.flagged = async ({ image }) => image !== undefined && (await sharp(image).metadata()).width === 1024;
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, false);
  assert.equal((await userOf(uid)).credits, balance - 1);
});

test("a failed sheet is remade once, and then its failed cells go alone", async () => {
  const { fake, jobId } = await startedSheetJob();
  sheetsReturn(fake, () => sheetPng(3, [4]));
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  // 2 main poses, the sheet twice, and cell 4's frame alone
  assert.equal(fake.imageCalls.filter((c) => isSheet(c.prompt)).length, 2);
  assert.equal(fake.imageCalls.length, 5);
  assert.equal(job.images, 5);
  assert.equal(job.framesDone, 8);
});

test("a re-queue after a remade sheet that still fails pays for no third sheet", async () => {
  const { fake, jobId } = await startedSheetJob();
  let sheets = 0;
  sheetsReturn(fake, async () => {
    if (++sheets === 2) fake.state.now += RUN_MS;
    return sheetPng(3, [4]);
  });
  await drain(fake);
  assert.equal(sheets, 2);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  assert.equal(job.run, 2);
});

test("an image call that failed counts toward the ceiling, since it may have been billed", async () => {
  const { fake, uid, jobId } = await startedSheetJob();
  await db.collection("sceneJobs").doc(jobId).update({ images: imageCeiling(8) - 4 });
  sheetsReturn(fake, () => sheetPng(3, [4]));
  const usual = fake.deps.image;
  let failures = 1;
  fake.deps.image = async (req) => {
    if (failures-- > 0) throw Object.assign(new Error("timed out"), { status: 500 });
    return usual(req);
  };
  await drain(fake);
  assert.equal(fake.imageCalls.filter((c) => isSheet(c.prompt)).length, 1);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  assert.equal(job.failedCalls, 1);
  assert.ok((await webpOf(uid, jobId, 5)).equals(await webpOf(uid, jobId, 0)));
});

test("an image call turned away by a rate limit doesn't count toward the ceiling", async () => {
  const { fake, jobId } = await startedSheetJob();
  await db.collection("sceneJobs").doc(jobId).update({ images: imageCeiling(8) - 4 });
  sheetsReturn(fake, () => sheetPng(3, [4]));
  const usual = fake.deps.image;
  let failures = 1;
  fake.deps.image = async (req) => {
    if (failures-- > 0) throw Object.assign(new Error("slow down"), { status: 429 });
    return usual(req);
  };
  await drain(fake);
  assert.equal(fake.imageCalls.filter((c) => isSheet(c.prompt)).length, 2);
});

test("a remade sheet that passes needs no single edits", async () => {
  const { fake, jobId } = await startedSheetJob();
  let tries = 0;
  sheetsReturn(fake, () => (++tries === 1 ? sheetPng(3, [4]) : sheetPng(3)));
  await drain(fake);
  assert.equal(fake.imageCalls.length, 4);
  assert.equal((await jobOf(jobId)).status, "done");
});

test("a spare cell that comes back empty doesn't fail a sheet", async () => {
  const { fake } = await startedSheetJob();
  // goodPlan(8) has six cells, so the last three are spare
  sheetsReturn(fake, () => sheetPng(3, [6, 7, 8]));
  await drain(fake);
  assert.equal(fake.imageCalls.length, 3);
});

test("past the ceiling, a failed cell shows its main pose", async () => {
  const { fake, uid, jobId } = await startedSheetJob();
  await db.collection("sceneJobs").doc(jobId).update({ images: imageCeiling(8) });
  sheetsReturn(fake, () => sheetPng(3, [4]));
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  // The first try of each image is still made, and nothing more
  assert.equal(fake.imageCalls.length, 3);
  // Cell 4 is frame 5, which edits frame 0
  assert.ok((await webpOf(uid, jobId, 5)).equals(await webpOf(uid, jobId, 0)));
});

test("the ceiling stops a main pose's border remakes too", async () => {
  const { fake, jobId } = await startedSheetJob();
  await db.collection("sceneJobs").doc(jobId).update({ images: imageCeiling(8) });
  const usual = fake.deps.image;
  fake.deps.image = async (req) => {
    if (isSheet(req.prompt)) return usual(req);
    fake.imageCalls.push(req);
    return patchy();
  };
  await drain(fake);
  assert.equal((await jobOf(jobId)).status, "done");
  assert.equal(fake.imageCalls.length, 3);
});

test("under the ceiling, a main pose's border remakes still run", async () => {
  const { fake, jobId } = await startedSheetJob();
  const usual = fake.deps.image;
  let patchyLeft = 1;
  fake.deps.image = async (req) => {
    if (isSheet(req.prompt) || patchyLeft-- <= 0) return usual(req);
    fake.imageCalls.push(req);
    return patchy();
  };
  await drain(fake);
  assert.equal(fake.imageCalls.length, 4);
  assert.equal((await jobOf(jobId)).images, 4);
});

test("a flagged sheet refuses the job like a flagged picture", async () => {
  const { fake, uid, jobId, balance } = await startedSheetJob();
  fake.deps.flagged = async ({ image }) => image !== undefined && (await sharp(image).metadata()).width === 1024;
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, false);
  const user = await userOf(uid);
  assert.equal(user.credits, balance - 1);
  assert.equal(user.refusals, 1);
});

test("a sheet that keeps failing to come back refunds in full", async () => {
  const { fake, uid, jobId, balance } = await startedSheetJob();
  sheetsReturn(fake, async () => {
    throw new Error("server error");
  });
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "failed");
  assert.equal(job.refunded, true);
  assert.equal((await userOf(uid)).credits, balance);
});

test("a redo in a sheet scene shows the fitted picture", async () => {
  const { fake, uid, jobId } = await sheetScene();
  fake.deps.image = async (req) => {
    fake.imageCalls.push(req);
    return repainted();
  };
  await startRedo(fake.deps, uid, { jobId, redoId: randomUUID(), frames: [1], credits: 0 });
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.redo.status, "done");
  assert.equal(job.revision, 2);
  assert.ok(Math.abs((await widthOf(await webpOf(uid, jobId, 1))) - 104) <= 3);
});

test("a cut frame's source is at full scale, like a main pose's, so a redo sees one size", async () => {
  const { uid, jobId } = await sheetScene();
  const share = async (id: number) => {
    const [picture] = await bucket.file(`sceneData/${uid}/${jobId}/src/f${String(id).padStart(3, "0")}.png`).download();
    return (await widthOf(picture)) / (await sharp(picture).metadata()).width!;
  };
  const [main, cut] = [await share(0), await share(1)];
  assert.ok(Math.abs(main - cut) < 0.015, `${main} ${cut}`);
});

test("a redo counts its images", async () => {
  const { fake, uid, jobId } = await sheetScene();
  const before = (await jobOf(jobId)).images;
  await startRedo(fake.deps, uid, { jobId, redoId: randomUUID(), frames: [1, 2], credits: 0 });
  await drain(fake);
  assert.equal((await jobOf(jobId)).images, before + 2);
});

test("an Ultra job makes one image per frame, unfitted, and counts them", async () => {
  await setPricing(START_PRICES);
  const fake = fakeDeps();
  const uid = await newUser(10);
  const jobId = randomUUID();
  await startScene(fake.deps, uid, { jobId, description: "a pigeon", style: "CARTOON", frames: 8, hasPhoto: false, credits: 2, ultra: true });
  await drain(fake);
  const job = await jobOf(jobId);
  assert.equal(job.status, "done");
  assert.equal(fake.imageCalls.length, 8);
  assert.equal(fake.imageCalls.filter((c) => isSheet(c.prompt)).length, 0);
  assert.equal(job.images, 8);
  assert.ok(Math.abs((await widthOf(await webpOf(uid, jobId, 0))) - 120) <= 2);
});

test("a job with no ultra field is redone per frame, unfitted", async () => {
  const { fake, uid, jobId } = await madeScene();
  await db.collection("sceneJobs").doc(jobId).update({ ultra: FieldValue.delete() });
  await startRedo(fake.deps, uid, { jobId, redoId: randomUUID(), frames: [1], credits: 1 });
  await drain(fake);
  assert.ok(Math.abs((await widthOf(await webpOf(uid, jobId, 1))) - 120) <= 2);
});

test("a duplicate scene task does nothing", async () => {
  const { fake, jobId } = await startedSheetJob();
  await drain(fake);
  const calls = fake.imageCalls.length;
  await runScene(fake.deps, jobId, 1);
  assert.equal(fake.imageCalls.length, calls);
});
