import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { test } from "node:test";
import sharp from "sharp";
import { strToU8, zipSync, Zippable } from "fflate";
import { cleanUpload, frameHashes, readUpload, stageStills, Upload } from "../marketPack";
import { imageType } from "../mime";
import { SceneFile } from "../sceneCheck";

const sha = (b: Uint8Array) => createHash("sha256").update(b).digest("hex");

const scene: SceneFile = {
  format: 1,
  name: "Market test",
  frames: ["f000.webp", "f001.webp", "f002.webp", "f003.webp"],
  clips: {
    calm: { frames: [0, 1], fps: 2 },
    hurt: { frames: [2, 1], fps: 2 },
    dead: { frames: [3], fps: 1 },
  },
  stages: [{ from: 0, idle: "calm" }, { from: 0.5, idle: "hurt" }, { from: 1, idle: "dead" }],
};

async function image(width = 64, height = 48, shade = 128): Promise<Buffer> {
  return sharp({ create: { width, height, channels: 4, background: { r: shade, g: 40, b: 40, alpha: 0.5 } } })
    .webp({ lossless: true })
    .toBuffer();
}

async function goodFrames(sc: SceneFile = scene): Promise<Map<string, Uint8Array>> {
  const frames = new Map<string, Uint8Array>();
  for (const [i, n] of sc.frames.entries()) frames.set(n, await image(64, 48, 40 + i * 30));
  return frames;
}

interface Parts {
  scene?: SceneFile;
  frames?: Map<string, Uint8Array>;
  manifest?: Record<string, unknown>;
  hashes?: Record<string, string>;
  extra?: Record<string, Uint8Array>;
}

// A pack as an uploader would send it, with any part replaceable
async function pack(p: Parts = {}): Promise<Uint8Array> {
  const sc = p.scene ?? scene;
  const files: Record<string, Uint8Array> = { "scene.json": strToU8(JSON.stringify(sc)) };
  for (const [n, b] of p.frames ?? (await goodFrames(sc))) files[n] = b;
  Object.assign(files, p.extra ?? {});
  const hashes = p.hashes ?? Object.fromEntries(Object.entries(files).map(([n, b]) => [n, sha(b)]));
  const manifest = { format: "doompet", schema: 2, minRenderer: 1, id: "market-test-0001", revision: 1, files: hashes, ...p.manifest };
  return zipSync({ "manifest.json": strToU8(JSON.stringify(manifest)), ...files }, { level: 1 });
}

const problem = (r: Upload | { problem: string }) => ("problem" in r ? r.problem : null);

test("a good pack reads to its scene and frames", async () => {
  const r = readUpload(await pack());
  assert.equal(problem(r), null);
  const up = r as Upload;
  assert.equal(up.frames.size, scene.frames.length);
  assert.equal(up.scene.name, "Market test");
});

test("things that aren't a pack are refused", () => {
  assert.ok(problem(readUpload(strToU8("this is not a zip at all"))));
  assert.match(problem(readUpload(zipSync({ "scene.json": strToU8("{}") })))!, /manifest/);
});

test("the manifest is held to the phone's rules", async () => {
  assert.match(problem(readUpload(await pack({ manifest: { schema: 1 } })))!, /schema/);
  assert.ok(problem(readUpload(await pack({ manifest: { format: "other" } }))));
  assert.ok(problem(readUpload(await pack({ manifest: { minRenderer: 2 } }))));
  assert.ok(problem(readUpload(await pack({ manifest: { id: "x" } }))));
});

test("a file the manifest doesn't list is refused", async () => {
  const files = await goodFrames();
  const hashes = Object.fromEntries([...files].map(([n, b]) => [n, sha(b)]));
  hashes["scene.json"] = sha(strToU8(JSON.stringify(scene)));
  delete hashes["f003.webp"];
  assert.match(problem(readUpload(await pack({ frames: files, hashes })))!, /manifest/);
});

test("a hash that doesn't match is refused", async () => {
  const files = await goodFrames();
  const hashes = Object.fromEntries([...files].map(([n, b]) => [n, sha(b)]));
  hashes["scene.json"] = sha(strToU8(JSON.stringify(scene)));
  hashes["f001.webp"] = sha(strToU8("other"));
  assert.match(problem(readUpload(await pack({ frames: files, hashes })))!, /hash/);
});

test("a stray file the scene doesn't use is refused", async () => {
  assert.match(problem(readUpload(await pack({ extra: { "extra.webp": await image() } })))!, /scene\.json/);
});

test("names outside the whitelist are refused", async () => {
  assert.match(problem(readUpload(await pack({ extra: { "../x.webp": await image() } })))!, /name/);
  assert.match(problem(readUpload(await pack({ extra: { "sub/f.webp": await image() } })))!, /name/);
  assert.match(problem(readUpload(await pack({ extra: { "F.webp": await image() } })))!, /name/);
  assert.match(problem(readUpload(await pack({ extra: { "f.png": await image() } })))!, /name/);
});

test("a duplicate name is refused", async () => {
  const bytes = Buffer.from(await pack({ extra: { "g000.webp": await image() } }));
  // Rename g000.webp to f000.webp in the local and central headers (same length)
  let at = bytes.indexOf("g000.webp");
  while (at >= 0) {
    bytes.write("f000.webp", at, "latin1");
    at = bytes.indexOf("g000.webp", at + 1);
  }
  assert.match(problem(readUpload(bytes))!, /duplicate/);
});

test("a scene.json with an error is refused", async () => {
  const bad = { ...scene, stages: [{ from: 0, idle: "nope" }, { from: 1, idle: "dead" }] };
  assert.match(problem(readUpload(await pack({ scene: bad })))!, /scene\.json/);
  const notJson = zipSync({ "manifest.json": strToU8("{}"), "scene.json": strToU8("{") });
  assert.ok(problem(readUpload(notJson)));
});

test("301 frames are refused", async () => {
  const names = Array.from({ length: 301 }, (_, i) => `f${String(i).padStart(3, "0")}.webp`);
  const big: SceneFile = { ...scene, frames: names };
  const img = await image(8, 8);
  const frames = new Map(names.map((n) => [n, img] as [string, Uint8Array]));
  assert.ok(problem(readUpload(await pack({ scene: big, frames }))));
});

test("a file over 1 MiB is refused", async () => {
  const frames = await goodFrames();
  frames.set("f002.webp", randomBytes(1024 * 1024 + 1));
  assert.match(problem(readUpload(await pack({ frames })))!, /1 MiB/);
});

test("a zip that lies about its size stops at the cap", async () => {
  // 2 MiB of zeros deflates to a few KB; its sizes are then rewritten to claim 10 bytes
  const zeros = new Uint8Array(2 * 1024 * 1024);
  const frames = await goodFrames();
  frames.set("f001.webp", zeros);
  const bytes = Buffer.from(await pack({ frames }));
  const claim = Buffer.alloc(4);
  claim.writeUInt32LE(zeros.length);
  const lie = Buffer.alloc(4);
  lie.writeUInt32LE(10);
  let patched = 0;
  for (let at = bytes.indexOf(claim); at >= 0; at = bytes.indexOf(claim, at + 1)) {
    lie.copy(bytes, at);
    patched++;
  }
  assert.ok(patched >= 1);
  assert.match(problem(readUpload(bytes))!, /1 MiB/);
});

test("a high-ratio entry is cut off near the cap, never inflated whole", async () => {
  const frames = await goodFrames();
  frames.set("f001.webp", new Uint8Array(200 * 1024 * 1024));
  const bytes = await pack({ frames });
  assert.ok(bytes.length < 1024 * 1024);
  let biggest = 0;
  let seen = 0;
  const r = readUpload(bytes, (n) => {
    biggest = Math.max(biggest, n);
    seen += n;
  });
  assert.match(problem(r)!, /1 MiB/);
  assert.ok(biggest < 8 * 1024 * 1024, `one chunk was ${biggest} bytes`);
  assert.ok(seen < 16 * 1024 * 1024, `${seen} bytes inflated`);
});

test("a pack over 32 MiB in all is refused", () => {
  // Thirty-three 1 MiB files of zeros: each is within its cap, together they are not
  const zeros = new Uint8Array(1024 * 1024);
  const files: Zippable = { "manifest.json": strToU8("{}") };
  for (let i = 0; i < 33; i++) files[`f${String(i).padStart(3, "0")}.webp`] = zeros;
  assert.match(problem(readUpload(zipSync(files, { level: 1 })))!, /32 MiB/);
});

test("a frame wider than 1024 px is refused before cleaning", async () => {
  const frames = await goodFrames();
  frames.set("f003.webp", await image(1025, 4));
  assert.match(problem(readUpload(await pack({ frames })))!, /size/);
});

test("a frame that isn't a WebP is refused", async () => {
  const frames = await goodFrames();
  frames.set("f000.webp", await sharp({ create: { width: 8, height: 8, channels: 3, background: "red" } }).png().toBuffer());
  assert.match(problem(readUpload(await pack({ frames })))!, /WebP/);
});

test("stageStills gives each stage's idle clip's first frame", () => {
  assert.deepEqual(stageStills(scene), ["f000.webp", "f002.webp", "f003.webp"]);
});

test("frameHashes follow the scene's frame order", async () => {
  const up = readUpload(await pack()) as Upload;
  assert.deepEqual(frameHashes(up), scene.frames.map((n) => sha(up.frames.get(n)!)));
});

test("cleaning gives a pack that reads again, with a WebP still per stage", async () => {
  const up = readUpload(await pack()) as Upload;
  const out = await cleanUpload(up, "market-clean-0001", 3);
  assert.equal(out.bytes, out.pack.length);
  const again = readUpload(out.pack) as Upload;
  assert.equal(problem(again), null);
  assert.equal(again.frames.size, scene.frames.length);
  assert.equal(out.stills.length, scene.stages.length);
  for (const s of out.stills) assert.equal(imageType(s), "image/webp");
  assert.deepEqual(frameHashes(again), out.cleanHashes);
  const meta = await sharp(again.frames.get("f000.webp")!).metadata();
  assert.equal(meta.width, 64);
  assert.equal(meta.height, 48);
});

test("cleaning drops what rides in a frame's metadata", async () => {
  const marked = await sharp(await image()).withMetadata({ exif: { IFD0: { Copyright: "secret-mark" } } }).webp({ lossless: true }).toBuffer();
  assert.ok(marked.includes("secret-mark"));
  const frames = await goodFrames();
  frames.set("f000.webp", marked);
  const up = readUpload(await pack({ frames })) as Upload;
  const out = await cleanUpload(up, "market-clean-0002", 1);
  const again = readUpload(out.pack) as Upload;
  assert.ok(!again.frames.get("f000.webp")!.includes("secret-mark"));
});
