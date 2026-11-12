// The admin website's one door: a callable that checks the `admin: true` claim, then runs a named operation with the
// Admin SDK. The browser has no Firestore or Storage access. Must not load sharp, googleapis or openai, directly or
// through an import (every function loads index.ts; see startup.test.ts).
import { Firestore, Timestamp } from "firebase-admin/firestore";
import type { getStorage } from "firebase-admin/storage";
import { HttpsError } from "firebase-functions/v2/https";

type Bucket = ReturnType<ReturnType<typeof getStorage>["bucket"]>;

export type AdminDeps = { db: Firestore; bucket: Bucket; now(): number };
export type Auth = { uid: string; token: Record<string, unknown> } | undefined;
export type Ctx = { by: string; note(extra: Record<string, unknown>): void };
export type Op = { write: boolean; run(deps: AdminDeps, input: Record<string, unknown>, ctx: Ctx): Promise<unknown> };

export const isAdmin = (auth: Auth): boolean => auth?.token?.admin === true;

// Filled by later tasks
export const OPS: Record<string, Op> = {};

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
