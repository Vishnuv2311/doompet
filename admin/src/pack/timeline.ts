import type { Clip, Pack } from "./readPack";

export function clipMs(clip: Clip): number {
  return (clip.frames.length / clip.fps) * 1000;
}

/** The frame id showing `ms` after the clip began; a finished one-shot holds its last frame. */
export function frameAt(clip: Clip, ms: number, loop: boolean): number {
  const n = clip.frames.length;
  let i = Math.floor((Math.max(0, ms) * clip.fps) / 1000);
  i = loop ? i % n : Math.min(i, n - 1);
  return clip.frames[i];
}

export function stageClips(pack: Pack, stage: number): { label: "Idle" | "Hit" | "Enter"; clip: string; loop: boolean }[] {
  const s = pack.stages[stage];
  if (!s) return [];
  const out: { label: "Idle" | "Hit" | "Enter"; clip: string; loop: boolean }[] = [{ label: "Idle", clip: s.idle, loop: true }];
  if (s.hit) out.push({ label: "Hit", clip: s.hit, loop: false });
  if (s.enter) out.push({ label: "Enter", clip: s.enter, loop: false });
  return out;
}
