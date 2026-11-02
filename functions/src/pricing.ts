// What a frame scene costs: credits = ceil(frames x rate). The rate is a server setting (config/pricing, which the
// future admin portal will edit) because it follows what OpenAI charges us per frame.

export const MIN_FRAMES = 4;

export function creditsFor(frames: number, rate: number): number {
  // Rounded first: 30 x 0.1 is 3.0000000000000004 in floating point, which must not cost 4
  return Math.max(1, Math.ceil(Math.round(frames * rate * 1e6) / 1e6));
}

export function parseRate(raw: unknown): number | null {
  return typeof raw === "number" && Number.isFinite(raw) && raw > 0 ? raw : null;
}
