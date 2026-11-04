// Reads a .doompet that a user uploads to the market, checks it as the phone's PackReader would, and re-encodes
// it. The upload is untrusted: sizes are counted while inflating (a zip's own size fields can lie), names are
// whitelisted, every file must be listed and hashed, and image sizes come from headers before any decoding.
// What the market serves is the cleaned copy, never the upload.

import { createHash } from "node:crypto";
import { Unzip, UnzipInflate, UnzipPassThrough } from "fflate";
import sharp from "sharp";
import { buildPack } from "./scenePack";
import { FRAME_NAME, MAX_FRAMES, SceneFile, sceneProblems } from "./sceneCheck";

// PackLimits in the app's PackFormat.kt
const MAX_FILE_BYTES = 1024 * 1024;
const MAX_PACK_BYTES = 32 * 1024 * 1024;
const MAX_ENTRIES = MAX_FRAMES + 2;
const MAX_SIDE = 1024;
const MAX_PROBLEMS = 3;
const MANIFEST = "manifest.json";
const SCENE_FILE = "scene.json";
const ID = /^[A-Za-z0-9-]{8,64}$/;
const RENDERER = 1;
// Compressed input fed to the unzipper at a time
const SLICE = 4 * 1024;

// A picture or pack the upload carries can't be decoded or rebuilt: the upload's fault, not ours
export class DecodeError extends Error {
  constructor(message: string, readonly cause?: unknown) {
    super(message);
  }
}

export interface Upload {
  scene: SceneFile;
  frames: Map<string, Buffer>;
}

const sha256 = (bytes: Uint8Array) => createHash("sha256").update(bytes).digest("hex");

class Reject extends Error {}

// Every entry of the zip by name, inflating no further than the caps allow
function entries(bytes: Uint8Array, onChunk?: (size: number) => void): Map<string, Buffer> {
  const out = new Map<string, Buffer>();
  const seen = new Set<string>();
  let total = 0;
  let failure: Reject | null = null;
  const unzip = new Unzip((file) => {
    if (failure) return;
    const name = file.name;
    const fail = (why: string) => {
      failure = new Reject(why);
      file.terminate();
    };
    if (name.endsWith("/") || (name !== MANIFEST && name !== SCENE_FILE && !FRAME_NAME.test(name))) return fail(`bad entry name: ${name.slice(0, 60)}`);
    if (seen.has(name)) return fail(`duplicate entry: ${name}`);
    if (seen.size >= MAX_ENTRIES) return fail("too many entries");
    seen.add(name);
    const chunks: Uint8Array[] = [];
    let size = 0;
    file.ondata = (err, chunk, final) => {
      if (failure) return;
      if (err) return fail("unreadable pack");
      onChunk?.(chunk.length);
      size += chunk.length;
      total += chunk.length;
      if (size > MAX_FILE_BYTES) return fail(`entry over 1 MiB: ${name}`);
      if (total > MAX_PACK_BYTES) return fail("pack over 32 MiB");
      chunks.push(chunk);
      if (final) out.set(name, Buffer.concat(chunks));
    };
    file.start();
  });
  unzip.register(UnzipInflate);
  unzip.register(UnzipPassThrough);
  try {
    // fflate hands over everything one push inflates as a single chunk, so a high-ratio entry would be fully in
    // memory before the caps are checked. Feeding small slices bounds each slice's output (deflate tops out near
    // 1000:1) and the loop stops at the first failure.
    for (let at = 0; at < bytes.length && !failure; at += SLICE) {
      const end = Math.min(at + SLICE, bytes.length);
      unzip.push(bytes.subarray(at, end), end === bytes.length);
    }
  } catch {
    throw failure ?? new Reject("unreadable pack");
  }
  if (failure) throw failure;
  return out;
}

// Width and height of a WebP from its header, as the phone's ImageHeader reads it; null when it isn't a WebP
function webpSize(b: Buffer): { w: number; h: number } | null {
  if (b.length < 16 || b.toString("latin1", 0, 4) !== "RIFF" || b.toString("latin1", 8, 12) !== "WEBP") return null;
  switch (b.toString("latin1", 12, 16)) {
    case "VP8X":
      return b.length < 30 ? null : { w: b.readUIntLE(24, 3) + 1, h: b.readUIntLE(27, 3) + 1 };
    case "VP8L": {
      if (b.length < 25 || b[20] !== 0x2f) return null;
      const bits = b.readUInt32LE(21);
      return { w: (bits & 0x3fff) + 1, h: ((bits >>> 14) & 0x3fff) + 1 };
    }
    case "VP8 ":
      if (b.length < 30 || b[23] !== 0x9d || b[24] !== 0x01 || b[25] !== 0x2a) return null;
      return { w: b.readUInt16LE(26) & 0x3fff, h: b.readUInt16LE(28) & 0x3fff };
    default:
      return null;
  }
}

function validate(files: Map<string, Buffer>): Upload {
  const manifestBytes = files.get(MANIFEST);
  if (!manifestBytes) throw new Reject("no manifest");
  let manifest: Record<string, unknown>;
  try {
    manifest = JSON.parse(manifestBytes.toString("utf8"));
  } catch {
    throw new Reject("manifest.json isn't JSON");
  }
  if (typeof manifest !== "object" || manifest === null || Array.isArray(manifest)) throw new Reject("manifest.json isn't an object");
  if (manifest.format !== "doompet") throw new Reject("not a DoomPet pack");
  if (manifest.schema !== 2) throw new Reject(`unsupported schema ${String(manifest.schema).slice(0, 20)}`);
  if (typeof manifest.minRenderer === "number" && manifest.minRenderer > RENDERER) throw new Reject("needs a newer DoomPet");
  if (typeof manifest.id !== "string" || !ID.test(manifest.id)) throw new Reject("bad id");
  const listed = manifest.files;
  if (typeof listed !== "object" || listed === null || Array.isArray(listed)) throw new Reject("manifest has no files");

  const sceneBytes = files.get(SCENE_FILE);
  if (!sceneBytes) throw new Reject("no scene.json");
  let raw: unknown;
  try {
    raw = JSON.parse(sceneBytes.toString("utf8"));
  } catch {
    throw new Reject("scene.json isn't JSON");
  }
  const problems = sceneProblems(raw);
  if (problems.length) throw new Reject(`scene.json: ${problems.slice(0, MAX_PROBLEMS).join("; ")}`);
  const scene = raw as SceneFile;

  const names = [...files.keys()].filter((n) => n !== MANIFEST);
  const listedNames = Object.keys(listed);
  if (names.length !== listedNames.length || !names.every((n) => Object.prototype.hasOwnProperty.call(listed, n))) {
    throw new Reject("files don't match the manifest");
  }
  const expected = new Set([...scene.frames, SCENE_FILE]);
  if (names.length !== expected.size || !names.every((n) => expected.has(n))) throw new Reject("files don't match scene.json");
  for (const n of names) if (sha256(files.get(n)!) !== (listed as Record<string, unknown>)[n]) throw new Reject(`hash mismatch: ${n}`);

  const frames = new Map<string, Buffer>();
  for (const name of scene.frames) {
    const bytes = files.get(name)!;
    const size = webpSize(bytes);
    if (!size) throw new Reject(`not a WebP: ${name}`);
    if (size.w < 1 || size.h < 1 || size.w > MAX_SIDE || size.h > MAX_SIDE) throw new Reject(`bad image size: ${name}`);
    frames.set(name, bytes);
  }
  return { scene, frames };
}

// onChunk (tests): the size of each piece of inflated data, as it arrives
export function readUpload(bytes: Uint8Array, onChunk?: (size: number) => void): Upload | { problem: string } {
  try {
    return validate(entries(bytes, onChunk));
  } catch (e) {
    return { problem: e instanceof Reject ? e.message.slice(0, 400) : "unreadable pack" };
  }
}

// Per stage, the first frame of its idle clip: the picture a market tile shows
export function stageStills(scene: SceneFile): string[] {
  return scene.stages.map((s) => scene.frames[scene.clips[s.idle].frames[0]]);
}

// SHA-256 (hex) of each frame, in the scene's frame order
export function frameHashes(up: Upload): string[] {
  return up.scene.frames.map((n) => sha256(up.frames.get(n)!));
}

// Every frame decoded and written again at its own size, so nothing but pixels survives (no metadata, no
// trailing bytes), then packed with the scene as a fresh pack. The stills are the cleaned stage pictures.
export async function cleanUpload(
  up: Upload,
  id: string,
  revision: number,
): Promise<{ pack: Buffer; stills: Buffer[]; cleanHashes: string[]; bytes: number }> {
  const frames = new Map<string, Buffer>();
  for (const name of up.scene.frames) {
    try {
      frames.set(name, await sharp(up.frames.get(name)!).webp({ quality: 90, alphaQuality: 100 }).toBuffer());
    } catch (e) {
      throw new DecodeError("A picture can't be decoded", e);
    }
  }
  let pack: Buffer;
  try {
    pack = buildPack({ id, revision, scene: up.scene, frames });
  } catch (e) {
    throw new DecodeError("The cleaned pack can't be built", e);
  }
  const stills = stageStills(up.scene).map((n) => frames.get(n)!);
  const cleanHashes = up.scene.frames.map((n) => sha256(frames.get(n)!));
  return { pack, stills, cleanHashes, bytes: pack.length };
}

type Obj = Record<string, unknown>;
const present = <T>(key: string, v: T | null | undefined): Obj => (v === undefined || v === null ? {} : { [key]: v });

// The scene built field by field from docs/scene-format/scene.schema.json, at every level: only the keys the schema
// defines survive, so nothing else an upload carries (and no string in it) reaches a pack the market serves. The
// name and idea are the screened ones the caller passes; the upload's own `about` and name are never used. The scene
// must already have passed sceneProblems. (R19)
export function cleanScene(u: SceneFile, name: string, idea: string): SceneFile {
  const clips = Object.fromEntries(Object.entries(u.clips).map(([k, c]) => [k, { frames: [...c.frames], fps: c.fps }]));
  const stages = u.stages.map((s) => ({ from: s.from, idle: s.idle, ...present("hit", s.hit), ...present("enter", s.enter) }));
  const box = u.box ? { ...present("size", u.box.size), ...present("widgetX", u.box.widgetX), ...present("widgetY", u.box.widgetY) } : undefined;
  const t = u.throw;
  const throwing = t
    ? {
        ...(t.edges ? { edges: [...t.edges] } : {}),
        ...(t.thrower ? { thrower: { clip: t.thrower.clip, size: t.thrower.size, ...present("faces", t.thrower.faces), release: t.thrower.release } } : {}),
        thrown: {
          clip: t.thrown.clip,
          size: t.thrown.size,
          to: { x: t.thrown.to.x, y: t.thrown.to.y },
          ...present("lift", t.thrown.lift),
          ms: t.thrown.ms,
          ...present("turns", t.thrown.turns),
        },
        ...(t.after ? { after: { ...present("clip", t.after.clip), dx: t.after.dx, dy: t.after.dy, ...present("lift", t.after.lift), ms: t.after.ms } } : {}),
      }
    : undefined;
  return {
    format: u.format,
    name,
    frames: [...u.frames],
    ...(u.weights ? { weights: [...u.weights] } : {}),
    clips,
    stages,
    ...(box ? { box } : {}),
    ...(throwing ? { throw: throwing } : {}),
    ...(idea ? { about: { description: idea } } : {}),
  };
}
