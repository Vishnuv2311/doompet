// What the admin website's review operations check and show. Pure: no Firestore reads, no sharp, no googleapis.
import type { DocumentData } from "firebase-admin/firestore";
import { DETECTOR_APPS, MAX_VERSION, REPO_URL } from "./adminTypes";
import type { DetectorIssue, FrameFlag, ListingView, MarketReportView, MessageView, SceneReportView, Screening, SubmissionView, ThreadView } from "./adminTypes";
import { MIN_FRAMES } from "./pricing";
import { MAX_FRAMES } from "./sceneCheck";
import { isId } from "./marketIds";
import { editProblem, whole } from "./marketEdit";

export const REFUSAL_REASONS: readonly string[] = ["copied", "real_person_no_consent", "sexual", "violent", "hate", "broken", "other"];
export const MAX_NOTE = 300;

const obj = (v: unknown): Record<string, unknown> => (typeof v === "object" && v !== null && !Array.isArray(v) ? (v as Record<string, unknown>) : {});
const str = (v: unknown): string | null => (typeof v === "string" ? v : null);
const num = (v: unknown): number | null => (typeof v === "number" && Number.isFinite(v) ? v : null);
const mark = (v: unknown): boolean | "violence" => (v === "violence" ? "violence" : v === true);

// market.ts checkSubmission writes `{ frame: <file name>, flag: true | "violence" }` for each flagged frame
function frameFlag(raw: unknown): FrameFlag | null {
  const f = obj(raw);
  if (typeof f.frame !== "string" || !f.frame) return null;
  if (f.flag === true) return { frame: f.frame, flag: "flagged" };
  if (f.flag === "violence") return { frame: f.frame, flag: "violence" };
  return null;
}

function readScreening(raw: unknown): Screening | null {
  if (typeof raw !== "object" || raw === null) return null;
  const s = obj(raw);
  const copied = obj(s.copied);
  const frames = Array.isArray(s.frames) ? s.frames.map(frameFlag).filter((f): f is FrameFlag => f !== null) : [];
  return {
    name: mark(s.name),
    idea: mark(s.idea),
    frames,
    copiedFrames: num(copied.frames) ?? 0,
    copiedListings: Array.isArray(copied.listings) ? copied.listings.filter((x): x is string => typeof x === "string") : [],
  };
}

// docs/market-review.md "The queue"
export function flagged(screening: unknown): boolean {
  const s = readScreening(screening);
  return !!s && (s.name !== false || s.idea !== false || s.frames.length > 0 || s.copiedFrames > 0);
}

const millis = (v: unknown): number => (v && typeof (v as { toMillis?: unknown }).toMillis === "function" ? (v as { toMillis(): number }).toMillis() : 0);

// Copies named fields only, so a new field on the document never reaches the site by accident
export function submissionView(id: string, doc: DocumentData): SubmissionView {
  return {
    id,
    status: str(doc.status) ?? "",
    name: str(doc.name) ?? "",
    idea: str(doc.idea) ?? "",
    style: str(doc.style) ?? "",
    madeWith: str(doc.madeWith) ?? "",
    handle: str(doc.handle),
    at: millis(doc.at),
    frames: num(doc.frames),
    bytes: num(doc.bytes),
    localName: str(doc.localName),
    replaces: str(doc.replaces),
    listingId: str(doc.listingId),
    revision: num(doc.revision),
    firstStill: typeof doc.files === "string" && doc.files.endsWith("/") ? `${doc.files}s0.webp` : null,
    reason: str(doc.reason),
    note: str(doc.note),
    publishProblem: str(doc.publishProblem),
    sets: Array.isArray(doc.sets) ? doc.sets.filter((x): x is string => typeof x === "string") : [],
    rank: num(doc.rank) ?? 0,
    screening: readScreening(doc.screening),
    flagged: flagged(doc.screening),
  };
}

const SENTENCES = {
  name: "The name is 1 to 40 characters with no space at the ends",
  idea: "The idea is at most 500 characters",
  rank: "The rank is a whole number",
  sets: "One of the shelves doesn't exist any more",
} as const;

// The checks a reviewer's edits must pass before the publish trigger sees them. `d` holds the fields the site sent,
// `stored` the submission as it is, `collections` the ids in config/market.collections.
export function editsProblem(d: Record<string, unknown>, stored: DocumentData, collections: Set<string>): string | null {
  const pick = (k: string) => (d[k] !== undefined ? d[k] : stored[k]);
  const p = editProblem({ name: pick("name"), idea: pick("idea"), rank: pick("rank"), sets: pick("sets") }, collections);
  return p ? SENTENCES[p] : null;
}

const arr = (v: unknown): string[] => (Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : []);
const count = (v: unknown): number => num(v) ?? 0;
const tally = (v: unknown): Record<string, number> => {
  const out: Record<string, number> = {};
  for (const [k, n] of Object.entries(obj(v))) if (typeof n === "number" && Number.isFinite(n)) out[k] = n;
  return out;
};
const orNull = (v: unknown): number | null => (v && typeof (v as { toMillis?: unknown }).toMillis === "function" ? (v as { toMillis(): number }).toMillis() : null);

// Copies named fields only (never `creator`), like submissionView
export function listingView(id: string, doc: DocumentData): ListingView {
  return {
    id,
    status: str(doc.status) ?? "",
    name: str(doc.name) ?? "",
    idea: str(doc.idea) ?? "",
    style: str(doc.style) ?? "",
    handle: str(doc.handle) ?? "",
    frames: count(doc.frames),
    bytes: count(doc.bytes),
    revision: count(doc.revision),
    sets: arr(doc.sets),
    rank: count(doc.rank),
    uses: count(doc.uses),
    week: count(doc.week),
    lastWeek: count(doc.lastWeek),
    hot: count(doc.hot),
    publishedAt: orNull(doc.publishedAt),
    goneAt: orNull(doc.goneAt),
    pack: str(doc.pack),
    stills: arr(doc.stills),
  };
}

export function reportView(listingId: string, doc: DocumentData, listing: DocumentData | undefined): MarketReportView {
  return {
    listingId,
    name: listing ? str(listing.name) : null,
    status: listing ? str(listing.status) : null,
    count: count(doc.count),
    reasons: tally(doc.reasons),
    anonCount: count(doc.anonCount),
    anonReasons: tally(doc.anonReasons),
    lastAt: orNull(doc.lastAt),
  };
}

// Stricter than parseMarketConfig on purpose: the reader repairs, the site refuses.
export function marketConfigProblems(raw: unknown): string[] {
  const c = obj(raw);
  const out: string[] = [];
  if (!whole(c.termsVersion)) out.push("The rules version is a whole number, 0 or more");
  if (!whole(c.maxWaiting) || c.maxWaiting < 1) out.push("Most waiting is a whole number, 1 or more");
  if (!whole(c.maxPerDay) || c.maxPerDay < 1) out.push("Most per day is a whole number, 1 or more");
  if (!Array.isArray(c.collections) || c.collections.length > 50) {
    out.push("There can be at most 50 shelves");
    return out;
  }
  const seen = new Set<string>();
  for (const item of c.collections) {
    const o = obj(item);
    const { id, label } = o;
    if (typeof id !== "string" || !/^[a-z0-9-]{1,30}$/.test(id) || id === "all" || id === "rest") out.push("A shelf id is 1 to 30 lowercase letters, digits or dashes, and not all or rest");
    else if (seen.has(id)) out.push(`Two shelves share the id ${id}`);
    else seen.add(id);
    if (typeof label !== "string" || label.length < 1 || label.length > 30 || label !== label.trim()) out.push("A shelf name is 1 to 30 characters with no space at the ends");
    if (typeof o.order !== "number" || !Number.isInteger(o.order)) out.push("A shelf order is a whole number");
  }
  return out;
}

export function decisionProblem(d: Record<string, unknown>, stored: DocumentData, collections: Set<string>): string | null {
  if (d.status !== "approved" && d.status !== "refused") return "Decide with approved or refused";
  if (d.note !== undefined && (typeof d.note !== "string" || d.note.length > MAX_NOTE)) return `The note is at most ${MAX_NOTE} characters`;
  if (d.status === "refused") {
    return typeof d.reason === "string" && REFUSAL_REASONS.includes(d.reason) ? null : "Pick a reason for the refusal";
  }
  if (d.reason !== undefined) return "An approval carries no reason";
  return editsProblem(d, stored, collections);
}

// The Storage files a reviewer may open (docs/market-review.md): a checked copy, a live listing's files and an Our AI
// result. Never a creator's raw upload, sceneData or uploads. Every part is a fixed shape, so no "..", "?" or "/" gets in.
const UID = "[A-Za-z0-9]{1,128}";
const FILE_SHAPES: RegExp[] = [
  new RegExp(`^submissions/${UID}/[^/]+/[A-Za-z0-9_-]{1,64}/(?:clean\\.doompet|s(?:[0-9]|[1-5][0-9]|6[0-3])\\.webp)$`),
  /^market\/[A-Za-z0-9-]{1,64}\/r[0-9]{1,9}(?:\.doompet|\/s(?:[0-9]|[1-5][0-9]|6[0-3])\.webp)$/,
  new RegExp(`^results/${UID}/[^/]+/r[0-9]{1,9}\\.doompet$`),
];
export function allowedFile(path: unknown): path is string {
  if (typeof path !== "string" || path.length > 400) return false;
  if (!FILE_SHAPES.some((r) => r.test(path))) return false;
  // the id segment (submission or job) is a UUID
  const parts = path.split("/");
  return parts[0] === "market" || isId(parts[2]);
}

// Copies named fields only: never secretHash, pushToken, dayKey or dayCount. canPush says only whether a reply can ring the phone.
export function threadView(id: string, doc: DocumentData): ThreadView {
  return {
    id,
    kind: str(doc.kind) ?? "other",
    status: str(doc.status) ?? "new",
    lastFrom: str(doc.lastFrom) ?? "user",
    appVersion: str(doc.appVersion) ?? "",
    sdk: num(doc.sdk) ?? 0,
    model: str(doc.model) ?? "",
    createdAt: millis(doc.createdAt),
    lastAt: millis(doc.lastAt),
    canPush: typeof doc.pushToken === "string",
  };
}

// Every report a scene report holds, signed in and out (docs/scene-reports.md). Missing numbers are 0.
export const reportTotal = (doc: DocumentData): number => (num(doc.count) ?? 0) + (num(doc.anonCount) ?? 0);

// A report needs a look until it is marked reviewed, and again once more reports arrive than when it was marked
// (`reviewedTotal`): reportScene merges into the same document, so `reviewed` alone would hide them.
export function sceneReportOpen(raw: unknown): boolean {
  const doc = obj(raw);
  return doc.reviewed !== true || reportTotal(doc) > (num(doc.reviewedTotal) ?? 0);
}

// Copies named fields only: never the report's uid (the job owner's uid appears only inside `pack`) or its reporters.
// job is the sceneJobs document, undefined once cleaned up.
export function sceneReportView(jobId: string, doc: DocumentData, job: DocumentData | undefined): SceneReportView {
  const uid = str(doc.uid);
  const revision = num(doc.revision);
  const path = job && uid && revision !== null ? `results/${uid}/${jobId}/r${revision}.doompet` : null;
  return {
    jobId,
    reason: str(doc.reason) ?? "other",
    count: num(doc.count) ?? 0,
    reasons: tally(doc.reasons),
    anonCount: num(doc.anonCount) ?? 0,
    anonReasons: tally(doc.anonReasons),
    at: millis(doc.at),
    reviewed: !sceneReportOpen(doc),
    newSinceReview: doc.reviewed === true ? Math.max(0, reportTotal(doc) - (num(doc.reviewedTotal) ?? 0)) : 0,
    gone: !job,
    description: job ? str(job.description) : null,
    style: job ? str(job.style) : null,
    pack: allowedFile(path) ? path : null,
  };
}

export function messageView(id: string, doc: DocumentData): MessageView {
  return { id, from: doc.from === "dev" ? "dev" : "user", text: str(doc.text) ?? "", at: millis(doc.at) };
}

// docs/pricing-settings.md. `current` is the saved document (or null): a pack in it can't leave.
export function pricingProblems(next: unknown, current: unknown): string[] {
  const out: string[] = [];
  if (typeof next !== "object" || next === null || Array.isArray(next)) return ["The prices are missing."];
  const n = next as Record<string, unknown>;
  const rate = (v: unknown) => typeof v === "number" && Number.isFinite(v) && v > 0;
  const stop = (v: unknown) => Number.isInteger(v) && (v as number) >= MIN_FRAMES && (v as number) <= MAX_FRAMES;
  if (!rate(n.creditsPerSheetFrame)) out.push("Credits per frame (Ultra Thinking off) must be a number above 0.");
  if (!rate(n.creditsPerFrame)) out.push("Credits per frame (Ultra Thinking on) must be a number above 0.");
  if (!rate(n.creditsPerRedoFrame)) out.push("Credits per fixed frame must be a number above 0.");
  if (!Number.isInteger(n.freeFixFrames) || (n.freeFixFrames as number) < 0) out.push("Free fix frames must be a whole number, 0 or more.");
  if (!Number.isInteger(n.freeSceneFrames) || (n.freeSceneFrames as number) < 0) out.push("Free first scene frames must be a whole number, 0 or more.");
  const stops = n.frameStops;
  if (!Array.isArray(stops) || stops.length < 1 || stops.length > 12 || !stops.every(stop) || new Set(stops).size !== stops.length) {
    out.push(`Frame counts must be 1 to 12 different whole numbers from ${MIN_FRAMES} to ${MAX_FRAMES}.`);
  } else if (!stops.includes(n.defaultFrames)) {
    out.push("The default frame count must be one of the frame counts.");
  }
  const packs = obj(n.packs);
  if (typeof n.packs !== "object" || n.packs === null || Array.isArray(n.packs)) out.push("Packs are missing.");
  else {
    for (const [id, p] of Object.entries(packs)) {
      const pack = obj(p);
      if (!/^[a-z0-9][a-z0-9_.]{0,59}$/.test(id)) out.push("A pack id starts with a lowercase letter or digit and then uses only lowercase letters, digits, _ and . (up to 60).");
      else if (!Number.isInteger(pack.credits) || (pack.credits as number) <= 0 || typeof pack.offered !== "boolean") out.push(`Pack "${id}" needs a whole number of credits above 0 and an offered switch.`);
    }
    for (const id of Object.keys(obj(obj(current).packs))) {
      if (!Object.prototype.hasOwnProperty.call(packs, id)) {
        out.push("A pack can't be deleted. Stop offering it instead.");
        break;
      }
    }
  }
  if (typeof n.waitMinutes !== "object" || n.waitMinutes === null || Array.isArray(n.waitMinutes)) out.push("Wait times are missing.");
  else {
    for (const [key, v] of Object.entries(n.waitMinutes)) {
      const frames = /^[1-9][0-9]*$/.test(key) ? Number(key) : NaN;
      const ok = Array.isArray(v) && v.length === 2 && v.every((x) => Number.isInteger(x)) && v[0] >= 1 && v[0] <= v[1];
      if (!stop(frames) || !ok) out.push(`The wait time for ${key} frames needs a frame count from ${MIN_FRAMES} to ${MAX_FRAMES} and two whole minutes, fewest first, at least 1.`);
    }
  }
  return out;
}

// docs/remote-config.md "config/app". The limits are the site's own, inside what the app reads (AppConfig.kt: 0 to Play's
// 2,100,000,000 for the numbers; a https://github.com/ address with a path): a typo of an extra zero can't lock everyone out.
// `kept` is the address already saved: the same text is let through, because the app accepts what the stricter rule refuses.
export function appConfigProblems(raw: unknown, kept?: unknown): string[] {
  if (typeof raw !== "object" || raw === null || Array.isArray(raw)) return ["The app settings are missing."];
  const c = raw as Record<string, unknown>;
  const version = (v: unknown) => Number.isInteger(v) && (v as number) >= 0 && (v as number) <= MAX_VERSION;
  const out: string[] = [];
  if (!version(c.minVersion)) out.push(`The lowest allowed version must be a whole number from 0 to ${MAX_VERSION}.`);
  if (!version(c.nudgeVersion)) out.push(`The version to nudge below must be a whole number from 0 to ${MAX_VERSION}.`);
  if (c.repoUrl !== undefined && (typeof c.repoUrl !== "string" || (!REPO_URL.test(c.repoUrl) && c.repoUrl !== kept))) out.push("The code address must start with https://github.com/ and have a path after it.");
  return out;
}

// docs/remote-config.md "config/detectors". The limits are the app's (DetectorConfig.kt): view ids [A-Za-z0-9_]{1,100}, at
// most 4 (the app keeps the first 4); labels at most 30, at most 60 characters, not blank, no ISO control characters.
const VIEW_ID = /^[A-Za-z0-9_]{1,100}$/;
const CONTROL = /[\u0000-\u001F\u007F-\u009F]/;
const MAX_IDS = 4;
const MAX_LABELS = 30;
const MAX_LABEL = 60;
const blank = (s: string) => !/\S/.test(s) && !s.includes("\uFEFF"); // Kotlin's isNotBlank counts U+FEFF as text

// Every problem, each with the box (such as "instagram.pager") it belongs to
export function detectorIssues(raw: unknown): DetectorIssue[] {
  if (typeof raw !== "object" || raw === null || Array.isArray(raw)) return [{ field: "", message: "The detectors are missing." }];
  const out: DetectorIssue[] = [];
  for (const [app, value] of Object.entries(raw as Record<string, unknown>)) {
    if (!Object.prototype.hasOwnProperty.call(DETECTOR_APPS, app)) {
      out.push({ field: app, message: `"${app}" isn't a reel app here. Use ${Object.keys(DETECTOR_APPS).join(", ")}.` });
      continue;
    }
    const spec = DETECTOR_APPS[app];
    if (typeof value !== "object" || value === null || Array.isArray(value)) {
      out.push({ field: app, message: `${spec.name} needs a list for each of its boxes.` });
      continue;
    }
    const fields = value as Record<string, unknown>;
    const known = [...spec.ids, ...spec.labels, ...spec.templates];
    for (const key of Object.keys(fields)) if (!known.includes(key)) out.push({ field: `${app}.${key}`, message: `${spec.name} has no "${key}" box.` });
    for (const key of known) {
      if (!Object.prototype.hasOwnProperty.call(fields, key)) continue;
      const field = `${app}.${key}`;
      const list = fields[key];
      const where = `${spec.name} "${key}"`;
      if (!Array.isArray(list) || list.some((x) => typeof x !== "string")) {
        out.push({ field, message: `${where} must be a list of text.` });
      } else if (spec.ids.includes(key)) {
        if (list.length < 1 || list.length > MAX_IDS || !list.every((x: string) => VIEW_ID.test(x))) {
          out.push({ field, message: `${where} needs 1 to ${MAX_IDS} view ids, each using only letters, digits and _ (up to 100 characters).` });
        }
      } else if (list.length < 1 || list.length > MAX_LABELS || !list.every((x: string) => !blank(x) && x.length <= MAX_LABEL && !CONTROL.test(x))) {
        out.push({ field, message: `${where} needs 1 to ${MAX_LABELS} labels, each up to ${MAX_LABEL} characters, not blank and with no control characters.` });
      } else if (spec.templates.includes(key) && !list.every((x: string) => x.split("%s").length === 2 && !blank(x.replace("%s", "")))) {
        out.push({ field, message: `${where} needs exactly one %s in each label, with some other text beside it.` });
      }
    }
  }
  return out;
}

export const detectorProblems = (raw: unknown): string[] => detectorIssues(raw).map((i) => i.message);
