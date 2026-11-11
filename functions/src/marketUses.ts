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
// (from a script, say) can't lift a scene up Hot, Trending or Popular. The usual day is the mean of its other days.
export const SPIKE = 10;
export const DAY_FLOOR = 100;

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

// Each good day's count past its cap (see SPIKE), by day key. Future days and bad keys or counts are left out.
export function excessOf(days: Record<string, number>, today: string): Record<string, number> {
  const good = Object.entries(days).filter(([key, n]) => {
    const age = ageOf(key, today);
    return age !== null && age >= 0 && goodCount(n);
  });
  const sum = good.reduce((all, [, n]) => all + n, 0);
  const out: Record<string, number> = {};
  for (const [key, n] of good) {
    const usual = good.length > 1 ? (sum - n) / (good.length - 1) : 0;
    const over = n - Math.max(DAY_FLOOR, SPIKE * usual);
    if (over > 0) out[key] = over;
  }
  return out;
}

// Uses this week (ages 0 to 6), the week before (7 to 13), and a score that halves every two days, each day capped
// (excessOf). The total loses the kept days' excess and `trimmed`, the excess of days already dropped. Older days,
// future days and bad counts add nothing.
export function statsOf(total: number, days: Record<string, number>, today: string, trimmed = 0): UseStats {
  const excess = excessOf(days, today);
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
        const stats = statsOf(doc.get("total"), days, today, doc.get("trimmed"));
        const stale = staleDays(days, today);
        if (sameStats(doc.get("rolled"), stats) && stale.length === 0) continue;
        changed.push({ doc, stats, stale });
      }
      if (changed.length === 0) return;
      const listings = await db.getAll(...changed.map((c) => db.collection("listings").doc(c.doc.id)));
      const batch = db.batch();
      changed.forEach(({ doc, stats, stale }, i) => {
        // A dropped day's excess moves into trimmed, so the total stays capped after the day is gone
        const excess = excessOf((doc.get("days") ?? {}) as Record<string, number>, today);
        const dropped = stale.reduce((all, key) => all + (excess[key] ?? 0), 0);
        // Listing documents are kept as records, so a missing one was deleted and its counts go too
        if (!listings[i].exists) {
          batch.delete(doc.ref);
          return;
        }
        if (listings[i].get("status") === "live") {
          batch.update(listings[i].ref, { ...stats });
          written++;
        }
        const drops = stale.flatMap((key) => [new FieldPath("days", key), FieldValue.delete()]);
        const trim = dropped > 0 ? [new FieldPath("trimmed"), FieldValue.increment(dropped)] : [];
        batch.update(doc.ref, "rolled", stats, ...trim, ...drops);
      });
      await batch.commit();
    },
    undefined,
    BATCH / 2,
  );
  logger.info("Rolled up market uses", { written, seen });
  return written;
}
