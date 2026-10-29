import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
const OUT = process.argv[2]; mkdirSync(OUT, { recursive: true });
const PAGE = 'file://' + join(OUT, '..', 'test.html');
const PORT = 9361, sleep = ms => new Promise(r => setTimeout(r, ms));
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
const out = { limit: await ev('__lab.state.limit') };
for (const id of ['cat', 'hamster', 'panda', 'dog', 'pigeon', 'boxer']) {
  await ev(`document.querySelector('#btnReset').click(); document.querySelector('#sizeSeg [data-v="132"]').click(); __lab.applyPreset('${id}'); 1`);
  await sleep(1500);
  const z = await zoom();
  const lim = await ev('__lab.state.limit');
  for (let k = 0; k < lim - 1; k++) { await ev('__lab.countReel(); 1'); await sleep(250); }
  await sleep(2500); await shot(`${id}-1-before-end.png`, z);
  await ev('__lab.countReel(); 1');
  await sleep(700); await shot(`${id}-2-falling.png`, z);
  await sleep(2500); await shot(`${id}-3-dead.png`, z);
  out[id] = await ev('({ kind: __lab.sim.final && __lab.sim.final.kind, done: __lab.sim.final && __lab.sim.final.done })');
}
// The code rule: a creature turned upside down only when the user asked for it
const R = t => `(() => { const R = JSON.parse(JSON.stringify(__lab.state.R)); R.life = 'CREATURE'; R.finale.transition = 'FLIP'; const f = __lab.logicGuard(R, ${JSON.stringify(t)}); return { t: R.finale.transition, f }; })()`;
out.guardCat = await ev(R('My cat gets hit by pellets'));
out.guardBeetle = await ev(R('A beetle hit by pebbles ends up on its back, legs kicking'));
out.guardCar = await ev(`(() => { const R = JSON.parse(JSON.stringify(__lab.state.R)); R.life = 'OBJECT'; R.eyes = null; R.finale.transition = 'FLIP'; __lab.logicGuard(R, 'a car'); return R.finale.transition; })()`);
out.describe = await ev('__lab.describe(__lab.state.R)').then(s => s.split('\n').pop());
out.problems = problems;
console.log(JSON.stringify(out, null, 1));
chrome.kill(); process.exit(0);
