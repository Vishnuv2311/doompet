// Makes real sheet scenes on the real models, through the real job code, without touching production: the job runs on
// the Firestore and Storage emulators, and only the OpenAI calls are real, and paid.
//
//   (cd functions && npm run build)
//   JAVA_HOME=... firebase emulators:exec --only firestore,storage --project demo-doompet "node ../tools/frames/proof_run.mjs [name...]"
//
// Results go to tools/frames/out/proof/<name>/: the .doompet, the plan, each sheet, and a contact sheet of every frame.
// A scene with a pack there is skipped, so a re-run pays only for what's missing. The key comes from Secret Manager and
// is never printed. A scene with a `photo` reads it from tools/frames/out/proof/photo.jpg. PROOF_MAX_IMAGES stops a scene
// from paying for more than that many pictures; what it had made is lost, since the emulators keep nothing.
import { execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { createRequire } from 'node:module';
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const OUT = join(ROOT, 'tools/frames/out/proof');
const require = createRequire(join(ROOT, 'functions/package.json'));

if (!process.env.FIRESTORE_EMULATOR_HOST || !process.env.FIREBASE_STORAGE_EMULATOR_HOST) {
  console.log('Run this inside firebase emulators:exec: it must never touch production.');
  process.exit(2);
}

const { initializeApp } = require('firebase-admin/app');
const { getFirestore } = require('firebase-admin/firestore');
const { getStorage } = require('firebase-admin/storage');
const OpenAI = require('openai').default;
const sharp = require('sharp');
const { startScene, runScene } = require('../functions/lib/sceneJobs.js');
const { openaiServices } = require('../functions/lib/openaiDeps.js');
const { imageCeiling, imagesFor, maxImages, packSheets } = require('../functions/lib/sheetPlan.js');

// About ₹2.2 for an edit, measured 2026-11-02 (439 output tokens, 1024 image tokens, about 400 text tokens)
const RUPEES_PER_IMAGE = 2.2;
const MAX_IMAGES = Number(process.env.PROOF_MAX_IMAGES ?? Infinity);

// PROOF_SCENES=<file.json> runs that list instead (same fields); PROOF_AT_ONCE runs that many scenes at a time
const SCENES = process.env.PROOF_SCENES ? JSON.parse(readFileSync(resolve(process.env.PROOF_SCENES), 'utf8')) : [
  { name: 'balloon', style: 'CARTOON', frames: 10, description: 'a red balloon, kids throw darts at it, it pops at the end' },
  { name: 'vase', style: 'CLAY', frames: 20, description: 'a clay vase, arrows hit it, it shatters at the end' },
  { name: 'robot', style: 'PIXEL', frames: 30, description: 'a small robot, people throw spanners at it' },
  { name: 'pet', style: 'PHOTO', frames: 20, description: 'people throw pebbles at it', photo: true },
];
const AT_ONCE = Math.max(1, Number(process.env.PROOF_AT_ONCE ?? 1));

const env = Object.fromEntries(readFileSync(join(ROOT, 'functions/.env'), 'utf8').split('\n').filter((l) => /^[A-Z_]+=/.test(l)).map((l) => l.split(/=(.*)/s).slice(0, 2)));
const KEY = execFileSync('firebase', ['functions:secrets:access', 'OPENAI_API_KEY', '--project', 'reality-check-36679'], { cwd: ROOT, stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();

initializeApp({ projectId: 'demo-doompet', storageBucket: 'demo-doompet.appspot.com' });
const db = getFirestore();
const bucket = getStorage().bucket();
await db.collection('config').doc('pricing').set({ creditsPerSheetFrame: 0.1, creditsPerFrame: 0.2, creditsPerRedoFrame: 0.2, freeFixFrames: 3, frameStops: [10, 20, 30], defaultFrames: 20 });

const ai = openaiServices(new OpenAI({ apiKey: KEY, maxRetries: 0 }), { planModel: env.PLAN_MODEL, imageModel: env.IMAGE_MODEL, imageQuality: env.IMAGE_QUALITY });

async function contactSheet(uid, jobId, count, path) {
  const tile = 200;
  const columns = 10;
  const tiles = [];
  for (let id = 0; id < count; id++) {
    const [webp] = await bucket.file(`sceneData/${uid}/${jobId}/frames/f${String(id).padStart(3, '0')}.webp`).download();
    tiles.push({ input: await sharp(webp).resize(tile - 4).flatten({ background: { r: 236, g: 226, b: 200 } }).png().toBuffer(), left: (id % columns) * tile + 2, top: Math.floor(id / columns) * tile + 2 });
  }
  const rows = Math.ceil(count / columns);
  await sharp({ create: { width: columns * tile, height: rows * tile, channels: 3, background: { r: 40, g: 40, b: 40 } } }).composite(tiles).png().toFile(path);
}

async function make(scene) {
  const dir = join(OUT, scene.name);
  if (existsSync(join(dir, `${scene.name}.doompet`))) return console.log(`${scene.name}: already made`);
  mkdirSync(dir, { recursive: true });
  const uid = `proof-${randomUUID()}`;
  const jobId = randomUUID();
  await db.collection('users').doc(uid).set({ credits: 100 });
  if (scene.photo) await bucket.file(`uploads/${uid}/${jobId}`).save(readFileSync(join(OUT, 'photo.jpg')), { contentType: 'image/jpeg', resumable: false });
  const queue = [];
  let sheetCalls = 0;
  let otherCalls = 0;
  const prompts = new Map();
  const started = Date.now();
  const deps = {
    db,
    bucket,
    format: readFileSync(join(ROOT, 'docs/scene-format/README.md'), 'utf8'),
    now: () => Date.now(),
    sleep: (ms) => new Promise((go) => setTimeout(go, ms)),
    enqueueScene: async (data) => { queue.push(data); },
    enqueueRedo: async () => {},
    plan: ai.plan,
    flagged: ai.flagged,
    image: async (req) => {
      if (sheetCalls + otherCalls >= MAX_IMAGES) throw new Error(`Stopped at ${MAX_IMAGES} images`);
      prompts.set(req.prompt, (prompts.get(req.prompt) ?? 0) + 1);
      if (req.prompt.startsWith('The given image is a sprite sheet')) sheetCalls++;
      else otherCalls++;
      return ai.image(req);
    },
    notify: async () => {},
  };
  await startScene(deps, uid, { jobId, description: scene.description, style: scene.style, frames: scene.frames, hasPhoto: scene.photo === true, credits: Math.ceil(scene.frames * 0.1), ultra: false });
  while (queue.length) {
    const next = queue.shift();
    await runScene(deps, next.jobId, next.run);
  }
  const job = (await db.collection('sceneJobs').doc(jobId).get()).data();
  const seconds = Math.round((Date.now() - started) / 1000);
  if (job.status !== 'done') return console.log(`${scene.name}: ${job.status}: ${job.error}; ${job.images} images paid; ${seconds} s`);
  const [plan] = await bucket.file(`sceneData/${uid}/${jobId}/plan.json`).download();
  writeFileSync(join(dir, 'plan.json'), plan);
  writeFileSync(join(dir, 'calls.json'), JSON.stringify([...prompts].map(([prompt, times]) => ({ times, prompt })), null, 1));
  const packing = packSheets(JSON.parse(plan.toString('utf8')));
  const [pack] = await bucket.file(job.packPath).download();
  writeFileSync(join(dir, `${scene.name}.doompet`), pack);
  await contactSheet(uid, jobId, job.framesTotal, join(dir, 'frames.png'));
  for (const sheet of packing.sheets) {
    const [picture] = await bucket.file(`sceneData/${uid}/${jobId}/sheets/${sheet.key}.png`).download();
    writeFileSync(join(dir, `sheet_${sheet.key}.png`), picture);
  }
  const [sources] = await bucket.getFiles({ prefix: `sceneData/${uid}/${jobId}/src/` });
  mkdirSync(join(dir, 'src'), { recursive: true });
  for (const file of sources) writeFileSync(join(dir, 'src', file.name.split('/').pop()), (await file.download())[0]);
  const frames = job.framesTotal;
  console.log(`${scene.name}: done in ${seconds} s. ${frames} frames, ${job.images} images (plan needed ${imagesFor(packing)}, budget ${maxImages(scene.frames)}, ceiling ${imageCeiling(scene.frames)}): ${packing.mains.length} main poses, ${packing.singles.length} alone, ${packing.sheets.length} sheets, ${sheetCalls - packing.sheets.length} sheet remakes, ${otherCalls} other calls. About ₹${Math.round(job.images * RUPEES_PER_IMAGE)}.`);
}

const asked = process.argv.slice(2);
const todo = SCENES.filter((s) => !asked.length || asked.includes(s.name));
await Promise.all(Array.from({ length: AT_ONCE }, async () => {
  for (let scene = todo.shift(); scene; scene = todo.shift()) {
    await make(scene).catch((e) => console.log(`${scene.name}: crashed: ${e && e.message}`));
  }
}));
