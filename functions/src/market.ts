// The market: scenes people share with each other. This file holds the server's side of it. Creators appear as a
// handle and a `creator` id, never a uid; listings never contain a uid. Everything from the network is untrusted.

import { createHash } from "node:crypto";
import { FieldValue } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { refuseDeleted } from "./account";
import type { Deps } from "./sceneJobs";

export interface MarketDeps extends Pick<Deps, "db" | "bucket" | "now" | "flagged"> {
  enqueueCheck(data: { submissionId: string }): Promise<void>;
  notifyMarket(uid: string, submissionId: string, status: "live" | "refused" | "removed"): Promise<void>;
}

// The admin portal edits config/market
export interface MarketConfig {
  collections: { id: string; label: string; order: number }[];
  termsVersion: number;
  maxWaiting: number;
  maxPerDay: number;
}

const DEFAULTS = { termsVersion: 0, maxWaiting: 3, maxPerDay: 10 };
const BATCH = 500;

const whole = (v: unknown): v is number => typeof v === "number" && Number.isInteger(v) && v >= 0;
const text = (v: unknown): v is string => typeof v === "string" && v.trim().length > 0;

// A bad field takes its default; a bad collection is dropped.
export function parseMarketConfig(raw: unknown): MarketConfig {
  const c = (typeof raw === "object" && raw !== null ? raw : {}) as Record<string, unknown>;
  const collections: MarketConfig["collections"] = [];
  if (Array.isArray(c.collections)) {
    for (const item of c.collections) {
      const o = (typeof item === "object" && item !== null ? item : {}) as Record<string, unknown>;
      if (text(o.id) && text(o.label) && typeof o.order === "number" && Number.isFinite(o.order)) {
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

export const HANDLE = /^[a-z0-9_.]{3,20}$/;

// What a listing says about its maker instead of a uid
export function creatorId(uid: string): string {
  return createHash("sha256").update(`doompet-market:${uid}`).digest("hex").slice(0, 16);
}

// Claims a handle (case doesn't matter, it is stored lowercase) and accepts the current terms. A creator who changes
// handle frees the old one, and their live listings show the new one.
export async function joinMarket(deps: MarketDeps, uid: string, raw: unknown): Promise<{ handle: string }> {
  const data = (typeof raw === "object" && raw !== null ? raw : {}) as Record<string, unknown>;
  if (typeof data.handle !== "string") throw new HttpsError("invalid-argument", "Pick a handle");
  const handle = data.handle.trim().toLowerCase();
  if (!HANDLE.test(handle)) throw new HttpsError("invalid-argument", "Use 3 to 20 letters, numbers, dots or underscores");
  const accepted = data.termsVersion;
  if (!whole(accepted)) throw new HttpsError("invalid-argument", "Accept the terms");
  if (await deps.flagged({ text: handle })) throw new HttpsError("invalid-argument", "Pick another handle");

  const { db } = deps;
  const userRef = db.collection("users").doc(uid);
  const claim = db.collection("handles").doc(handle);
  await db.runTransaction(async (tx) => {
    await refuseDeleted(tx, db, uid);
    const config = parseMarketConfig((await tx.get(db.collection("config").doc("market"))).data());
    if (accepted < config.termsVersion) throw new HttpsError("failed-precondition", "The terms have changed");
    const taken = await tx.get(claim);
    if (taken.exists && taken.get("uid") !== uid) throw new HttpsError("already-exists", "That handle is taken");
    const old = (await tx.get(userRef)).get("handle");
    if (typeof old === "string" && old !== handle) tx.delete(db.collection("handles").doc(old));
    tx.set(claim, { uid, at: FieldValue.serverTimestamp() });
    tx.set(userRef, { handle, marketTerms: config.termsVersion }, { merge: true });
  });

  const live = await db.collection("listings").where("creator", "==", creatorId(uid)).where("status", "==", "live").get();
  for (let i = 0; i < live.docs.length; i += BATCH) {
    const batch = db.batch();
    for (const doc of live.docs.slice(i, i + BATCH)) batch.update(doc.ref, { handle });
    await batch.commit();
  }
  return { handle };
}
