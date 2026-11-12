// Gives or takes away the admin website's claim (`admin: true`) on an account, in PRODUCTION.
//
//   gcloud auth application-default login            (once)
//   node tools/ops/set_admin.mjs --email <address>            sets the claim and prints the uid
//   node tools/ops/set_admin.mjs --remove --email <address>   clears it and signs the account out everywhere
//   node tools/ops/set_admin.mjs --list                       prints every account that has it
//
// Other claims the account has are kept. Giving the claim: the account signs in again (or waits up to an hour) to get
// its new token. Removing it takes effect at once: the admin function checks revocation on every call.
import { createRequire } from 'node:module';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const ROOT = resolve(HERE, '../..');
const require = createRequire(join(ROOT, 'functions/package.json'));
const { initializeApp } = require('firebase-admin/app');
const { getAuth } = require('firebase-admin/auth');

if (process.env.FIRESTORE_EMULATOR_HOST || process.env.FIREBASE_AUTH_EMULATOR_HOST) { console.log('This changes production accounts; run it outside the emulators.'); process.exit(2); }

const args = process.argv.slice(2);
const flag = (name) => { const i = args.indexOf(name); if (i < 0) return undefined; const v = args[i + 1]; args.splice(i, 2); return v; };
const has = (name) => { const i = args.indexOf(name); if (i < 0) return false; args.splice(i, 1); return true; };
const remove = has('--remove');
const list = has('--list');
const email = flag('--email');

initializeApp({ projectId: 'reality-check-36679' });
const auth = getAuth();

if (list) {
  let token;
  do {
    const page = await auth.listUsers(1000, token);
    for (const u of page.users) if (u.customClaims?.admin === true) console.log(`${u.uid}  ${u.email ?? '(no email)'}`);
    token = page.pageToken;
  } while (token);
} else if (email) {
  const user = await auth.getUserByEmail(email);
  const { admin: _was, ...others } = user.customClaims ?? {};
  if (remove) {
    await auth.setCustomUserClaims(user.uid, others);
    await auth.revokeRefreshTokens(user.uid);
    console.log(`${user.uid}  ${email}  is no longer an admin`);
  } else {
    await auth.setCustomUserClaims(user.uid, { ...others, admin: true });
    console.log(`${user.uid}  ${email}  is an admin`);
  }
} else {
  console.log('Usage: --email <address> | --remove --email <address> | --list');
  process.exit(1);
}
