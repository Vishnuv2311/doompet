// The checks on a scene.json, ported from the phone's SceneFile.problems() with the same wording: the planner's
// output is held to these so a job never delivers a scene the phone would refuse. Structure only, never what
// it shows. docs/scene-format is the one definition, and the tests hold this to its examples.

export interface SceneFile {
  format: number;
  name: string;
  frames: string[];
  weights?: number[];
  clips: Record<string, { frames: number[]; fps: number }>;
  stages: { from: number; idle: string; hit?: string; enter?: string }[];
  box?: { size?: number; widgetX?: number; widgetY?: number };
  throw?: {
    edges?: string[];
    thrower?: { clip: string; size: number; faces?: string; release: number };
    thrown: { clip: string; size: number; to: { x: number; y: number }; lift?: number; ms: number; turns?: boolean };
    after?: { clip?: string; dx: number; dy: number; lift?: number; ms: number };
  };
  about?: { description?: string; madeBy?: string };
}

export const MAX_FRAMES = 300;
export const FRAME_NAME = /^[a-z0-9][a-z0-9_-]{0,39}\.webp$/;
const CLIP_NAME = /^[A-Za-z0-9_-]{1,40}$/;
const MAX_WEIGHT = 100;
const SIDES = ["LEFT", "RIGHT", "TOP", "BOTTOM"];
const FACES = ["LEFT", "RIGHT", "NONE"];
const EPS = 1e-4;

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === "object" && v !== null && !Array.isArray(v);
const isNumber = (v: unknown): v is number => typeof v === "number" && Number.isFinite(v);
const isInt = (v: unknown): v is number => Number.isInteger(v);
const isString = (v: unknown): v is string => typeof v === "string";
const isList = <T>(v: unknown, each: (i: unknown) => i is T): v is T[] => Array.isArray(v) && v.every(each);
const absent = (v: unknown) => v === undefined || v === null;
const within = (v: number, low: number, high: number) => v >= low && v <= high;

// What the phone's JSON parser refuses before its checks run: a missing field or a wrong type. Null counts as
// absent only where the phone's field is nullable.
function shapeProblem(s: unknown): string | null {
  if (!isObject(s)) return "the file isn't an object";
  if (!isInt(s.format)) return "format";
  if (!isString(s.name)) return "name";
  if (!isList(s.frames, isString)) return "frames";
  if (!absent(s.weights) && !isList(s.weights, isInt)) return "weights";
  if (!isObject(s.clips)) return "clips";
  for (const clip of Object.values(s.clips)) {
    if (!isObject(clip) || !isList(clip.frames, isInt) || !isNumber(clip.fps)) return "clips";
  }
  const stage = (t: unknown) => isObject(t) && isNumber(t.from) && isString(t.idle) && (absent(t.hit) || isString(t.hit)) && (absent(t.enter) || isString(t.enter));
  if (!Array.isArray(s.stages) || !s.stages.every(stage)) return "stages";
  if (s.box !== undefined) {
    if (!isObject(s.box) || [s.box.size, s.box.widgetX, s.box.widgetY].some((n) => n !== undefined && !isNumber(n))) return "box";
  }
  if (!absent(s.throw)) return throwShapeProblem(s.throw);
  return null;
}

function throwShapeProblem(t: unknown): string | null {
  if (!isObject(t)) return "throw";
  if (t.edges !== undefined && !(Array.isArray(t.edges) && t.edges.every((e) => SIDES.includes(e)))) return "throw edges";
  const h = t.thrower;
  if (!absent(h)) {
    if (!isObject(h) || !isString(h.clip) || !isNumber(h.size) || !isInt(h.release)) return "thrower";
    if (h.faces !== undefined && !FACES.includes(h.faces as string)) return "thrower faces";
  }
  const f = t.thrown;
  if (!isObject(f) || !isString(f.clip) || !isNumber(f.size) || !isInt(f.ms) || !isObject(f.to) || !isNumber(f.to.x) || !isNumber(f.to.y)) return "thrown";
  if ((f.lift !== undefined && !isNumber(f.lift)) || (f.turns !== undefined && typeof f.turns !== "boolean")) return "thrown";
  const a = t.after;
  if (!absent(a)) {
    if (!isObject(a) || !isNumber(a.dx) || !isNumber(a.dy) || !isInt(a.ms)) return "after";
    if ((!absent(a.clip) && !isString(a.clip)) || (a.lift !== undefined && !isNumber(a.lift))) return "after";
  }
  return null;
}

// Everything wrong with a parsed scene.json, empty if it plays
export function sceneProblems(raw: unknown): string[] {
  const shape = shapeProblem(raw);
  if (shape) return [`Not a scene file: ${shape}`];
  const s = raw as SceneFile;
  const out: string[] = [];
  if (s.format !== 1) out.push(`format ${s.format}: only format 1 is played`);
  if (!within(s.name.length, 1, 60)) out.push("name: 1 to 60 characters");
  else if (!s.name.trim()) out.push("name: blank");

  if (!within(s.frames.length, 1, MAX_FRAMES)) out.push(`frames: 1 to ${MAX_FRAMES}, not ${s.frames.length} (too many or none)`);
  for (const f of s.frames) if (!FRAME_NAME.test(f)) out.push(`frame "${f}": not a flat .webp name (a-z, 0-9, _ and -)`);
  for (const f of new Set(s.frames.filter((f, i) => s.frames.indexOf(f) !== i))) out.push(`frame "${f}": listed more than once`);
  if (!absent(s.weights)) {
    const w = s.weights!;
    if (w.length !== s.frames.length) out.push(`weights: one per frame (${s.frames.length}), not ${w.length}`);
    w.forEach((v, i) => {
      if (!within(v, 1, MAX_WEIGHT)) out.push(`weights: frame ${i}'s weight ${v} is not 1 to ${MAX_WEIGHT}`);
    });
  }

  for (const [name, clip] of Object.entries(s.clips)) {
    if (!CLIP_NAME.test(name)) out.push(`clip "${name}": names use A-Z, a-z, 0-9, _ and -`);
    if (!within(clip.frames.length, 1, MAX_FRAMES)) out.push(`clip "${name}": 1 to ${MAX_FRAMES} entries, not ${clip.frames.length}`);
    for (const id of new Set(clip.frames)) if (!within(id, 0, s.frames.length - 1)) out.push(`clip "${name}": frame ${id} does not exist`);
    if (!within(clip.fps, 1, 60)) out.push(`clip "${name}": fps ${clip.fps} is not 1 to 60`);
  }
  const hasClip = (name: string) => Object.prototype.hasOwnProperty.call(s.clips, name);
  const clip = (owner: string, name?: string | null) => {
    if (!absent(name) && !hasClip(name!)) out.push(`${owner}: clip "${name}" does not exist`);
  };

  if (!within(s.stages.length, 2, 64)) out.push(`stages: 2 to 64, not ${s.stages.length}`);
  if (s.stages.length && s.stages[0].from !== 0) out.push(`stage 0: must start at 0, not ${s.stages[0].from}`);
  const last = s.stages.length - 1;
  if (last > 0 && s.stages[last].from !== 1) out.push(`stage ${last}: the last stage must start at 1, not ${s.stages[last].from}`);
  s.stages.forEach((t, i) => {
    if (i > 0 && t.from <= s.stages[i - 1].from) out.push(`stage ${i}: must start after stage ${i - 1} (${t.from} <= ${s.stages[i - 1].from})`);
    clip(`stage ${i} idle`, t.idle);
    clip(`stage ${i} hit`, t.hit);
    clip(`stage ${i} enter`, t.enter);
  });

  const { size = 1, widgetX = 0, widgetY = 0 } = s.box ?? {};
  if (!within(size, 1, 3.3)) out.push(`box: size ${size} is not 1 to 3.3`);
  if (!within(widgetX, 0, 0.5) || !within(widgetY, 0, 0.7)) out.push("box: the widget must sit 0 to 0.5 from the left and 0 to 0.7 from the top");
  if (widgetX + 1 > size + EPS || widgetY + 1 > size + EPS) out.push("box: the widget must fit inside it");
  if (size - widgetX > 2 + EPS || size - widgetY > 1.6 + EPS) out.push("box: reaches past the target window (at most 2 widths right and 1.6 below the widget's left and top)");

  if (!absent(s.throw)) {
    const t = s.throw!;
    const edges = t.edges ?? SIDES;
    if (edges.length === 0 || new Set(edges).size !== edges.length) out.push("throw: edges must be one or more different sides");
    if (!absent(t.thrower)) {
      const h = t.thrower!;
      clip("thrower", h.clip);
      if (!within(h.size, 0.1, 1.5)) out.push(`thrower: size ${h.size} is not 0.1 to 1.5`);
      if (hasClip(h.clip) && !within(h.release, 0, s.clips[h.clip].frames.length - 1)) out.push(`thrower: release ${h.release} is not a position in clip "${h.clip}"`);
    }
    const f = t.thrown;
    clip("thrown", f.clip);
    if (!within(f.size, 0.05, 1)) out.push(`thrown: size ${f.size} is not 0.05 to 1`);
    if (!within(f.to.x, 0, 1) || !within(f.to.y, 0, 1)) out.push("thrown: to must be within the stage square (0 to 1)");
    if (!within(f.lift ?? 0, 0, 1)) out.push(`thrown: lift ${f.lift} is not 0 to 1`);
    if (!within(f.ms, 100, 10000)) out.push(`thrown: ms ${f.ms} is not 100 to 10000`);
    if (!absent(t.after)) {
      const a = t.after!;
      clip("after", a.clip);
      if (!within(a.ms, 100, 10000)) out.push(`after: ms ${a.ms} is not 100 to 10000`);
      if (!within(a.lift ?? 0, 0, 1)) out.push(`after: lift ${a.lift} is not 0 to 1`);
      if (!within(a.dx, -2, 2) || !within(a.dy, -2, 2)) out.push("after: dx and dy must be -2 to 2");
    }
  }
  return out;
}
