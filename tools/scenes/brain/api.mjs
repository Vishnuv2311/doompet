// Makes the brain scene's pictures with the OpenAI Images API (the app's key, as tools/scenes/api.mjs), because
// Codex was out of usage on 2026-11-10 (owner's pick). Same model, quality and size as the other scenes.
// Usage: node tools/scenes/brain/api.mjs <name...>   (a name whose PNG exists is skipped unless --redo)
// p01 healthy, p10 the ending, p02..p09 between; r1..r4 a big pimple (on p02, p05, p08, p10); s1..s4 the same
// pimple just starting (edited from r1..r4).
import fs from 'fs';
import { execSync } from 'child_process';
const ROOT = new URL('../../..', import.meta.url).pathname;
const DIR = `${ROOT}tools/scenes/brain`;
const KEY = execSync('firebase functions:secrets:access OPENAI_API_KEY --project reality-check-36679', { cwd: ROOT, stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
const common = { model: 'gpt-image-2.5-flare', background: 'opaque', output_format: 'png', size: '1024x1024', quality: 'medium' };

const STYLE = 'Style: match the attached images exactly: a glossy, realistic 3D render of a human brain, front view, soft pink cortex, wet shiny highlights, thin red veins on the folds, soft studio light from the top left. Plain pure white background, no floor shadow, no border, no text or letters anywhere. Square canvas.';
const KEEP = 'Keep the exact same brain: the same outline, folds, brainstem, camera, scale and position on the canvas, so the frames line up when played in sequence. No blood, no gore, no pus, nothing bursting or dripping.';

const STAGES = [
  'one dark charcoal-grey patch about the size of a coin on the upper right half, with one flat dark lump in its middle; everything else still healthy pink and glossy.',
  'two dark charcoal-grey patches (upper right and upper left), each with one flat dark lump; the rest still pink and glossy.',
  'three dark charcoal-grey patches, each with a flat dark lump; the pink next to them is a little duller.',
  'four dark grey patches, a bit bigger, spreading along the folds; the pink is less glossy.',
  'about a third of the surface is dark charcoal grey, in patches spread over both halves and mixed with pink (never one whole half dark and the other pink), with five flat dark lumps; the pink that is left is dull.',
  'about half of the surface is dark grey, in patches spread over both halves and mixed with pink (never one whole half dark and the other pink), with six flat dark lumps; very little shine left.',
  'about two thirds of the brain is dark grey-brown, with seven flat dark lumps; the pink that is left is pale and dull.',
  'almost all of the brain is dark grey-brown, with eight flat dark lumps; only a few small pink patches are left; nearly as sick as the ending.',
];
const PIMPLE = 'one big angry pimple swells out of the brain on a part that is still pink: an inflamed bright red raised base, a large round glossy yellow head, puffy red swollen skin around it and small red veins spreading from it. It is huge: about a quarter of the brain\'s width (about 220 pixels across on this 1024-pixel canvas), the biggest thing on the brain, easy to see even when the picture is shown tiny. It has not burst.';
const SPOTS = ['upper left half', 'left half, at the middle', 'upper right half', 'top, near the middle'];

const jobs = {
  p01: { from: ['ref_ad.png'], prompt: 'Redraw the brain in the attached image as the first frame of a small animation: the same healthy pink brain, front view, the same shape and look (both halves, the folds, the small brainstem at the bottom), alone and centred on the canvas, filling about 80 percent of its height. It is healthy and glossy: no marks, no spots, no bumps.' },
  p10: { from: ['art/p01.png'], prompt: `Edit the attached image into the last frame of the animation: the same brain after a whole day of scrolling reels. About 85 percent of its surface has turned dull, dark charcoal grey with a muddy brown tint, matte and dry, with no shine left; about eight flat dark-grey lumps (old deflated pimples) sit scattered over both halves; only two or three small patches of the original pink remain. It looks sick and worn out. ${KEEP} Change only its colour and surface.` },
};
STAGES.forEach((d, i) => {
  const n = i + 2;
  jobs[`p${String(n).padStart(2, '0')}`] = { from: ['art/p01.png', 'art/p10.png'],
    prompt: `The first attached image is stage 1 of 10 of an animation, the second is stage 10 (the ending). Draw stage ${n} of 10, a step between them: ${d} ${KEEP} Only change what this stage describes.` };
});
['p02', 'p05', 'p08', 'p10'].forEach((base, i) => {
  jobs[`r${i + 1}`] = { from: [`art/${base}.png`],
    prompt: `Edit the attached image into a quick reaction frame of the same moment: ${PIMPLE} Put it on the ${SPOTS[i]} of the brain, on pink, not on a dark patch. ${KEEP} Everything else stays exactly as it is.` };
  jobs[`s${i + 1}`] = { from: [`art/r${i + 1}.png`],
    prompt: `Edit the attached image into the same frame a moment earlier: the pimple is only starting to swell. At the exact same spot there is a small red raised bump, about a third of the pimple's size, with a tiny yellow tip. ${KEEP} Everything else stays exactly as it is.` };
});

async function call(name) {
  const j = jobs[name], t = Date.now();
  let res, body = {};
  for (let attempt = 0; attempt < 6; attempt++) {
    if (attempt) await new Promise(r => setTimeout(r, 8000 + Math.random() * 8000));
    const fd = new FormData();
    for (const [k, v] of Object.entries(common)) fd.append(k, v);
    fd.append('prompt', `${j.prompt} ${STYLE}`);
    for (const f of j.from) fd.append('image[]', new Blob([fs.readFileSync(`${DIR}/${f}`)], { type: 'image/png' }), f.split('/').pop());
    // The body is read inside the retry: a socket that drops mid-download throws here too
    try { res = await fetch('https://api.openai.com/v1/images/edits', { method: 'POST', headers: { Authorization: `Bearer ${KEY}` }, body: fd }); body = await res.json(); }
    catch { res = undefined; continue; }
    if (res.ok || (res.status < 500 && res.status !== 429)) break;
  }
  if (!res || !res.ok) { console.log(`FAIL ${name} ${res?.status} ${(body.error?.message || '').slice(0, 300)}`); return; }
  fs.writeFileSync(`${DIR}/art/${name}.png`, Buffer.from(body.data[0].b64_json, 'base64'));
  console.log(`OK ${name} in ${((Date.now() - t) / 1000).toFixed(0)} s`);
}

const redo = process.argv.includes('--redo');
const names = process.argv.slice(2).filter(a => a !== '--redo');
for (const n of names) if (!jobs[n]) throw new Error(`unknown ${n}`);
const todo = names.filter(n => redo || !fs.existsSync(`${DIR}/art/${n}.png`));
fs.writeFileSync(`${DIR}/prompts.json`, JSON.stringify(Object.fromEntries(Object.entries(jobs).map(([k, v]) => [k, { from: v.from, prompt: `${v.prompt} ${STYLE}` }])), null, 1) + '\n');
// 4 at once
let next = 0;
await Promise.all(Array.from({ length: 4 }, async () => { while (next < todo.length) await call(todo[next++]); }));
