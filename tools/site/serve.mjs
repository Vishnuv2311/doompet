// A small server for the public site's tests: serves hosting/doompet the way Firebase Hosting does
// (cleanUrls, no trailing slash, 404.html) with the `doompet` site's headers from firebase.json.
// `delay` maps a path prefix to milliseconds, or to 'fail' to drop the connection, to test slow or broken loads.
import { createServer } from 'node:http';
import { readFile, stat } from 'node:fs/promises';
import { join, extname, resolve, dirname, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..');

const TYPES = {
  '.html': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8', '.js': 'text/javascript; charset=utf-8',
  '.json': 'application/json', '.webp': 'image/webp', '.png': 'image/png', '.jpg': 'image/jpeg', '.svg': 'image/svg+xml',
  '.woff2': 'font/woff2', '.txt': 'text/plain; charset=utf-8', '.ico': 'image/x-icon',
};

// Firebase Hosting globs as used in firebase.json: `**`, `*` and extglob `@(a|b)`.
export function globToRegExp(glob) {
  let re = '';
  for (let i = 0; i < glob.length; i++) {
    const c = glob[i];
    if (c === '*' && glob[i + 1] === '*') { re += '.*'; i++; if (glob[i + 1] === '/') i++; }
    else if (c === '*') re += '[^/]*';
    else if (c === '@' && glob[i + 1] === '(') { const end = glob.indexOf(')', i); re += `(?:${glob.slice(i + 2, end)})`; i = end; }
    else re += c.replace(/[.+?^${}()|[\]\\]/g, '\\$&');
  }
  return new RegExp(`^/?${re}$`);
}

async function siteHeaders() {
  const conf = JSON.parse(await readFile(join(ROOT, 'firebase.json'), 'utf8'));
  const site = conf.hosting.find((h) => h.site === 'doompet');
  return (site.headers || []).map((h) => ({ match: globToRegExp(h.source), headers: h.headers }));
}

const isFile = (p) => stat(p).then((s) => s.isFile(), () => false);

async function resolveFile(root, path) {
  if (path === '/') return join(root, 'index.html');
  const base = join(root, path);
  if (!base.startsWith(root + sep)) return null;
  for (const p of [base + '.html', join(base, 'index.html'), base]) if (await isFile(p)) return p;
  return null;
}

export async function startServer({ root = join(ROOT, 'hosting/doompet'), port = 0, delay = {} } = {}) {
  root = resolve(ROOT, root);
  const rules = await siteHeaders();
  const server = createServer(async (req, res) => {
    const path = decodeURIComponent(new URL(req.url, 'http://x').pathname);
    const slow = Object.entries(delay).find(([prefix]) => path.startsWith(prefix));
    if (slow && slow[1] === 'fail') { req.socket.destroy(); return; }
    if (slow) await new Promise((r) => setTimeout(r, slow[1]));
    for (const rule of rules) if (rule.match.test(path)) for (const { key, value } of rule.headers) res.setHeader(key, value);
    if (path.length > 1 && path.endsWith('/')) { res.writeHead(301, { Location: path.slice(0, -1) }); res.end(); return; }
    if (path.endsWith('.html') || path.endsWith('/index')) {
      const clean = path.replace(/(\/index)?\.html$|\/index$/, '') || '/';
      res.writeHead(301, { Location: clean }); res.end(); return;
    }
    const file = await resolveFile(root, path);
    const status = file ? 200 : 404;
    const body = await readFile(file || join(root, '404.html'));
    res.writeHead(status, { 'Content-Type': TYPES[extname(file || '.html')] || 'application/octet-stream' });
    res.end(req.method === 'HEAD' ? undefined : body);
  });
  await new Promise((r) => server.listen(port, '127.0.0.1', r));
  return {
    url: `http://127.0.0.1:${server.address().port}`,
    close: () => new Promise((r) => { server.closeAllConnections(); server.close(r); }),
  };
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const s = await startServer({ port: Number(process.argv[2] || 5180) });
  console.log(`serving hosting/doompet at ${s.url}`);
}
