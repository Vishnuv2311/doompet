import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
const OUT = process.argv[2]; mkdirSync(OUT, { recursive: true });
const PAGE = 'file://' + join(OUT, '..', 'test.html');
const PORT = 9351, sleep = ms => new Promise(r => setTimeout(r, ms));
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
const S = () => ev(`(() => { const s = __lab.sim; return { wake: +s.wake.toFixed(2), z: s.parts.filter(p => p.spr === 'proc:z').length, bang: s.parts.filter(p => p.spr === 'emoji:❗').length, brace: +s.brace.toFixed(2), vis: s.vis, final: !!s.final, look: s.look }; })()`);
const out = {};
// 1. the sleeping cat preset
await ev(`document.querySelector('#btnReset').click(); document.querySelector('#sizeSeg [data-v="132"]').click(); __lab.applyPreset('cat'); 1`);
await sleep(3200);
const z = await zoom();
out.asleep = await S();
out.eyes = await ev('JSON.parse(JSON.stringify(__lab.sim.eyes))');
out.mouth = await ev('JSON.parse(JSON.stringify(__lab.sim.mouth))');
await shot('cat-1-asleep.png', z);
await ev('__lab.countReel(); 1');
let maxBrace = 0; for (let i = 0; i < 12; i++) { maxBrace = Math.max(maxBrace, (await S()).brace); await sleep(25); }
out.braceWhileAsleep = maxBrace;
await sleep(20); out.justHit = await S(); await shot('cat-2-woken.png', z);
await sleep(800); out.looking = await S(); await shot('cat-3-looking.png', z);
await sleep(2400); out.dozing = await S(); await shot('cat-4-dozing.png', z);
await sleep(3200); out.backAsleep = await S(); await shot('cat-5-back-asleep.png', z);
// two quick reels: the second throw is seen coming once the first has woken it
await ev('__lab.countReel(); __lab.countReel(); 1');
maxBrace = 0; for (let i = 0; i < 24; i++) { maxBrace = Math.max(maxBrace, (await S()).brace); await sleep(20); }
out.braceSecondShot = maxBrace;
await sleep(1000);
for (let k = 0; k < 2; k++) { await ev('__lab.countReel(); 1'); await sleep(700); }
await sleep(6500); out.hurtAfter6s = await S(); await shot('cat-6-hurt-awake.png', z);
for (let k = 0; k < 5; k++) { await ev('__lab.countReel(); 1'); await sleep(700); }
await sleep(3000); out.dead = await S(); await shot('cat-7-dead.png', z);
out.packState = await ev('JSON.parse(document.querySelector("#recipeJson").textContent).state');

// 2. built-in rules on an illogical answer
const bad = {"story":{"before":"A cat sleeps on the sofa.","hit":"A book drops on it.","after":"It keeps sleeping.","day":"Bumps grow.","end":"It is flattened."},"checks":["x"],"subject":"a cat asleep on the sofa","life":"CREATURE","state":{"start":"ASLEEP","dozesOff":true,"zzzFrom":[0.72,0.22]},"art":{"victim":{"emoji":"🐈","prompt":"A cat curled up asleep"},"thrown":{"emoji":"📕","prompt":"A heavy hardback book"},"stays":{"emoji":"📕","prompt":"Books"},"awake":{"prompt":"The same cat jolted awake, eyes wide"},"hurt":{"prompt":"The same cat, bumps on its head, grumpy"},"final":{"prompt":"The same cat flat under a pile of books, X_X"}},"damage":{"kind":"BUMP","where":[[0.5,0.85],[0.3,0.4]],"color":null,"size":0.15,"swells":true,"redness":true,"prompt":"A red bump","svg":null},"idle":{"move":"WAG","speed":1,"effect":"NONE","at":null},"hurt":{"from":0.5,"move":"WOBBLE","effect":"DIZZY","at":null},"dead":{"move":"STILL"},"eyes":{"points":[[0.3,0.3]],"size":0.03},"mouth":null,"thrown":{"arrives":"DROP","spin":true,"size":0.3,"target":null,"then":"BOUNCE"},"impact":{"burst":"STARS"},"stays":{"mode":"STICK","at":null,"size":0.25,"cap":12},"grows":null,"perReel":{"body":"NONE","amount":0.5,"at":null,"colour":"BRUISE","smokeFrom":null},"atLimit":{"transition":"FLATTEN","then":"STARS","at":[0.5,0.3]},"needsFrames":[],"notes":"Books drop on a sleeping cat."};
await ev(`document.querySelector('#btnReset').click(); __lab.useAiRecipe(${JSON.stringify(bad)}); 1`); await sleep(500);
out.guard = await ev(`({ idle: __lab.state.R.idle.move, tint: __lab.state.R.progress.tint, stays: __lab.state.R.residue.mode, zones: __lab.state.R.wound.zones, notes: document.querySelector('#askNotes').innerText })`);
await sleep(2500); await shot('books-1-asleep.png', z);
await ev('__lab.countReel(); 1'); await sleep(450); out.booksHit = await S(); await shot('books-2-woken.png', z);
out.describe = await ev('__lab.describe(__lab.state.R)');

// 3. the whole flow with a stand-in for Claude: the second look fixes a cat that should be asleep
const firstAnswer = { ...bad, state: { start: 'AWAKE', dozesOff: false, zzzFrom: null }, idle: { move: 'BREATHE', speed: .7, effect: 'NONE', at: null }, stays: { mode: 'PILE', at: null, size: .25, cap: 12 }, perReel: { body: 'NONE', amount: .5, at: null, colour: 'NONE', smokeFrom: null } };
const review = { problems: ['The description says the cat is asleep, but it starts awake, so it would flinch at the first book.'], fix: { state: { start: 'ASLEEP', dozesOff: true, zzzFrom: [0.72, 0.22] }, '__proto__': { polluted: true } } };
await ev(`(() => { const answers = [${JSON.stringify(firstAnswer)}, ${JSON.stringify(review)}]; window.__prompts = [];
  __lab.setSampler({ limits: async () => ({ images: false }), json: async (p, o) => { window.__prompts.push(p); await new Promise(r => setTimeout(r, 150)); return JSON.parse(JSON.stringify(answers.shift())); } });
  document.querySelector('#askText').value = 'A cat asleep on the sofa. Books fall off the shelf onto it.'; document.querySelector('#askGo').click(); return 1; })()`);
await sleep(1200);
out.flow = await ev(`({ start: __lab.state.R.mood.start, status: document.querySelector('#askStatus').textContent, notes: document.querySelector('#askNotes').innerText, prompts: window.__prompts.length,
  p1: ['COMMON SENSE', 'story.before', 'state.start', 'checks'].map(k => window.__prompts[0].includes(k)), p2: ['WHAT THE APP WILL SHOW', 'Asleep'].map(k => window.__prompts[1].includes(k)), polluted: ({}).polluted === true })`);
const nb = await ev(`(() => { const r = document.querySelector('#askNotes').getBoundingClientRect(); return { x: r.x, y: r.y, width: r.width, height: Math.min(r.height, 900), scale: 1 }; })()`);
await shot('flow-notes.png', nb);
// 4. the second look failing must not lose the scene
await ev(`(() => { let n = 0; __lab.setSampler({ limits: async () => ({ images: false }), json: async () => { if (n++ === 0) return JSON.parse(JSON.stringify(${JSON.stringify(bad)})); throw { code: 'rate_limited' }; } });
  document.querySelector('#askGo').click(); return 1; })()`);
await sleep(800);
out.skipped = await ev(`({ status: document.querySelector('#askStatus').textContent, note: [...document.querySelectorAll('#askNotes p.muted')].map(p => p.textContent) })`);
console.log(JSON.stringify({ problems, ...out }, null, 1));
ws.close(); chrome.kill(); process.exit(0);
