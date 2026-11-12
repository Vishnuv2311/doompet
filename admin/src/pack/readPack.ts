import { unzipSync } from "fflate";

export type Clip = { frames: number[]; fps: number };
export type Stage = { from: number; idle: string; hit?: string; enter?: string };
export type Pack = {
  name: string;
  frames: { name: string; bytes: Uint8Array }[];
  clips: Record<string, Clip>;
  stages: Stage[];
  thrown: string | null;
  thrower: string | null;
};

const NOT_A_PACK = { problem: "This file isn't a scene pack." };
const NO_PICTURE = { problem: "The scene names a picture that isn't in the pack." };
const NO_STAGES = { problem: "The scene has no stages." };

type Obj = Record<string, unknown>;
const isObj = (v: unknown): v is Obj => typeof v === "object" && v !== null && !Array.isArray(v);

/** Reads only what the viewer needs; never throws. */
export function readPack(zip: Uint8Array): Pack | { problem: string } {
  try {
    return read(zip);
  } catch {
    return NOT_A_PACK;
  }
}

function read(zip: Uint8Array): Pack | { problem: string } {
  let files: Record<string, Uint8Array>;
  try {
    files = unzipSync(zip);
  } catch {
    return NOT_A_PACK;
  }
  const sceneBytes = Object.prototype.hasOwnProperty.call(files, "scene.json") ? files["scene.json"] : null;
  if (!sceneBytes) return NOT_A_PACK;
  let scene: unknown;
  try {
    scene = JSON.parse(new TextDecoder().decode(sceneBytes));
  } catch {
    return NOT_A_PACK;
  }
  if (!isObj(scene) || !Array.isArray(scene.frames) || !isObj(scene.clips) || !Array.isArray(scene.stages)) return NOT_A_PACK;

  const frames: Pack["frames"] = [];
  for (const n of scene.frames) {
    if (typeof n !== "string") return NOT_A_PACK;
    if (!Object.prototype.hasOwnProperty.call(files, n)) return NO_PICTURE;
    frames.push({ name: n, bytes: files[n] });
  }

  const clips: Record<string, Clip> = {};
  for (const [id, raw] of Object.entries(scene.clips)) {
    if (!isObj(raw) || !Array.isArray(raw.frames) || typeof raw.fps !== "number" || !(raw.fps > 0)) return NOT_A_PACK;
    for (const f of raw.frames) {
      if (typeof f !== "number" || !Number.isInteger(f) || f < 0 || f >= frames.length) return NO_PICTURE;
    }
    clips[id] = { frames: raw.frames as number[], fps: raw.fps };
  }

  if (scene.stages.length === 0) return NO_STAGES;
  const has = (id: unknown): id is string => typeof id === "string" && Object.prototype.hasOwnProperty.call(clips, id);
  const stages: Stage[] = [];
  for (const s of scene.stages) {
    if (!isObj(s) || typeof s.from !== "number" || !has(s.idle)) return NOT_A_PACK;
    const stage: Stage = { from: s.from, idle: s.idle };
    for (const k of ["hit", "enter"] as const) {
      if (s[k] === undefined) continue;
      if (!has(s[k])) return NOT_A_PACK;
      stage[k] = s[k] as string;
    }
    stages.push(stage);
  }

  let thrown: string | null = null;
  let thrower: string | null = null;
  if (scene.throw !== undefined) {
    if (!isObj(scene.throw)) return NOT_A_PACK;
    for (const side of ["thrown", "thrower"] as const) {
      const part = scene.throw[side];
      if (part === undefined) continue;
      if (!isObj(part) || !has(part.clip)) return NOT_A_PACK;
      if (side === "thrown") thrown = part.clip;
      else thrower = part.clip;
    }
  }

  return { name: typeof scene.name === "string" ? scene.name : "", frames, clips, stages, thrown, thrower };
}
