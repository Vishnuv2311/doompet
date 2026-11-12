// The admin website's one door: a callable that checks the `admin: true` claim, then runs a named operation with the
// Admin SDK. The browser has no Firestore or Storage access. Must not load sharp, googleapis or openai, directly or
// through an import (every function loads index.ts; see startup.test.ts).
import { Firestore, Timestamp } from "firebase-admin/firestore";
import type { getStorage } from "firebase-admin/storage";
import { HttpsError } from "firebase-functions/v2/https";
import { marketOps } from "./adminMarket";
import { settingsOps } from "./adminSettings";
import type { Seen } from "./adminTypes";

type Bucket = ReturnType<ReturnType<typeof getStorage>["bucket"]>;

export type AdminDeps = { db: Firestore; bucket: Bucket; now(): number };
export type Auth = { uid: string; token: Record<string, unknown> } | undefined;
export type Ctx = { by: string; note(extra: Record<string, unknown>): void };
export type Op = { write: boolean; run(deps: AdminDeps, input: Record<string, unknown>, ctx: Ctx): Promise<unknown> };

// The callable framework decodes the ID token without checking revocation, so the admin function checks it itself:
// the caller's own token, verified with revocation (`verify` is getAuth().verifyIdToken(token, true) in index.ts).
// A missing, malformed, bad or revoked token is no auth at all.
export async function verifiedAuth(header: string | undefined, verify: (token: string) => Promise<Record<string, unknown>>): Promise<Auth> {
  const match = /^Bearer (\S+)$/.exec(header ?? "");
  if (!match) return undefined;
  try {
    const token = await verify(match[1]);
    return typeof token.uid === "string" ? { uid: token.uid, token } : undefined;
  } catch {
    return undefined;
  }
}

export const isAdmin =(auth: Auth): boolean => auth?.token?.admin === true;

// Writes some top-level fields of config/{name}. `seen` is the update time the site read (null: no document then); if the
// document changed since, nothing is written. An existing document is updated (named fields replaced whole, others stay).
export async function saveConfig(deps: AdminDeps, name: string, seen: Seen, fields: Record<string, unknown>, ctx: Ctx): Promise<{ seen: Seen }> {
  const ref = deps.db.doc(`config/${name}`);
  await deps.db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (updateTimeOf(snap) !== seen) throw new HttpsError("aborted", "Changed somewhere else. Reload and try again.");
    const before: Record<string, unknown> = {};
    for (const k of Object.keys(fields)) before[k] = snap.get(k) ?? null;
    ctx.note({ before, after: fields });
    if (snap.exists) tx.update(ref, fields);
    else tx.set(ref, fields);
  });
  return { seen: updateTimeOf(await ref.get()) };
}

export const updateTimeOf = (snap: { exists: boolean; updateTime?: Timestamp }): Seen =>
  snap.exists && snap.updateTime ? `${snap.updateTime.seconds}.${String(snap.updateTime.nanoseconds).padStart(9, "0")}` : null;

// Later tasks add their operations here
export const OPS: Record<string, Op> = { ...marketOps, ...settingsOps };

export async function runAdmin(deps: AdminDeps, auth: Auth, data: unknown, ops: Record<string, Op> = OPS): Promise<unknown> {
  if (!auth || !isAdmin(auth)) throw new HttpsError("permission-denied", "This account isn't an admin.");
  const input = data && typeof data === "object" && !Array.isArray(data) ? (data as Record<string, unknown>) : {};
  const name = input.op;
  if (typeof name !== "string" || !Object.hasOwn(ops, name)) throw new HttpsError("invalid-argument", "That isn't something the admin can do.");
  const op = ops[name];
  const extra: Record<string, unknown> = {};
  const result = await op.run(deps, input, { by: auth.uid, note: (e) => Object.assign(extra, e) });
  if (op.write) {
    const target = input.id ?? input.jobId ?? null;
    await deps.db.collection("adminLog").add({ ...extra, at: Timestamp.fromMillis(deps.now()), by: auth.uid, op: name, target });
  }
  return result;
}
