// The market's publish checks and config reader. This file loads no sharp (market.ts does, through marketPack.ts), so the
// admin function can use it. It imports nothing from market.ts or marketPack.ts.
import type { MarketConfig } from "./adminTypes";

export type { MarketConfig };

export const MAX_NAME = 40;
export const MAX_IDEA = 500;
export const MAX_SETS = 20;

const DEFAULTS = { termsVersion: 0, maxWaiting: 3, maxPerDay: 10 };

export const whole = (v: unknown): v is number => typeof v === "number" && Number.isInteger(v) && v >= 0;
const text = (v: unknown): v is string => typeof v === "string" && v.trim().length > 0;

// A bad field takes its default; a bad collection is dropped. A collection's order is a whole number, as the app reads it.
export function parseMarketConfig(raw: unknown): MarketConfig {
  const c = (typeof raw === "object" && raw !== null ? raw : {}) as Record<string, unknown>;
  const collections: MarketConfig["collections"] = [];
  if (Array.isArray(c.collections)) {
    for (const item of c.collections) {
      const o = (typeof item === "object" && item !== null ? item : {}) as Record<string, unknown>;
      if (text(o.id) && text(o.label) && typeof o.order === "number" && Number.isInteger(o.order)) {
        collections.push({ id: o.id, label: o.label, order: o.order });
      }
    }
  }
  return {
    collections,
    termsVersion: whole(c.termsVersion) ? c.termsVersion : DEFAULTS.termsVersion,
    maxWaiting: whole(c.maxWaiting) && c.maxWaiting > 0 ? c.maxWaiting : DEFAULTS.maxWaiting,
    maxPerDay: whole(c.maxPerDay) && c.maxPerDay > 0 ? c.maxPerDay : DEFAULTS.maxPerDay,
  };
}

// What a reviewer's edits must satisfy before anything is published
export type Problem = "name" | "idea" | "rank" | "sets";
export function editProblem(sub: { name: unknown; idea: unknown; rank: unknown; sets: unknown }, collections: Set<string>): Problem | null {
  const { name, idea, rank, sets } = sub;
  if (typeof name !== "string" || name !== name.trim() || name.length < 1 || name.length > MAX_NAME) return "name";
  if (idea !== undefined && (typeof idea !== "string" || idea.length > MAX_IDEA)) return "idea";
  if (rank !== undefined && (typeof rank !== "number" || !Number.isInteger(rank))) return "rank";
  if (sets !== undefined && (!Array.isArray(sets) || sets.length > MAX_SETS || sets.some((x) => typeof x !== "string" || !collections.has(x)))) return "sets";
  return null;
}
