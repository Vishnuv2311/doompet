// Makes the missing frames of each scene in tools/scenes/plans.json with the OpenAI Images API, using the
// app's own key (Secret Manager, as tools/frames/make.mjs does). Same prompts and file names as the Codex runs,
// so either can fill in for the other. A frame waits for the frames it edits; 4 calls at once.
// Usage: node tools/scenes/api.mjs [id...]
import fs from 'fs';
import { execSync } from 'child_process';
const ROOT = new URL('../..', import.meta.url).pathname;
const plans = JSON.parse(fs.readFileSync(`${ROOT}tools/scenes/plans.json`, 'utf8'));
const ids = process.argv.slice(2).length ? process.argv.slice(2) : Object.keys(plans).filter(k => !k.startsWith('_'));
const KEY = execSync('firebase functions:secrets:access OPENAI_API_KEY --project reality-check-36679', { cwd: ROOT, stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
const common = { model: 'gpt-image-2.5-flare', background: 'opaque', output_format: 'png', size: '1024x1024', quality: 'medium' };
const STYLE = 'Style: match the attached images exactly: soft storybook illustration, warm gentle shading, thin warm-brown outline, chibi proportions with big shiny eyes. Plain pure white background, no floor shadow, no border, no text or letters anywhere unless asked. Square canvas.';
const KEEP = 'Keep the exact same character (same face, colours, markings, proportions), the exact same props and their exact shapes, the same camera, the same scale and the same position on the canvas, so the frames line up when played in sequence. Cartoon only: no blood, no wounds, never limp or lifeless.';
const art = (id, n) => `${ROOT}tools/scenes/${id}/art/${n}.png`;

const jobs = [];
for (const id of ids) {
  const p = plans[id];
  p.stages.forEach((d, i) => {
    const n = i + 2;
    jobs.push({ id, name: `p${String(n).padStart(2, '0')}`, from: ['p01', 'p10'],
      prompt: `The first attached image is stage 1 of 10 of an animation, the second is stage 10 (the ending). Draw stage ${n} of 10, a step between them: ${d} ${KEEP} Only change what this stage describes.` });
  });
  ['p02', 'p05', 'p08', 'p10'].forEach((base, i) => {
    jobs.push({ id, name: `r${i + 1}`, from: [base],
      prompt: `Edit the attached image into a quick momentary reaction frame of the same moment: ${p.reactions[i]} ${KEEP} Only change the pose and expression for this reaction.` });
  });
  (p.thrown || []).forEach((d, i) => {
    jobs.push({ id, name: `t${i + 1}`, from: ['p01'],
      prompt: `Using the attached image only as the art-style reference, draw ${d} Do not draw the character. Centered, filling about 60 percent of the canvas.` });
  });
}

async function call(j) {
  const t = Date.now();
  let res;
  for (let attempt = 0; attempt < 8; attempt++) {
    if (attempt) await new Promise(r => setTimeout(r, 8000 + Math.random() * 8000));
    const fd = new FormData();
    for (const [k, v] of Object.entries(common)) fd.append(k, v);
    fd.append('prompt', `${j.prompt} ${STYLE}`);
    for (const f of j.from) fd.append('image[]', new Blob([fs.readFileSync(art(j.id, f))], { type: 'image/png' }), `${f}.png`);
    try { res = await fetch('https://api.openai.com/v1/images/edits', { method: 'POST', headers: { Authorization: `Bearer ${KEY}` }, body: fd }); }
    catch { continue; }
    if (res.ok || (res.status < 500 && res.status !== 429)) break;
  }
  const body = res ? await res.json() : {};
  if (!res || !res.ok) { console.log(`FAIL ${j.id}/${j.name} ${res?.status} ${(body.error?.message || '').slice(0, 200)}`); return false; }
  fs.writeFileSync(art(j.id, j.name), Buffer.from(body.data[0].b64_json, 'base64'));
  console.log(`OK ${j.id}/${j.name} in ${((Date.now() - t) / 1000).toFixed(0)} s`);
  return true;
}

const todo = jobs.filter(j => !fs.existsSync(art(j.id, j.name)));
console.log(`${todo.length} frames to make`);
const failed = new Set();
const ready = j => j.from.every(f => fs.existsSync(art(j.id, f)));
const blocked = j => j.from.some(f => failed.has(`${j.id}/${f}`));
let running = 0;
await new Promise(done => {
  const tick = () => {
    for (let i = todo.length - 1; i >= 0; i--) if (blocked(todo[i])) { failed.add(`${todo[i].id}/${todo[i].name}`); console.log(`SKIP ${todo[i].id}/${todo[i].name}`); todo.splice(i, 1); }
    if (!todo.length && !running) return done();
    while (running < 4) {
      const i = todo.findIndex(ready);
      if (i < 0) break;
      const j = todo.splice(i, 1)[0];
      running++;
      call(j).then(ok => { if (!ok) failed.add(`${j.id}/${j.name}`); running--; });
    }
    setTimeout(tick, 1000);
  };
  tick();
});
console.log(failed.size ? `${failed.size} not made` : 'ALL DONE');
