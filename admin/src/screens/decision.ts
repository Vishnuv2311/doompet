import type { SubmissionView } from "../../../functions/src/adminTypes";
import { frameLabel } from "../pack/frameFlags";

export const REASONS: { value: string; label: string }[] = [
  { value: "copied", label: "Copied" },
  { value: "real_person_no_consent", label: "A real person without consent" },
  { value: "sexual", label: "Sexual" },
  { value: "violent", label: "Violent" },
  { value: "hate", label: "Hate" },
  { value: "broken", label: "Broken" },
  { value: "other", label: "Other" },
];

export const NAME_MAX = 40;
export const IDEA_MAX = 500;
export const NOTE_MAX = 300;

type Draft = { name: string; idea: string; sets: string[]; rank: string };

/**
 * The approval to send: the decision plus only the fields the reviewer changed. `shelvesLoaded` false (config/market
 * didn't load): the shelves are never sent, so a failed load can't clear real ones.
 */
export function approveInput(sub: SubmissionView, draft: Draft, shelvesLoaded = true): Record<string, unknown> | { problem: string } {
  const rank = draft.rank.trim();
  if (!/^-?\d+$/.test(rank)) return { problem: "Rank is a whole number." };
  const out: Record<string, unknown> = { id: sub.id, status: "approved" };
  if (draft.name !== sub.name) out.name = draft.name;
  if (draft.idea !== sub.idea) out.idea = draft.idea;
  const same = draft.sets.length === sub.sets.length && draft.sets.every((s, i) => s === sub.sets[i]);
  if (!same && shelvesLoaded) out.sets = draft.sets;
  if (Number(rank) !== sub.rank) out.rank = Number(rank);
  return out;
}

/** The edits for a stuck submission: what changed, no status; the shelves are always sent when they are the problem. */
export function fixInput(sub: SubmissionView, draft: Draft, shelvesLoaded = true): Record<string, unknown> | { problem: string } {
  if (sub.publishProblem === "sets" && !shelvesLoaded) return { problem: "The shelves didn't load. Load them first." };
  const input = approveInput(sub, draft, shelvesLoaded);
  if (typeof input.problem === "string") return input as { problem: string };
  const edits = { ...(input as Record<string, unknown>) };
  delete edits.status;
  if (sub.publishProblem === "sets") edits.sets = draft.sets;
  return edits;
}

/**
 * The config's shelves, then any shelf id the submission holds that the config no longer has (so it can be unchecked).
 * `shelves` null (not loaded): only the held ids, by id, since nothing says they are gone.
 */
export function shelfOptions(shelves: { id: string; label: string }[] | null, sets: string[]): { id: string; label: string }[] {
  if (shelves === null) return sets.filter((s, i) => sets.indexOf(s) === i).map((id) => ({ id, label: id }));
  const known = new Set(shelves.map((s) => s.id));
  const extra = sets.filter((s, i) => !known.has(s) && sets.indexOf(s) === i).map((id) => ({ id, label: `${id} (not a shelf any more)` }));
  return [...shelves, ...extra];
}

export const reasonLabel = (value: string): string => REASONS.find((r) => r.value === value)?.label ?? value;

export type Fix ={ text: string; action: "edit" | "requeue-checking" | "requeue-waiting" | "refuse" };

/** What to do about an approved submission that couldn't be published (docs/market-review.md). */
export function fixFor(publishProblem: string): Fix {
  switch (publishProblem) {
    case "name":
      return { text: "The name is empty, over 40 characters or has spaces at the ends.", action: "edit" };
    case "idea":
      return { text: "The idea is over 500 characters.", action: "edit" };
    case "rank":
      return { text: "The rank is not a whole number.", action: "edit" };
    case "sets":
      return { text: "A shelf is missing or there are too many.", action: "edit" };
    case "not_checked":
      return { text: "It was approved before its check finished.", action: "requeue-checking" };
    case "no_handle":
      return { text: "The creator has no handle. They must join the market again first, then send it back to waiting.", action: "requeue-waiting" };
    default:
      return { text: "Its checked copy is missing or can't be read.", action: "refuse" };
  }
}

/** What a check flagged, in a few words, or null when nothing. */
export function flagText(sub: SubmissionView): string | null {
  const s = sub.screening;
  if (!s) return null;
  const parts: string[] = [];
  if (s.name) parts.push("name");
  if (s.idea) parts.push("idea");
  if (s.frames.length) parts.push(`${s.frames.length} ${s.frames.length === 1 ? "frame" : "frames"}`);
  if (s.copiedFrames) parts.push(`${s.copiedFrames} copied`);
  return parts.length ? parts.join(", ") : null;
}

/** The screening result in words, one line each. `frameNames` are the pack's frames in order, once it is open. */
export function screeningLines(sub: SubmissionView, frameNames?: string[]): string[] {
  const s = sub.screening;
  if (!s) return ["This scene was not screened."];
  const lines: string[] = [];
  const text = (what: string, v: boolean | "violence") => {
    if (v === "violence") lines.push(`The ${what} mentions violence only. That passes.`);
    else if (v) lines.push(`The ${what} was flagged.`);
  };
  text("name", s.name);
  text("idea", s.idea);
  for (const f of s.frames) lines.push(`${frameLabel(f.frame, frameNames)} was flagged${f.flag === "violence" ? " for violence only" : ""}.`);
  if (s.copiedFrames) lines.push(`${s.copiedFrames} ${s.copiedFrames === 1 ? "frame matches" : "frames match"} another creator's listing.`);
  return lines.length ? lines : ["Nothing was flagged."];
}

export function ago(at: number, now: number = Date.now()): string {
  const m = Math.max(0, Math.round((now - at) / 60000));
  if (m < 1) return "just now";
  if (m < 60) return `${m} min ago`;
  const h = Math.round(m / 60);
  if (h < 48) return `${h} h ago`;
  return `${Math.round(h / 24)} days ago`;
}

export const MADE_WITH: Record<string, string> = { our_ai: "Our AI", your_ai: "Your AI", other: "Other" };
