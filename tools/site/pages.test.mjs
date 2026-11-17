// The site's other pages (privacy, delete, not found) and the share image. Needs Google Chrome.
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { startServer } from './serve.mjs';
import { openPage } from './browser.mjs';

let server;
before(async () => { server = await startServer(); });
after(() => server.close());

const PRIVACY_SITE = 'This site has no cookies and no analytics. Its scripts only play the pictures on the page and send nothing. Its fonts and pictures come from this site, and Firebase Hosting serves the pages.';

for (const path of ['/privacy', '/delete', '/nope']) {
  test(`${path}: local font, app icon, no errors`, async () => {
    const { page, errors, csp, close } = await openPage(server.url + path, { width: 390, height: 844 });
    try {
      await page.evaluate(() => document.fonts.ready);
      const manrope = await page.evaluate(() => [...document.fonts].some((f) => f.family.replace(/"/g, '') === 'Manrope' && f.status === 'loaded'));
      assert.equal(manrope, true, 'Manrope loaded from the site');
      assert.deepEqual(errors.filter((e) => !(path === '/nope' && e.includes('404'))), []);
      assert.deepEqual(csp, []);
      const cats = await page.$$eval('[src*="cat-"], [href*="cat-"], [content*="cat-"]', (els) => els.length);
      assert.equal(cats, 0);
      assert.equal(await page.locator('link[rel="icon"]').getAttribute('href'), '/img/icon.png');
      assert.equal(await page.locator('.brand img').getAttribute('src'), '/img/icon.png');
      if (path !== '/nope') {
        assert.equal(await page.locator('meta[property="og:image"]').getAttribute('content'), 'https://doompet.app/img/og.png');
        assert.equal(await page.locator('link[rel="canonical"]').getAttribute('href'), `https://doompet.app${path}`);
        assert.equal(await page.locator('meta[property="og:url"]').getAttribute('content'), `https://doompet.app${path}`);
      }
    } finally { await close(); }
  });
}

test('/privacy describes this site as it is', async () => {
  const { page, close } = await openPage(server.url + '/privacy', { width: 390, height: 844 });
  try {
    const text = await page.evaluate(() => document.body.textContent.replace(/\s+/g, ' '));
    assert.ok(text.includes(PRIVACY_SITE));
    assert.ok(!text.includes('Google Fonts'));
  } finally { await close(); }
});

test('/nope: not found, with the duckling fine', async () => {
  const res = await fetch(server.url + '/nope');
  assert.equal(res.status, 404);
  const { page, close } = await openPage(server.url + '/nope', { width: 390, height: 844 });
  try {
    const img = page.locator('main img');
    assert.equal(await img.getAttribute('src'), '/scenes/duckling/f000.webp');
    assert.equal(await img.getAttribute('alt'), 'The duckling, fine');
    assert.ok(await img.evaluate((i) => i.complete && i.naturalWidth > 0));
    assert.ok((await page.textContent('h1')).includes("There's no page here."));
  } finally { await close(); }
});

test('the share image is 1200 × 630', async () => {
  const png = await readFile(new URL('../../hosting/doompet/img/og.png', import.meta.url));
  assert.equal(png.toString('ascii', 1, 4), 'PNG');
  assert.deepEqual([png.readUInt32BE(16), png.readUInt32BE(20)], [1200, 630]);
});
