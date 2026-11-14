// What redeemPurchase makes of Google Play's answers. Pure, so it is tested without Play; nothing here loads googleapis.

import { logger } from "firebase-functions";
import { HttpsError } from "firebase-functions/v2/https";

// The fields of Play's purchases.products.get answer that the grant depends on
export interface PlayProduct {
  purchaseState?: number | null;
  obfuscatedExternalAccountId?: string | null;
  productId?: string | null;
}

// Refuses a purchase that isn't complete, isn't this account's, or names another pack. Play answers for the product
// in the request path and often leaves productId out ("may not be present"), so a missing one is taken; refusing it
// would refuse every real purchase.
export function checkPurchase(data: PlayProduct, productId: string, tag: string): void {
  // 0 = purchased
  if (data.purchaseState !== 0) throw new HttpsError("failed-precondition", "The purchase isn't complete");
  if (data.obfuscatedExternalAccountId !== tag) throw new HttpsError("permission-denied", "Not your purchase");
  if (data.productId && data.productId !== productId) throw new HttpsError("permission-denied", "Not that purchase");
}

// A failed call to Play, as a fixed error. Play's error carries the request URL, which holds the purchase token, so
// only the HTTP status and Google's reason are logged. A 4xx (a bad, expired or another app's token) won't change on
// a retry; anything else may. The app treats every failure alike: it tries again at its next start.
export function playFailure(e: unknown): HttpsError {
  const err = e as { status?: unknown; response?: { status?: unknown; data?: { error?: { errors?: { reason?: unknown }[] } } } } | null;
  const raw = err?.status ?? err?.response?.status;
  const status = typeof raw === "number" ? raw : undefined;
  const reason = err?.response?.data?.error?.errors?.[0]?.reason;
  logger.warn("Play couldn't check a purchase", {
    status: status ?? null,
    reason: typeof reason === "string" && /^[A-Za-z]{1,64}$/.test(reason) ? reason : null,
    error: e instanceof Error ? e.name : "unknown",
  });
  if (status !== undefined && status >= 400 && status < 500) return new HttpsError("failed-precondition", "Play doesn't know this purchase");
  return new HttpsError("unavailable", "Couldn't reach Play");
}

// The app's call when the shop opens ({ warm: true }), so the purchase that may follow finds the server ready
export function isWarmUp(data: unknown): boolean {
  return (data as { warm?: unknown } | null | undefined)?.warm === true;
}

// make's result, made on the first call and shared after; a failure is forgotten, so the next call tries again
export function keepOnce<T>(make: () => Promise<T>): () => Promise<T> {
  let kept: Promise<T> | undefined;
  return () =>
    (kept ??= make().catch((e) => {
      kept = undefined;
      throw e;
    }));
}
