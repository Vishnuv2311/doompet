// Fills the Firebase emulators with a small, fixed admin world. Never runs against production: it refuses unless the
// Firestore and Auth emulator hosts are set. Every run first clears the emulators' Firestore, Storage and Auth data.
//
//   FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 \
//   FIREBASE_STORAGE_EMULATOR_HOST=127.0.0.1:9199 npm run seed
import { randomBytes } from "node:crypto";
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { unzipSync, zipSync } from "fflate";

const fsHost = process.env.FIRESTORE_EMULATOR_HOST;
const authHost = process.env.FIREBASE_AUTH_EMULATOR_HOST;
if (!fsHost || !authHost) {
  console.log("Set FIRESTORE_EMULATOR_HOST and FIREBASE_AUTH_EMULATOR_HOST: this seed only runs against the emulators.");
  process.exit(2);
}
if (!process.env.FIREBASE_STORAGE_EMULATOR_HOST) {
  console.log("Set FIREBASE_STORAGE_EMULATOR_HOST too.");
  process.exit(2);
}

const PROJECT = "demo-doompet";
const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const require = createRequire(join(ROOT, "functions/package.json"));
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, Timestamp } = require("firebase-admin/firestore");
const { getStorage } = require("firebase-admin/storage");

initializeApp({ projectId: PROJECT, storageBucket: `${PROJECT}.appspot.com` });
const db = getFirestore();
const auth = getAuth();
const bucket = getStorage().bucket();

// 1. Clear everything
const wipe = async (url) => {
  const res = await fetch(url, { method: "DELETE" });
  if (!res.ok) throw new Error(`${url}: ${res.status}`);
};
await wipe(`http://${fsHost}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`);
await wipe(`http://${authHost}/emulator/v1/projects/${PROJECT}/accounts`);
await bucket.deleteFiles({ force: true });

// 2. Accounts
const admin = await auth.createUser({ email: "admin@doompet.test", password: "admin-test-pass", emailVerified: true });
await auth.setCustomUserClaims(admin.uid, { admin: true });
await auth.createUser({ email: "plain@doompet.test", password: "plain-test-pass", emailVerified: true });

// 3. Files: the example pack as the checked copy, two of its frames as stills
const exampleBytes = readFileSync(join(ROOT, "docs/scene-format/examples/server-made.doompet"));
const frames = unzipSync(new Uint8Array(exampleBytes));
// The example's frames are header-only WebPs that no browser can decode, so the seeded scenes use two real pictures
const sharp = require("sharp");
const picture = (r, g, b) => sharp({ create: { width: 64, height: 64, channels: 4, background: { r, g, b, alpha: 1 } } }).webp().toBuffer();
const still0 = await picture(230, 120, 40);
const still1 = await picture(40, 120, 230);
const packBytes = Buffer.from(zipSync({ ...frames, "f000.webp": new Uint8Array(still0), "f001.webp": new Uint8Array(still1) }));
// Every seeded file must be one the file server serves, or the smoke can't open it (needs `npm run build` in functions/)
const { allowedFile } = require(join(ROOT, "functions/lib/adminRules.js"));
const put = (path, data, contentType) => {
  if (!allowedFile(path)) throw new Error(`adminFile would refuse the seeded path ${path}`);
  return bucket.file(path).save(data, { contentType });
};

const at = (n) => Timestamp.fromMillis(1_800_000_000_000 + n * 60_000);
const ID = (n) => `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;
const noScreen = { name: false, idea: false, frames: [], copied: { frames: 0, listings: [] } };

const submissions = [
  { id: ID(1), name: "Wet Cat", idea: "A kitten gets splashed by water balloons", screening: { ...noScreen, frames: [{ frame: "f001.webp", flag: true }] }, n: 1 },
  { id: ID(2), name: "Wet Cat Two", idea: "A better wet kitten", replaces: "listing-wet-cat", screening: noScreen, n: 2 },
  { id: ID(3), name: "Sad Cloud", idea: "A rain cloud that cries", screening: noScreen, n: 3 },
];
for (const s of submissions) {
  const files = `submissions/umaker/${s.id}/run1/`;
  await put(`${files}clean.doompet`, packBytes, "application/zip");
  await put(`${files}s0.webp`, still0, "image/webp");
  await put(`${files}s1.webp`, still1, "image/webp");
  const { n, ...rest } = s;
  await db.doc(`submissions/${s.id}`).set({ uid: "umaker", style: "CARTOON", madeWith: "your_ai", status: "waiting", handle: "maker", frames: 2, bytes: packBytes.length, at: at(n), files, sets: [], rank: 0, ...rest });
}

// A pack that won't open
const broken = ID(4);
await put(`submissions/umaker/${broken}/run1/clean.doompet`, randomBytes(10), "application/zip");
await put(`submissions/umaker/${broken}/run1/s0.webp`, still0, "image/webp");
await db.doc(`submissions/${broken}`).set({ uid: "umaker", name: "Broken Pack", idea: "", style: "CLAY", madeWith: "your_ai", status: "waiting", handle: "maker", at: at(4), files: `submissions/umaker/${broken}/run1/`, sets: [], rank: 0, screening: noScreen });

// A pack that opens (a real zip, a real scene.json) but whose pictures aren't images
const garbled = ID(6);
const garbledFiles = Object.fromEntries(Object.entries(frames).map(([name, data]) => [name, name.endsWith(".json") ? data : new Uint8Array(randomBytes(64))]));
await put(`submissions/umaker/${garbled}/run1/clean.doompet`, Buffer.from(zipSync(garbledFiles)), "application/zip");
await put(`submissions/umaker/${garbled}/run1/s0.webp`, still0, "image/webp");
await db.doc(`submissions/${garbled}`).set({ uid: "umaker", name: "Garbled Pictures", idea: "", style: "CLAY", madeWith: "your_ai", status: "waiting", handle: "maker", at: at(6), files: `submissions/umaker/${garbled}/run1/`, sets: [], rank: 0, screening: noScreen });

// Approved but not published
await db.doc(`submissions/${ID(5)}`).set({ uid: "umaker", name: "Stuck Fox", idea: "A fox in the rain", style: "CARTOON", madeWith: "our_ai", status: "approved", publishProblem: "name", handle: "maker", at: at(5), sets: [], rank: 0, screening: noScreen });

// 4. Config
await db.doc("config/market").set({ collections: [{ id: "animals", label: "Animals", order: 1 }, { id: "trending", label: "Trending", order: 2 }], termsVersion: 1, maxWaiting: 3, maxPerDay: 10 });
await db.doc("config/pricing").set({
  creditsPerSheetFrame: 0.1,
  creditsPerFrame: 0.2,
  creditsPerRedoFrame: 0.2,
  freeFixFrames: 3,
  frameStops: [10, 20, 30],
  defaultFrames: 20,
  packs: { credits_5: { credits: 5, offered: true }, credits_15: { credits: 15, offered: true }, credits_40: { credits: 40, offered: true } },
  waitMinutes: { 10: [2, 6], 20: [5, 15], 30: [20, 45] },
});

await db.doc("config/app").set({ minVersion: 0, nudgeVersion: 0 });
await db.doc("config/detectors").set({ instagram: { pager: ["new_pager", "clips_viewer_view_pager"] }, facebook: { viewer: ["Reels tab details"], author: ["View %s's reels"] } });

// 5. Listings and a market report
const listing = (extra) => ({ status: "live", name: "", idea: "", style: "CARTOON", handle: "maker", creator: "c0ffee0000000000", frames: 2, bytes: packBytes.length, revision: 1, stages: 2, sets: [], rank: 0, publishedAt: at(0), uses: 0, week: 0, lastWeek: 0, hot: 0, ...extra });
await put("market/listing-wet-cat/r1.doompet", packBytes, "application/zip");
await put("market/listing-wet-cat/r1/s0.webp", still0, "image/webp");
await put("market/listing-wet-cat/r1/s1.webp", still1, "image/webp");
await db.doc("listings/listing-wet-cat").set(listing({ name: "Wet Kitten", idea: "A kitten and water balloons", sets: ["animals"], rank: 1, pack: "market/listing-wet-cat/r1.doompet", stills: ["market/listing-wet-cat/r1/s0.webp", "market/listing-wet-cat/r1/s1.webp"] }));
await db.doc("listings/listing-duck").set(listing({ name: "Duckling", idea: "A duckling and a tiny phone", style: "CLAY", publishedAt: at(1) }));
await db.doc("marketReports/listing-wet-cat").set({ count: 2, reasons: { sexual: 1, other: 1 }, anonCount: 1, anonReasons: { other: 1 }, lastAt: at(10) });
await db.doc("marketReports/listing-wet-cat/by/reporter-1").set({ uid: "reporter-1", at: at(10) });

// 6. Talk to DoomPet
// Threads are in the past: a reply is written at the real now and must come last
const past = (n) => Timestamp.fromMillis(Date.now() - (60 - n) * 60_000);
const thread = { secretHash: "seed-secret-hash", kind: "bug", appVersion: "2.0", sdk: 36, model: "Pixel 8", dayKey: 1, dayCount: 1 };
await db.doc("feedback/t-new").set({ ...thread, status: "new", lastFrom: "user", createdAt: past(20), lastAt: past(22) });
await db.doc("feedback/t-new/messages/m1").set({ from: "user", text: "The baby scene is great.", at: past(20) });
await db.doc("feedback/t-new/messages/m2").set({ from: "dev", text: "Thanks for telling us!", at: past(21) });
await db.doc("feedback/t-new/messages/m3").set({ from: "user", text: "<b>bold</b> <script>alert(1)</script>", at: past(22) });
await db.doc("feedback/t-done").set({ ...thread, kind: "idea", status: "done", lastFrom: "dev", createdAt: past(15), lastAt: past(16) });
await db.doc("feedback/t-done/messages/m1").set({ from: "user", text: "Add a dragon.", at: past(15) });
await db.doc("feedback/t-done/messages/m2").set({ from: "dev", text: "On the list.", at: past(16) });

// 7. Scene reports: one with its job, one whose job is gone
const job = ID(9);
await put(`results/umaker/${job}/r1.doompet`, packBytes, "application/zip");
await db.doc(`sceneJobs/${job}`).set({ uid: "umaker", description: "A snowman in the sun", style: "PIXEL", frames: 10 });
await db.doc(`sceneReports/${job}`).set({ jobId: job, uid: "umaker", revision: 1, found: true, reason: "violent", count: 2, reasons: { violent: 2 }, anonCount: 0, anonReasons: {}, at: at(30), reviewed: true, reviewedAt: at(29), reviewedTotal: 1 });
await db.doc("sceneReports/job-gone").set({ jobId: "job-gone", uid: "umaker", revision: 1, found: true, reason: "other", count: 1, reasons: { other: 1 }, anonCount: 0, anonReasons: {}, at: at(31) });

console.log("Seeded: admin@doompet.test / admin-test-pass (admin), plain@doompet.test / plain-test-pass (plain).");
