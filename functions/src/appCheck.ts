// consumeAppCheckToken marks a token used before (alreadyConsumed) and still runs the handler: it doesn't refuse it.
// The functions that anyone may call signed out spend each token once, so each refuses a used one here, before any
// work. The app asks for a limited-use token for every such call, so a real phone never sends one twice.

import { HttpsError } from "firebase-functions/v2/https";

export function refuseUsedToken(app: { alreadyConsumed?: boolean } | undefined): void {
  if (app?.alreadyConsumed === true) throw new HttpsError("unauthenticated", "Try again");
}
