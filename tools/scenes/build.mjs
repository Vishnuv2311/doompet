// Builds the twelve built-in scenes (scene.json + WebP frames) from the white-background PNGs in tools/scenes/<id>/art.
// Usage: node tools/scenes/build.mjs [id...]   (all scenes when none are named)
// Output: app/src/main/assets/builtin/<id>/. Design: docs/superpowers/specs/2026-11-05-fourteen-scenes-design.md
//
// Every scene has the same shape: 10 stage poses (p01..p10, held while idle, so a quiet scene never redraws),
// 4 reactions (r1 drawn on p02, r2 on p05, r3 on p08, r4 on p10) played on each reel, and for the scenes with a
// thrown thing, t1 in flight and t2 after it lands. A stage's hit is its group's reaction, back to its pose; its
// enter is the same, so moving to a new stage plays a hit and then shows the new pose.
import { createRequire } from 'module';
import fs from 'fs';
const ROOT = new URL('../..', import.meta.url).pathname;
const require = createRequire(`${ROOT}functions/package.json`);
const sharp = require('sharp');

// name: shown on the scene's page; throw: how its thrown thing flies (none for scenes whose reaction is the hit)
const SCENES = {
  wet_cat: {
    name: 'Kitten · water balloons', strict: true, description: 'A kitten hit by water balloons, more soaked with every reel',
    throw: { edges: ['LEFT', 'RIGHT', 'TOP'], size: 0.3, to: { x: 0.5, y: 0.42 }, lift: 0.25, ms: 900, after: { dx: 0, dy: 0.02, ms: 400 } },
  },
  stung_dog: {
    name: 'Puppy · bees', description: 'A puppy stung by bees, puffier with every reel',
    // The bee's art faces right; it comes in from the right, top or bottom, so its flight frame is mirrored to face
    // left. The flying-away frame faces right and leaves up and to the right
    throw: { edges: ['RIGHT', 'TOP', 'BOTTOM'], size: 0.24, to: { x: 0.55, y: 0.38 }, lift: 0.15, ms: 1100, flopThrown: true,
      after: { dx: 0.9, dy: -0.8, lift: 0.1, ms: 900 } },
  },
  snow_bunny: {
    name: 'Bunny · snowballs', strict: true, description: 'A bunny hit by snowballs, buried deeper with every reel',
    throw: { edges: ['LEFT', 'RIGHT', 'TOP'], size: 0.26, to: { x: 0.5, y: 0.35 }, lift: 0.25, ms: 900, after: { dx: 0, dy: 0.02, ms: 400 } },
  },
  messy_panda: {
    name: 'Panda · tomatoes', description: 'A panda hit by tomatoes and eggs, messier with every reel',
    throw: { edges: ['LEFT', 'RIGHT', 'TOP'], size: 0.28, to: { x: 0.5, y: 0.38 }, lift: 0.25, ms: 900, after: { dx: 0, dy: 0.02, ms: 400 } },
  },
  otter: { name: 'Otter · mirror', description: 'An otter whose mirror turns to show you, slumped over your phone' },
  duckling: { name: 'Duckling · tiny phone', description: 'A duckling that copies you, its toys drifting away' },
  story_cat: { name: 'Cat · stories', description: 'A cat whose stories fade, one picture at a time' },
  nest: {
    name: 'Bluebird · cold nest', strict: true, description: 'A bluebird whose nest frosts over, egg and all',
    throw: { edges: ['TOP'], size: 0.2, to: { x: 0.45, y: 0.3 }, lift: 0, ms: 1800 },
  },
  squirrel: { name: 'Squirrel · acorns', description: "A squirrel whose acorns roll away, one per reel" },
  fox: { name: 'Fox · grey canvas', description: 'A painter fox whose canvas turns grey' },
  tortoise: { name: 'Tortoise · flower', description: 'A tortoise whose flower loses its petals' },
  pup: { name: 'Pup · empty bowl', description: 'A shelter pup whose bowl empties' },
};

// Near-white joined to the border becomes clear; a light rim next to it is eroded twice, then a soft edge
// (as tools/baby/build.mjs)
// strict: for white art (snow, splashes) only pure, neutral white counts as background, and no rim is eroded
async function cutout(file, strict = false) {
  const { data, info } = await sharp(file).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  const { width: w, height: h } = info, n = w * h;
  const spread = strict ? 4 : 24;
  const light = (p, lo) => { const i = p * 4; return Math.min(data[i], data[i+1], data[i+2]) > lo && Math.max(data[i], data[i+1], data[i+2]) - Math.min(data[i], data[i+1], data[i+2]) < spread; };
  const bg = new Uint8Array(n); const q = [];
  for (let x = 0; x < w; x++) q.push(x, (h-1)*w + x);
  for (let y = 0; y < h; y++) q.push(y*w, y*w + w - 1);
  while (q.length) { const p = q.pop(); if (bg[p] || !light(p, strict ? 248 : 226)) continue; bg[p] = 1; const x = p % w;
    if (x > 0) q.push(p-1); if (x < w-1) q.push(p+1); if (p >= w) q.push(p-w); if (p < n-w) q.push(p+w); }
  const nextToBg = p => { const x = p % w; return (x > 0 && bg[p-1]) || (x < w-1 && bg[p+1]) || (p >= w && bg[p-w]) || (p < n-w && bg[p+w]); };
  for (let pass = 0; pass < (strict ? 0 : 2); pass++) { const add = [];
    for (let p = 0; p < n; p++) if (!bg[p] && light(p, 200) && nextToBg(p)) add.push(p);
    for (const p of add) bg[p] = 1; }
  for (let p = 0; p < n; p++) { const i = p * 4;
    if (bg[p]) { data[i+3] = 0; continue; }
    if (nextToBg(p)) data[i+3] = 170; }
  return sharp(data, { raw: { width: w, height: h, channels: 4 } }).png().toBuffer();
}

const webp = s => s.webp({ quality: 82, alphaQuality: 90, effort: 6 });
const pad = i => `f${String(i).padStart(3, '0')}.webp`;

async function build(id) {
  const s = SCENES[id];
  const src = `${ROOT}tools/scenes/${id}/art`;
  const cut = file => cutout(file, !!s.strict);
  const out = `${ROOT}app/src/main/assets/builtin/${id}`;
  fs.rmSync(out, { recursive: true, force: true });
  fs.mkdirSync(out, { recursive: true });
  const frames = [], weights = [];
  const add = async (img, weight) => { const name = pad(frames.length); await webp(img).toFile(`${out}/${name}`); frames.push(name); weights.push(weight); return frames.length - 1; };

  const pose = [];
  for (let n = 1; n <= 10; n++) pose.push(await add(sharp(await cut(`${src}/p${String(n).padStart(2, '0')}.png`)).resize(384, 384), 100));
  const react = [];
  for (let n = 1; n <= 4; n++) react.push(await add(sharp(await cut(`${src}/r${n}.png`)).resize(384, 384), 100));
  // Thrown things are trimmed to their art and fitted into 256 px, as the baby's mosquito
  const small = async (file, flop) => {
    const trimmed = await sharp(await cut(file)).trim({ threshold: 0 }).png().toBuffer();
    let img = sharp(trimmed).resize(256, 256, { fit: 'contain', background: { r: 0, g: 0, b: 0, alpha: 0 } });
    return flop ? sharp(await img.png().toBuffer()).flop() : img;
  };

  const clips = {}, stages = [];
  for (let n = 1; n <= 10; n++) {
    const r = react[n <= 3 ? 0 : n <= 6 ? 1 : n <= 9 ? 2 : 3];
    clips[`idle${n}`] = { frames: [pose[n - 1]], fps: 1 };
    clips[`hit${n}`] = { frames: [r, r, r, r, r, pose[n - 1]], fps: 6 };
    const stage = { from: (n - 1) / 9, idle: `idle${n}`, hit: `hit${n}` };
    if (n > 1) stage.enter = `hit${n}`;
    stages.push(stage);
  }
  stages[9].from = 1;

  const scene = { format: 1, name: s.name, frames, weights, clips, stages, box: { size: 1.25, widgetX: 0.1, widgetY: 0.15 } };
  if (s.throw) {
    const t = s.throw;
    const t1 = await add(await small(`${src}/t1.png`, t.flopThrown), 100);
    clips.fly = { frames: [t1], fps: 1 };
    scene.throw = { edges: t.edges, thrown: { clip: 'fly', size: t.size, to: t.to, lift: t.lift, ms: t.ms } };
    if (t.after) {
      const t2 = await add(await small(`${src}/t2.png`, false), 60);
      clips.away = { frames: [t2, t2, t2], fps: 8 };
      scene.throw.after = { clip: 'away', dx: t.after.dx, dy: t.after.dy, lift: t.after.lift ?? 0, ms: t.after.ms };
    }
  }
  scene.about = { description: s.description, madeBy: 'Codex and OpenAI image generation' };
  fs.writeFileSync(`${out}/scene.json`, JSON.stringify(scene, null, 1) + '\n');
  const bytes = frames.reduce((sum, f) => sum + fs.statSync(`${out}/${f}`).size, 0);
  console.log(`${id}: ${frames.length} frames, ${(bytes / 1024).toFixed(0)} KiB`);
}

const ids = process.argv.slice(2).length ? process.argv.slice(2) : Object.keys(SCENES);
for (const id of ids) {
  if (!SCENES[id]) throw new Error(`unknown scene ${id}`);
  await build(id);
}
