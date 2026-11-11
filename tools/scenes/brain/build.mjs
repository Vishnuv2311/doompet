// Builds the brain scene (scene.json + WebP frames) from the white-background PNGs in tools/scenes/brain/art.
// Usage: node tools/scenes/brain/build.mjs [out dir]   (default: the built-in scene, SceneChoice.BRAIN)
// Same shape as tools/scenes/build.mjs: 10 stage poses (p01..p10) held while idle, and on each reel the stage's
// pimple swells (s, then r) and goes back to its pose. r1/s1 serve stages 1-3, r2/s2 4-6, r3/s3 7-9, r4/s4 10.
import { createRequire } from 'module';
import fs from 'fs';
const ROOT = new URL('../../..', import.meta.url).pathname;
const require = createRequire(`${ROOT}functions/package.json`);
const sharp = require('sharp');
const SRC = `${ROOT}tools/scenes/brain/art`;
const OUT = process.argv[2] || `${ROOT}app/src/main/assets/builtin/brain`;

// Near-white joined to the border becomes clear, a light rim next to it is eroded twice, then a soft edge
// (the cut-out of tools/scenes/build.mjs)
async function cutout(file) {
  const { data, info } = await sharp(file).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  const { width: w, height: h } = info, n = w * h;
  const light = (p, lo) => { const i = p * 4; return Math.min(data[i], data[i+1], data[i+2]) > lo && Math.max(data[i], data[i+1], data[i+2]) - Math.min(data[i], data[i+1], data[i+2]) < 24; };
  const bg = new Uint8Array(n); const q = [];
  for (let x = 0; x < w; x++) q.push(x, (h-1)*w + x);
  for (let y = 0; y < h; y++) q.push(y*w, y*w + w - 1);
  while (q.length) { const p = q.pop(); if (bg[p] || !light(p, 226)) continue; bg[p] = 1; const x = p % w;
    if (x > 0) q.push(p-1); if (x < w-1) q.push(p+1); if (p >= w) q.push(p-w); if (p < n-w) q.push(p+w); }
  const nextToBg = p => { const x = p % w; return (x > 0 && bg[p-1]) || (x < w-1 && bg[p+1]) || (p >= w && bg[p-w]) || (p < n-w && bg[p+w]); };
  for (let pass = 0; pass < 2; pass++) { const add = [];
    for (let p = 0; p < n; p++) if (!bg[p] && light(p, 200) && nextToBg(p)) add.push(p);
    for (const p of add) bg[p] = 1; }
  for (let p = 0; p < n; p++) { const i = p * 4;
    if (bg[p]) { data[i+3] = 0; continue; }
    if (nextToBg(p)) data[i+3] = 170; }
  return sharp(data, { raw: { width: w, height: h, channels: 4 } }).png().toBuffer();
}

const webp = s => s.webp({ quality: 82, alphaQuality: 90, effort: 6 });
const pad = i => `f${String(i).padStart(3, '0')}.webp`;

fs.rmSync(OUT, { recursive: true, force: true });
fs.mkdirSync(OUT, { recursive: true });
const frames = [], weights = [];
const add = async (name, weight) => {
  const f = pad(frames.length);
  // The brain is drawn 25% smaller than the other scenes (owner, 2026-11-10): its box is the widget itself
  // (1 width, not 1.25) and the art fills 15/16 of each frame, so it covers 0.75 of the old 85 dp square
  const art = await sharp(await cutout(`${SRC}/${name}.png`)).resize(360, 360).png().toBuffer();
  await webp(sharp(art).extend({ top: 12, bottom: 12, left: 12, right: 12, background: { r: 0, g: 0, b: 0, alpha: 0 } })).toFile(`${OUT}/${f}`);
  frames.push(f); weights.push(weight);
  return frames.length - 1;
};

const pose = [];
for (let n = 1; n <= 10; n++) pose.push(await add(`p${String(n).padStart(2, '0')}`, 100));
const big = [], small = [];
for (let n = 1; n <= 4; n++) { big.push(await add(`r${n}`, 100)); small.push(await add(`s${n}`, 60)); }

const clips = {}, stages = [];
for (let n = 1; n <= 10; n++) {
  const g = n <= 3 ? 0 : n <= 6 ? 1 : n <= 9 ? 2 : 3;
  const s = small[g], r = big[g];
  clips[`idle${n}`] = { frames: [pose[n - 1]], fps: 1 };
  clips[`hit${n}`] = { frames: [s, s, r, r, r, r, r, pose[n - 1]], fps: 8 };
  const stage = { from: (n - 1) / 9, idle: `idle${n}`, hit: `hit${n}` };
  if (n > 1) stage.enter = `hit${n}`;
  stages.push(stage);
}
stages[9].from = 1;

const scene = {
  format: 1, name: 'Brain · pimples', frames, weights, clips, stages, box: { size: 1, widgetX: 0, widgetY: 0 },
  about: { description: 'A brain that grows a pimple with every reel, and goes dark where it was', madeBy: 'OpenAI image generation' },
};
fs.writeFileSync(`${OUT}/scene.json`, JSON.stringify(scene, null, 1) + '\n');
const bytes = frames.reduce((sum, f) => sum + fs.statSync(`${OUT}/${f}`).size, 0);
console.log(`brain: ${frames.length} frames, ${(bytes / 1024).toFixed(0)} KiB -> ${OUT}`);
