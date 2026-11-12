// The admin website's settings pages. Must not load sharp, googleapis or openai: see admin.ts.
import { HttpsError } from "firebase-functions/v2/https";
import type { Op } from "./admin";
import { saveConfig, updateTimeOf } from "./adminConfig";
import { marketConfigProblems, pricingProblems } from "./adminRules";
import type { CheckPricingResult, MarketConfigResult, PriceRow, PricingDoc, PricingResult, Seen } from "./adminTypes";
import { parseMarketConfig } from "./marketEdit";
import { creditsFor } from "./pricing";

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
    const shelves = (c.collections as { id: string; label: string; order: number }[]).map(({ id, label, order }) => ({ id, label, order }));
    const fields = { collections: shelves, termsVersion: c.termsVersion, maxWaiting: c.maxWaiting, maxPerDay: c.maxPerDay };
    return saveConfig(deps, "market", seen as Seen, fields, ctx);
  },
};

const getPricing: Op = {
  write: false,
  async run({ db }) {
    const snap = await db.doc("config/pricing").get();
    const result: PricingResult = { pricing: snap.exists ? (snap.data() as PricingDoc) : null, seen: updateTimeOf(snap) };
    return result;
  },
};

const checkPricing: Op = {
  write: false,
  async run({ db }, input) {
    const current = (await db.doc("config/pricing").get()).data() ?? null;
    const problems = pricingProblems(input.pricing, current);
    const prices: PriceRow[] = [];
    if (!problems.length) {
      const p = input.pricing as PricingDoc;
      for (const frames of [...p.frameStops].sort((a, b) => a - b)) prices.push({ frames, sheet: creditsFor(frames, p.creditsPerSheetFrame), ultra: creditsFor(frames, p.creditsPerFrame) });
    }
    const result: CheckPricingResult = { problems, prices };
    return result;
  },
};

const setPricing: Op = {
  write: true,
  async run(deps, input, ctx) {
    const seen = input.seen;
    if (seen !== null && typeof seen !== "string") throw new HttpsError("invalid-argument", "Reload the prices and try again.");
    // The prices alone first (their own mistakes), then, inside saveConfig after its staleness test, against the saved
    // document: a stale tab hears "changed somewhere else", not a pack-deletion complaint about packs it never saw.
    const own = pricingProblems(input.pricing, null)[0];
    if (own) throw new HttpsError("invalid-argument", own);
    const fields = pricingFields(input.pricing as PricingDoc);
    return saveConfig(deps, "pricing", seen as Seen, fields, ctx, (current) => {
      const problem = pricingProblems(input.pricing, current ?? null)[0];
      if (problem) throw new HttpsError("invalid-argument", problem);
    });
  },
};

// The eight documented fields, stops in order (the server reads them sorted, so the document says the same)
export function pricingFields(p: PricingDoc): Record<string, unknown> {
  return {
    creditsPerSheetFrame: p.creditsPerSheetFrame,
    creditsPerFrame: p.creditsPerFrame,
    creditsPerRedoFrame: p.creditsPerRedoFrame,
    freeFixFrames: p.freeFixFrames,
    frameStops: [...p.frameStops].sort((a, b) => a - b),
    defaultFrames: p.defaultFrames,
    packs: Object.fromEntries(Object.entries(p.packs).map(([id, k]) => [id, { credits: k.credits, offered: k.offered }])),
    waitMinutes: Object.fromEntries(Object.entries(p.waitMinutes).map(([k, v]) => [k, [v[0], v[1]]])),
  };
}

export const settingsOps: Record<string, Op> = { getMarketConfig, setMarketConfig, getPricing, checkPricing, setPricing };
