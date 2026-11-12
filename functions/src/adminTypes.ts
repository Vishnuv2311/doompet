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
export type Screening = {
  name: boolean | "violence";
  idea: boolean | "violence";
  frames: { frame: number; flag: string }[];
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
