// Opens a page in the system's Google Chrome through playwright-core (installed for admin/), collecting
// page errors, console errors and Content Security Policy violations.
import { createRequire } from 'node:module';

const require = createRequire(new URL('../../admin/package.json', import.meta.url));
const { chromium } = require('playwright-core');

const CHROME = process.env.CHROME_PATH || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';

export async function openPage(url, { width, height, reducedMotion = false, javaScript = true } = {}) {
  const browser = await chromium.launch({ executablePath: CHROME, headless: true });
  const context = await browser.newContext({
    viewport: { width, height },
    reducedMotion: reducedMotion ? 'reduce' : 'no-preference',
    javaScriptEnabled: javaScript,
  });
  const page = await context.newPage();
  const errors = [], csp = [];
  page.on('pageerror', (e) => errors.push(`pageerror: ${e.message}`));
  page.on('console', (m) => {
    if (m.type() !== 'error') return;
    const text = `${m.text()} ${m.location().url || ''}`.trim();
    (/Content Security Policy/.test(text) ? csp : errors).push(text);
  });
  await page.exposeFunction('__cspViolation', (s) => csp.push(s));
  await page.addInitScript(() => {
    document.addEventListener('securitypolicyviolation', (e) => window.__cspViolation(`${e.violatedDirective} ${e.blockedURI}`));
  });
  try {
    await page.goto(url, { waitUntil: 'load' });
  } catch (e) {
    await browser.close();
    throw e;
  }
  return { page, errors, csp, close: () => browser.close() };
}
