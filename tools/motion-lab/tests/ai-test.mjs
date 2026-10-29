import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
const OUT = process.argv[2]; mkdirSync(OUT, { recursive: true });
const PAGE = 'file://' + join(OUT, '..', 'test.html');
const PORT = 9343, sleep = ms => new Promise(r => setTimeout(r, ms));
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
await ev("__lab.applyPreset('car'); 1");
const status0 = await ev('document.querySelector("#askStatus").textContent');
await ev('document.querySelector("#askGo").click(); 1'); await sleep(200);
const statusClick = await ev('document.querySelector("#askStatus").textContent');
// garbage answers must not break anything
for (const bad of ['null', '"text"', '[1,2]', '{"foo":1}', '{"idle":{"move":"EXPLODE","at":[9,"x"]},"stays":{"mode":"STICK","cap":"lots"},"art":{"victim":{"emoji":"<img src=x onerror=alert(1)>"}}}']) {
  await ev(`__lab.useAiRecipe(${bad}); 1`); await sleep(150); await ev('__lab.countReel(); 1'); await sleep(600);
}
const shot = async (name, clip) => { const r = await send('Page.captureScreenshot', { format: 'png', ...(clip ? { clip } : {}) }); writeFileSync(join(OUT, name), Buffer.from(r.result.data, 'base64')); };
const ham = {"subject":"a greedy hamster","life":"CREATURE","art":{"victim":{"emoji":"🐹","prompt":"A hamster holding a sunflower seed in both paws"},"thrown":{"emoji":"🥜","prompt":"A whole peanut"},"stays":{"emoji":"🥜","prompt":"Cracked peanut shells"},"hurt":{"prompt":"The same hamster, cheeks stuffed huge, eyes heavy"},"final":{"emoji":"😵","prompt":"The same hamster on its back, giant cheeks, X_X eyes"}},"idle":{"move":"TALK","speed":1.8,"effect":"NONE","at":null},"hurt":{"from":0.5,"move":"PANT","effect":"SWEAT","at":[0.22,0.35]},"dead":{"move":"ROCK"},"eyes":{"points":[[0.38,0.5],[0.62,0.5]],"size":0.05},"thrown":{"arrives":"THROW_ARC","spin":true,"size":0.18,"target":[0.5,0.62],"then":"SWALLOW"},"impact":{"burst":"NONE"},"stays":{"mode":"PILE","at":null,"size":0.16,"cap":24},"grows":null,"perReel":{"body":"INFLATE","amount":0.8,"at":[0.5,0.6],"colour":"NONE","smokeFrom":null},"atLimit":{"transition":"FLIP","then":"STARS","at":[0.5,0.3]},"needsFrames":["Holding the seed in its paws"],"notes":"Peanuts vanish into its cheeks, which swell every reel; shells pile up; it pants once stuffed and ends on its back, rocking."};
await ev(`document.querySelector('#btnReset').click(); document.querySelector('#sizeSeg [data-v="132"]').click(); 1`);
await ev(`__lab.useAiRecipe(${JSON.stringify(ham)}); 1`); await sleep(400);
const z = await ev(`(() => { const r = document.querySelector('#phone').getBoundingClientRect(); return { x: r.x, y: r.y + r.height * .38, width: r.width * .5, height: r.height * .3, scale: 2 }; })()`);
const recipe = await ev('({ R: __lab.state.R, eyes: __lab.sim.eyes })');
const motion = [];
for (let k = 1; k <= 10; k++) {
  await ev('__lab.countReel(); 1'); await sleep(k === 10 ? 2600 : 800);
  if ([3, 6, 9].includes(k)) await shot(`ham-${k}.png`, z);
}
await shot('ham-dead.png', z);
for (let i = 0; i < 6; i++) { motion.push(await ev('(() => { const M = __lab.sim.M; return Math.round(Math.atan2(M.b, M.a) * 180 / Math.PI); })()')); await sleep(230); }
const st = await ev('({ preset: __lab.state.presetId, R: { victim: __lab.state.R.victim, thrown: __lab.state.R.thrown, mode: __lab.state.R.residue.mode, after: __lab.state.R.projectile.after }, chips: [...document.querySelectorAll("#presets button")].map(b => b.textContent).slice(0,3), notes: document.querySelector("#askNotes").innerText, recipeOpen: document.querySelector("#recipeBox").open })');
const shotX = async (name, clip) => { const r = await send('Page.captureScreenshot', { format: 'png', ...(clip ? { clip } : {}) }); writeFileSync(join(OUT, name), Buffer.from(r.result.data, 'base64')); };

console.log(JSON.stringify({ problems, status0, statusClick, st, eyes: recipe.eyes, hurt: recipe.R.hurt, dead: recipe.R.dead, progress: recipe.R.progress, idle: recipe.R.idle, final: recipe.R.final, deadRotation: motion }, null, 1));
ws.close(); chrome.kill(); process.exit(0);
