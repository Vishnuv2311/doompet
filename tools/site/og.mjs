// Makes the share image (hosting/doompet/img/og.png, 1200 × 630) from the home page itself:
// the kitten on its reel beside "Every reel you scroll hits your pet." Needs Google Chrome.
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
  await page.waitForTimeout(300);
  await page.screenshot({ path: out });
  if (errors.length) throw new Error(errors.join('\n'));
  console.log(`wrote ${out}`);
} finally {
  await close();
  await server.close();
}
