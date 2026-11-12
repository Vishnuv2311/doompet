import type { PriceRow, PricingDoc } from "../../../functions/src/adminTypes";

export type Form = {
  sheet: string;
  ultra: string;
  redo: string;
  freeFix: string;
  stops: string;
  defaultFrames: string;
  packs: { id: string; credits: string; offered: boolean; isNew: boolean }[];
  waits: { frames: string; fewest: string; most: string }[];
};

const num = (n: number) => String(n);

export function toForm(doc: PricingDoc | null): Form {
  if (!doc) return { sheet: "", ultra: "", redo: "", freeFix: "", stops: "", defaultFrames: "", packs: [], waits: [] };
  return {
    sheet: num(doc.creditsPerSheetFrame),
    ultra: num(doc.creditsPerFrame),
    redo: num(doc.creditsPerRedoFrame),
    freeFix: num(doc.freeFixFrames),
    stops: doc.frameStops.join(", "),
    defaultFrames: num(doc.defaultFrames),
    packs: Object.entries(doc.packs).map(([id, p]) => ({ id, credits: num(p.credits), offered: p.offered, isNew: false })),
    waits: Object.entries(doc.waitMinutes)
      .map(([frames, [fewest, most]]) => ({ frames, fewest: num(fewest), most: num(most) }))
      .sort((a, b) => Number(a.frames) - Number(b.frames)),
  };
}

const WHOLE = /^\d+$/;
const DECIMAL = /^\d+(\.\d+)?$/;

function rate(s: string, name: string): number | { problem: string } {
  const t = s.trim();
  return DECIMAL.test(t) ? Number(t) : { problem: `${name} must be a number like 0.1, written with a point.` };
}
function whole(s: string, name: string): number | { problem: string } {
  const t = s.trim();
  return WHOLE.test(t) ? Number(t) : { problem: `${name} must be a whole number.` };
}
const bad = (x: unknown): x is { problem: string } => typeof x === "object" && x !== null;

export function fromForm(form: Form): PricingDoc | { problem: string } {
  const sheet = rate(form.sheet, "Credits per frame (Ultra Thinking off)");
  if (bad(sheet)) return sheet;
  const ultra = rate(form.ultra, "Credits per frame (Ultra Thinking on)");
  if (bad(ultra)) return ultra;
  const redo = rate(form.redo, "Credits per frame (Fix frames)");
  if (bad(redo)) return redo;
  const freeFix = whole(form.freeFix, "Free fix frames");
  if (bad(freeFix)) return freeFix;

  const frameStops: number[] = [];
  for (const part of form.stops.split(",")) {
    const n = whole(part, "Frame counts");
    if (bad(n)) return { problem: "Frame counts must be whole numbers with commas between them, like 10, 20, 30." };
    frameStops.push(n);
  }
  const defaultFrames = whole(form.defaultFrames, "First pick");
  if (bad(defaultFrames)) return defaultFrames;

  const packs: PricingDoc["packs"] = {};
  for (const p of form.packs) {
    const id = p.id.trim();
    if (!id) return { problem: "A pack needs its product id." };
    if (Object.prototype.hasOwnProperty.call(packs, id)) return { problem: `The pack ${id} is listed twice.` };
    const credits = whole(p.credits, `Credits in ${id}`);
    if (bad(credits)) return credits;
    packs[id] = { credits, offered: p.offered };
  }

  const waitMinutes: PricingDoc["waitMinutes"] = {};
  for (const w of form.waits) {
    if (!w.frames.trim() && !w.fewest.trim() && !w.most.trim()) continue;
    const frames = whole(w.frames, "A wait time's frame count");
    if (bad(frames)) return frames;
    const fewest = whole(w.fewest, `The fewest minutes for ${frames} frames`);
    if (bad(fewest)) return fewest;
    const most = whole(w.most, `The most minutes for ${frames} frames`);
    if (bad(most)) return most;
    if (Object.prototype.hasOwnProperty.call(waitMinutes, String(frames))) return { problem: `The wait time for ${frames} frames is listed twice.` };
    waitMinutes[String(frames)] = [fewest, most];
  }

  return { creditsPerSheetFrame: sheet, creditsPerFrame: ultra, creditsPerRedoFrame: redo, freeFixFrames: freeFix, frameStops, defaultFrames, packs, waitMinutes };
}

/** Prices that differ for frame counts present on both sides. */
export function changes(before: PriceRow[], after: PriceRow[]): { frames: number; sheet: [number, number]; ultra: [number, number] }[] {
  const was = new Map(before.map((r) => [r.frames, r]));
  const out: { frames: number; sheet: [number, number]; ultra: [number, number] }[] = [];
  for (const r of after) {
    const b = was.get(r.frames);
    if (b && (b.sheet !== r.sheet || b.ultra !== r.ultra)) out.push({ frames: r.frames, sheet: [b.sheet, r.sheet], ultra: [b.ultra, r.ultra] });
  }
  return out;
}
