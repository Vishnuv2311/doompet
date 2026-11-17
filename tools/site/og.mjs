// Makes the share image (hosting/doompet/img/og.png, 1200 × 630) from the home page itself:
// the kitten on its reel beside "Every reel you scroll hits your pet.", with the name in the corner. Needs Google Chrome.
//   node tools/site/og.mjs
import { fileURLToPath } from 'node:url';
import { startServer } from './serve.mjs';
import { openPage } from './browser.mjs';

const out = fileURLToPath(new URL('../../hosting/doompet/img/og.png', import.meta.url));
const server = await startServer();
const { page, errors, close } = await openPage(`${server.url}/?pet=wet_cat`, { width: 1200, height: 630, reducedMotion: true });
try {
  await page.evaluate(() => document.fonts.ready.then(() => undefined));
  await page.waitForFunction(() => {
    const img = document.querySelector('#heroStage img.pet');
    return img.complete && img.naturalWidth > 0 && img.getAttribute('src').startsWith('/scenes/wet_cat/');
  });
  // The share image is the hero with the name in its corner: the bar floats over it and loses its buttons,
  // so the whole phone fits in 630 px
  await page.evaluate(() => {
    const bar = document.querySelector('.bar');
    bar.style.position = 'absolute';
    bar.style.width = '100%';
    bar.style.background = 'transparent';
    bar.querySelector('nav').style.display = 'none';
    document.querySelector('.hero').style.paddingTop = '35px';
  });
  await page.waitForTimeout(300);
  await page.screenshot({ path: out });
  if (errors.length) throw new Error(errors.join('\n'));
  console.log(`wrote ${out}`);
} finally {
  await close();
  await server.close();
}
