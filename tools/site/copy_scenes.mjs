// Copies the five built-in scenes from the app into the public site: scene.json and the frames it lists, nothing else.
//   node tools/site/copy_scenes.mjs          copy (replaces each scene's folder)
//   node tools/site/copy_scenes.mjs --check  print what differs, exit 1 if anything does
import { readFile, readdir, mkdir, rm, copyFile } from 'node:fs/promises';
import { join, dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export const SCENE_IDS = ['baby', 'wet_cat', 'duckling', 'stung_dog', 'brain'];

const wanted = async (dir) => {
  const scene = JSON.parse(await readFile(join(dir, 'scene.json'), 'utf8'));
  return ['scene.json', ...scene.frames];
};

const read = (path) => readFile(path).catch(() => null);

export async function copyScenes({ src, dest, ids }) {
  for (const id of ids) {
    const from = join(src, id), to = join(dest, id);
    const files = await wanted(from);
    await rm(to, { recursive: true, force: true });
    await mkdir(to, { recursive: true });
    for (const f of files) await copyFile(join(from, f), join(to, f));
  }
}

export async function checkScenes({ src, dest, ids }) {
  const out = [];
  for (const id of ids) {
    const from = join(src, id), to = join(dest, id);
    const files = await wanted(from);
    const present = await readdir(to).catch(() => []);
    for (const f of new Set([...files, ...present])) {
      const a = files.includes(f) ? await read(join(from, f)) : null;
      const b = present.includes(f) ? await read(join(to, f)) : null;
      if (!a || !b || !a.equals(b)) out.push(`${id}/${f}`);
    }
  }
  return out.sort();
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
  const opts = { src: join(root, 'app/src/main/assets/builtin'), dest: join(root, 'hosting/doompet/scenes'), ids: SCENE_IDS };
  if (process.argv.includes('--check')) {
    const diff = await checkScenes(opts);
    for (const d of diff) console.log(`differs: ${d}`);
    process.exit(diff.length ? 1 : 0);
  }
  await copyScenes(opts);
  console.log(`copied ${SCENE_IDS.length} scenes to hosting/doompet/scenes`);
}
