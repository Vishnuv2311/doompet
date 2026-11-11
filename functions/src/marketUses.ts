// The math behind the market's Hot, Trending and Popular sorts. Pure, so it needs no Firestore. Kept apart from
// market.ts, which loads the image libraries.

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
