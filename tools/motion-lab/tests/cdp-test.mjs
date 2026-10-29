// Drives the prototype in headless Chrome over the DevTools protocol: plays every scene, captures the phone,
// checks the frame clock sleeps, and checks phone-width layout and dark mode. Usage: node cdp-test.mjs <outDir>
import { spawn } from 'node:child_process';
import { writeFileSync, mkdirSync, mkdtempSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';

const OUT = process.argv[2];
mkdirSync(OUT, { recursive: true });
const PAGE = 'file://' + join(OUT, '..', 'test.html');
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
const PORT = 9341;
const sleep = ms => new Promise(r => setTimeout(r, ms));

const chrome = spawn(CHROME, ['--headless=new', `--remote-debugging-port=${PORT}`, `--user-data-dir=${mkdtempSync(join(tmpdir(), 'lab-'))}`,
  '--window-size=1280,900', '--hide-scrollbars', '--no-first-run', '--no-default-browser-check', 'about:blank'], { stdio: 'ignore' });

let targets;
for (let i = 0; i < 50; i++) {
  try { targets = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json(); if (targets.some(t => t.type === 'page')) break; } catch { }
  await sleep(200);
}
const page = targets.find(t => t.type === 'page');
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise(r => ws.addEventListener('open', r, { once: true }));
let seq = 0;
const pending = new Map();
const problems = [];
ws.addEventListener('message', ev => {
  const m = JSON.parse(ev.data);
  if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); return; }
  if (m.method === 'Runtime.exceptionThrown') problems.push('EXCEPTION ' + JSON.stringify(m.params.exceptionDetails).slice(0, 600));
  if (m.method === 'Runtime.consoleAPICalled' && ['error', 'warning', 'assert'].includes(m.params.type)) problems.push('CONSOLE ' + m.params.type + ' ' + m.params.args.map(a => a.value ?? a.description).join(' ').slice(0, 400));
  if (m.method === 'Log.entryAdded' && m.params.entry.level === 'error') problems.push('LOG ' + m.params.entry.text.slice(0, 300) + ' ' + (m.params.entry.url || ''));
});
const send = (method, params = {}) => new Promise(res => { const id = ++seq; pending.set(id, res); ws.send(JSON.stringify({ id, method, params })); });
const ev = async expr => {
  const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true });
  if (r.result?.exceptionDetails) problems.push('EVAL ' + expr.slice(0, 80) + ' -> ' + JSON.stringify(r.result.exceptionDetails).slice(0, 400));
  return r.result?.result?.value;
};
const shots = [];
async function snap(label) {
  const rect = await ev(`(() => { const r = document.querySelector('#phone').getBoundingClientRect(); return { x: r.x + scrollX, y: r.y + scrollY + r.height * .26, width: r.width * .62, height: r.height * .44 }; })()`);
  const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { ...rect, scale: 2 } });
  shots.push({ label, data: r.result.data });
}
async function sheet(name, cols = 4) {
  const cells = shots.splice(0).map(s => `<figure><img src="data:image/png;base64,${s.data}"><figcaption>${s.label}</figcaption></figure>`).join('');
  const file = join(OUT, name + '.html');
  writeFileSync(file, `<!doctype html><meta charset="utf-8"><style>body{margin:8px;background:#ddd;font:12px system-ui}main{display:grid;grid-template-columns:repeat(${cols},1fr);gap:8px}figure{margin:0;background:#fff;padding:4px}img{width:100%;display:block}figcaption{padding:3px}</style><main>${cells}</main>`);
  await send('Page.navigate', { url: 'file://' + file });
  await sleep(800);
  const dims = await ev('({ w: document.documentElement.scrollWidth, h: document.documentElement.scrollHeight })');
  const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: dims.w, height: dims.h, scale: 1 } });
  writeFileSync(join(OUT, name + '.png'), Buffer.from(r.result.data, 'base64'));
}
async function open() {
  await send('Page.navigate', { url: PAGE });
  await sleep(1800);
  const ok = await ev('!!window.__lab');
  if (ok) await ev("__lab.applyPreset('car'); 1");
  if (!ok) problems.push('window.__lab missing after load');
}

await send('Runtime.enable'); await send('Log.enable'); await send('Page.enable');
await send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });

// 1. Car, new engine: one reel in slow motion, then to the limit
await open();
const timeline = [];
await ev('__lab.countReel(); 1');
for (const t of [60, 160, 240, 330, 420, 700, 1400]) {
  const t0 = Date.now(); await snap(`car hit +${t}ms`); timeline.push(Date.now() - t0);
  await sleep(Math.max(0, t === 1400 ? 0 : 60));
}
await sleep(1200);
for (let k = 0; k < 4; k++) { await ev('__lab.countReel(); 1'); await sleep(450); }
await sleep(900); await snap('car 5/10, idle');
for (let k = 0; k < 4; k++) { await ev('__lab.countReel(); 1'); await sleep(450); }
await sleep(900); await snap('car 9/10');
await ev('__lab.countReel(); 1'); await sleep(260); await snap('car limit +0.26s'); await sleep(420); await snap('car limit +0.7s'); await sleep(1400); await snap('car dead');
// Today engine, same car
await ev(`__lab.setMode('TODAY'); document.querySelector('#btnReset').click(); 1`); await sleep(300);
await ev('__lab.countReel(); 1');
for (const t of [150, 330, 520, 700]) { await sleep(t === 150 ? 150 : 170); await snap(`TODAY car +${t}ms`); }
await sleep(800);
for (let k = 0; k < 9; k++) { await ev('__lab.countReel(); 1'); await sleep(420); }
await sleep(1600); await snap('TODAY car dead');
await sheet('1-car', 4);

// 2. Every preset: three reels, then to the limit
await open();
const ids = await ev('[...document.querySelectorAll("#presets button")].map(b => b.dataset.v)');
for (const id of ids) {
  await ev(`__lab.applyPreset('${id}'); 1`); await sleep(250);
  for (let k = 0; k < 4; k++) { await ev('__lab.countReel(); 1'); await sleep(380); }
  await sleep(80); await snap(`${id} 4/10 in flight`);
  await sleep(900); await snap(`${id} 4/10 rest`);
  for (let k = 0; k < 6; k++) { await ev('__lab.countReel(); 1'); await sleep(330); }
  await sleep(2200); await snap(`${id} dead`);
  await ev(`document.querySelector('#btnReset').click(); 1`);
}
await sheet('2-presets', 6);

// 3. Frame clock: SLEEP draws nothing at rest; WINDOW moves for 10 s then sleeps; ALWAYS runs at the idle rate
await open();
const F = () => ev('__lab.frames');
await ev(`document.querySelector('#idleSeg [data-v="OFF"]').click(); 1`); await sleep(5000);
await ev('__lab.countReel(); 1'); await sleep(2500);
let f0 = await F(); await sleep(3000); const sleepRest3s = (await F()) - f0;
await ev(`document.querySelector('#idleSeg [data-v="WINDOW"]').click(); 1`); await sleep(5000);
f0 = await F(); await ev('__lab.countReel(); 1'); await sleep(10600);
const windowFrames = (await F()) - f0;
f0 = await F(); await sleep(3000); const afterWindow3s = (await F()) - f0;
await ev(`document.querySelector('#idleSeg [data-v="ALWAYS"]').click(); 1`); await sleep(1500);
f0 = await F(); await sleep(5000); const always5s = (await F()) - f0;
const meter = await ev('document.querySelector(".meter-line").textContent');
const clock = { sleepRest3s, windowFrames, afterWindow3s, always5s, meter };

// 4. Phone width and dark mode
await send('Emulation.setDeviceMetricsOverride', { width: 412, height: 915, deviceScaleFactor: 2.625, mobile: true });
await open();
await ev('__lab.countReel(); 1'); await sleep(1500);
const mobile = await ev('({ scrollW: document.documentElement.scrollWidth, innerW: innerWidth, phone: (() => { const r = document.querySelector("#phone").getBoundingClientRect(); return [r.x, r.width, r.height]; })() })');
let r = await send('Page.captureScreenshot', { format: 'png' });
writeFileSync(join(OUT, '4-mobile-top.png'), Buffer.from(r.result.data, 'base64'));
await ev('document.querySelector("#bench").scrollIntoView(); 1'); await sleep(300);
r = await send('Page.captureScreenshot', { format: 'png' });
writeFileSync(join(OUT, '4-mobile-bench.png'), Buffer.from(r.result.data, 'base64'));
await send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });
await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: 'dark' }] });
await open();
r = await send('Page.captureScreenshot', { format: 'png' });
writeFileSync(join(OUT, '5-desktop-dark.png'), Buffer.from(r.result.data, 'base64'));

console.log(JSON.stringify({ problems, clock, mobile, snapMs: timeline }, null, 1));
ws.close(); chrome.kill();
process.exit(0);
