// The admin website's settings pages. Must not load sharp, googleapis or openai: see admin.ts.
import { HttpsError } from "firebase-functions/v2/https";
import type { Op } from "./admin";
import { saveConfig, updateTimeOf } from "./adminConfig";
import { appConfigProblems, detectorIssues, detectorProblems, marketConfigProblems, pricingProblems } from "./adminRules";
import { APP_MAX_VERSION, APP_REPO_PREFIX, DETECTOR_APPS } from "./adminTypes";
import type { AppConfigDoc, AppConfigResult, CheckDetectorsResult, CheckPricingResult, DetectorsResult, MarketConfigResult, PriceRow, PricingDoc, PricingResult, Seen } from "./adminTypes";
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
    // As stored: the site reads every field as possibly missing (PricingResult)
    const result: PricingResult = { pricing: snap.exists ? (snap.data() ?? {}) : null, seen: updateTimeOf(snap) };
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

// The nine documented fields, stops in order (the server reads them sorted, so the document says the same)
export function pricingFields(p: PricingDoc): Record<string, unknown> {
  return {
    creditsPerSheetFrame: p.creditsPerSheetFrame,
    creditsPerFrame: p.creditsPerFrame,
    creditsPerRedoFrame: p.creditsPerRedoFrame,
    freeFixFrames: p.freeFixFrames,
    freeSceneFrames: p.freeSceneFrames,
    frameStops: [...p.frameStops].sort((a, b) => a - b),
    defaultFrames: p.defaultFrames,
    packs: Object.fromEntries(Object.entries(p.packs).map(([id, k]) => [id, { credits: k.credits, offered: k.offered }])),
    waitMinutes: Object.fromEntries(Object.entries(p.waitMinutes).map(([k, v]) => [k, [v[0], v[1]]])),
  };
}

// Read exactly as the app does (AppConfig.kt `asVersion`): a whole number from 0 to Play's ceiling, anything else is 0 (no floor)
const wholeNumber = (v: unknown): number => (Number.isInteger(v) && (v as number) >= 0 && (v as number) <= APP_MAX_VERSION ? (v as number) : 0);
// The address the app uses (AppConfig.kt `isGithubAddress`)
const appAcceptsRepo = (v: unknown): v is string => typeof v === "string" && v.startsWith(APP_REPO_PREFIX) && v.length > APP_REPO_PREFIX.length;

const getAppConfig: Op = {
  write: false,
  async run({ db }) {
    const snap = await db.doc("config/app").get();
    const d = snap.data() ?? {};
    const config: AppConfigDoc = { minVersion: wholeNumber(d.minVersion), nudgeVersion: wholeNumber(d.nudgeVersion) };
    if (appAcceptsRepo(d.repoUrl)) config.repoUrl = d.repoUrl; // as stored, so a save can't take away an address phones use
    const result: AppConfigResult = { config, seen: updateTimeOf(snap) };
    return result;
  },
};

const setAppConfig: Op = {
  write: true,
  async run(deps, input, ctx) {
    const seen = input.seen;
    if (seen !== null && typeof seen !== "string") throw new HttpsError("invalid-argument", "Reload the settings and try again.");
    // The address is judged again below against the saved one; here only its type and the numbers
    const sent = (input.config as { repoUrl?: unknown } | null)?.repoUrl;
    const problem = appConfigProblems(input.config, sent)[0];
    if (problem) throw new HttpsError("invalid-argument", problem);
    const c = input.config as AppConfigDoc;
    // repoUrl undefined (the box was cleared): the field is removed, so the app uses its built-in address
    const fields = { minVersion: c.minVersion, nudgeVersion: c.nudgeVersion, repoUrl: c.repoUrl };
    return saveConfig(deps, "app", seen as Seen, fields, ctx, (current) => {
      // An address the site's rule refuses is let through only if it is the one already saved
      const bad = appConfigProblems(input.config, current?.repoUrl)[0];
      if (bad) throw new HttpsError("invalid-argument", bad);
      // Raising the floor locks out older apps: the number has to be typed. Compared with the saved value, after the stale test.
      if (c.minVersion > wholeNumber(current?.minVersion) && input.confirmMin !== c.minVersion) {
        throw new HttpsError("failed-precondition", "Type the version number to lock out older apps.");
      }
    });
  },
};

const getDetectors: Op = {
  write: false,
  async run({ db }) {
    const snap = await db.doc("config/detectors").get();
    const result: DetectorsResult = { detectors: snap.data() ?? {}, seen: updateTimeOf(snap) };
    return result;
  },
};

const checkDetectors: Op = {
  write: false,
  async run(_deps, input) {
    const result: CheckDetectorsResult = { problems: detectorIssues(input.detectors) };
    return result;
  },
};

const setDetectors: Op = {
  write: true,
  async run(deps, input, ctx) {
    const seen = input.seen;
    if (seen !== null && typeof seen !== "string") throw new HttpsError("invalid-argument", "Reload the detectors and try again.");
    const problem = detectorProblems(input.detectors)[0];
    if (problem) throw new HttpsError("invalid-argument", problem);
    const d = input.detectors as Record<string, Record<string, string[]>>;
    // Each app in the input replaces that app's field whole; an app left out is removed, so the app uses its built-in values.
    // Other top-level fields stay.
    const fields: Record<string, unknown> = {};
    for (const [app, spec] of Object.entries(DETECTOR_APPS)) {
      const box = d[app];
      fields[app] = box === undefined ? undefined : Object.fromEntries([...spec.ids, ...spec.labels, ...spec.templates].filter((k) => box[k] !== undefined).map((k) => [k, [...box[k]]]));
    }
    return saveConfig(deps, "detectors", seen as Seen, fields, ctx);
  },
};

export const settingsOps: Record<string, Op> = { getMarketConfig, setMarketConfig, getPricing, checkPricing, setPricing, getAppConfig, setAppConfig, getDetectors, checkDetectors, setDetectors };
