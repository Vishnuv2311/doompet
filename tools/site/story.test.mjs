import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { PETS, LIMIT, pickPet, stageIdx, beat, headsUpOn, stateFor, bubbleFor, Volley } from '../../hosting/doompet/js/story.js';

const scene = (id) => JSON.parse(readFileSync(new URL(`../../hosting/doompet/scenes/${id}/scene.json`, import.meta.url), 'utf8'));
const pet = (id) => PETS.find((p) => p.id === id);

test('the five pets, their names and endings', () => {
  assert.deepEqual(PETS.map((p) => [p.id, p.name, p.label, p.ending]), [
    ['baby', 'baby', 'Baby', 'is very sick'],
    ['wet_cat', 'kitten', 'Kitten', "isn't okay"],
    ['duckling', 'duckling', 'Duckling', "isn't okay"],
    ['stung_dog', 'puppy', 'Puppy', "isn't okay"],
    ['brain', 'brain', 'Brain', "isn't okay"],
  ]);
  assert.equal(LIMIT, 30);
});

test('pickPet: ?pet= wins when it names a pet, else random', () => {
  assert.equal(pickPet('?pet=brain', () => 0.99).id, 'brain');
  assert.equal(pickPet('?pet=car', () => 0).id, 'baby');
  assert.equal(pickPet('', () => 0.99).id, 'brain');
});

test('stageIdx: the last stage whose from is reached', () => {
  const baby = scene('baby');
  assert.deepEqual([7, 8, 29, 30].map((n) => stageIdx(baby, n, 30)), [0, 1, 3, 4]);
});

test('beat: intro, the reels, the limit, midnight', () => {
  assert.equal(beat(0, 30).k, 'intro');
  assert.deepEqual([beat(0.35, 30).k, beat(0.35, 30).count], ['rot', 15]);
  assert.equal(beat(0.6, 30).count, 29);
  assert.equal(beat(0.585, 30).count, 28);
  assert.deepEqual([beat(0.7, 30).k, beat(0.7, 30).count], ['limit', 30]);
  const r = beat(0.8, 30);
  assert.deepEqual([r.k, r.count], ['reset', 0]);
  assert.ok(Math.abs(r.rot - 0.5) < 1e-9);
});

test('headsUpOn: from one reel before the limit until midnight', () => {
  assert.equal(headsUpOn(beat(0.585, 30), 30), false);
  assert.equal(headsUpOn(beat(0.6, 30), 30), true);
  assert.equal(headsUpOn(beat(0.7, 30), 30), true);
  assert.equal(headsUpOn(beat(0.8, 30), 30), false);
});

test('stateFor: the See for yourself line and its colour', () => {
  const kitten = pet('wet_cat');
  assert.deepEqual(stateFor(0, 30, kitten), { text: 'Fine', tone: 'green' });
  assert.deepEqual(stateFor(9, 30, kitten), { text: 'A bit hurt', tone: 'green' });
  assert.deepEqual(stateFor(10, 30, kitten), { text: 'Not doing well', tone: 'amber' });
  assert.deepEqual(stateFor(20, 30, kitten), { text: 'Really not okay', tone: 'red' });
  assert.deepEqual(stateFor(30, 30, kitten), { text: "Kitten isn't okay", tone: 'red' });
  assert.equal(stateFor(30, 30, pet('baby')).text, 'Baby is very sick');
});

test('bubbleFor: the hero pet speaks up', () => {
  assert.equal(bubbleFor(1), 'Ow.');
  assert.equal(bubbleFor(3), 'Ow.');
  assert.equal(bubbleFor(4), 'Ouch.');
  assert.equal(bubbleFor(6), 'Ouch.');
  assert.equal(bubbleFor(7), 'Please stop.');
  assert.equal(bubbleFor(8), 'Please stop.');
});

test('Volley: one shot at a time, the next shows the newest stage', () => {
  const sc = scene('wet_cat');
  const fake = { sc, shots: [], idles: [], shoot(f, done) { this.shots.push(f()); this.done = done; }, idle(s) { this.idles.push(s); } };
  const v = new Volley(fake, 30);
  v.set(5);
  assert.equal(fake.shots.length, 1);
  v.set(12);
  assert.equal(fake.shots.length, 1);
  fake.done();
  assert.equal(fake.shots.length, 2);
  assert.equal(fake.shots[1], stageIdx(sc, 12, 30));
  fake.done();
  v.set(3);
  assert.equal(fake.shots.length, 2);
  assert.equal(fake.idles.at(-1), stageIdx(sc, 3, 30));
});

// A box and image that stand in for the DOM, enough for Pet
const fakeBox = () => {
  const cls = new Set(), kids = [];
  const img = { src: '' };
  return {
    img, kids, cls, clientWidth: 100, clientHeight: 100, offsetWidth: 100,
    querySelector: (s) => (s === 'img.pet' ? img : null),
    classList: { add: (...c) => c.forEach((x) => cls.add(x)), remove: (...c) => c.forEach((x) => cls.delete(x)), contains: (c) => cls.has(c) },
    appendChild: (el) => { kids.push(el); el.remove = () => kids.splice(kids.indexOf(el), 1); },
  };
};
const urls = (sc, id) => ({ ...sc, id, frames: sc.frames.map((f) => `/scenes/${id}/${f}`) });
const idleFrame = (sc, st) => sc.frames[sc.clips[sc.stages[st].idle].frames[0]];

test('Pet: use shows the stage-0 idle frame', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  const sc = urls(scene('wet_cat'), 'wet_cat');
  const box = fakeBox(), p = new Pet(box);
  p.use(sc);
  assert.equal(box.img.src, idleFrame(sc, 0));
  assert.equal(p.sc, sc);
  p.stop();
});

test('Pet: still pets change in place, with no jolt and no wait', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  const sc = urls(scene('wet_cat'), 'wet_cat');
  const box = fakeBox(), p = new Pet(box);
  p.still = true;
  p.use(sc);
  let done = false;
  p.shoot(() => 5, () => { done = true; });
  assert.equal(done, true);
  assert.equal(box.cls.has('jolt'), false);
  assert.equal(box.kids.length, 0);
  assert.equal(box.img.src, idleFrame(sc, 5));
  p.stop();
});

test('Pet: stop takes a thrown thing off and cancels its hit', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  globalThis.requestAnimationFrame = (cb) => setTimeout(() => cb(performance.now()), 16);
  globalThis.document = { createElement: () => ({ style: {}, className: '', src: '' }) };
  const sc = urls(scene('wet_cat'), 'wet_cat');
  const box = fakeBox(), p = new Pet(box);
  p.use(sc);
  let done = false;
  p.shoot(() => 3, () => { done = true; });
  assert.equal(box.kids.length, 1);
  p.stop();
  assert.equal(box.kids.length, 0);
  await new Promise((r) => setTimeout(r, 900));
  assert.equal(done, false);
  assert.equal(box.cls.has('jolt'), false);
  delete globalThis.requestAnimationFrame;
  delete globalThis.document;
});

test('Pet: a hit squashes even after a hop', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  const sc = urls(scene('wet_cat'), 'wet_cat');
  const box = fakeBox(), p = new Pet(box);
  p.use(sc);
  box.cls.add('hop');
  p.hit(1, () => {});
  assert.equal(box.cls.has('jolt'), true);
  assert.equal(box.cls.has('hop'), false, 'a later .hop rule would win over .jolt');
  p.stop();
});

test('Pet: a paused idle loop stops at the end of its round and resumes', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  const sc = { id: 't', frames: ['a', 'b'], clips: { idle: { frames: [0, 1], fps: 50 } }, stages: [{ from: 0, idle: 'idle', hit: 'idle' }] };
  const box = fakeBox(), p = new Pet(box);
  p.use(sc);
  p.pause();
  await new Promise((r) => setTimeout(r, 120));
  let changes = 0, last = box.img.src;
  const watch = setInterval(() => { if (box.img.src !== last) { changes++; last = box.img.src; } }, 5);
  await new Promise((r) => setTimeout(r, 200));
  assert.equal(changes, 0, 'no frames while paused');
  p.resume();
  await new Promise((r) => setTimeout(r, 200));
  clearInterval(watch);
  assert.ok(changes >= 3, `frames again after resume (${changes})`);
  p.stop();
});

test('Pet: a shot still finishes while paused', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  const sc = { id: 't', frames: ['a', 'b'], clips: { idle: { frames: [0, 1], fps: 50 }, hit: { frames: [1, 1], fps: 50 } }, stages: [{ from: 0, idle: 'idle', hit: 'hit' }] };
  const box = fakeBox(), p = new Pet(box);
  p.use(sc);
  p.pause();
  let done = false;
  p.hit(0, () => { done = true; });
  await new Promise((r) => setTimeout(r, 150));
  assert.equal(done, true);
  p.stop();
});

// ---------- second round: fixes and a faster first hit ----------

test('healthTone: green, then amber under 60, then red under 30', async () => {
  const { healthTone } = await import('../../hosting/doompet/js/story.js');
  assert.deepEqual([100, 60, 57, 30, 27, 0].map(healthTone), ['green', 'green', 'amber', 'amber', 'red', 'red']);
});

test('Volley: a reset during a shot still ends on the stage-0 pet', () => {
  const sc = scene('baby');
  const fake = { sc, shots: [], idles: [], shoot(f, done) { this.shots.push(f()); this.done = done; }, idle(s) { this.idles.push(s); } };
  const v = new Volley(fake, 30);
  v.set(24);
  v.reset();
  fake.done();
  assert.equal(fake.idles.at(-1), 0);
});

test('Volley: a shot whose count went back down lands with no hit', () => {
  const sc = scene('wet_cat');
  const fake = { sc, idles: [], shoot(f, done) { this.land = f; this.done = done; }, idle(s) { this.idles.push(s); } };
  const v = new Volley(fake, 30);
  v.set(15);
  v.set(0);
  assert.equal(fake.land(), -1);
  assert.equal(fake.idles.at(-1), stageIdx(sc, 0, 30));
  let again = false;
  fake.shoot = () => { again = true; };
  fake.done();
  assert.equal(again, false);
});

// A stand-in for requestAnimationFrame and document.createElement, with a sprite that counts its src writes
const fakeDom = () => {
  globalThis.requestAnimationFrame = (cb) => setTimeout(() => cb(performance.now()), 16);
  const made = [];
  globalThis.document = { createElement: () => {
    const sp = { style: {}, className: '', writes: 0, _src: '' };
    Object.defineProperty(sp, 'src', { get() { return this._src; }, set(v) { this.writes++; this._src = v; } });
    made.push(sp);
    return sp;
  } };
  return { made, done: () => { delete globalThis.requestAnimationFrame; delete globalThis.document; } };
};

test('Pet: a shot told not to land takes the thrown thing away, with no hit', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  const dom = fakeDom();
  const sc = urls(scene('wet_cat'), 'wet_cat');
  const box = fakeBox(), p = new Pet(box);
  p.use(sc);
  let done = false;
  p.shoot(() => -1, () => { done = true; });
  await new Promise((r) => setTimeout(r, 900));
  assert.equal(done, true);
  assert.equal(box.cls.has('jolt'), false);
  assert.equal(box.kids.length, 0);
  p.stop();
  dom.done();
});

test('Pet: the thrown thing changes picture only when its frame changes', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  const dom = fakeDom();
  const sc = urls(scene('wet_cat'), 'wet_cat');
  const p = new Pet(fakeBox());
  p.use(sc);
  p.shoot(() => 1, () => {});
  await new Promise((r) => setTimeout(r, 1400));
  assert.ok(dom.made[0].writes <= 3, `${dom.made[0].writes} writes`);
  p.stop();
  dom.done();
});

test('firstFrames: what the first shot needs, and no more', async () => {
  const { firstFrames } = await import('../../hosting/doompet/js/story.js');
  const sc = urls(scene('baby'), 'baby');
  const need = new Set([sc.stages[0].idle, sc.stages[0].hit, sc.throw.thrown.clip, sc.throw.after.clip].flatMap((c) => sc.clips[c].frames).map((i) => sc.frames[i]));
  assert.deepEqual(new Set(firstFrames(sc)), need);
  assert.ok(firstFrames(sc).length < sc.frames.length);
  const brain = urls(scene('brain'), 'brain');
  assert.ok(firstFrames(brain).every((u) => u.startsWith('/scenes/brain/')));
});

test('preload: frames count as loaded once decoded; a broken one never does', async () => {
  const { preload } = await import('../../hosting/doompet/js/story.js');
  globalThis.Image = class { decode() { return this.src.endsWith('bad') ? Promise.reject(new Error('x')) : Promise.resolve(); } };
  const sc = { frames: ['a', 'b', 'bad'] };
  await preload(sc, ['a']);
  assert.deepEqual([...sc.loaded], ['a']);
  await preload(sc);
  assert.deepEqual([...sc.loaded].sort(), ['a', 'b']);
  delete globalThis.Image;
});

test('Pet: a frame that has not loaded yet is skipped, the last one stays', async () => {
  const { Pet } = await import('../../hosting/doompet/js/story.js');
  const sc = { id: 't', frames: ['a', 'b'], loaded: new Set(['a']), clips: { idle: { frames: [0, 1], fps: 50 } }, stages: [{ from: 0, idle: 'idle', hit: 'idle' }] };
  const box = fakeBox(), p = new Pet(box);
  p.use(sc);
  const seen = new Set();
  const watch = setInterval(() => seen.add(box.img.src), 5);
  await new Promise((r) => setTimeout(r, 150));
  clearInterval(watch);
  assert.deepEqual([...seen], ['a']);
  sc.loaded.add('b');
  await new Promise((r) => setTimeout(r, 100));
  assert.equal(['a', 'b'].includes(box.img.src), true);
  p.stop();
});

test('Pet: a frame that arrives late shows as soon as it loads', async () => {
  const { Pet, preload } = await import('../../hosting/doompet/js/story.js');
  globalThis.Image = class { decode() { return Promise.resolve(); } };
  const sc = { id: 't', frames: ['a', 'b'], loaded: new Set(['a']), clips: { idle0: { frames: [0], fps: 1 }, idle1: { frames: [1], fps: 1 } }, stages: [{ from: 0, idle: 'idle0', hit: 'idle0' }, { from: 0.5, idle: 'idle1', hit: 'idle1' }] };
  const box = fakeBox(), p = new Pet(box);
  p.use(sc);
  p.idle(1);
  assert.equal(box.img.src, 'a', 'b is not in yet');
  await preload(sc, ['b']);
  assert.equal(box.img.src, 'b');
  p.stop();
  delete globalThis.Image;
});
