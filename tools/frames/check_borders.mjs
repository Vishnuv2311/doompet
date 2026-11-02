// Prints which cached frames in tools/frames/out fail the server's border check, with the share of the border
// that is solid, to set BORDER_MAX_OPAQUE on real pictures. Needs `npm run build` in functions/.
//
//   node tools/frames/check_borders.mjs [folder ...]
import { readdirSync, readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const require = createRequire(join(ROOT, 'functions/package.json'));
const { bordersClear, borderShare, BORDER_MAX_OPAQUE } = require('./lib/frameImage.js');
const OUT = join(ROOT, 'tools/frames/out');

let flagged = 0;
let total = 0;
const shares = [];
for (const dir of process.argv.length > 2 ? process.argv.slice(2) : readdirSync(OUT)) {
  for (const f of readdirSync(join(OUT, dir)).filter((n) => n.endsWith('.png')).sort((a, b) => parseInt(a) - parseInt(b))) {
    const png = readFileSync(join(OUT, dir, f));
    const share = await borderShare(png);
    shares.push(share);
    total++;
    if (!(await bordersClear(png))) {
      flagged++;
      console.log(`${dir}/${f}: ${(share * 100).toFixed(1)}% of the border is solid`);
    }
  }
}
shares.sort((a, b) => b - a);
console.log(`${flagged} of ${total} flagged at ${BORDER_MAX_OPAQUE}; highest shares: ${shares.slice(0, 8).map((s) => (s * 100).toFixed(1)).join(', ')}%`);
