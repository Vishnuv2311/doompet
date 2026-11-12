// Saving a config document for the admin website. Must not load sharp, googleapis or openai: see admin.ts.
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import type { AdminDeps, Ctx } from "./admin";
import type { Seen } from "./adminTypes";

const CHANGED = "Changed somewhere else. Reload and try again.";

export const seenOf = (t: Timestamp): string => `${t.seconds}.${String(t.nanoseconds).padStart(9, "0")}`;

export const updateTimeOf = (snap: { exists: boolean; updateTime?: Timestamp }): Seen => (snap.exists && snap.updateTime ? seenOf(snap.updateTime) : null);

function timeOf(seen: string): Timestamp | null {
  const m = /^(\d{1,12})\.(\d{9})$/.exec(seen);
  return m ? new Timestamp(Number(m[1]), Number(m[2])) : null;
}

// Writes some top-level fields of config/{name}. `seen` is the update time the site read (null: no document then). The
// write itself carries that as its precondition, so a change made in between can't be overwritten, and the time it
// returns is this write's own. An existing document is updated (named fields replaced whole, others stay).
export async function saveConfig(deps: AdminDeps, name: string, seen: Seen, fields: Record<string, unknown>, ctx: Ctx, check?: (current: Record<string, unknown> | undefined) => void): Promise<{ seen: Seen }> {
  const ref = deps.db.doc(`config/${name}`);
  const snap = await ref.get();
  const stamp = seen === null ? null : timeOf(seen);
  if (seen !== null && !stamp) throw new HttpsError("aborted", CHANGED);
  if (updateTimeOf(snap) !== seen) throw new HttpsError("aborted", CHANGED);
  check?.(snap.data()); // after the staleness test, on the very snapshot the write's precondition matches
  const before: Record<string, unknown> = {};
  for (const k of Object.keys(fields)) before[k] = snap.get(k) ?? null;
  // A field given as undefined is removed (on a new document there is nothing to remove)
  const kept = Object.fromEntries(Object.entries(fields).filter(([, v]) => v !== undefined));
  const write: Record<string, unknown> = Object.fromEntries(Object.entries(fields).map(([k, v]) => [k, v === undefined ? FieldValue.delete() : v]));
  const after = Object.fromEntries(Object.entries(fields).map(([k, v]) => [k, v === undefined ? null : v]));
  try {
    const result = stamp ? await ref.update(write, { lastUpdateTime: stamp }) : await ref.create(kept);
    ctx.note({ before, after });
    return { seen: seenOf(result.writeTime) };
  } catch (e) {
    const code = (e as { code?: unknown }).code;
    if (code === 9 || code === 6 || code === 5 || code === "failed-precondition" || code === "already-exists" || code === "not-found") throw new HttpsError("aborted", CHANGED);
    throw e;
  }
}
