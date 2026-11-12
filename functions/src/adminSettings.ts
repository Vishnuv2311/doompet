// The admin website's settings pages. Must not load sharp, googleapis or openai: see admin.ts.
import { HttpsError } from "firebase-functions/v2/https";
import { saveConfig, updateTimeOf } from "./admin";
import type { Op } from "./admin";
import { marketConfigProblems } from "./adminRules";
import type { MarketConfigResult, Seen } from "./adminTypes";
import { parseMarketConfig } from "./marketEdit";

const getMarketConfig: Op = {
  write: false,
  async run({ db }) {
    const snap = await db.doc("config/market").get();
    const result: MarketConfigResult = { config: parseMarketConfig(snap.data()), seen: updateTimeOf(snap) };
    return result;
  },
};

const setMarketConfig: Op = {
  write: true,
  async run(deps, input, ctx) {
    const seen = input.seen;
    if (seen !== null && typeof seen !== "string") throw new HttpsError("invalid-argument", "Reload the settings and try again.");
    const problem = marketConfigProblems(input.config)[0];
    if (problem) throw new HttpsError("invalid-argument", problem);
    const c = input.config as Record<string, unknown>;
    const fields = { collections: c.collections, termsVersion: c.termsVersion, maxWaiting: c.maxWaiting, maxPerDay: c.maxPerDay };
    return saveConfig(deps, "market", seen as Seen, fields, ctx);
  },
};

export const settingsOps: Record<string, Op> = { getMarketConfig, setMarketConfig };
