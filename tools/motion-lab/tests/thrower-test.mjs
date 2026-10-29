import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
const OUT = process.argv[2]; mkdirSync(OUT, { recursive: true });
const PAGE = 'file://' + join(OUT, '..', 'test.html');
const PORT = 9365, sleep = ms => new Promise(r => setTimeout(r, ms));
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
const zoom = () => ev(`(() => { const r = document.querySelector('#phone').getBoundingClientRect(); return { x: r.x, y: r.y, width: r.width, height: r.height, scale: 1 }; })()`);
const base = (o) => ({ story: {}, checks: [], inferred: [], life: 'CREATURE', state: { start: 'AWAKE' }, eyes: null, mouth: null, impact: { burst: 'STARS' }, idle: { move: 'BREATHE' }, hurt: { from: .5, move: 'WOBBLE', effect: 'DIZZY' }, dead: { move: 'STILL' }, perReel: { body: 'NONE' }, atLimit: { transition: 'TIP_OVER', then: 'STARS' }, ...o });
const plunger = base({ subject: 'my dog', thrower: { emoji: '🏹', prompt: 'A toy bow', action: 'SHOOT', faces: 'UP_RIGHT', size: .45 }, art: { victim: { emoji: '🐶' }, thrown: { emoji: '🪠' }, stays: { emoji: '🪠' } }, damage: { kind: 'BUMP', where: [[.5, .2]], size: .14, swells: true, redness: true, cause: 'A red ring where the suction cup grabs' }, thrown: { arrives: 'SHOOT', pointFirst: true, tip: 'DOWN', size: .3, then: 'AUTO' }, stays: { mode: 'STICK', size: .3, cap: 6 } });
const pebbles = base({ subject: 'a pigeon', thrower: { emoji: '🤚', prompt: 'A kid\'s hand', action: 'THROW', faces: 'FRONT', size: .42 }, art: { victim: { emoji: '🐦' }, thrown: { emoji: '🪨' }, stays: { emoji: '🪶' } }, damage: { kind: 'NONE' }, thrown: { arrives: 'THROW_ARC', spin: true, size: .15, then: 'BOUNCE' }, impact: { burst: 'FEATHERS' }, stays: { mode: 'SCATTER', size: .18, cap: 20 } });
const out = {};
for (const [name, o] of [['plunger', plunger], ['pebbles', pebbles]]) {
  await ev(`document.querySelector('#btnReset')?.click(); document.querySelector('#sizeSeg [data-v="132"]').click(); __lab.useAiRecipe(${JSON.stringify(o)}, null, { said: 'x' }); 1`);
  await sleep(1500);
  const z = await zoom();
  await ev('__lab.countReel(); 1');
  for (const t of [120, 300, 420, 520, 900, 1300]) { await sleep(t - (out[name + 'last'] || 0)); out[name + 'last'] = t; await shot(`${name}-${String(t).padStart(4, '0')}.png`, z); }
  delete out[name + 'last'];
  await sleep(1200);
  for (let k = 0; k < 3; k++) { await ev('__lab.countReel(); 1'); await sleep(120); }
  await sleep(500); await shot(`${name}-volley.png`, z);
  await sleep(2500); await shot(`${name}-after.png`, z);
  out[name] = await ev('({ launcher: __lab.state.R.launcher, tpl: __lab.state.R.projectile.template, along: __lab.state.R.projectile.along, vis: __lab.sim.vis, shots: __lab.sim.shots.length })');
}
out.describe = await ev('__lab.describe(__lab.state.R)').then(t => t.split('\n').find(l => l.startsWith('Every')));
out.problems = problems;
console.log(JSON.stringify(out, null, 1));
chrome.kill(); process.exit(0);
