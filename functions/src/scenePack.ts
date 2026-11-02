// Packs a finished scene as a schema 2 .doompet, the file the phone's PackReader reads. A bad pack would fail on
// the phone after the user paid, so whatever the reader would refuse is an error here.

import { createHash } from "node:crypto";
import { strToU8, zipSync, Zippable } from "fflate";
import { SceneFile, sceneProblems } from "./sceneCheck";

// PackLimits in the app's PackFormat.kt
const MAX_FILE_BYTES = 1024 * 1024;
const MAX_PACK_BYTES = 32 * 1024 * 1024;
const SCENE_FILE = "scene.json";
// Local time on purpose: a zip stores local fields, so this writes the same bytes in every time zone
const MTIME = new Date(2026, 0, 1, 12);

export function buildPack(input: { id: string; revision: number; scene: SceneFile; frames: Map<string, Buffer> }): Buffer {
  const problems = sceneProblems(input.scene);
  if (problems.length) throw new Error(`Bad scene: ${problems.slice(0, 3).join("; ")}`);
  const named = new Set(input.scene.frames);
  for (const name of named) if (!input.frames.has(name)) throw new Error(`Missing frame ${name}`);
  for (const name of input.frames.keys()) if (!named.has(name)) throw new Error(`Frame ${name} isn't in the scene`);

  const files = new Map<string, Uint8Array>([[SCENE_FILE, strToU8(JSON.stringify(input.scene))]]);
  for (const name of input.scene.frames) files.set(name, input.frames.get(name)!);
  let total = 0;
  const hashes: Record<string, string> = {};
  for (const [name, bytes] of files) {
    if (bytes.length > MAX_FILE_BYTES) throw new Error(`${name} is over 1 MiB`);
    total += bytes.length;
    hashes[name] = createHash("sha256").update(bytes).digest("hex");
  }
  if (total > MAX_PACK_BYTES) throw new Error("The pack is over 32 MiB");

  const manifest = { format: "doompet", schema: 2, minRenderer: 1, id: input.id, revision: input.revision, files: hashes };
  const zip: Zippable = { "manifest.json": strToU8(JSON.stringify(manifest)) };
  for (const [name, bytes] of files) zip[name] = bytes;
  return Buffer.from(zipSync(zip, { level: 6, mtime: MTIME }));
}
