import type { PriceRow, PricingDoc, StoredPricing } from "../../../functions/src/adminTypes";

export type Form = {
  sheet: string;
  ultra: string;
  redo: string;
  freeFix: string;
  freeScene: string;
  stops: string;
  defaultFrames: string;
  packs: { id: string; credits: string; offered: boolean; isNew: boolean }[];
  waits: { frames: string; fewest: string; most: string }[];
};

// A stored document is read field by field: a missing field, or one of another kind, is an empty box or an empty list.
const num = (n: unknown) => (typeof n === "number" && Number.isFinite(n) ? String(n) : "");
const record = (v: unknown): Record<string, unknown> => (typeof v === "object" && v !== null && !Array.isArray(v) ? (v as Record<string, unknown>) : {});
const isNum = (n: unknown): n is number => typeof n === "number" && Number.isFinite(n);

export function toForm(doc: StoredPricing | PricingDoc | null): Form {
  if (!doc) return { sheet: "", ultra: "", redo: "", freeFix: "", freeScene: "0", stops: "", defaultFrames: "", packs: [], waits: [] };
  const stops = doc.frameStops;
  return {
    sheet: num(doc.creditsPerSheetFrame),
    ultra: num(doc.creditsPerFrame),
    redo: num(doc.creditsPerRedoFrame),
    freeFix: num(doc.freeFixFrames),
    // Saved before the free first scene existed: none, as the server reads it
    freeScene: num(doc.freeSceneFrames) || "0",
    stops: Array.isArray(stops) && stops.every(isNum) ? stops.join(", ") : "",
    defaultFrames: num(doc.defaultFrames),
    packs: Object.entries(record(doc.packs)).map(([id, raw]) => {
      const p = record(raw);
      return { id, credits: num(p.credits), offered: p.offered === true, isNew: false };
    }),
    waits: Object.entries(record(doc.waitMinutes))
      .map(([frames, v]) => {
        const pair = Array.isArray(v) ? v : [];
        return { frames, fewest: num(pair[0]), most: num(pair[1]) };
      })
      .sort((a, b) => Number(a.frames) - Number(b.frames)),
  };
}

/** The stored document as the form would send it, or null when nothing is stored or it can't be read whole. */
export function savedPricing(doc: StoredPricing | PricingDoc | null): PricingDoc | null {
  if (!doc) return null;
  const read = fromForm(toForm(doc));
  return "problem" in read ? null : read;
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
  const freeScene = whole(form.freeScene, "Free first scene frames");
  if (bad(freeScene)) return freeScene;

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

  return { creditsPerSheetFrame: sheet, creditsPerFrame: ultra, creditsPerRedoFrame: redo, freeFixFrames: freeFix, freeSceneFrames: freeScene, frameStops, defaultFrames, packs, waitMinutes };
}

const credits = (n: number) => `${n} ${n === 1 ? "credit" : "credits"}`;

/** Every value a person pays or gets that differs between the saved document (null: nothing stored) and the one being sent. */
export function differences(before: PricingDoc | null, after: PricingDoc, beforePrices: PriceRow[], afterPrices: PriceRow[]): string[] {
  const out: string[] = [];
  const was = new Map(beforePrices.map((r) => [r.frames, r]));
  for (const r of afterPrices) {
    const b = before ? was.get(r.frames) : undefined;
    if (!b) {
      out.push(`${r.frames} frames ${before ? "start" : "are"} offered: ${credits(r.sheet)} (Ultra Thinking off), ${credits(r.ultra)} (Ultra Thinking on).`);
      continue;
    }
    if (b.sheet !== r.sheet) out.push(`${r.frames} frames: ${b.sheet} → ${r.sheet} credits (Ultra Thinking off)`);
    if (b.ultra !== r.ultra) out.push(`${r.frames} frames: ${b.ultra} → ${r.ultra} credits (Ultra Thinking on)`);
  }
  if (before) for (const b of beforePrices) if (!afterPrices.some((r) => r.frames === b.frames)) out.push(`${b.frames} frames stop being offered.`);
  if (!before || before.creditsPerRedoFrame !== after.creditsPerRedoFrame) {
    out.push(before ? `Fixing frames: ${before.creditsPerRedoFrame} → ${after.creditsPerRedoFrame} credits a frame` : `Fixing frames: ${after.creditsPerRedoFrame} credits a frame`);
  }
  if (!before || before.freeFixFrames !== after.freeFixFrames) {
    out.push(before ? `Free fix: ${before.freeFixFrames} → ${after.freeFixFrames} frames` : `Free fix: ${after.freeFixFrames} frames`);
  }
  if (!before || before.freeSceneFrames !== after.freeSceneFrames) {
    out.push(before ? `Free first scene: ${before.freeSceneFrames} → ${after.freeSceneFrames} frames` : `Free first scene: ${after.freeSceneFrames} frames`);
  }
  const packs = before?.packs ?? {};
  for (const [id, p] of Object.entries(after.packs)) {
    const b = packs[id];
    if (!b) out.push(`${id} (${credits(p.credits)}) ${p.offered ? "starts being offered" : "is added, not offered"}.`);
    else {
      if (b.offered !== p.offered) out.push(`${id} ${p.offered ? "starts" : "stops"} being offered.`);
      if (b.credits !== p.credits) out.push(`${id} gives ${b.credits} → ${p.credits} credits.`);
    }
  }
  return out;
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
