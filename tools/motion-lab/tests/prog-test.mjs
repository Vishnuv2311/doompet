// Damage ladder: captures each preset at every count from 0 to the limit, then dead at two moments.
// Usage: node prog-test.mjs <outDir> <preset,preset,...>
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
const OUT = process.argv[2]; mkdirSync(OUT, { recursive: true });
const IDS = (process.argv[3] || 'hamster').split(',');
const PAGE = 'file://' + join(OUT, '..', 'test.html');
const PORT = 9345, sleep = ms => new Promise(r => setTimeout(r, ms));
const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', ['--headless=new', `--remote-debugging-port=${PORT}`, `--user-data-dir=${mkdtempSync(join(tmpdir(), 'lab-'))}`, '--window-size=1280,900', '--hide-scrollbars', 'about:blank'], { stdio: 'ignore' });
let targets; for (let i = 0; i < 50; i++) { try { targets = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json(); if (targets.some(t => t.type === 'page')) break; } catch { } await sleep(200); }
const ws = new WebSocket(targets.find(t => t.type === 'page').webSocketDebuggerUrl);
await new Promise(r => ws.addEventListener('open', r, { once: true }));
let seq = 0; const pending = new Map(); const problems = [];
ws.addEventListener('message', ev => { const m = JSON.parse(ev.data); if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); return; }
  if (m.method === 'Runtime.exceptionThrown') problems.push('EXC ' + JSON.stringify(m.params.exceptionDetails).slice(0, 700));
  if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') problems.push('CONSOLE ' + JSON.stringify(m.params.args).slice(0, 300)); });
const send = (method, params = {}) => new Promise(res => { const id = ++seq; pending.set(id, res); ws.send(JSON.stringify({ id, method, params })); });
const ev = async e => { const r = await send('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true }); if (r.result?.exceptionDetails) problems.push('EVAL ' + JSON.stringify(r.result.exceptionDetails).slice(0, 400)); return r.result?.result?.value; };
await send('Runtime.enable'); await send('Page.enable');
await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: 'light' }] });
await send('Page.navigate', { url: PAGE }); await sleep(1800);
// 132 dp so the details are readable in the sheet
await ev(`document.querySelector('#sizeSeg [data-v="132"]').click(); 1`);
const ZOOM = process.argv[4] === "zoom";
const clip = await ev(ZOOM ? `(() => { const r = document.querySelector("#phone").getBoundingClientRect(), W = 132 * r.width / 412; return { x: r.x + 14 * r.width / 412 - W * .25, y: r.y + r.height * .52 - W * .45, width: W * 1.5, height: W * 1.6, scale: 3 }; })()` : `(() => { const r = document.querySelector("#phone").getBoundingClientRect(); return { x: r.x, y: r.y + r.height * .33, width: r.width * .5, height: r.height * .36, scale: 2 }; })()`);
const shots = [], info = {};
const snap = async label => { const r = await send('Page.captureScreenshot', { format: 'png', clip }); shots.push({ label, data: r.result.data }); };
for (const id of IDS) {
  await ev(`__lab.applyPreset('${id}'); document.querySelector('#btnReset').click(); 1`); await sleep(500);
  info[id] = await ev('JSON.stringify(__lab.sim.eyes)');
  await snap(`${id} 0/10`);
  for (let k = 1; k <= 10; k++) {
    await ev('__lab.countReel(); 1'); await sleep(k === 10 ? 2600 : 900);
    if ([2, 4, 6, 8, 9, 10].includes(k)) await snap(`${id} ${k}/10${k === 10 ? ' dead' : ''}`);
  }
  await sleep(450); await snap(`${id} dead +0.45s`);
  await sleep(500); await snap(`${id} dead +0.95s`);
}
const cells = shots.map(s => `<figure><img src="data:image/png;base64,${s.data}"><figcaption>${s.label}</figcaption></figure>`).join('');
const file = join(OUT, 'ladder.html');
writeFileSync(file, `<!doctype html><meta charset="utf-8"><style>body{margin:8px;background:#ddd;font:13px system-ui}main{display:grid;grid-template-columns:repeat(9,1fr);gap:6px}figure{margin:0;background:#fff;padding:3px}img{width:100%;display:block}</style><main>${cells}</main>`);
await send('Emulation.setDeviceMetricsOverride', { width: 1800, height: 900, deviceScaleFactor: 1, mobile: false });
await send('Page.navigate', { url: 'file://' + file }); await sleep(900);
const dims = await ev('({ w: document.documentElement.scrollWidth, h: document.documentElement.scrollHeight })');
const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: dims.w, height: dims.h, scale: 1 } });
writeFileSync(join(OUT, 'ladder.png'), Buffer.from(r.result.data, 'base64'));
console.log(JSON.stringify({ problems, info }, null, 1));
ws.close(); chrome.kill(); process.exit(0);
