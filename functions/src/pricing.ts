// What things cost. Everything here comes from one Firestore document, config/pricing, which the admin portal edits,
// so a price can change with no app release: docs/pricing-settings.md is what the portal builds from. Credits for a
// scene or a redo = ceil(frames x rate).

import { MAX_FRAMES } from "./sceneCheck";

export const MIN_FRAMES = 4;

export interface Pack {
  credits: number;
  offered: boolean;
}

export interface Pricing {
  sheetRate: number | null;
  ultraRate: number | null;
  redoRate: number | null;
  freeFixFrames: number;
  // A new account's first scene doesn't charge for this many frames; 0 is none
  freeSceneFrames: number;
  frameStops: number[];
  defaultFrames: number | null;
  packs: Record<string, Pack>;
  // Frame count to the fewest and most minutes a job usually takes. Only shown while a job runs.
  waitMinutes: Record<number, [number, number]>;
}

export function creditsFor(frames: number, rate: number): number {
  // Rounded first: 30 x 0.1 is 3.0000000000000004 in floating point, which must not cost 4
  return Math.max(1, Math.ceil(Math.round(frames * rate * 1e6) / 1e6));
}

export function parseRate(raw: unknown): number | null {
  return typeof raw === "number" && Number.isFinite(raw) && raw > 0 ? raw : null;
}

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === "object" && v !== null && !Array.isArray(v);

function parseStops(raw: unknown): number[] {
  if (!Array.isArray(raw) || !raw.length || !raw.every((n) => Number.isInteger(n) && n >= MIN_FRAMES && n <= MAX_FRAMES)) return [];
  return [...new Set(raw as number[])].sort((a, b) => a - b);
}

function parsePacks(raw: unknown): Record<string, Pack> {
  if (!isObject(raw)) return {};
  const good = (p: unknown): p is Pack => isObject(p) && Number.isInteger(p.credits) && (p.credits as number) > 0 && typeof p.offered === "boolean";
  return Object.fromEntries(Object.entries(raw).filter(([, p]) => good(p))) as Record<string, Pack>;
}

// Keys are frame counts written as strings, as Firestore keeps them; each value is [fewest, most] whole minutes
function parseWait(raw: unknown): Record<number, [number, number]> {
  if (!isObject(raw)) return {};
  const wait: Record<number, [number, number]> = {};
  for (const [key, value] of Object.entries(raw)) {
    const frames = /^[1-9][0-9]*$/.test(key) ? Number(key) : NaN;
    if (!(frames >= MIN_FRAMES && frames <= MAX_FRAMES)) continue;
    if (!Array.isArray(value) || value.length !== 2 || !value.every((n) => Number.isInteger(n))) continue;
    const [min, max] = value as number[];
    if (min >= 1 && min <= max) wait[frames] = [min, max];
  }
  return wait;
}

// Never throws: a bad value means that one thing isn't available, and whoever needs it says so
export function parsePricing(raw: unknown): Pricing {
  const r = isObject(raw) ? raw : {};
  const frameStops = parseStops(r.frameStops);
  const free = r.freeFixFrames;
  const freeScene = r.freeSceneFrames;
  return {
    sheetRate: parseRate(r.creditsPerSheetFrame),
    ultraRate: parseRate(r.creditsPerFrame),
    redoRate: parseRate(r.creditsPerRedoFrame),
    freeFixFrames: Number.isInteger(free) && (free as number) > 0 ? (free as number) : 0,
    freeSceneFrames: Number.isInteger(freeScene) && (freeScene as number) > 0 ? (freeScene as number) : 0,
    frameStops,
    defaultFrames: frameStops.includes(r.defaultFrames as number) ? (r.defaultFrames as number) : null,
    packs: parsePacks(r.packs),
    waitMinutes: parseWait(r.waitMinutes),
  };
}

// Whether offered or not: something already bought must still be granted
export function packCredits(pricing: Pricing, productId: string): number | null {
  return Object.prototype.hasOwnProperty.call(pricing.packs, productId) ? pricing.packs[productId].credits : null;
}

// The first fix of a sheet scene doesn't charge for its first free frames. A job made per frame has none, and neither
// does one made before sheets existed: such a job has no ultra field.
export function freeFixLeft(job: { ultra?: boolean; freeFixUsed?: boolean }, pricing: Pricing): number {
  return job.ultra === false && !job.freeFixUsed ? pricing.freeFixFrames : 0;
}

// An account gets one free first scene. Its job id is kept on the account once used, and taken off again if that
// job is refunded, so a scene that failed doesn't spend it.
export function freeSceneLeft(account: Record<string, unknown> | undefined, pricing: Pricing): number {
  return account?.freeSceneJob ? 0 : pricing.freeSceneFrames;
}

// The credits for a scene or a fix once its free frames are taken off: nothing left to pay for is free
export function paidCredits(count: number, rate: number, freeLeft: number): number {
  const paid = Math.max(0, count - freeLeft);
  return paid === 0 ? 0 : creditsFor(paid, rate);
}
