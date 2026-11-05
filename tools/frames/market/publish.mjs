// Puts made scenes into the PRODUCTION market through the server's own path: uploads each pack as a submission of the
// given account, queues the server's check (screening, copy check, clean re-encode), approves it once it is waiting,
// as the admin website would, and waits for the publish trigger to make it live.
//
//   gcloud auth application-default login            (once)
//   node tools/frames/market/publish.mjs --uid <uid> [--rank N] [name...]
//   node tools/frames/market/publish.mjs --find      (lists accounts that have a market handle)
//
// Scenes come from scenes.json (title, idea, style) and their packs from tools/frames/out/proof/<name>/<name>.doompet.
// published.json records each submission, so a re-run never submits a scene twice: it carries on from where it was.
// The account must have joined the market in the app (a handle and the current rules).
import { randomUUID } from 'node:crypto';
import { createRequire } from 'node:module';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const ROOT = resolve(HERE, '../../..');
const require = createRequire(join(ROOT, 'functions/package.json'));
const { initializeApp } = require('firebase-admin/app');
const { getFirestore, Timestamp } = require('firebase-admin/firestore');
const { getStorage } = require('firebase-admin/storage');
const { getFunctions } = require('firebase-admin/functions');

if (process.env.FIRESTORE_EMULATOR_HOST) { console.log('This publishes to production; run it outside the emulators.'); process.exit(2); }

const args = process.argv.slice(2);
const flag = (name) => { const i = args.indexOf(name); if (i < 0) return undefined; const v = args[i + 1]; args.splice(i, 2); return v; };
const find = args.includes('--find') && args.splice(args.indexOf('--find'), 1);
const uid = flag('--uid');
const rank = Number(flag('--rank') ?? 0);

initializeApp({ projectId: 'reality-check-36679', storageBucket: 'reality-check-36679.firebasestorage.app' });
const db = getFirestore();
const bucket = getStorage().bucket();

if (find) {
  const users = await db.collection('users').where('handle', '>', '').get();
  for (const u of users.docs) console.log(`${u.id}  @${u.get('handle')}  rules ${u.get('marketTerms') ?? 'not accepted'}`);
  process.exit(0);
}
if (!uid) { console.log('usage: publish.mjs --uid <uid> [--rank N] [name...]   (or --find)'); process.exit(2); }

const SCENES = JSON.parse(readFileSync(join(HERE, 'scenes.json'), 'utf8'));
const LEDGER = join(HERE, 'published.json');
const ledger = existsSync(LEDGER) ? JSON.parse(readFileSync(LEDGER, 'utf8')) : {};
const save = () => writeFileSync(LEDGER, JSON.stringify(ledger, null, 1) + '\n');
const sleep = (ms) => new Promise((go) => setTimeout(go, ms));

const user = await db.collection('users').doc(uid).get();
const terms = (await db.collection('config').doc('market').get()).get('termsVersion') ?? 0;
if (typeof user.get('handle') !== 'string') { console.log('That account has no market handle: join the market in the app first.'); process.exit(1); }
if (!(user.get('marketTerms') >= terms)) { console.log('That account hasn\'t accepted the current market rules: accept them in the app first.'); process.exit(1); }
console.log(`Publishing as @${user.get('handle')}`);

async function waitFor(ref, done, minutes) {
  for (const end = Date.now() + minutes * 60_000; Date.now() < end; await sleep(10_000)) {
    const doc = await ref.get();
    if (done(doc)) return doc;
  }
  return null;
}

async function publish(scene) {
  const pack = join(ROOT, 'tools/frames/out/proof', scene.name, `${scene.name}.doompet`);
  if (!existsSync(pack)) return console.log(`${scene.name}: not made yet`);
  const entry = (ledger[scene.name] ??= {});
  if (entry.listingId) return console.log(`${scene.name}: already live as ${entry.listingId}`);
  const id = (entry.submissionId ??= randomUUID());
  save();
  const ref = db.collection('submissions').doc(id);
  if (!(await ref.get()).exists) {
    const file = bucket.file(`submissions/${uid}/${id}.doompet`);
    await file.save(readFileSync(pack), { contentType: 'application/octet-stream', resumable: false });
    const [meta] = await file.getMetadata();
    const now = Timestamp.now();
    await ref.create({ uid, name: scene.title, idea: scene.idea, style: scene.style, madeWith: 'other', status: 'checking', uploadMd5: meta.md5Hash, at: now, queuedAt: now });
    await getFunctions().taskQueue('checkSubmission').enqueue({ submissionId: id }).catch((e) => console.log(`${scene.name}: not queued (${e.code ?? e.message}); the hourly sweep will check it`));
    console.log(`${scene.name}: submitted ${id}`);
  }
  const checked = await waitFor(ref, (d) => d.get('status') !== 'checking', 75);
  if (!checked) return console.log(`${scene.name}: still checking; run again later`);
  if (checked.get('status') === 'refused') return console.log(`${scene.name}: refused by the check: ${checked.get('reason')} ${checked.get('note') ?? ''}`);
  if (checked.get('status') === 'waiting') {
    const s = checked.get('screening') ?? {};
    if (s.name || s.idea || (s.frames ?? []).length || s.copied?.frames) console.log(`${scene.name}: screening flagged ${JSON.stringify(s)}`);
    await ref.update({ status: 'approved', rank });
  }
  const live = await waitFor(ref, (d) => d.get('status') === 'live' || d.get('publishProblem'), 10);
  if (!live || live.get('publishProblem')) return console.log(`${scene.name}: not live: ${live ? live.get('publishProblem') : 'timed out'}`);
  entry.listingId = live.get('listingId');
  save();
  console.log(`${scene.name}: live as ${entry.listingId}`);
}

const asked = args;
await Promise.all(SCENES.filter((s) => !asked.length || asked.includes(s.name)).map((s) => publish(s).catch((e) => console.log(`${s.name}: failed: ${e.message}`))));
