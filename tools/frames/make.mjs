// Makes an AI frame scene from a plan, for the debug test scenes.
//
//   node tools/frames/make.mjs tools/frames/plans/<id>.json
//
// A plan is a scene.json whose `frames` are { prompt, from?, px?, weight? } and which has a top-level `style`.
// A frame with `from` is an edit of that earlier frame (so the character stays the same); one without is
// made new from text. Pictures are cached as PNG in tools/frames/out/<id>/ (a re-run continues from the
// cache), converted to WebP, and written with the scene.json (no prompts, no style; each frame's weight,
// 100 if none, goes in its weights list) to
// app/src/labScenes/assets/scenes/<id>/. The OpenAI key is read from Secret Manager and never printed.
import { execFileSync, execSync } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { basename, dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const planFile = process.argv[2];
if (!planFile) { console.log('usage: node tools/frames/make.mjs <plan.json>'); process.exit(2); }
const id = basename(planFile, '.json');
const plan = JSON.parse(readFileSync(planFile, 'utf8'));
const OUT = join(ROOT, 'tools/frames/out', id);
const DEST = join(ROOT, 'app/src/labScenes/assets/scenes', id);
mkdirSync(OUT, { recursive: true });

const KEY = execSync('firebase functions:secrets:access OPENAI_API_KEY --project reality-check-36679', { cwd: ROOT, stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
const RULES = 'Transparent background: nothing else in the picture, no ground, shadow, text or frame. Cartoonish, no blood or gore.';
const SAME = 'Keep exactly the same character, art style, camera, angle, size and position as the given image, so the pictures line up when played as animation frames; change only what is described.';
const common = { model: 'gpt-image-2.5-flare', background: 'transparent', output_format: 'png', size: '1024x1024', quality: 'medium' };

async function call(i, prompt, from) {
  const path = join(OUT, `${i}.png`);
  if (existsSync(path)) return path;
  const t = Date.now();
  let res;
  for (let attempt = 0; attempt < 12; attempt++) {
    if (attempt && res && res.status === 429) await new Promise(r => setTimeout(r, 8000 + Math.random() * 8000));
    if (from) {
      const fd = new FormData();
      for (const [k, v] of Object.entries(common)) fd.append(k, v);
      fd.append('prompt', prompt);
      fd.append('image', new Blob([readFileSync(from)], { type: 'image/png' }), 'frame.png');
      res = await fetch('https://api.openai.com/v1/images/edits', { method: 'POST', headers: { Authorization: `Bearer ${KEY}` }, body: fd });
    } else {
      res = await fetch('https://api.openai.com/v1/images/generations', { method: 'POST', headers: { Authorization: `Bearer ${KEY}`, 'Content-Type': 'application/json' }, body: JSON.stringify({ ...common, prompt, n: 1 }) });
    }
    if (res.ok || (res.status < 500 && res.status !== 429)) break;
  }
  const j = await res.json();
  if (!res.ok) { console.log(`${id}/${i}: FAILED ${res.status} ${(j.error && j.error.message || '').slice(0, 200)}`); return null; }
  writeFileSync(path, Buffer.from(j.data[0].b64_json, 'base64'));
  console.log(`${id}/${i}: ok in ${((Date.now() - t) / 1000).toFixed(0)} s`);
  return path;
}

// At most 4 calls at once; a frame waits for the frame it edits
let running = 0;
const waiting = [];
async function slot(fn) {
  if (running >= 4) await new Promise(r => waiting.push(r));
  running++;
  try { return await fn(); } finally { running--; waiting.shift()?.(); }
}
const made = [];
plan.frames.forEach((f, i) => {
  made[i] = (async () => {
    const from = f.from == null ? null : await made[f.from];
    if (f.from != null && !from) return null;
    const prompt = from ? `${f.prompt}. ${SAME} ${plan.style} ${RULES}` : `${f.prompt}. ${plan.style} ${RULES}`;
    return slot(() => call(i, prompt, from));
  })();
});
const paths = await Promise.all(made);
const missing = paths.map((p, i) => p ? null : i).filter(i => i != null);
if (missing.length) { console.log(`${id}: ${missing.length} frames missing (${missing.join(', ')}); no scene written. Re-run to retry.`); process.exit(1); }

rmSync(DEST, { recursive: true, force: true });
mkdirSync(DEST, { recursive: true });
const names = paths.map((p, i) => {
  const name = `f${String(i).padStart(3, '0')}.webp`;
  execFileSync('cwebp', ['-quiet', '-q', '80', '-alpha_q', '90', '-resize', String(plan.frames[i].px || 384), '0', p, '-o', join(DEST, name)]);
  return name;
});
const { style, ...scene } = plan;
const weights = plan.frames.map(f => f.weight ?? 100);
writeFileSync(join(DEST, 'scene.json'), JSON.stringify({ ...scene, frames: names, weights }, null, 1) + '\n');
console.log(`${id}: ${names.length} frames written to ${DEST}`);
