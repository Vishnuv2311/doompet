// Makes a scene's images with the same OpenAI settings as the Our AI server (functions/src/index.ts):
// the start image first, then the woken, hurt and final looks as edits of it, and the small things fresh.
// Usage: node gen.mjs scenes/<id>.json   (writes out/<id>/<slot>.png, skips slots already made)
import { execSync } from 'node:child_process';
import { readFileSync, writeFileSync, existsSync, mkdirSync } from 'node:fs';
import { basename, dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const REPO = join(dirname(fileURLToPath(import.meta.url)), '..', '..', '..');

const file = process.argv[2], id = basename(file, '.json');
const scene = JSON.parse(readFileSync(file, 'utf8')), o = scene.recipe;
const OUT = join('out', id); mkdirSync(OUT, { recursive: true });
const KEY = execSync('firebase functions:secrets:access OPENAI_API_KEY --project reality-check-36679', { cwd: REPO, stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
const MODEL = 'gpt-image-2.5-flare', QUALITY = 'medium';
const RULES = 'Bold flat cartoon sticker style. Transparent background: nothing else in the picture, no ground, shadow, text or frame. Cartoonish, no blood or gore.';
const SAME = 'Keep exactly the same character, camera, angle, size and position as the given image, so they line up when swapped.';
const common = { model: MODEL, background: 'transparent', output_format: 'png', size: '1024x1024', quality: QUALITY };

async function call(slot, prompt, from) {
  const path = join(OUT, slot + '.png');
  if (existsSync(path)) return path;
  const t = Date.now();
  let res;
  for (let attempt = 0; attempt < 12; attempt++) {
    // The account allows 20 images a minute: wait out a rate limit and try again
    if (attempt && res && res.status === 429) await new Promise(r => setTimeout(r, 8000 + Math.random() * 8000));
    if (from) {
      const fd = new FormData();
      for (const [k, v] of Object.entries(common)) fd.append(k, v);
      fd.append('prompt', prompt);
      fd.append('image', new Blob([readFileSync(from)], { type: 'image/png' }), 'start.png');
      res = await fetch('https://api.openai.com/v1/images/edits', { method: 'POST', headers: { Authorization: `Bearer ${KEY}` }, body: fd });
    } else {
      res = await fetch('https://api.openai.com/v1/images/generations', { method: 'POST', headers: { Authorization: `Bearer ${KEY}`, 'Content-Type': 'application/json' }, body: JSON.stringify({ ...common, prompt, n: 1 }) });
    }
    if (res.ok || (res.status < 500 && res.status !== 429)) break;
  }
  const j = await res.json();
  if (!res.ok) { console.log(`${id}/${slot}: FAILED ${res.status} ${(j.error && j.error.message || '').slice(0, 200)}`); return null; }
  writeFileSync(path, Buffer.from(j.data[0].b64_json, 'base64'));
  console.log(`${id}/${slot}: ok in ${((Date.now() - t) / 1000).toFixed(0)} s`);
  return path;
}
const g = (p) => p.split('.').reduce((a, k) => a == null ? a : a[k], o);
const victim = await call('victim', `${g('art.victim.prompt')}, whole and centered, filling about 80% of a square image. ${RULES}`);
if (!victim) process.exit(1);
const jobs = [];
const asleep = g('state.start') === 'ASLEEP';
if (asleep && g('art.awake.prompt')) jobs.push(call('woken', `${g('art.awake.prompt')}. ${SAME} ${RULES}`, victim));
if (g('art.hurt.prompt')) jobs.push(call('hurt', `${g('art.hurt.prompt')}. ${SAME} ${RULES}`, victim));
if (g('art.final.prompt')) jobs.push(call('final', `${g('art.final.prompt')}. Same character and style as the given image, the same size, filling about 80% of a square image. ${RULES}`, victim));
if (g('art.thrown.prompt')) jobs.push(call('thrown', `${g('art.thrown.prompt')}, a single one on its own, centered, filling most of a square image${g('thrown.pointFirst') ? `, its front pointing straight up` : ''}. ${RULES}`));
if (g('damage.prompt') && g('damage.kind') !== 'NONE') jobs.push(call('mark', `${g('damage.prompt')}, on its own, centered in a square image, as a sticker that is laid over the victim at the spot it was hit. ${RULES}`));
if (g('art.stays.prompt')) jobs.push(call('stays', `${g('art.stays.prompt')}, a single one on its own, centered, filling most of a square image. ${RULES}`));
if (g('thrower.prompt')) jobs.push(call('thrower', `${g('thrower.prompt')}, on its own, centered, filling most of a square image. ${RULES}`));
await Promise.all(jobs);
