import { test, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, mkdir, writeFile, readdir } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { copyScenes, checkScenes, SCENE_IDS } from './copy_scenes.mjs';

let src, dest;
const ids = ['x'];

beforeEach(async () => {
  const root = await mkdtemp(join(tmpdir(), 'scenes-'));
  src = join(root, 'src');
  dest = join(root, 'dest');
  await mkdir(join(src, 'x'), { recursive: true });
  await writeFile(join(src, 'x', 'scene.json'), JSON.stringify({ frames: ['f000.webp', 'f001.webp'] }));
  await writeFile(join(src, 'x', 'f000.webp'), 'zero');
  await writeFile(join(src, 'x', 'f001.webp'), 'one');
  await writeFile(join(src, 'x', 'extra.webp'), 'unused');
});

test('lists the five scenes in page order', () => {
  assert.deepEqual(SCENE_IDS, ['baby', 'wet_cat', 'duckling', 'stung_dog', 'brain']);
});

test('copies only scene.json and listed frames', async () => {
  await copyScenes({ src, dest, ids });
  assert.deepEqual((await readdir(join(dest, 'x'))).sort(), ['f000.webp', 'f001.webp', 'scene.json']);
});

test('check is empty after a copy', async () => {
  await copyScenes({ src, dest, ids });
  assert.deepEqual(await checkScenes({ src, dest, ids }), []);
});

test('check names a changed frame', async () => {
  await copyScenes({ src, dest, ids });
  await writeFile(join(dest, 'x', 'f001.webp'), 'other bytes');
  assert.deepEqual(await checkScenes({ src, dest, ids }), ['x/f001.webp']);
});

test('check names a stale extra file', async () => {
  await copyScenes({ src, dest, ids });
  await writeFile(join(dest, 'x', 'old.webp'), 'old');
  assert.deepEqual(await checkScenes({ src, dest, ids }), ['x/old.webp']);
});

test('check names a missing frame', async () => {
  await copyScenes({ src, dest, ids });
  await writeFile(join(src, 'x', 'scene.json'), JSON.stringify({ frames: ['f000.webp', 'f001.webp', 'extra.webp'] }));
  assert.deepEqual(await checkScenes({ src, dest, ids }), ['x/extra.webp', 'x/scene.json']);
});

test('a copy replaces a stale folder', async () => {
  await copyScenes({ src, dest, ids });
  await writeFile(join(dest, 'x', 'old.webp'), 'old');
  await copyScenes({ src, dest, ids });
  assert.deepEqual((await readdir(join(dest, 'x'))).sort(), ['f000.webp', 'f001.webp', 'scene.json']);
});
