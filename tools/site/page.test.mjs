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
      'Stop doomscrolling',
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
      assert.deepEqual(errors, []);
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
  assert.doesNotMatch(html, /<script(?![^>]*\ssrc=)(?![^>]*type="application\/ld\+json")[^>]*>/); // data blocks aren't scripts
});

// ---------- the page script: the visit's pet, hero loop and chrome ----------

const NAMES = ['baby', 'kitten', 'duckling', 'puppy', 'brain'];
const scrollToY = (page, y) => page.evaluate((y) => scrollTo({ top: y, behavior: 'instant' }), y);
const scrollToEl = (page, sel, at = 'center') => page.evaluate(([sel, at]) => {
  const r = document.querySelector(sel).getBoundingClientRect();
  const y = scrollY + r.top + (at === 'center' ? r.height / 2 - innerHeight / 2 : 0);
  scrollTo({ top: y, behavior: 'instant' });
}, [sel, at]);
// Scrolls down the whole page in half screens, so every rise-in has been seen
const scrollThrough = async (page) => {
  const h = await page.evaluate(() => document.documentElement.scrollHeight);
  for (let y = 0; y < h; y += 400) { await scrollToY(page, y); await page.waitForTimeout(60); }
  await page.waitForTimeout(900);
};
const petSrc = (page, sel) => page.locator(sel).evaluate((img) => img.getAttribute('src') || '');
const visibleHeadings = (page) => page.evaluate(() => [...document.querySelectorAll('h1, h2')].filter((el) => {
  const r = el.getBoundingClientRect();
  if (!r.width || !r.height) return false;
  for (let e = el; e; e = e.parentElement) if (getComputedStyle(e).opacity !== '1') return false;
  return true;
}).length);

test('one pet everywhere', async () => {
  const { page, close } = await open('/?pet=duckling');
  try {
    const names = await page.$$eval('.petname', (els) => els.map((e) => e.textContent));
    assert.ok(names.length >= 3);
    for (const n of names) assert.equal(n, 'duckling');
    await page.waitForFunction(() => document.querySelector('#heroStage img.pet').getAttribute('src').startsWith('/scenes/duckling/'));
    await scrollToEl(page, '#finalPet');
    await page.waitForFunction(() => document.querySelector('#finalPet img.pet').getAttribute('src').startsWith('/scenes/duckling/'));
  } finally { await close(); }
  const second = await open('/');
  try {
    const names = await second.page.$$eval('.petname', (els) => els.map((e) => e.textContent));
    assert.equal(new Set(names).size, 1);
    assert.ok(NAMES.includes(names[0]), names[0]);
  } finally { await second.close(); }
});

test('hero loop: a swipe, a hit and a word from the pet', async () => {
  const { page, close } = await open('/?pet=wet_cat');
  try {
    await page.waitForFunction(() => document.querySelector('#bubble').textContent === 'Ow.' && document.querySelector('#bubble').classList.contains('on')
      && document.querySelector('#heroStage .pill').textContent === '3/30', null, { timeout: 2500 });
  } finally { await close(); }
});

test('reduced motion: the hero stays still', async () => {
  const { page, close } = await open('/?pet=wet_cat', { reducedMotion: true });
  try {
    await page.evaluate(() => { window.__bubbled = false; new MutationObserver(() => { if (document.querySelector('#bubble').classList.contains('on')) window.__bubbled = true; }).observe(document.querySelector('#bubble'), { attributes: true }); });
    await page.waitForTimeout(4000);
    assert.equal(await page.locator('#heroStage .pill').textContent(), '0/30');
    assert.equal(await page.evaluate(() => window.__bubbled), false);
  } finally { await close(); }
});

test('dock: on phones, only between the hero button and the end, never over the story', async () => {
  const { page, close } = await open('/');
  try {
    const on = async () => { await page.waitForTimeout(400); return page.evaluate(() => document.querySelector('#dock').classList.contains('on')); };
    assert.equal(await on(), false, 'at the top');
    await scrollToEl(page, '.seeit');
    assert.equal(await on(), true, 'at See for yourself');
    await page.evaluate(() => { const s = document.querySelector('#how'); scrollTo({ top: s.offsetTop + s.offsetHeight / 2 - innerHeight / 2, behavior: 'instant' }); });
    assert.equal(await on(), false, 'in the story');
    await scrollToEl(page, '#get');
    assert.equal(await on(), false, 'at the end');
  } finally { await close(); }
  const wide = await open('/', { width: 1280, height: 800 });
  try {
    await scrollToEl(wide.page, '.seeit');
    await wide.page.waitForTimeout(400);
    assert.equal(await wide.page.evaluate(() => getComputedStyle(document.querySelector('#dock')).display), 'none');
  } finally { await wide.close(); }
});

test('rise-in: only what starts below the fold is armed', async () => {
  const { page, close } = await open('/', { width: 1280, height: 800 });
  try {
    assert.equal(await page.evaluate(() => document.querySelector('.apps').classList.contains('armed')), false);
    assert.equal(await page.evaluate(() => document.querySelector('#faq .head2').classList.contains('armed')), true);
    assert.equal(await page.evaluate(() => document.querySelector('#faq .head2').classList.contains('in')), false);
    await scrollToEl(page, '#faq .head2');
    await page.waitForFunction(() => document.querySelector('#faq .head2').classList.contains('in'), null, { timeout: 2000 });
    await page.waitForTimeout(400);
    assert.equal(await page.evaluate(() => document.querySelector('.apps').classList.contains('armed')), false);
  } finally { await close(); }
});

test('a scene that fails to load breaks nothing', async () => {
  const s = await startServer({ delay: { '/scenes/': 'fail' } });
  const { page, errors, csp, close } = await openPage(s.url + '/', { width: 390, height: 844 });
  try {
    await page.waitForTimeout(2500);
    await scrollThrough(page);
    assert.deepEqual(errors.filter((e) => !e.startsWith('Failed to load resource')), []);
    assert.deepEqual(csp, []);
    const total = await page.evaluate(() => document.querySelectorAll('h1, h2').length);
    assert.equal(await visibleHeadings(page), total);
    const links = await page.$$eval('a[href*="play.google.com"]', (as) => as.map((a) => a.href));
    assert.ok(links.length >= 5 && links.every((h) => h === PLAY));
  } finally { await close(); await s.close(); }
});

test('a slow scene plays once it arrives', async () => {
  const s = await startServer({ delay: { '/scenes/': 3000 } });
  const { page, errors, close } = await openPage('about:blank', { width: 390, height: 844 });
  try {
    // The load event waits for the frames too, so time this from the moment the page is parsed
    await page.goto(s.url + '/?pet=duckling', { waitUntil: 'domcontentloaded' });
    // The scene and its frames are still on their way: no swipe, no hit
    await page.waitForTimeout(2000);
    assert.equal(await page.locator('#heroStage .pill').textContent(), '0/30');
    assert.equal(await page.evaluate(() => document.querySelector('#heroStage .petbox').classList.contains('jolt')), false);
    // Once it has arrived the loop plays as usual
    await page.waitForFunction(() => document.querySelector('#heroStage .pill').textContent === '3/30', null, { timeout: 20000 });
    assert.ok((await petSrc(page, '#heroStage img.pet')).startsWith('/scenes/duckling/'));
    assert.deepEqual(errors, []);
  } finally { await close(); await s.close(); }
});

// ---------- the scroll story ----------

const toStory = async (page, p) => {
  await page.evaluate((p) => {
    const s = document.querySelector('#how');
    scrollTo({ top: s.offsetTop + p * (s.offsetHeight - innerHeight), behavior: 'instant' });
  }, p);
  await page.waitForTimeout(400);
};
const story = (page) => page.evaluate(() => {
  const m = document.querySelector('#mix');
  return {
    h2: m.querySelector('.cap h2').textContent,
    p: m.querySelector('.cap p').textContent,
    meter: m.querySelector('.meter .num').textContent,
    who: m.querySelector('.meter .who').textContent,
    pill: m.querySelector('.pill').textContent,
    headsUp: m.querySelector('.banner').classList.contains('on'),
    banner: m.querySelector('.banner').textContent,
    cards: m.querySelectorAll('.nf').length,
    cardsOn: m.querySelectorAll('.nf.on').length,
    night: m.querySelector('.night').classList.contains('on'),
  };
});

for (const [width, height] of [[390, 844], [1280, 800]]) {
  test(`story beats at ${width}`, async () => {
    const { page, errors, csp, close } = await open('/?pet=wet_cat', { width, height });
    try {
      await page.waitForFunction(() => document.querySelector('#how').classList.contains('live'));
      await toStory(page, 0.02);
      let s = await story(page);
      assert.equal(s.h2, 'This is your kitten');
      assert.equal(s.p, 'Now watch what 30 reels do to it.');
      assert.equal(s.meter, '100%');
      assert.equal(s.who, 'Kitten');

      await toStory(page, 0.35);
      s = await story(page);
      assert.equal(s.h2, 'This is your kitten on reels');
      assert.equal(s.p, '15 reels today');
      assert.equal(s.pill, '15/30');
      assert.equal(s.meter, '50%');

      await toStory(page, 0.585);
      assert.equal((await story(page)).headsUp, false);

      await toStory(page, 0.6);
      s = await story(page);
      assert.equal(s.headsUp, true);
      assert.ok(s.banner.includes('Last reel.'), s.banner);
      assert.ok(s.banner.includes('One more and Kitten takes the last hit.'), s.banner);

      await toStory(page, 0.7);
      s = await story(page);
      assert.equal(s.h2, "Your kitten isn't okay.");
      assert.equal(s.p, 'That was your daily limit.');
      assert.equal(s.cards, 8);
      assert.equal(s.cardsOn, 8);
      assert.equal(s.headsUp, true);

      await toStory(page, 0.8);
      s = await story(page);
      assert.equal(s.night, true);
      assert.equal(await page.locator('#mix .night .clock').textContent(), '12:00');
      assert.equal(s.h2, "Midnight. It's back.");
      assert.equal(s.p, 'Keep it under 30 tomorrow.');
      assert.equal(s.headsUp, false);
      assert.equal(s.pill, '0/30');

      assert.deepEqual(errors, []);
      assert.deepEqual(csp, []);
    } finally { await close(); }
  });
}

test('story: the baby is very sick at the limit', async () => {
  const { page, close } = await open('/?pet=baby');
  try {
    await page.waitForFunction(() => document.querySelector('#how').classList.contains('live'));
    await toStory(page, 0.7);
    assert.equal((await story(page)).h2, 'Your baby is very sick.');
  } finally { await close(); }
});

test('story: jumping back leaves no shot behind', async () => {
  const { page, close } = await open('/?pet=wet_cat');
  try {
    await page.waitForFunction(() => document.querySelector('#how').classList.contains('live'));
    await scrollToEl(page, '#how', 'start');
    await page.waitForFunction(() => document.querySelector('#mix img.pet').getAttribute('src') === '/scenes/wet_cat/f000.webp');
    await page.waitForTimeout(300);
    await page.evaluate(() => { const s = document.querySelector('#how'); scrollTo({ top: s.offsetTop + 0.5 * (s.offsetHeight - innerHeight), behavior: 'instant' }); });
    await page.waitForTimeout(60);
    await page.evaluate(() => { const s = document.querySelector('#how'); scrollTo({ top: s.offsetTop, behavior: 'instant' }); });
    await page.waitForTimeout(2500);
    assert.equal(await page.locator('#mix .thrown').count(), 0);
    assert.equal(await petSrc(page, '#mix img.pet'), '/scenes/wet_cat/f000.webp');
    assert.equal((await story(page)).pill, '0/30');
  } finally { await close(); }
});

// ---------- See for yourself, the scene tiles and reels a year ----------

const slide = (page, sel, value) => page.evaluate(([sel, value]) => {
  const r = document.querySelector(sel);
  r.value = String(value);
  r.dispatchEvent(new Event('input', { bubbles: true }));
}, [sel, value]);
const seeState = (page) => page.evaluate(() => [document.querySelector('#seeN').textContent, document.querySelector('#seeState').textContent]);
const chosen = (page) => page.$$eval('#seeChips .chip.on', (cs) => cs.map((c) => c.textContent));

test('see for yourself: the slider', async () => {
  const { page, close } = await open('/?pet=wet_cat');
  try {
    await scrollToEl(page, '.seeit');
    await page.waitForTimeout(500);
    for (const [n, state] of [[0, 'Fine'], [15, 'Not doing well'], [30, "Kitten isn't okay"]]) {
      await slide(page, '#seeRange', n);
      assert.deepEqual(await seeState(page), [String(n), state]);
    }
  } finally { await close(); }
});

test('see for yourself: a chip loads its pet only when tapped', async () => {
  const { page, errors, close } = await open('/?pet=wet_cat');
  try {
    const asked = [];
    page.on('request', (r) => { if (r.url().endsWith('/scenes/brain/scene.json')) asked.push(r.url()); });
    assert.deepEqual(await page.$$eval('#seeChips .chip', (cs) => cs.map((c) => c.textContent)), ['Baby', 'Kitten', 'Duckling', 'Puppy', 'Brain']);
    assert.deepEqual(await chosen(page), ['Kitten']);
    await scrollToEl(page, '.seeit');
    await page.waitForTimeout(500);
    assert.equal(asked.length, 0);
    await page.click('#seeChips .chip[data-pet="brain"]');
    assert.deepEqual(await chosen(page), ['Brain']);
    await page.waitForFunction(() => document.querySelector('#seePet img.pet').getAttribute('src').startsWith('/scenes/brain/'));
    await page.waitForTimeout(300);
    assert.equal(asked.length, 1);
    await slide(page, '#seeRange', 30);
    assert.equal((await seeState(page))[1], "Brain isn't okay");
    assert.deepEqual(errors, []);
  } finally { await close(); }
});

test('see for yourself: rapid chips end on the last one tapped', async () => {
  const s = await startServer({ delay: { '/scenes/baby/scene.json': 1500 } });
  const { page, close } = await openPage(s.url + '/?pet=wet_cat', { width: 390, height: 844 });
  try {
    await scrollToEl(page, '.seeit');
    await page.waitForTimeout(500);
    await page.click('#seeChips .chip[data-pet="baby"]');
    await page.click('#seeChips .chip[data-pet="duckling"]');
    await page.waitForTimeout(2500); // the baby lands at about 1.6 s, after the duckling
    assert.deepEqual(await chosen(page), ['Duckling']);
    assert.ok((await petSrc(page, '#seePet img.pet')).startsWith('/scenes/duckling/'));
  } finally { await close(); await s.close(); }
});

test('your own scene: four pets and a tile for yours', async () => {
  const { page, close } = await open('/');
  try {
    assert.deepEqual(await page.$$eval('#tiles img', (is) => is.map((i) => i.getAttribute('src'))),
      ['/scenes/baby/f000.webp', '/scenes/wet_cat/f000.webp', '/scenes/duckling/f000.webp', '/scenes/stung_dog/f000.webp']);
    assert.equal(await page.locator('#tiles .tile.add').textContent(), '+ Yours');
  } finally { await close(); }
});

for (const reducedMotion of [false, true]) {
  test(`reels a year${reducedMotion ? ', reduced motion' : ''}`, async () => {
    const { page, close } = await open('/', { reducedMotion });
    try {
      await scrollToEl(page, '.calc');
      assert.equal(await page.locator('.calc .perday').textContent(), '60 a day');
      assert.equal(await page.locator('#year').textContent(), '21,900');
      await slide(page, '#perDay', 100);
      assert.equal(await page.locator('#perDayN').textContent(), '100');
      await page.waitForTimeout(reducedMotion ? 60 : 600);
      assert.equal(await page.locator('#year').textContent(), '36,500');
    } finally { await close(); }
  });
}

// ---------- the App limits phone ----------

const limits = (page) => page.evaluate(() => {
  const r = document.querySelector('#limitsPhone');
  return { stop: r.querySelector('.stop').classList.contains('on'), open: r.querySelector('.open').textContent, ready: r.querySelector('.open').classList.contains('ready'), handle: r.querySelector('.h').textContent };
});
// Waits until `ms` after t0 (the moment the phone was scrolled into view)
const until = async (page, t0, ms) => { const left = t0 + ms - Date.now(); if (left > 0) await page.waitForTimeout(left); };

test('App limits phone: the stop screen comes fast, then counts down', async () => {
  const { page, close } = await open('/');
  try {
    await scrollToEl(page, '#limitsPhone');
    const t0 = Date.now();
    await until(page, t0, 300);
    assert.equal((await limits(page)).stop, false, 'not yet at 0.3 s');
    await until(page, t0, 2000);
    assert.equal((await limits(page)).stop, true, 'up by 2 s');
    await until(page, t0, 3400);
    assert.equal((await limits(page)).open, 'Open in 4s');
    await until(page, t0, 7200);
    const s = await limits(page);
    assert.deepEqual([s.open, s.ready], ['Open', true]);
    assert.equal(await page.evaluate(() => document.body.textContent.includes('closes in 1 minute')), false);
  } finally { await close(); }
});

test('App limits phone: starts over after being scrolled away', async () => {
  const { page, close } = await open('/');
  try {
    await scrollToEl(page, '#limitsPhone');
    await page.waitForTimeout(1000);
    assert.equal((await limits(page)).handle, 'wild.meadow');
    await scrollToY(page, 0);
    await page.waitForTimeout(3000);
    await scrollToEl(page, '#limitsPhone');
    await page.waitForTimeout(300);
    const s = await limits(page);
    assert.equal(s.handle, 'sk8.daily');
    assert.equal(s.stop, false);
  } finally { await close(); }
});

test('App limits phone: reduced motion shows the stop screen and holds still', async () => {
  const { page, close } = await open('/', { reducedMotion: true });
  try {
    await scrollToEl(page, '#limitsPhone');
    await page.waitForTimeout(200);
    let s = await limits(page);
    assert.deepEqual([s.stop, s.open], [true, 'Open in 5s']);
    await page.waitForTimeout(3000);
    s = await limits(page);
    assert.deepEqual([s.stop, s.open], [true, 'Open in 5s']);
  } finally { await close(); }
});

// ---------- fixes from the final review ----------

test('only the visit\'s pet loads on the first screen', async () => {
  const { page, close } = await open('/?pet=baby');
  try {
    await page.waitForTimeout(2000);
    const kitten = await page.evaluate(() => performance.getEntriesByType('resource').map((e) => e.name).filter((n) => n.includes('/scenes/wet_cat/')));
    assert.deepEqual(kitten, []);
    assert.ok((await petSrc(page, '#heroStage img.pet')).startsWith('/scenes/baby/'));
  } finally { await close(); }
});

test('see for yourself: a throw never widens the page', async () => {
  const { page, close } = await open('/?pet=stung_dog', { width: 320, height: 780 });
  try {
    await scrollToEl(page, '.seeit');
    await page.waitForTimeout(2000);
    const [widest, iw] = await page.evaluate(async () => {
      let widest = 0;
      const t0 = performance.now(), r = document.querySelector('#seeRange');
      r.value = '5';
      r.dispatchEvent(new Event('input', { bubbles: true }));
      while (performance.now() - t0 < 2500) {
        widest = Math.max(widest, document.documentElement.scrollWidth);
        await new Promise((ok) => requestAnimationFrame(ok));
      }
      return [widest, innerWidth];
    });
    assert.ok(widest <= iw, `scrollWidth reached ${widest} at ${iw}`);
  } finally { await close(); }
});

test('nothing moves off screen', async () => {
  const { page, close } = await open('/?pet=baby');
  try {
    await page.waitForTimeout(1500);
    const changes = await page.evaluate(async () => {
      const imgs = ['#mix img.pet', '#seePet img.pet', '#finalPet img.pet'].map((s) => document.querySelector(s));
      let n = 0;
      const obs = new MutationObserver((ms) => { n += ms.length; });
      imgs.forEach((i) => obs.observe(i, { attributes: true, attributeFilter: ['src'] }));
      await new Promise((ok) => setTimeout(ok, 3500));
      obs.disconnect();
      return n;
    });
    assert.equal(changes, 0, 'off-screen pets changed frames');
    assert.equal(await page.evaluate(() => getComputedStyle(document.querySelector('#mix .cloud')).animationPlayState), 'paused');
    await scrollToEl(page, '#how', 'start');
    await page.waitForTimeout(400);
    assert.equal(await page.evaluate(() => getComputedStyle(document.querySelector('#mix .cloud')).animationPlayState), 'running');
  } finally { await close(); }
});

test('the story\'s decorations stay out of the way of screen readers', async () => {
  const { page, close } = await open('/');
  try {
    assert.equal(await page.locator('#mix [role="status"], #mix [aria-live]').count(), 0);
    for (const sel of ['#mix .nfs', '#mix .phone', '#mix .sky', '#mix .hill']) {
      assert.equal(await page.locator(sel).first().evaluate((e) => e.closest('[aria-hidden="true"]') !== null), true, sel);
    }
  } finally { await close(); }
});

test('a hit after a hop still squashes the pet', async () => {
  const { page, close } = await open('/?pet=wet_cat');
  try {
    await page.waitForFunction(() => document.querySelector('#heroStage .pill').textContent === '3/30', null, { timeout: 5000 });
    await page.evaluate(() => {
      const b = document.querySelector('#heroStage .petbox');
      window.__anims = [];
      b.addEventListener('animationstart', (e) => { if (e.target === b) window.__anims.push(e.animationName); });
      b.classList.add('hop');
    });
    await page.waitForFunction(() => document.querySelector('#heroStage .pill').textContent === '6/30', null, { timeout: 4000 });
    await page.waitForTimeout(1500);
    const names = await page.evaluate(() => window.__anims);
    assert.ok(names.includes('jolt'), `started: ${names.join(', ')}`);
  } finally { await close(); }
});

// ---------- second round: fixes and a faster first hit ----------

test('the hero starts once its first frames are in, not the whole scene', async () => {
  const s = await startServer({ delay: { '/scenes/wet_cat/f005.webp': 8000 } });
  const { page, close } = await openPage('about:blank', { width: 390, height: 844 });
  try {
    await page.goto(s.url + '/?pet=wet_cat', { waitUntil: 'domcontentloaded' });
    await page.waitForFunction(() => document.querySelector('#heroStage .pill').textContent === '3/30', null, { timeout: 2500 });
  } finally { await close(); await s.close(); }
});

test('story meter: amber under 60%, red under 30%', async () => {
  const { page, close } = await open('/?pet=wet_cat');
  try {
    await page.waitForFunction(() => document.querySelector('#how').classList.contains('live'));
    const tone = async (count) => {
      await toStory(page, 0.08 + (count / 30) * 0.54);
      return page.evaluate(() => { const b = document.querySelector('#mix .meter .bar2 i'); return b.classList.contains('red') ? 'red' : b.classList.contains('amber') ? 'amber' : 'green'; });
    };
    assert.deepEqual([await tone(12), await tone(13), await tone(21), await tone(22)], ['green', 'amber', 'amber', 'red']);
  } finally { await close(); }
});

test('see for yourself: a chip that failed to load tries again on the next tap', async () => {
  const { page, close } = await open('/?pet=wet_cat');
  try {
    let first = true;
    await page.route('**/scenes/brain/scene.json', (r) => { if (first) { first = false; return r.abort(); } return r.continue(); });
    await scrollToEl(page, '.seeit');
    await page.waitForTimeout(400);
    await page.click('#seeChips .chip[data-pet="brain"]');
    await page.waitForTimeout(500);
    await page.click('#seeChips .chip[data-pet="wet_cat"]');
    await page.click('#seeChips .chip[data-pet="brain"]');
    await page.waitForFunction(() => /\/scenes\/brain\/f0(0[1-9]|[1-9])/.test(document.querySelector('#seePet img.pet').getAttribute('src')) || document.querySelector('#seePet img.pet').__frame, null, { timeout: 3000 });
    await slide(page, '#seeRange', 30);
    await page.waitForTimeout(2500);
    assert.ok((await petSrc(page, '#seePet img.pet')).startsWith('/scenes/brain/'));
    assert.notEqual(await petSrc(page, '#seePet img.pet'), '/scenes/brain/f000.webp', 'the brain should have moved to a later stage');
  } finally { await close(); }
});

test('reels a year starts from the slider as the browser left it', async () => {
  const { page, close } = await openPage('about:blank', { width: 390, height: 844 });
  try {
    await page.addInitScript(() => {
      document.addEventListener('readystatechange', () => { if (document.readyState === 'interactive') document.querySelector('#perDay').value = '120'; });
    });
    await page.goto(server.url + '/', { waitUntil: 'load' });
    assert.equal(await page.locator('#perDayN').textContent(), '120');
    assert.equal(await page.locator('#year').textContent(), '43,800');
    assert.equal(await page.locator('#perDay').getAttribute('aria-valuetext'), '120 a day, 43,800 reels a year');
    assert.equal(await page.locator('#year').getAttribute('aria-live'), null);
  } finally { await close(); }
});

test('the story writes nothing while it is off screen', async () => {
  const { page, close } = await open('/?pet=wet_cat');
  try {
    await page.waitForTimeout(1200);
    const n = await page.evaluate(async () => {
      let n = 0;
      const obs = new MutationObserver((ms) => { n += ms.length; });
      obs.observe(document.querySelector('#mix'), { subtree: true, childList: true, characterData: true, attributes: true });
      const end = document.querySelector('#how').offsetTop - innerHeight - 40; // stay short of the story
      for (let y = 0; y <= end; y += 20) { scrollTo({ top: y, behavior: 'instant' }); await new Promise((ok) => requestAnimationFrame(ok)); }
      await new Promise((ok) => setTimeout(ok, 300));
      obs.disconnect();
      return n;
    });
    assert.equal(n, 0);
  } finally { await close(); }
});

test('App limits phone: the next round swipes on to the surfer', async () => {
  const { page, close } = await open('/');
  try {
    await scrollToEl(page, '#limitsPhone');
    await page.waitForFunction(() => document.querySelector('#limitsPhone .h').textContent === 'wild.meadow', null, { timeout: 3000 });
    // the second round starts at 8.6 s and swipes 0.45 s later
    await page.waitForFunction(() => document.querySelector('#limitsPhone .h').textContent === 'swell.report', null, { timeout: 15000 });
  } finally { await close(); }
});

// ---------- search ----------

test('search: structured data says only what the page says', async () => {
  const { page, csp, close } = await open('/', { width: 1280, height: 800 });
  try {
    const blocks = await page.$$eval('script[type="application/ld+json"]', (ss) => ss.map((x) => JSON.parse(x.textContent)));
    assert.equal(blocks.length, 1);
    const graph = blocks[0]['@graph'];
    const of = (t) => graph.find((n) => n['@type'] === t);
    const app = of('MobileApplication');
    assert.equal(app.name, 'DoomPet');
    assert.equal(app.operatingSystem, 'Android');
    assert.deepEqual([app.offers.price, app.offers.priceCurrency], ['0', 'USD']);
    assert.equal(app.installUrl, PLAY);
    for (const made of ['aggregateRating', 'review', 'reviewCount', 'ratingValue']) assert.ok(!(made in app), `no invented ${made}`);
    assert.equal(of('WebSite').url, 'https://doompet.app/');
    assert.equal(of('Organization').logo, 'https://doompet.app/img/icon.png');
    const faq = of('FAQPage').mainEntity;
    const shown = await page.$$eval('#faq details', (ds) => ds.map((d) => [d.querySelector('summary').textContent, d.querySelector('p').textContent]));
    assert.deepEqual(faq.map((q) => [q.name, q.acceptedAnswer.text]), shown);
    assert.deepEqual(csp, []);
  } finally { await close(); }
});

test('search: robots.txt and the sitemap', async () => {
  const robots = await fetch(server.url + '/robots.txt');
  assert.equal(robots.status, 200);
  const r = await robots.text();
  assert.match(r, /^User-agent: \*$/m);
  assert.doesNotMatch(r, /^Disallow: \/$/m);
  assert.match(r, /^Sitemap: https:\/\/doompet\.app\/sitemap\.xml$/m);
  const map = await fetch(server.url + '/sitemap.xml');
  assert.equal(map.status, 200);
  const locs = [...(await map.text()).matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => m[1]);
  assert.deepEqual(locs, ['https://doompet.app/', 'https://doompet.app/privacy', 'https://doompet.app/delete']);
});

test('search: fonts and pictures are cached for a week', async () => {
  for (const path of ['/fonts/manrope.woff2', '/img/icon.png', '/img/stop-graduate.jpg']) {
    const res = await fetch(server.url + path);
    assert.equal(res.headers.get('cache-control'), 'public, max-age=604800', path);
  }
  const scene = await fetch(server.url + '/scenes/baby/f000.webp');
  assert.equal(scene.headers.get('cache-control'), null, 'scene frames keep the default: their names stay the same when a scene changes');
});

// ---------- AI assistants ----------

test('AI: llms.txt states the facts and the FAQ as the page does', async () => {
  const res = await fetch(server.url + '/llms.txt');
  assert.equal(res.status, 200);
  assert.match(res.headers.get('content-type'), /^text\/plain/);
  const txt = await res.text();
  assert.match(txt, /^# DoomPet\n\n> /);
  for (const fact of ['Android', 'Google Play', 'free, with no ads', 'Instagram Reels, YouTube Shorts, Facebook Reels and Snapchat Spotlight', '30 reels', 'https://doompet.app/privacy', 'https://play.google.com/store/apps/details?id=dev.vishnuv.realitycheck']) {
    assert.ok(txt.includes(fact), `llms.txt should say: ${fact}`);
  }
  for (const not of ['TikTok', 'Lite', 'battery', 'rating', 'review']) assert.ok(!txt.includes(not), `llms.txt should not say: ${not}`);
  const { page, close } = await open('/', { width: 1280, height: 800 });
  try {
    const faq = await page.$$eval('#faq details', (ds) => ds.map((d) => [d.querySelector('summary').textContent, d.querySelector('p').textContent]));
    for (const [q, a] of faq) assert.ok(txt.includes(`### ${q}\n\n${a}\n`), `llms.txt FAQ: ${q}`);
    assert.equal(await page.locator('link[rel="alternate"][href="/llms.txt"]').count(), 1, 'the home page links llms.txt');
  } finally { await close(); }
});

test('AI: structured data dates the page and ties DoomPet to its Play listing', async () => {
  const { page, close } = await open('/', { width: 1280, height: 800 });
  try {
    const graph = (await page.$eval('script[type="application/ld+json"]', (x) => JSON.parse(x.textContent)))['@graph'];
    const of = (t) => graph.find((n) => n['@type'] === t);
    const map = await (await fetch(server.url + '/sitemap.xml')).text();
    const homeMod = map.match(/<loc>https:\/\/doompet\.app\/<\/loc><lastmod>([^<]+)<\/lastmod>/)[1];
    assert.equal(of('WebPage').dateModified, homeMod, 'the page and the sitemap agree on the date');
    assert.ok(of('Organization').sameAs.includes('https://play.google.com/store/apps/details?id=dev.vishnuv.realitycheck'));
    assert.equal(of('WebPage').about['@id'], of('MobileApplication')['@id']);
  } finally { await close(); }
});
