import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { indexNowPayload, KEY_FILE } from './indexnow.mjs';

test('IndexNow: the key file holds its own name, and the payload lists the sitemap', async () => {
  const site = new URL('../../hosting/doompet/', import.meta.url);
  const key = (await readFile(new URL(KEY_FILE, site), 'utf8')).trim();
  assert.match(key, /^[a-f0-9]{32}$/);
  assert.equal(KEY_FILE, `${key}.txt`);
  const map = await readFile(new URL('sitemap.xml', site), 'utf8');
  const body = indexNowPayload(map, key);
  assert.deepEqual(body, {
    host: 'doompet.app',
    key,
    keyLocation: `https://doompet.app/${key}.txt`,
    urlList: ['https://doompet.app/', 'https://doompet.app/privacy', 'https://doompet.app/delete'],
  });
});
