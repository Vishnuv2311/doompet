import type { FrameFlag } from "../../../functions/src/adminTypes";

/** What each flag says under its frame. */
export const FLAG_WORDS: Record<FrameFlag["flag"], string> = { flagged: "flagged", violence: "violence only" };

/** "Frame 2" (numbered from 1) when the pack has a frame of that file name, else "Frame <file name>". */
export function frameLabel(frame: string, names?: string[]): string {
  const i = names ? names.indexOf(frame) : -1;
  return i >= 0 ? `Frame ${i + 1}` : `Frame ${frame}`;
}

/** For each of the pack's frames, in order, the words of the flags on it. A flag on a frame the pack lacks shows nowhere here. */
export function flagsByFrame(flags: FrameFlag[], names: string[]): string[][] {
  return names.map((n) => flags.filter((f) => f.frame === n).map((f) => FLAG_WORDS[f.flag]));
}
