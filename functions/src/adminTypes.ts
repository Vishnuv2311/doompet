// Shapes the admin function and the admin website share. This file imports nothing, ever: the browser build includes it.
export type Ok = { ok: true };

// What the admin portal edits in config/market
export interface MarketConfig {
  collections: { id: string; label: string; order: number }[];
  termsVersion: number;
  maxWaiting: number;
  maxPerDay: number;
}

// Reviewing submissions. Times are milliseconds.
// A flagged frame: `frame` is its file name in the scene (as the check writes it), `flag` "flagged" (the check's `true`)
// or "violence" (extreme violence alone).
export type FrameFlag = { frame: string; flag: "flagged" | "violence" };
export type Screening = {
  name: boolean | "violence";
  idea: boolean | "violence";
  frames: FrameFlag[];
  copiedFrames: number;
  copiedListings: string[];
};

export interface SubmissionView {
  id: string;
  status: string;
  name: string;
  idea: string;
  style: string;
  madeWith: string;
  handle: string | null;
  at: number;
  frames: number | null;
  bytes: number | null;
  localName: string | null;
  replaces: string | null;
  listingId: string | null;
  revision: number | null;
  firstStill: string | null; // `${files}s0.webp`, not checked against Storage
  reason: string | null;
  note: string | null;
  publishProblem: string | null;
  sets: string[];
  rank: number;
  screening: Screening | null;
  flagged: boolean;
}

export interface SubmissionDetail extends SubmissionView {
  pack: string | null; // `${files}clean.doompet`, null when the submission has no `files`
  stills: string[]; // `${files}s0.webp`, ... in stage order
  job: { description: string; style: string; frames: number } | null;
}

export type Decision = {
  id: string;
  status: "approved" | "refused";
  reason?: string;
  note?: string;
  name?: string;
  idea?: string;
  sets?: string[];
  rank?: number;
};

// Listings. `pack` and `stills` are storage paths.
export interface ListingView {
  id: string;
  status: string;
  name: string;
  idea: string;
  style: string;
  handle: string;
  frames: number;
  bytes: number;
  revision: number;
  sets: string[];
  rank: number;
  uses: number;
  week: number;
  lastWeek: number;
  hot: number;
  publishedAt: number | null;
  goneAt: number | null;
  pack: string | null;
  stills: string[];
}

export interface MarketReportView {
  listingId: string;
  name: string | null;
  status: string | null;
  count: number;
  reasons: Record<string, number>;
  anonCount: number;
  anonReasons: Record<string, number>;
  lastAt: number | null;
}

// A document's update time when it was read; null when it didn't exist
export type Seen = string | null;

export type ListingsInput = { status: "live" | "removed" | "withdrawn" };
export type EditListingInput = { id: string; rank?: number; sets?: string[] };
export type RemoveListingInput = { id: string };
export type SetMarketConfigInput = { config: MarketConfig; seen: Seen };
export type MarketConfigResult = { config: MarketConfig; seen: Seen };

// config/pricing, docs/pricing-settings.md
export type PricingDoc = {
  creditsPerSheetFrame: number;
  creditsPerFrame: number;
  creditsPerRedoFrame: number;
  freeFixFrames: number;
  // Frames a new account's first scene doesn't charge for; 0 is off
  freeSceneFrames: number;
  frameStops: number[];
  defaultFrames: number;
  packs: Record<string, { credits: number; offered: boolean }>;
  waitMinutes: Record<string, [number, number]>;
};
export type PriceRow = { frames: number; sheet: number; ultra: number };
// config/pricing as stored: any field may be missing or of another kind (waitMinutes came later than the rest)
export type StoredPricing = { [K in keyof PricingDoc]?: unknown } & Record<string, unknown>;
export type PricingResult = { pricing: StoredPricing | null; seen: Seen };
export type CheckPricingInput = { pricing: PricingDoc };
export type CheckPricingResult = { problems: string[]; prices: PriceRow[] };
export type SetPricingInput = { pricing: PricingDoc; seen: Seen };

// Talk to DoomPet. Times are milliseconds. A thread's secret hash and push token never appear here.
export interface ThreadView {
  id: string;
  kind: string;
  status: string;
  lastFrom: string;
  appVersion: string;
  sdk: number;
  model: string;
  createdAt: number;
  lastAt: number;
  canPush: boolean;
}

export interface MessageView {
  id: string;
  from: "user" | "dev";
  text: string;
  at: number;
}

// The longest message, from the phone (feedback.ts) or a reply from the website
export const MAX_TEXT = 2000;

export type ThreadsInput = { before?: number };
export type ThreadsResult = { items: ThreadView[] };
export type ThreadResult = { thread: ThreadView; messages: MessageView[] };
export type ReplyInput = { id: string; replyId: string; text: string };
export type ThreadStatus = "new" | "read" | "done";
export type SetThreadStatusInput = { id: string; status: ThreadStatus };

// Scene reports (docs/scene-reports.md). Never the report's uid or its reporters. `pack` is a file the site may open.
export interface SceneReportView {
  jobId: string;
  reason: string;
  count: number;
  reasons: Record<string, number>;
  anonCount: number;
  anonReasons: Record<string, number>;
  at: number;
  reviewed: boolean; // false again once more reports arrive than when it was marked
  newSinceReview: number; // reports since it was marked reviewed (0 when it never was)
  gone: boolean;
  description: string | null;
  style: string | null;
  pack: string | null;
}
export type SceneReportsResult = { items: SceneReportView[] };
export type MarkSceneReportInput = { jobId: string; reviewed: boolean };

// What needs a person, for the home page
export interface Counts {
  waiting: number;
  flagged: number;
  stuck: number;
  marketReports: number;
  sceneReports: number;
  threads: number;
}

// config/app (docs/remote-config.md): what the site shows and saves. A missing field reads as 0 and no repoUrl.
export type AppConfigDoc = { minVersion: number; nudgeVersion: number; repoUrl?: string };
export type AppConfigResult = { config: AppConfigDoc; seen: Seen };
export type SetAppConfigInput = { config: AppConfigDoc; seen: Seen; confirmMin?: number };

// config/detectors: the raw document ({} when missing). `field` is the box a problem belongs to, such as "instagram.pager".
export type DetectorsResult = { detectors: unknown; seen: Seen };
export type SetDetectorsInput = { detectors: unknown; seen: Seen };
export type DetectorIssue = { field: string; message: string };
export type CheckDetectorsResult = { problems: DetectorIssue[] };

// One definition each, for the server and the site (this file imports nothing, so the site can use it).
// The site's own ceiling for the version numbers: inside the app's, so a stray extra zero can't lock everyone out.
export const MAX_VERSION = 1000000;
// What the app reads (AppConfig.kt `asVersion`): a whole number from 0 to this, anything else counts as 0.
export const APP_MAX_VERSION = 2100000000;
// The code address the site accepts. The app accepts any https://github.com/ address with something after it.
export const REPO_URL = /^https:\/\/github\.com\/[^/\s]+(\/[^\s]*)?$/;
export const APP_REPO_PREFIX = "https://github.com/";

// The reel apps and their boxes (docs/remote-config.md), by what each box holds: view ids, labels (matched as text, such as
// Snapchat's page, a description prefix) or labels with one %s in them.
export const DETECTOR_APPS: Record<string, { name: string; ids: string[]; labels: string[]; templates: string[] }> = {
  instagram: { name: "Instagram", ids: ["pager", "video", "caption", "sheet"], labels: ["reelBy", "sponsored"], templates: [] },
  youtube: { name: "YouTube", ids: ["recycler", "overlay", "timeBar", "panel"], labels: ["channel", "of"], templates: [] },
  snapchat: { name: "Snapchat", ids: ["container", "viewer", "survey"], labels: ["page"], templates: [] },
  facebook: { name: "Facebook", ids: [], labels: ["viewer"], templates: ["author"] },
  // Known by their player alone (PlayerReels); Instagram Lite's top is the view its reel list starts at the top of
  tiktok: { name: "TikTok", ids: ["player"], labels: [], templates: [] },
  tiktokLite: { name: "TikTok Lite", ids: ["player"], labels: [], templates: [] },
  instagramLite: { name: "Instagram Lite", ids: ["player", "top"], labels: [], templates: [] },
  facebookLite: { name: "Facebook Lite", ids: ["player"], labels: [], templates: [] },
};
