// What the server does to each picture the image model returns. The model drifts in scale and position between
// frames, so a smooth idle jitters (align), and now and then leaves opaque patches where the background should
// be clear (bordersClear).

// Loaded on first use. Every function loads this file, and a native module that fails on the runtime mustn't take
// the functions that never touch a picture with it.
const loadSharp = () => import("sharp").then((m) => m.default);

export type Align = "box" | "base" | "none";

// The frame size of the measured test scenes
export const FRAME_PX = 384;
// A pixel counts as drawn above this alpha
const VISIBLE_ALPHA = 16;
// Border check: the outer 1% of the picture may have this share of its pixels solid
const BORDER_OPAQUE_ALPHA = 250;
export const BORDER_MAX_OPAQUE = 0.02;
// A change of size beyond this is a change of pose, not drift
const MAX_DRIFT = 0.05;
// The bottom of the drawing, whose middle is where a thing stands
const FEET = 0.1;

export interface Box {
  left: number;
  top: number;
  width: number;
  height: number;
}

async function alphaOf(png: Buffer) {
  const sharp = await loadSharp();
  const { data, info } = await sharp(png).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  return { width: info.width, height: info.height, alpha: (x: number, y: number) => data[(y * info.width + x) * info.channels + info.channels - 1] };
}

export async function bordersClear(png: Buffer): Promise<boolean> {
  return (await borderShare(png)) < BORDER_MAX_OPAQUE;
}

// The share of the outer 1% that is solid
export async function borderShare(png: Buffer): Promise<number> {
  const { width, height, alpha } = await alphaOf(png);
  const ring = Math.max(1, Math.floor(Math.min(width, height) * 0.01));
  let total = 0;
  let solid = 0;
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      if (x >= ring && x < width - ring && y >= ring && y < height - ring) continue;
      total++;
      if (alpha(x, y) >= BORDER_OPAQUE_ALPHA) solid++;
    }
  }
  return solid / total;
}

// The smallest box holding everything drawn, or null if nothing is
export async function visibleBox(png: Buffer): Promise<Box | null> {
  const { width, height, alpha } = await alphaOf(png);
  let left = width;
  let top = height;
  let right = -1;
  let bottom = -1;
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      if (alpha(x, y) <= VISIBLE_ALPHA) continue;
      if (x < left) left = x;
      if (x > right) right = x;
      if (y < top) top = y;
      if (y > bottom) bottom = y;
    }
  }
  return right < 0 ? null : { left, top, width: right - left + 1, height: bottom - top + 1 };
}

// Moves a frame onto its source's place. box: fits a small drift to the source's visible box; a bigger difference
// is a real change of shape (a raised head), so it is treated as base. base: moves only, feet to the source's feet,
// but stops at the canvas's edge: a frame that doesn't quite line up beats one missing a side. none: left alone.
export async function align(png: Buffer, source: Buffer, mode: Align): Promise<Buffer> {
  if (mode === "none") return png;
  const [frame, target] = await Promise.all([visibleBox(png), visibleBox(source)]);
  if (!frame || !target) return png;
  const scale = Math.min(target.width / frame.width, target.height / frame.height);
  const drift = Math.max(Math.abs(target.width / frame.width - 1), Math.abs(target.height / frame.height - 1));
  if (mode === "box" && drift <= MAX_DRIFT) {
    const width = Math.max(1, Math.round(frame.width * scale));
    const height = Math.max(1, Math.round(frame.height * scale));
    return place(png, frame, width, height, Math.round(target.left + (target.width - width) / 2), Math.round(target.top + (target.height - height) / 2));
  }
  const left = Math.round((await feetX(source, target)) - ((await feetX(png, frame)) - frame.left));
  const top = target.top + target.height - frame.height;
  const sharp = await loadSharp();
  const { width, height } = await sharp(png).metadata();
  return place(png, frame, frame.width, frame.height, Math.max(0, Math.min(left, width - frame.width)), Math.max(0, Math.min(top, height - frame.height)));
}

// The middle of what is drawn in the bottom of a box
async function feetX(png: Buffer, box: Box): Promise<number> {
  const { alpha } = await alphaOf(png);
  const from = box.top + box.height - Math.max(1, Math.round(box.height * FEET));
  let sum = 0;
  let count = 0;
  for (let y = from; y < box.top + box.height; y++) {
    for (let x = box.left; x < box.left + box.width; x++) {
      if (alpha(x, y) <= VISIBLE_ALPHA) continue;
      sum += x + 0.5;
      count++;
    }
  }
  return sum / count;
}

// The frame's box, resized, on a clear canvas of the same size, with whatever leaves the canvas cut off
async function place(png: Buffer, box: Box, width: number, height: number, left: number, top: number): Promise<Buffer> {
  const sharp = await loadSharp();
  const meta = await sharp(png).metadata();
  const canvasW = meta.width;
  const canvasH = meta.height;
  const shownLeft = Math.max(0, left);
  const shownTop = Math.max(0, top);
  const shownW = Math.min(left + width, canvasW) - shownLeft;
  const shownH = Math.min(top + height, canvasH) - shownTop;
  const canvas = sharp({ create: { width: canvasW, height: canvasH, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } });
  if (shownW <= 0 || shownH <= 0) return canvas.png().toBuffer();
  const resized = await sharp(png).extract(box).resize(width, height, { fit: "fill" }).png().toBuffer();
  const shown = await sharp(resized).extract({ left: shownLeft - left, top: shownTop - top, width: shownW, height: shownH }).toBuffer();
  return canvas.composite([{ input: shown, left: shownLeft, top: shownTop }]).png().toBuffer();
}

export async function toFrameWebp(png: Buffer): Promise<Buffer> {
  const sharp = await loadSharp();
  return sharp(png).resize(FRAME_PX).webp({ quality: 80, alphaQuality: 90 }).toBuffer();
}
