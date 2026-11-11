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

// Uses this week (ages 0 to 6), the week before (7 to 13), and a score that halves every two days. Older days,
// future days and bad counts add nothing.
export function statsOf(total: number, days: Record<string, number>, today: string): UseStats {
  let week = 0;
  let lastWeek = 0;
  let hot = 0;
  for (const [key, n] of Object.entries(days)) {
    const age = ageOf(key, today);
    if (age === null || age < 0 || age >= KEEP_DAYS || !goodCount(n)) continue;
    if (age < 7) week += n;
    else lastWeek += n;
    hot += n * Math.pow(0.5, age / 2);
  }
  return { uses: goodCount(total) ? total : 0, week, lastWeek, hot: Math.round(hot * 1000) / 1000 };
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
        const stats = statsOf(doc.get("total"), days, today);
        const stale = staleDays(days, today);
        if (sameStats(doc.get("rolled"), stats) && stale.length === 0) continue;
        changed.push({ doc, stats, stale });
      }
      if (changed.length === 0) return;
      const listings = await db.getAll(...changed.map((c) => db.collection("listings").doc(c.doc.id)));
      const batch = db.batch();
      changed.forEach(({ doc, stats, stale }, i) => {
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
        batch.update(doc.ref, "rolled", stats, ...drops);
      });
      await batch.commit();
    },
    undefined,
    BATCH / 2,
  );
  logger.info("Rolled up market uses", { written, seen });
  return written;
}
