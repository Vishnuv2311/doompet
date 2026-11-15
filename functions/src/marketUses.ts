// The market's Hot, Trending and Popular sorts: the math (pure), counting a use and the hourly roll-up onto the
// listings. Kept apart from market.ts, which loads the image libraries. Nothing here stores or logs who used a
// scene, only counts per listing per UTC day.

import { FieldPath, FieldValue, Firestore, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { HttpsError } from "firebase-functions/v2/https";
import { BATCH, isId } from "./marketIds";
import { eachPage } from "./pages";

export const KEEP_DAYS = 14;

export type UseStats = { uses: number; week: number; lastWeek: number; hot: number };

// A day counts at most SPIKE times the listing's usual day, and never less than DAY_FLOOR, so a burst of made-up uses
// (from a script, say) can't lift a scene up Hot, Trending or Popular. The usual day is the median of the USUAL_DAYS
// days before it, each at its capped count and a day with no uses at 0, so neither later days, nor capped bursts,
// nor a new listing's first days can raise it. A finished day's excess is frozen in the usage document (`excess`),
// so it doesn't change as older days drop out.
export const SPIKE = 10;
export const DAY_FLOOR = 100;
export const USUAL_DAYS = 7;

const DAY_MS = 86_400_000;
const KEY = /^\d{4}-\d{2}-\d{2}$/;

// The UTC date of a time, as yyyy-mm-dd
export function dayKey(ms: number): string {
  return new Date(ms).toISOString().slice(0, 10);
}

// Whole days from a key's UTC midnight to today's, or null for a key that isn't a date
function ageOf(key: string, today: string): number | null {
  if (!KEY.test(key) || !KEY.test(today)) return null;
  const a = Date.parse(`${key}T00:00:00Z`);
  const b = Date.parse(`${today}T00:00:00Z`);
  if (!Number.isFinite(a) || !Number.isFinite(b)) return null;
  return Math.round((b - a) / DAY_MS);
}

const goodCount = (n: unknown): n is number => typeof n === "number" && Number.isFinite(n) && n >= 0;

function median(values: number[]): number {
  if (values.length === 0) return 0;
  const sorted = [...values].sort((a, b) => a - b);
  const mid = Math.floor(sorted.length / 2);
  return sorted.length % 2 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
}

// Each good day's count past its cap (see SPIKE), by day key, with 0 for a day under it. A day in `frozen` keeps the
// excess stored for it. Future days and bad keys or counts are left out.
export function excessOf(days: Record<string, number>, today: string, frozen: Record<string, number> = {}): Record<string, number> {
  const good = new Map<number, number>();
  const keyAt = new Map<number, string>();
  for (const [key, n] of Object.entries(days)) {
    const age = ageOf(key, today);
    if (age === null || age < 0 || !goodCount(n)) continue;
    good.set(age, n);
    keyAt.set(age, key);
  }
  const out: Record<string, number> = {};
  // Oldest first, so each day's usual level is built from the capped counts of the days before it
  const capped = new Map<number, number>();
  for (const age of [...good.keys()].sort((a, b) => b - a)) {
    const n = good.get(age)!;
    const key = keyAt.get(age)!;
    let over: number;
    if (goodCount(frozen[key])) {
      over = Math.min(frozen[key], n);
    } else {
      const before: number[] = [];
      for (let back = 1; back <= USUAL_DAYS; back++) before.push(capped.get(age + back) ?? 0);
      over = Math.max(0, n - Math.max(DAY_FLOOR, SPIKE * median(before)));
    }
    out[key] = over;
    capped.set(age, n - over);
  }
  return out;
}

// Uses this week (ages 0 to 6), the week before (7 to 13), and a score that halves every two days, each day capped
// (excessOf). The total loses the kept days' excess and `trimmed`, the excess of days already dropped. Older days,
// future days and bad counts add nothing.
export function statsOf(
  total: number,
  days: Record<string, number>,
  today: string,
  trimmed = 0,
  frozen: Record<string, number> = {},
): UseStats {
  const excess = excessOf(days, today, frozen);
  let week = 0;
  let lastWeek = 0;
  let hot = 0;
  let over = goodCount(trimmed) ? trimmed : 0;
  for (const [key, raw] of Object.entries(days)) {
    const age = ageOf(key, today);
    if (age === null || age < 0 || age >= KEEP_DAYS || !goodCount(raw)) continue;
    const n = raw - (excess[key] ?? 0);
    over += excess[key] ?? 0;
    if (age < 7) week += n;
    else lastWeek += n;
    hot += n * Math.pow(0.5, age / 2);
  }
  const uses = goodCount(total) ? Math.max(0, total - over) : 0;
  return { uses, week, lastWeek, hot: Math.round(hot * 1000) / 1000 };
}

// The day keys to drop: junk keys and days 14 or more old. Future days are kept.
export function staleDays(days: Record<string, number>, today: string): string[] {
  return Object.keys(days).filter((key) => {
    const age = ageOf(key, today);
    return age === null || age >= KEEP_DAYS;
  });
}

// Whether a stored copy already says this, so a roll-up skips a needless write
export function sameStats(a: UseStats | undefined, b: UseStats): boolean {
  return !!a && a.uses === b.uses && a.week === b.week && a.lastWeek === b.lastWeek && Math.abs(a.hot - b.hot) < 0.001;
}

type Deps = { db: Firestore; now(): number };

// Counts one use of a live listing, for today and in total. Works signed out; no uid, install or token is kept.
export async function countUse(deps: Deps, raw: unknown): Promise<{ counted: true }> {
  const { listingId } = (typeof raw === "object" && raw !== null ? raw : {}) as { listingId?: unknown };
  if (!isId(listingId)) throw new HttpsError("invalid-argument", "Bad listing");
  const { db } = deps;
  const listing = await db.collection("listings").doc(listingId).get();
  if (!listing.exists || listing.get("status") !== "live") throw new HttpsError("not-found", "That scene isn't in the market");
  const now = deps.now();
  await db.collection("listingUses").doc(listingId).set(
    { total: FieldValue.increment(1), days: { [dayKey(now)]: FieldValue.increment(1) }, lastAt: Timestamp.fromMillis(now) },
    { merge: true },
  );
  return { counted: true };
}

// Copies each listing's use stats onto the listing (the market sorts on them) and drops days past KEEP_DAYS. A
// listing whose numbers haven't changed isn't written; counts whose listing document is missing are deleted. Returns
// how many listings were written.
export async function rollUp(deps: Deps): Promise<number> {
  const { db } = deps;
  const today = dayKey(deps.now());
  let written = 0;
  let seen = 0;
  // Half a page of documents, so a batch of a listing and a usage write each stays under BATCH writes
  await eachPage(
    db.collection("listingUses"),
    async (docs) => {
      const changed = [];
      for (const doc of docs) {
        seen++;
        const days = (doc.get("days") ?? {}) as Record<string, number>;
        const frozen = (doc.get("excess") ?? {}) as Record<string, number>;
        const stale = staleDays(days, today);
        // Finished days (before today) whose excess isn't stored yet: stored now, and never worked out again
        const excess = excessOf(days, today, frozen);
        // A dropped day's excess moves into trimmed, so the total stays capped after the day is gone. The stats of
        // this run count it too: the day is already too old for statsOf, and trimmed doesn't hold it until the write.
        const dropped = stale.reduce((all, key) => all + (excess[key] ?? 0), 0);
        const trimmed = doc.get("trimmed");
        const stats = statsOf(doc.get("total"), days, today, (goodCount(trimmed) ? trimmed : 0) + dropped, frozen);
        const freeze = Object.keys(excess).filter((key) => key !== today && !(key in frozen) && !stale.includes(key));
        if (sameStats(doc.get("rolled"), stats) && stale.length === 0 && freeze.length === 0) continue;
        changed.push({ doc, stats, stale, excess, freeze, dropped });
      }
      if (changed.length === 0) return;
      const listings = await db.getAll(...changed.map((c) => db.collection("listings").doc(c.doc.id)));
      const batch = db.batch();
      changed.forEach(({ doc, stats, stale, excess, freeze, dropped }, i) => {
        // Listing documents are kept as records, so a missing one was deleted and its counts go too
        if (!listings[i].exists) {
          batch.delete(doc.ref);
          return;
        }
        if (listings[i].get("status") === "live") {
          batch.update(listings[i].ref, { ...stats });
          written++;
        }
        const drops = stale.flatMap((key) => [new FieldPath("days", key), FieldValue.delete(), new FieldPath("excess", key), FieldValue.delete()]);
        const freezes = freeze.flatMap((key) => [new FieldPath("excess", key), excess[key]]);
        const trim = dropped > 0 ? [new FieldPath("trimmed"), FieldValue.increment(dropped)] : [];
        batch.update(doc.ref, "rolled", stats, ...trim, ...freezes, ...drops);
      });
      await batch.commit();
    },
    undefined,
    BATCH / 2,
  );
  logger.info("Rolled up market uses", { written, seen });
  return written;
}
