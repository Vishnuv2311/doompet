// Builds the baby scene folder (scene.json + WebP frames) from Codex's white-background PNGs.
// Usage: node tools/baby/build.mjs tools/baby/art app/src/main/assets/builtin/baby
import { createRequire } from 'module';
import fs from 'fs';
const require = createRequire(new URL('../../functions/package.json', import.meta.url));
const sharp = require('sharp');
const [,, src, out] = process.argv;
fs.mkdirSync(out, { recursive: true });

// Near-white connected to the border becomes transparent; a light rim next to it is eroded twice, then a soft edge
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

const frames = [];
for (let i = 0; i <= 15; i++) {
  const name = `f${String(i).padStart(3, '0')}.webp`;
  await sharp(await cutout(`${src}/f${String(i).padStart(2, "0")}.webp`)).resize(384, 384).webp({ quality: 82, alphaQuality: 90, effort: 6 }).toFile(`${out}/${name}`);
  frames.push(name);
}
// Mosquito: flight and dive frames face left (it comes in from the right, top or bottom); m3 flies away to the right
for (const [i, m] of ['m0', 'm1', 'm2', 'm3'].entries()) {
  const name = `f${String(16 + i).padStart(3, '0')}.webp`;
  let img = sharp(await cutout(`${src}/${m}.webp`)).trim({ threshold: 0 });
  const buf = await img.png().toBuffer();
  let s = sharp(buf).resize(256, 256, { fit: 'contain', background: { r: 0, g: 0, b: 0, alpha: 0 } });
  if (m !== 'm3') s = s.flop();
  await s.webp({ quality: 82, alphaQuality: 90, effort: 6 }).toFile(`${out}/${name}`);
  frames.push(name);
}

const scene = {
  format: 1,
  name: 'Baby · mosquitoes',
  frames,
  weights: [100, 45, 100, 100, 50, 100, 100, 50, 100, 100, 60, 100, 70, 100, 100, 100, 100, 50, 60, 100],
  clips: {
    idle0: { frames: [0, 0, 0, 1, 1, 0, 0, 0, 1, 0], fps: 3 },
    hit0: { frames: [2, 2, 2, 2, 0], fps: 6 },
    idle1: { frames: [3, 3, 3, 4, 4, 4, 3, 4], fps: 2 },
    hit1: { frames: [5, 5, 5, 5, 5, 3], fps: 6 },
    idle2: { frames: [6, 6, 7, 7, 6, 7], fps: 2 },
    hit2: { frames: [8, 8, 8, 8, 8, 6], fps: 6 },
    idle3: { frames: [9, 9, 10, 10, 10, 9, 10], fps: 2 },
    hit3: { frames: [11, 11, 11, 11, 11, 11, 9], fps: 6 },
    sicken: { frames: [12, 12, 12, 12, 15, 15], fps: 4 },
    sick: { frames: [15, 15, 13, 13, 13, 15, 13, 13], fps: 2 },
    wail: { frames: [14, 14, 14, 14, 14, 15], fps: 6 },
    fly: { frames: [16, 17], fps: 18 },
    away: { frames: [18, 18, 19, 19, 19, 19, 19, 19], fps: 10 }
  },
  stages: [
    { from: 0, idle: 'idle0', hit: 'hit0' },
    { from: 0.25, idle: 'idle1', hit: 'hit1', enter: 'hit1' },
    { from: 0.5, idle: 'idle2', hit: 'hit2', enter: 'hit2' },
    { from: 0.75, idle: 'idle3', hit: 'hit3', enter: 'hit3' },
    { from: 1, idle: 'sick', hit: 'wail', enter: 'sicken' }
  ],
  box: { size: 1.25, widgetX: 0.1, widgetY: 0.15 },
  throw: {
    edges: ['RIGHT', 'TOP', 'BOTTOM'],
    thrown: { clip: 'fly', size: 0.3, to: { x: 0.52, y: 0.4 }, lift: 0.15, ms: 1100 },
    after: { clip: 'away', dx: 0.9, dy: -0.8, lift: 0.1, ms: 900 }
  },
  about: { description: 'A baby bitten by mosquitoes, sicker with every reel', madeBy: 'Codex image generation' }
};
fs.writeFileSync(`${out}/scene.json`, JSON.stringify(scene, null, 1) + '\n');
