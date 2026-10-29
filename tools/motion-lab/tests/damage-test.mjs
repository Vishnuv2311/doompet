import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
const OUT = process.argv[2]; mkdirSync(OUT, { recursive: true });
const PAGE = 'file://' + join(OUT, '..', 'test.html');
const PORT = 9363, sleep = ms => new Promise(r => setTimeout(r, ms));
const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', ['--headless=new', `--remote-debugging-port=${PORT}`, `--user-data-dir=${mkdtempSync(join(tmpdir(), 'lab-'))}`, '--window-size=1280,900', '--hide-scrollbars', 'about:blank'], { stdio: 'ignore' });
let targets; for (let i = 0; i < 50; i++) { try { targets = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json(); if (targets.some(t => t.type === 'page')) break; } catch { } await sleep(200); }
const ws = new WebSocket(targets.find(t => t.type === 'page').webSocketDebuggerUrl);
await new Promise(r => ws.addEventListener('open', r, { once: true }));
let seq = 0; const pending = new Map(); const problems = [];
ws.addEventListener('message', ev => { const m = JSON.parse(ev.data); if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); return; }
  if (m.method === 'Runtime.exceptionThrown') problems.push('EXC ' + JSON.stringify(m.params.exceptionDetails).slice(0, 500));
  if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') problems.push('CONSOLE ' + JSON.stringify(m.params.args).slice(0, 300)); });
const send = (method, params = {}) => new Promise(res => { const id = ++seq; pending.set(id, res); ws.send(JSON.stringify({ id, method, params })); });
const ev = async e => { const r = await send('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true }); if (r.result?.exceptionDetails) problems.push('EVAL ' + JSON.stringify(r.result.exceptionDetails).slice(0, 400)); return r.result?.result?.value; };
await send('Runtime.enable'); await send('Page.enable');
await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: 'light' }] });
await send('Page.navigate', { url: PAGE }); await sleep(1800);
const status0 = await ev('document.querySelector("#askStatus").textContent');
const shot = async (name, clip) => { const r = await send('Page.captureScreenshot', { format: 'png', ...(clip ? { clip } : {}) }); writeFileSync(join(OUT, name), Buffer.from(r.result.data, 'base64')); };
const zoom = () => ev(`(() => { const r = document.querySelector('#phone').getBoundingClientRect(); return { x: r.x, y: r.y + r.height * .36, width: r.width * .5, height: r.height * .32, scale: 2.5 }; })()`);
const out = {};
for (const id of ['cat', 'dog', 'panda']) {
  await ev(`document.querySelector('#btnReset').click(); document.querySelector('#sizeSeg [data-v="132"]').click(); __lab.applyPreset('${id}'); 1`);
  await sleep(1500);
  const z = await zoom();
  for (let k = 0; k < 2; k++) { await ev('__lab.countReel(); 1'); await sleep(900); }
  await sleep(1500); await shot(`${id}-2.png`, z);
  for (let k = 0; k < 4; k++) { await ev('__lab.countReel(); 1'); await sleep(900); }
  await sleep(1500); await shot(`${id}-6.png`, z);
  out[id] = await ev('({ art: __lab.state.R.woundArt, loaded: !!__lab.sprite(__lab.state.R.woundArt) })');
}
// A made-up answer from Claude for a white cat and bees
const ans = {"story":{"before":"A white cat naps.","hit":"A bee stings its nose and flies off.","after":"It yowls and paws at its nose.","day":"Its nose and cheeks puff up pink.","end":"It slumps, X_X."},"checks":["A bee flies off, so nothing stays."],"inferred":["Honeybees, small and fast, going for the face.","White fur, so the pink welts show clearly.","Stings on one spot swell it more, so the nose puffs up."],"subject":"my white cat","life":"CREATURE","state":{"start":"ASLEEP","dozesOff":true,"zzzFrom":[0.7,0.2]},"art":{"victim":{"emoji":"🐈","prompt":"A white cat"},"thrown":{"emoji":"🐝","prompt":"A honeybee"},"stays":{"emoji":null,"prompt":null},"awake":{"prompt":"The same cat, eyes wide"},"hurt":{"prompt":"The same cat with a puffy pink nose"},"final":{"prompt":"The same cat flipped on its back, X_X"}},"damage":{"kind":"STING","cause":"Bee venom puffs the skin on its nose into a pale pink welt with the stinger left in.","where":[[0.3,0.35]],"color":"#f08a9a","size":0.15,"swells":true,"redness":true,"prompt":"A puffy pink sting welt with a stinger","svg":"<svg viewBox=\"0 0 100 100\"><circle cx=\"50\" cy=\"50\" r=\"20\" fill=\"#f9a7b0\"/><path d=\"M50 50L62 32\" stroke=\"#111\" stroke-width=\"3\"/></svg>"},"idle":{"move":"BREATHE","speed":0.7,"effect":"NONE","at":null},"hurt":{"from":0.5,"move":"SAG","effect":"TEARS","at":null},"dead":{"move":"STILL"},"eyes":null,"mouth":null,"thrown":{"arrives":"FLY_IN","spin":false,"size":0.2,"target":null,"then":"FLY_OFF"},"impact":{"burst":"STARS"},"stays":{"mode":"NONE","at":null,"size":0.2,"cap":24},"grows":null,"perReel":{"body":"NONE","amount":0.5,"at":null,"colour":"NONE","smokeFrom":null},"atLimit":{"transition":"FLIP","then":"STARS","at":[0.5,0.3]},"needsFrames":[],"notes":"Bees sting the face."};
await ev(`document.querySelector('#btnReset').click(); __lab.useAiRecipe(${JSON.stringify(ans)}, null, { said: 'My white cat. Bees.', reviewed: true }); 1`); await sleep(800);
out.notes = await ev(`document.querySelector('#askNotes').innerText`);
out.transition = await ev('__lab.state.R.finale.transition');
out.describe = await ev('__lab.describe(__lab.state.R)').then(t => t.split('\n').find(l => l.startsWith('Damage')));
out.pack = await ev('JSON.parse(document.querySelector("#recipeJson").textContent).damage');
const nb = await ev(`(() => { const r = document.querySelector('#askNotes').getBoundingClientRect(); return { x: r.x, y: r.y + scrollY, width: r.width, height: Math.min(r.height, 900), scale: 1 }; })()`);
await shot('notes.png', nb);
out.problems = problems;
console.log(JSON.stringify(out, null, 1));
chrome.kill(); process.exit(0);
