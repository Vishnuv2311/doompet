import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
const OUT = process.argv[2]; mkdirSync(OUT, { recursive: true });
const PAGE = 'file://' + join(OUT, '..', 'test.html');
const PORT = 9366, sleep = ms => new Promise(r => setTimeout(r, ms));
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
const id = process.argv[3] || 'pigeon';
const full = () => ev(`(() => { const r = document.querySelector('#phone').getBoundingClientRect(); return { x: r.x, y: r.y, width: r.width, height: r.height, scale: 1 }; })()`);
const zoom = () => ev(`(() => { const r = document.querySelector('#phone').getBoundingClientRect(); return { x: r.x, y: r.y + r.height * .38, width: r.width * .55, height: r.height * .3, scale: 2.4 }; })()`);
await ev(`document.querySelector('#sizeSeg [data-v="132"]').click(); __lab.useRealScene(__lab.REAL_SCENES.find(s => s.id === '${id}')); 1`);
await sleep(2500);
const out = { R: await ev('({ v: __lab.state.R.victim, final: __lab.state.R.final, hurt: __lab.state.R.hurtArt, woken: __lab.state.R.wokenArt, thrown: __lab.state.R.thrown, mark: __lab.state.R.mark, wound: __lab.state.R.woundArt, launcher: __lab.state.R.launcher, tr: __lab.state.R.finale.transition, start: __lab.state.R.mood.start })') };
const z = await zoom(), f = await full();
await shot('1-start.png', z);
await ev('__lab.countReel(); 1'); await sleep(250); await shot('2-windup-full.png', f);
await sleep(450); await shot('3-hit.png', z);
await sleep(1600); await shot('4-after1.png', z);
for (let k = 0; k < 4; k++) { await ev('__lab.countReel(); 1'); await sleep(1300); }
await sleep(1500); await shot('5-hurt.png', z);
for (let k = 0; k < 4; k++) { await ev('__lab.countReel(); 1'); await sleep(1300); }
await sleep(1200); await ev('__lab.countReel(); 1'); await sleep(900); await shot('6-falling.png', z);
await sleep(2500); await shot('7-dead.png', z);
out.notes = (await ev(`document.querySelector('#askNotes').innerText`)).slice(0, 600);
out.problems = problems;
console.log(JSON.stringify(out, null, 1));
chrome.kill(); process.exit(0);
