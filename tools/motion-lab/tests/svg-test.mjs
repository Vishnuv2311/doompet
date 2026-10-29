// AI path with a drawn damage mark: a dog stung by bees, and a hostile SVG that must be refused. Usage: node svg-test.mjs <outDir>
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
const OUT = process.argv[2]; mkdirSync(OUT, { recursive: true });
const PORT = 9347, sleep = ms => new Promise(r => setTimeout(r, ms));
const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', ['--headless=new', `--remote-debugging-port=${PORT}`, `--user-data-dir=${mkdtempSync(join(tmpdir(), 'lab-'))}`, '--window-size=1280,900', '--hide-scrollbars', 'about:blank'], { stdio: 'ignore' });
let targets; for (let i = 0; i < 50; i++) { try { targets = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json(); if (targets.some(t => t.type === 'page')) break; } catch { } await sleep(200); }
const ws = new WebSocket(targets.find(t => t.type === 'page').webSocketDebuggerUrl);
await new Promise(r => ws.addEventListener('open', r, { once: true }));
let seq = 0; const pending = new Map(); const problems = [];
ws.addEventListener('message', ev => { const m = JSON.parse(ev.data); if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); return; }
  if (m.method === 'Runtime.exceptionThrown') problems.push('EXC ' + JSON.stringify(m.params.exceptionDetails).slice(0, 600));
  if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') problems.push('CONSOLE ' + JSON.stringify(m.params.args).slice(0, 300)); });
const send = (method, params = {}) => new Promise(res => { const id = ++seq; pending.set(id, res); ws.send(JSON.stringify({ id, method, params })); });
const ev = async e => { const r = await send('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true }); if (r.result?.exceptionDetails) problems.push('EVAL ' + JSON.stringify(r.result.exceptionDetails).slice(0, 400)); return r.result?.result?.value; };
await send('Runtime.enable'); await send('Page.enable');
await send('Page.navigate', { url: 'file://' + join(OUT, '..', 'test.html') }); await sleep(1800);
await ev("__lab.applyPreset('car'); 1");
const welt = '<svg viewBox="0 0 100 100"><defs><radialGradient id="w" cx="45%" cy="40%" r="55%"><stop offset="0" stop-color="#ffd0c8"/><stop offset=".45" stop-color="#e5483c"/><stop offset=".85" stop-color="#b8261c"/><stop offset="1" stop-color="#b8261c" stop-opacity="0"/></radialGradient></defs><circle cx="50" cy="50" r="40" fill="#ff6b5b" opacity=".35"/><circle cx="50" cy="52" r="28" fill="url(#w)"/><line x1="50" y1="50" x2="40" y2="34" stroke="#1a1414" stroke-width="3" stroke-linecap="round"/><ellipse cx="42" cy="42" rx="7" ry="4" fill="#fff" opacity=".6"/></svg>';
const dog = { subject: 'my dog', life: 'CREATURE', art: { victim: { emoji: '🐶', prompt: 'A beagle puppy face' }, thrown: { emoji: '🐝', prompt: 'A cartoon bee' }, stays: { emoji: null, prompt: null }, hurt: { prompt: 'The same puppy with three red swollen stings, nose puffed up, one eye half shut' }, final: { prompt: 'The same puppy on its back, face swollen with stings, X_X eyes' } },
  damage: { kind: 'STING', where: [[0.5, 0.64], [0.3, 0.36], [0.72, 0.3]], color: '#e0473b', size: 0.15, swells: true, redness: true, prompt: 'A small red swollen bee-sting welt with a tiny black stinger', svg: welt },
  idle: { move: 'WAG', speed: 1.3, effect: 'NONE', at: null }, hurt: { from: 0.4, move: 'PANT', effect: 'TEARS', at: null }, dead: { move: 'TWITCH' }, eyes: { points: [[0.37, 0.5], [0.63, 0.5]], size: 0.05 },
  thrown: { arrives: 'FLY_IN', spin: false, size: 0.2, target: null, then: 'FLY_OFF' }, impact: { burst: 'STARS' }, stays: { mode: 'NONE' }, grows: null,
  perReel: { body: 'NONE', amount: 0.5, at: null, colour: 'NONE', smokeFrom: null }, atLimit: { transition: 'FLIP', then: 'STARS', at: [0.5, 0.3] }, needsFrames: [], notes: 'Bees sting its nose and around its eyes; each spot swells a little more; it ends on its back.' };
await ev(`document.querySelector('#btnReset').click(); 1`);
await ev(`__lab.useAiRecipe(${JSON.stringify(dog)})`); await sleep(300);
const got = await ev('({ art: __lab.state.R.woundArt, kind: __lab.state.R.wound.kind, residue: __lab.state.R.residue.mode, tint: __lab.state.R.progress.tint, notesImg: !!document.querySelector("#askNotes .drawn img"), notes: document.querySelector("#askNotes").innerText })');
for (let k = 0; k < 7; k++) { await ev('__lab.countReel(); 1'); await sleep(700); }
await sleep(900);
const r0 = await ev(`(() => { const r = document.querySelector("#phone").getBoundingClientRect(), W = 96 * r.width / 412; return { x: r.x + 14 * r.width / 412 - W * .25, y: r.y + r.height * .52 - W * .45, width: W * 1.5, height: W * 1.6, scale: 4 }; })()`);
const s1 = await send('Page.captureScreenshot', { format: 'png', clip: r0 });
writeFileSync(join(OUT, 'dog-svg-7.png'), Buffer.from(s1.result.data, 'base64'));
const notesRect = await ev('(() => { const r = document.querySelector("#askNotes").getBoundingClientRect(); return { x: r.x, y: r.y + scrollY, width: r.width, height: r.height, scale: 1 }; })()');
const s2 = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: notesRect });
writeFileSync(join(OUT, 'notes.png'), Buffer.from(s2.result.data, 'base64'));
// hostile marks are refused and the built-in stand-in is used
const bad = [
  '<svg onload="alert(1)" viewBox="0 0 100 100"><circle r="9"/></svg>',
  '<svg viewBox="0 0 100 100"><script>alert(1)</script></svg>',
  '<svg viewBox="0 0 100 100"><image href="https://example.com/x.png"/></svg>',
  '<svg viewBox="0 0 100 100"><use href="https://example.com/a.svg#x"/></svg>',
  'not svg', 42,
];
const refused = [];
for (const b of bad) { await ev(`__lab.useAiRecipe(${JSON.stringify({ ...dog, damage: { ...dog.damage, svg: b } })})`); refused.push(await ev('__lab.state.R.woundArt')); }
console.log(JSON.stringify({ problems, got, refused }, null, 1));
ws.close(); chrome.kill(); process.exit(0);
