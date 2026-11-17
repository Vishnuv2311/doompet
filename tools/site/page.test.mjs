// The home page in real Chrome, served with the live site's headers. Needs Google Chrome.
//   node --test tools/site/page.test.mjs
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { startServer } from './serve.mjs';
import { openPage } from './browser.mjs';

export const PLAY = 'https://play.google.com/store/apps/details?id=dev.vishnuv.realitycheck&utm_source=doompet.app&utm_campaign=home';
export const CSP = "default-src 'none'; script-src 'self'; style-src 'self'; font-src 'self'; img-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";

let server;
before(async () => { server = await startServer(); });
after(() => server.close());

const open = (path, opts = {}) => openPage(server.url + path, { width: 390, height: 844, ...opts });

test('head', async () => {
  const { page, close } = await open('/', { width: 1280, height: 800 });
  try {
    assert.equal(await page.title(), 'DoomPet: Stop Doomscrolling');
    const meta = (sel) => page.locator(sel).getAttribute('content');
    assert.equal(await meta('meta[name="description"]'), 'A pet takes a hit for every reel you scroll. Quit scrolling, limit screen time.');
    assert.equal(await page.locator('link[rel="canonical"]').getAttribute('href'), 'https://doompet.app/');
    assert.equal(await meta('meta[property="og:image"]'), 'https://doompet.app/img/og.png');
    assert.equal(await meta('meta[name="twitter:card"]'), 'summary_large_image');
    assert.equal(await page.locator('link[rel="icon"]').getAttribute('href'), '/img/icon.png');
  } finally { await close(); }
});

test('install links all open Google Play', async () => {
  const { page, close } = await open('/', { width: 1280, height: 800 });
  try {
    const links = await page.$$eval('a', (as) => as.filter((a) => /Get|Google Play/.test(a.textContent)).map((a) => a.getAttribute('href')));
    assert.ok(links.length >= 5, `only ${links.length} install links`);
    for (const href of links) assert.equal(href, PLAY);
  } finally { await close(); }
});

test('copy', async () => {
  const { page, close } = await open('/', { width: 1280, height: 800 });
  try {
    const text = await page.evaluate(() => document.body.textContent.replace(/\s+/g, ' '));
    for (const s of [
      'Every reel you scroll hits your pet.',
      "A pet sits on your reels and takes a hit for each one. Stay under your limit and it's fine.",
      'Free · iPhone soon',
      'Drag it. Watch it hurt.',
      'Three steps. Then scroll like always.',
      "When time's up, the app closes.",
      'Put anything in the spotlight.',
      'How many reels a day?',
      'Can DoomPet see what I watch?',
      'Which apps does it work on?',
      'What happens at my limit?',
      'Does it cost anything?',
      'Is there an iPhone app?',
      'Instagram Reels, YouTube Shorts, Facebook Reels and Snapchat Spotlight.',
      'Go study.',
      'Close Short videos',
    ]) assert.ok(text.includes(s), `missing: ${s}`);
    for (const s of ['battery', 'Battery', 'Lite', 'TikTok', 'closes in 1 minute']) assert.ok(!text.includes(s), `should not say: ${s}`);
  } finally { await close(); }
});

test('headers carry the strict policy', async () => {
  const res = await fetch(server.url + '/');
  assert.equal(res.headers.get('content-security-policy'), CSP);
  assert.equal(res.headers.get('x-content-type-options'), 'nosniff');
});

for (const [width, height] of [[1280, 800], [390, 844]]) {
  test(`no errors or policy violations at ${width}`, async () => {
    const { page, errors, csp, close } = await open('/', { width, height });
    try {
      await page.waitForTimeout(500);
      assert.deepEqual(errors.filter((e) => !e.includes('/js/home.js')), []);
      assert.deepEqual(csp, []);
    } finally { await close(); }
  });
}

test('no horizontal scroll from 320 px up', async () => {
  for (const width of [320, 360, 390, 768, 1280]) {
    const { page, close } = await open('/', { width, height: 800 });
    try {
      const [sw, iw] = await page.evaluate(() => [document.documentElement.scrollWidth, innerWidth]);
      assert.ok(sw <= iw, `${width}: scrollWidth ${sw} > ${iw}`);
    } finally { await close(); }
  }
});

test('without JavaScript every heading and install link shows', async () => {
  const { page, close } = await open('/', { javaScript: false });
  try {
    const hidden = await page.evaluate(() => {
      const shown = (el) => {
        const r = el.getBoundingClientRect();
        if (!r.width || !r.height) return false;
        for (let e = el; e; e = e.parentElement) if (getComputedStyle(e).opacity !== '1' || getComputedStyle(e).visibility === 'hidden') return false;
        return true;
      };
      const els = [...document.querySelectorAll('h1, h2, a[href*="play.google.com"]')].filter((e) => !e.closest('#dock'));
      return els.filter((e) => !shown(e)).map((e) => e.outerHTML.slice(0, 80));
    });
    assert.deepEqual(hidden, []);
    for (const sel of ['#heroStage img.pet', '#finalPet img.pet']) {
      const [src, w] = await page.locator(sel).evaluate((img) => [img.getAttribute('src'), img.naturalWidth]);
      assert.equal(src, '/scenes/wet_cat/f000.webp');
      assert.ok(w > 0, `${sel} did not load`);
    }
  } finally { await close(); }
});

test('no inline styles or scripts', async () => {
  const html = await readFile(new URL('../../hosting/doompet/index.html', import.meta.url), 'utf8');
  assert.doesNotMatch(html, /\sstyle=/);
  assert.doesNotMatch(html, /<style/);
  assert.doesNotMatch(html, /<script(?![^>]*\ssrc=)[^>]*>/);
});
