import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readFileSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { test } from "node:test";
import { strFromU8, unzipSync } from "fflate";
import { buildPack } from "../scenePack";
import { SceneFile } from "../sceneCheck";

const GOLDEN = resolve(__dirname, "../../../docs/scene-format/examples/server-made.doompet");

const scene: SceneFile = {
  format: 1,
  name: "Server made",
  frames: ["f000.webp", "f001.webp"],
  weights: [100, 50],
  clips: { calm: { frames: [0], fps: 1 }, dead: { frames: [1], fps: 1 } },
  stages: [{ from: 0, idle: "calm" }, { from: 1, idle: "dead" }],
  about: { description: "a test", madeBy: "Our AI" },
};

// The header of a 256 px WebP, which is all the phone's reader looks at before decoding
function webp(extra = 0): Buffer {
  const vp8x = Buffer.alloc(18 + extra);
  vp8x.write("VP8X", 0, "latin1");
  vp8x.writeUInt32LE(10, 4);
  vp8x[8] = 0x10;
  vp8x.writeUIntLE(255, 12, 3);
  vp8x.writeUIntLE(255, 15, 3);
  const riff = Buffer.alloc(12);
  riff.write("RIFF", 0, "latin1");
  riff.writeUInt32LE(4 + vp8x.length, 4);
  riff.write("WEBP", 8, "latin1");
  return Buffer.concat([riff, vp8x]);
}

const frames = () => new Map(scene.frames.map((n) => [n, webp()] as [string, Buffer]));
const pack = () => buildPack({ id: "server-made-0001", revision: 1, scene, frames: frames() });

test("the manifest lists scene.json and every frame with its SHA-256", () => {
  const files = unzipSync(pack());
  const manifest = JSON.parse(strFromU8(files["manifest.json"]));
  assert.equal(manifest.format, "doompet");
  assert.equal(manifest.schema, 2);
  assert.equal(manifest.minRenderer, 1);
  assert.equal(manifest.id, "server-made-0001");
  assert.equal(manifest.revision, 1);
  assert.deepEqual(Object.keys(manifest.files).sort(), ["f000.webp", "f001.webp", "scene.json"]);
  for (const [name, hash] of Object.entries(manifest.files)) {
    assert.equal(hash, createHash("sha256").update(files[name]).digest("hex"), name);
  }
});

test("every entry sits at the top level", () => {
  assert.deepEqual(Object.keys(unzipSync(pack())).sort(), ["f000.webp", "f001.webp", "manifest.json", "scene.json"]);
});

test("a missing or an extra frame throws", () => {
  const missing = frames();
  missing.delete("f001.webp");
  assert.throws(() => buildPack({ id: "server-made-0001", revision: 1, scene, frames: missing }), /f001/);
  assert.throws(() => buildPack({ id: "server-made-0001", revision: 1, scene, frames: frames().set("f002.webp", webp()) }), /f002/);
});

test("a scene with problems throws", () => {
  assert.throws(() => buildPack({ id: "server-made-0001", revision: 1, scene: { ...scene, stages: [] }, frames: frames() }), /stages/);
});

test("a file over 1 MiB or a pack over 32 MiB throws", () => {
  assert.throws(() => buildPack({ id: "server-made-0001", revision: 1, scene, frames: frames().set("f001.webp", webp(1024 * 1024)) }), /1 MiB/);
  const names = Array.from({ length: 40 }, (_, i) => `f${String(i).padStart(3, "0")}.webp`);
  const big = new Map(names.map((n) => [n, webp(900 * 1024)] as [string, Buffer]));
  const many: SceneFile = { ...scene, frames: names, weights: undefined };
  assert.throws(() => buildPack({ id: "server-made-0001", revision: 1, scene: many, frames: big }), /32 MiB/);
});

// The phone's reader is tested on this same file (SceneFormatTest), so the two can't drift apart
test("the pack matches the golden file the phone's reader is tested on", () => {
  if (process.env.UPDATE_GOLDEN) writeFileSync(GOLDEN, pack());
  assert.deepEqual(pack(), readFileSync(GOLDEN));
});
