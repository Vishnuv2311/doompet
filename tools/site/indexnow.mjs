// Tells IndexNow search engines (Bing, which ChatGPT search uses, plus Yandex, Seznam and Naver) that the
// site's pages changed. Run it after `firebase deploy --only hosting:doompet`, once the key file is live.
//   node tools/site/indexnow.mjs          send the sitemap's URLs
//   node tools/site/indexnow.mjs --dry    print what would be sent
import { readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

// The key is public by design: IndexNow checks that https://doompet.app/<key>.txt holds it.
export const KEY_FILE = '0c0bf813f1c8b9476f295a4e26b41e85.txt';
const HOST = 'doompet.app';

export function indexNowPayload(sitemapXml, key) {
  const urlList = [...sitemapXml.matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => m[1]);
  return { host: HOST, key, keyLocation: `https://${HOST}/${key}.txt`, urlList };
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const site = new URL('../../hosting/doompet/', import.meta.url);
  const key = (await readFile(new URL(KEY_FILE, site), 'utf8')).trim();
  const body = indexNowPayload(await readFile(new URL('sitemap.xml', site), 'utf8'), key);
  if (process.argv.includes('--dry')) {
    console.log(JSON.stringify(body, null, 2));
  } else {
    const live = await fetch(body.keyLocation).then((r) => r.text(), () => '');
    if (live.trim() !== key) throw new Error(`${body.keyLocation} doesn't hold the key yet: deploy first`);
    const res = await fetch('https://api.indexnow.org/indexnow', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json; charset=utf-8' },
      body: JSON.stringify(body),
    });
    console.log(`IndexNow: ${res.status} ${res.statusText} for ${body.urlList.length} URLs`);
    if (!res.ok && res.status !== 202) process.exit(1);
  }
}
