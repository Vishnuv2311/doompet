// Fixes frames of a scene proof_run.mjs made, on the real image model, through the real job code, without touching
// production: the job runs on the Firestore and Storage emulators, and only the OpenAI calls are real, and paid. Checks
// that a fixed frame comes back at the size of the frames round it.
//
//   (cd functions && npm run build)
//   JAVA_HOME=... firebase emulators:exec --only firestore,storage --project demo-doompet "node ../tools/frames/proof_redo.mjs <scene> <frame> [frame...]"
//
// Writes tools/frames/out/proof/<scene>/redo.png: each fixed frame before and after, on dark. The key comes from Secret
// Manager and is never printed.
import { execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { createRequire } from 'node:module';
import { mkdtempSync, readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const require = createRequire(join(ROOT, 'functions/package.json'));

if (!process.env.FIRESTORE_EMULATOR_HOST || !process.env.FIREBASE_STORAGE_EMULATOR_HOST) {
  console.log('Run this inside firebase emulators:exec: it must never touch production.');
  process.exit(2);
}

const { initializeApp } = require('firebase-admin/app');
const { FieldValue, getFirestore } = require('firebase-admin/firestore');
const { getStorage } = require('firebase-admin/storage');
const OpenAI = require('openai').default;
const sharp = require('sharp');
const { runRedo, startRedo } = require('../functions/lib/sceneJobs.js');
const { openaiServices } = require('../functions/lib/openaiDeps.js');
const { unfitted } = require('../functions/lib/frameSheet.js');
const { packSheets } = require('../functions/lib/sheetPlan.js');

const [scene, ...asked] = process.argv.slice(2);
const redone = asked.map(Number);
const OUT = join(ROOT, 'tools/frames/out/proof', scene);
// A remade border can take 2 more calls per frame
const MOST_CALLS = redone.length * 3;

const env = Object.fromEntries(readFileSync(join(ROOT, 'functions/.env'), 'utf8').split('\n').filter((l) => /^[A-Z_]+=/.test(l)).map((l) => l.split(/=(.*)/s).slice(0, 2)));
const KEY = execFileSync('firebase', ['functions:secrets:access', 'OPENAI_API_KEY', '--project', 'reality-check-36679'], { cwd: ROOT, stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();

initializeApp({ projectId: 'demo-doompet', storageBucket: 'demo-doompet.appspot.com' });
const db = getFirestore();
const bucket = getStorage().bucket();
await db.collection('config').doc('pricing').set({ creditsPerSheetFrame: 0.1, creditsPerFrame: 0.2, creditsPerRedoFrame: 0.2, freeFixFrames: 3, frameStops: [10, 20, 30], defaultFrames: 20 });

const name = (id) => `f${String(id).padStart(3, '0')}`;
const uid = `proof-${randomUUID()}`;
const jobId = randomUUID();
const prefix = `sceneData/${uid}/${jobId}/`;
const planBytes = readFileSync(join(OUT, 'plan.json'));
const plan = JSON.parse(planBytes.toString('utf8'));
const unpacked = mkdtempSync(join(tmpdir(), 'proof-redo-'));
execFileSync('unzip', ['-q', join(OUT, `${scene}.doompet`), '-d', unpacked]);

await bucket.file(`${prefix}plan.json`).save(planBytes, { contentType: 'application/json', resumable: false });
const cut = new Set(packSheets(plan).sheets.flatMap((s) => s.cells).filter((id) => id !== null));
for (let id = 0; id < plan.frames.length; id++) {
  await bucket.file(`${prefix}frames/${name(id)}.webp`).save(readFileSync(join(unpacked, `${name(id)}.webp`)), { contentType: 'image/webp', resumable: false });
  // Scenes made before cut frames kept their source at full scale
  const source = readFileSync(join(OUT, 'src', `${name(id)}.png`));
  await bucket.file(`${prefix}src/${name(id)}.png`).save(cut.has(id) ? await unfitted(source) : source, { contentType: 'image/png', resumable: false });
}
await db.collection('users').doc(uid).set({ credits: 100 });
await db.collection('sceneJobs').doc(jobId).set({
  uid, description: 'a proof scene', style: 'PIXEL', frames: plan.frames.length, framesTotal: plan.frames.length, framesDone: plan.frames.length,
  hasPhoto: false, price: 3, status: 'done', run: 1, revision: 1, billed: true, images: 0, ultra: false, createdAt: FieldValue.serverTimestamp(),
});

const ai = openaiServices(new OpenAI({ apiKey: KEY, maxRetries: 0 }), { planModel: env.PLAN_MODEL, imageModel: env.IMAGE_MODEL, imageQuality: env.IMAGE_QUALITY });
const queue = [];
let calls = 0;
const deps = {
  db,
  bucket,
  format: readFileSync(join(ROOT, 'docs/scene-format/README.md'), 'utf8'),
  now: () => Date.now(),
  sleep: (ms) => new Promise((go) => setTimeout(go, ms)),
  enqueueScene: async () => {},
  enqueueRedo: async (data) => { queue.push(data); },
  plan: ai.plan,
  flagged: ai.flagged,
  image: async (req) => {
    if (++calls > MOST_CALLS) throw new Error(`Stopped at ${MOST_CALLS} image calls`);
    return ai.image(req);
  },
  notify: async () => {},
};
await startRedo(deps, uid, { jobId, redoId: randomUUID(), frames: redone, credits: 0 });
while (queue.length) {
  const next = queue.shift();
  await runRedo(deps, next.jobId, next.redoId);
}
const job = (await db.collection('sceneJobs').doc(jobId).get()).data();
console.log(`${scene}: fix ${job.redo.status}, ${job.images} images paid, ${calls} calls, revision ${job.revision}`);
if (job.redo.status !== 'done') process.exit(1);

async function drawnBox(webp) {
  const { data, info } = await sharp(webp).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  let [left, right, top, bottom] = [info.width, -1, info.height, -1];
  for (let y = 0; y < info.height; y++) {
    for (let x = 0; x < info.width; x++) {
      if (data[(y * info.width + x) * 4 + 3] <= 96) continue;
      [left, right, top, bottom] = [Math.min(left, x), Math.max(right, x), Math.min(top, y), Math.max(bottom, y)];
    }
  }
  return `${right - left + 1}x${bottom - top + 1}`;
}

const tiles = [];
const dark = { r: 18, g: 18, b: 22 };
for (let i = 0; i < redone.length; i++) {
  const id = redone[i];
  const before = readFileSync(join(unpacked, `${name(id)}.webp`));
  const [after] = await bucket.file(`${prefix}frames/${name(id)}.webp`).download();
  const clip = plan.clips.find((c) => c.frames.includes(id)).frames;
  const others = await Promise.all([...new Set(clip)].filter((f) => f !== id).map(async (f) => `${f}: ${await drawnBox(readFileSync(join(unpacked, `${name(f)}.webp`)))}`));
  console.log(`frame ${id}: before ${await drawnBox(before)}, after ${await drawnBox(after)}; its clip ${others.join(', ')}`);
  for (const [column, picture] of [before, after].entries()) tiles.push({ input: await sharp(picture).flatten({ background: dark }).png().toBuffer(), left: column * 388, top: i * 388 });
}
await sharp({ create: { width: 2 * 388, height: redone.length * 388, channels: 3, background: { r: 90, g: 90, b: 90 } } }).composite(tiles).png().toFile(join(OUT, 'redo.png'));
console.log(readdirSync(OUT).includes('redo.png') ? 'wrote redo.png' : 'no picture');
