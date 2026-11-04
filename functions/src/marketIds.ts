// Names the market's modules share. Kept apart from market.ts, which loads the image libraries, so that account.ts
// can reach the clean-up without loading them.

import { createHash } from "node:crypto";

export const BATCH = 500;
export const MAX_ID = 128;

// What a listing says about its maker instead of a uid
export function creatorId(uid: string): string {
  return createHash("sha256").update(`doompet-market:${uid}`).digest("hex").slice(0, 16);
}

export const uploadFile = (uid: string, id: string) => `submissions/${uid}/${id}.doompet`;
export const checkedFolder = (uid: string, id: string) => `submissions/${uid}/${id}/`;
