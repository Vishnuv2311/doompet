import { createHash } from "node:crypto";

// The tag the app puts on a purchase (BillingFlowParams.setObfuscatedAccountId) so it can only be redeemed
// by the account that bought it: SHA-256 of "doompet:" + uid, in hex (64 characters, Play's limit).
// Must match Shop.accountTag in the app.
export function accountTag(uid: string): string {
  return createHash("sha256").update(`doompet:${uid}`).digest("hex");
}
