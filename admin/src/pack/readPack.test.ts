import { readdirSync, readFileSync } from "node:fs";
import { zipSync, strToU8 } from "fflate";
import { expect, test } from "vitest";
import { readPack, type Pack } from "./readPack";

const examples = new URL("../../../docs/scene-format/examples/", import.meta.url);
const NOT_A_PACK = { problem: "This file isn't a scene pack." };

function zipOf(files: Record<string, string | Uint8Array>): Uint8Array {
  const out: Record<string, Uint8Array> = {};
  for (const [k, v] of Object.entries(files)) out[k] = typeof v === "string" ? strToU8(v) : v;
  return zipSync(out);
}

test("the server's own pack opens", () => {
  const p = readPack(new Uint8Array(readFileSync(new URL("server-made.doompet", examples)))) as Pack;
  expect(p.frames.length).toBeGreaterThan(0);
  expect(p.stages[0].from).toBe(0);
  expect(p.stages.at(-1)!.from).toBe(1);
});

test("every valid example opens", () => {
  const dir = new URL("valid/", examples);
  const names = readdirSync(dir).filter((n) => n.endsWith(".json"));
  expect(names.length).toBeGreaterThan(0);
  for (const n of names) {
    const text = readFileSync(new URL(n, dir), "utf8");
    const scene = JSON.parse(text) as { frames: string[] };
    const files: Record<string, string | Uint8Array> = { "scene.json": text };
    for (const f of scene.frames) files[f] = new Uint8Array([1, 2, 3]);
    const p = readPack(zipOf(files));
    expect(p, n).not.toHaveProperty("problem");
    expect((p as Pack).frames.length, n).toBe(scene.frames.length);
  }
});

test("junk is a problem, not a throw", () => {
  expect(readPack(new Uint8Array([1, 2, 3]))).toEqual(NOT_A_PACK);
  expect(readPack(zipOf({ "scene.json": "{" }))).toEqual(NOT_A_PACK);
  expect(readPack(zipOf({ "scene.json": JSON.stringify({ name: "x", frames: ["a.webp"], clips: {}, stages: [] }) }))).toHaveProperty("problem");
});

const base = {
  name: "x",
  frames: ["a.webp"],
  clips: { calm: { frames: [0], fps: 2 } },
  stages: [{ from: 0, idle: "calm" }, { from: 1, idle: "calm" }],
};

test("a zip without scene.json is not a pack", () => {
  expect(readPack(zipOf({ "a.webp": "x" }))).toEqual(NOT_A_PACK);
});

test("a missing picture, no stages, and a missing clip are problems", () => {
  expect(readPack(zipOf({ "scene.json": JSON.stringify(base) }))).toEqual({ problem: "The scene names a picture that isn't in the pack." });
  expect(readPack(zipOf({ "scene.json": JSON.stringify({ ...base, stages: [] }), "a.webp": "x" }))).toEqual({ problem: "The scene has no stages." });
  const noClip = { ...base, stages: [{ from: 0, idle: "nope" }] };
  expect(readPack(zipOf({ "scene.json": JSON.stringify(noClip), "a.webp": "x" }))).toHaveProperty("problem");
  const badId = { ...base, clips: { calm: { frames: [5], fps: 2 } } };
  expect(readPack(zipOf({ "scene.json": JSON.stringify(badId), "a.webp": "x" }))).toHaveProperty("problem");
  const badThrow = { ...base, throw: { thrown: { clip: "nope" } } };
  expect(readPack(zipOf({ "scene.json": JSON.stringify(badThrow), "a.webp": "x" }))).toHaveProperty("problem");
});

test("a good small pack reads its parts", () => {
  const p = readPack(zipOf({ "scene.json": JSON.stringify({ ...base, throw: { thrown: { clip: "calm" } } }), "a.webp": "x" })) as Pack;
  expect(p.name).toBe("x");
  expect(p.thrown).toBe("calm");
  expect(p.thrower).toBeNull();
  expect(p.frames[0].name).toBe("a.webp");
});

const sceneOf = (o: object) => JSON.stringify(o);
const SAME = { problem: "This file isn't a scene pack." };
const NO_PIC = { problem: "The scene names a picture that isn't in the pack." };

test("an unnamed big entry is never inflated and doesn't stop the pack opening", () => {
  const zeros = new Uint8Array(2 * 1024 * 1024);
  const p = readPack(zipOf({ "scene.json": sceneOf(base), "a.webp": "x", "extra.bin": zeros }));
  expect(p).not.toHaveProperty("problem");
});

test("a named frame over 1 MiB is refused", () => {
  const big = new Uint8Array(1024 * 1024 + 1);
  expect(readPack(zipOf({ "scene.json": sceneOf(base), "a.webp": big }))).toEqual(SAME);
});

test("a scene.json over 1 MiB is refused", () => {
  const pad = { ...base, about: "x".repeat(1024 * 1024 + 1) };
  expect(readPack(zipOf({ "scene.json": sceneOf(pad), "a.webp": "x" }))).toEqual(SAME);
});

test("301 frames are refused", () => {
  const names = Array.from({ length: 301 }, (_, i) => `f${i}.webp`);
  const files: Record<string, string> = { "scene.json": sceneOf({ ...base, frames: names }) };
  for (const n of names) files[n] = "x";
  expect(readPack(zipOf(files))).toEqual(SAME);
});

test("bad clips are refused with the exact sentence", () => {
  const withClip = (clip: unknown) => readPack(zipOf({ "scene.json": sceneOf({ ...base, clips: { calm: clip } }), "a.webp": "x" }));
  expect(withClip({ frames: [], fps: 2 })).toEqual(SAME);
  expect(withClip({ frames: [0], fps: 0 })).toEqual(SAME);
  expect(withClip({ frames: [0], fps: -3 })).toEqual(SAME);
  expect(withClip({ frames: [0], fps: "2" })).toEqual(SAME);
  expect(withClip({ frames: [-1], fps: 2 })).toEqual(NO_PIC);
  expect(withClip({ frames: [0.5], fps: 2 })).toEqual(NO_PIC);
});

test("a non-finite fps is refused", () => {
  const text = sceneOf(base).replace('"fps":2', '"fps":1e999');
  expect(readPack(zipOf({ "scene.json": text, "a.webp": "x" }))).toEqual(SAME);
});
