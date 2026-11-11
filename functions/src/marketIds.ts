// Names the market's modules share. Kept apart from market.ts, which loads the image libraries, so that account.ts
// can reach the clean-up without loading them.

import { createHash } from "node:crypto";
import type { DocumentData } from "firebase-admin/firestore";

export const BATCH = 500;
// Every id the market takes from a caller or a document is a lowercase UUID (listings and submissions are made with
// randomUUID, jobs by the app), which also keeps ".", ".." and "__x__" out of document paths
export const isId = (v: unknown): v is string => typeof v === "string" && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(v);

// What a listing says about its maker instead of a uid
export function creatorId(uid: string): string {
  return createHash("sha256").update(`doompet-market:${uid}`).digest("hex").slice(0, 16);
}

export const uploadFile = (uid: string, id: string) => `submissions/${uid}/${id}.doompet`;
export const checkedFolder = (uid: string, id: string) => `submissions/${uid}/${id}/`;

// The one listing change the market module has work for. A roll-up writes counts to every live listing each hour, so
// the trigger checks this before it loads the module.
export const isRemoval = (before: DocumentData | undefined, after: DocumentData | undefined): boolean =>
  before?.status === "live" && after?.status === "removed";
