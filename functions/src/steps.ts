// A daily job of several clean-ups: one that fails is logged and the rest still run (it is tried again tomorrow). If
// any failed, the run fails at the end, so the function-error alert still fires.

import { logger } from "firebase-functions";

export type Step = [what: string, run: () => Promise<void>];

export async function runSteps(steps: Step[]): Promise<void> {
  const failed: string[] = [];
  for (const [what, run] of steps) {
    try {
      await run();
    } catch (e) {
      failed.push(what);
      logger.warn("A clean-up step failed", { what, error: e instanceof Error ? e.name : "unknown" });
    }
  }
  if (failed.length) throw new Error(`Clean-up steps failed: ${failed.join(", ")}`);
}
