// What the server does with a sprite sheet: many frames drawn on one image, so one image pays for all of them. A sheet
// is an edit of a starting sheet, its main pose in every cell, which sets where each copy sits and how big it is.

import { FRAME_PX } from "./frameImage";

// Loaded on first use, as in frameImage.ts: a native module that fails mustn't take functions that never touch a picture
const loadSharp = () => import("sharp").then((m) => m.default);

// A main pose takes this share of its canvas, so a pose has room to reach past it
export const CELL_FILL = 0.87;
const SHEET_PX = 1024;
// A pixel counts as drawn above this alpha
const DRAWN_ALPHA = 96;
// The model leaves a faint haze round what it draws
const FAINT_ALPHA = 16;
// Now and then it leaves a big see-through cloud, which a dark reel shows as smoke. A soft edge or a faint line is thin,
// and real frames stayed under 0.1% of the picture by this measure where a cloud took over 10%.
const HAZE_ALPHA = 120;
const HAZE_THICK = 0.006;
const HAZE_AREA = 0.01;
// A cloud is the lesser part of a picture (real ones held 7% to 31% of its alpha). More than this, it's a see-through
// subject, like a ghost, and it stays.
const HAZE_MOST_OF_PICTURE = 0.5;
const SOLID_ALPHA = 250;
// A cell holds at least this share of what its main pose has in a cell, whatever shape it's in
const LEAST_SHARE_OF_MAIN = 0.3;
// A figure may cross a line between cells by a little; an opaque patch or merged figures fill far more of them
const MOST_SOLID_ON_LINES = 0.05;
// A piece this small and this far from its cell's figure is a speck, not a feather
const SPECK_AREA = 0.003;
const SPECK_GAP = 0.08;
// Faint pixels are the soft edge of something drawn, and stay only this close to it
const FAINT_WITHIN_PX = 10;
// How far past its cell a frame's picture reaches, so a small shift can't lose an edge
const CELL_MARGIN = 0.12;
// One scale per sheet: per cell, the victim pulses. A cell's best match can only be trusted so far.
const SCALES = [0.84, 0.86, 0.88, 0.9, 0.92, 0.94, 0.96, 0.98, 1, 1.02, 1.04];
const LEAST_SCALE = 0.92;
const MOST_SCALE = 1.04;
// Matching runs small first, and looks this far as a share of the frame
const SMALL_PX = 128;
const REACH = 0.08;
const FINE_REACH_PX = 3;
// Each pixel's error is capped, so what really moved (a raised head) can't outvote what stayed
const ERROR_CAP = 96;
const BARELY_DRAWN_ALPHA = 32;
// Pinning: a wide blur weakens thin differences along outlines, which are drift, below the threshold
const PIN_BLUR = 4;
const PIN_THRESHOLD = 80;
// Ink this far from the other picture's drawing is a change however thin (motion lines)
const PIN_MARGIN_PX = 6;
const PIN_GROW_PX = 8;
const PIN_FEATHER = 1.2;
// With this much of the drawing changed there's nothing still to pin
const PIN_WHOLE_FROM = 0.42;

interface Raw {
  data: Buffer;
  width: number;
  height: number;
}

async function rawOf(png: Buffer): Promise<Raw> {
  const sharp = await loadSharp();
  const { data, info } = await sharp(png).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  return { data, width: info.width, height: info.height };
}

const pngOf = async ({ data, width, height }: Raw) => (await loadSharp())(data, { raw: { width, height, channels: 4 } }).png().toBuffer();

// A connected piece of what's drawn
interface Piece {
  id: number;
  area: number;
  sumX: number;
  sumY: number;
  left: number;
  right: number;
  top: number;
  bottom: number;
}

function piecesOf({ data, width, height }: Raw, isPart = (alpha: number) => alpha > DRAWN_ALPHA): { label: Int32Array; pieces: Piece[] } {
  const total = width * height;
  const label = new Int32Array(total).fill(-1);
  const pieces: Piece[] = [];
  const stack = new Int32Array(total);
  for (let start = 0; start < total; start++) {
    if (label[start] !== -1 || !isPart(data[start * 4 + 3])) continue;
    const piece: Piece = { id: pieces.length, area: 0, sumX: 0, sumY: 0, left: width, right: -1, top: height, bottom: -1 };
    let top = 0;
    stack[top++] = start;
    label[start] = piece.id;
    while (top) {
      const at = stack[--top];
      const x = at % width;
      const y = (at - x) / width;
      piece.area++;
      piece.sumX += x;
      piece.sumY += y;
      if (x < piece.left) piece.left = x;
      if (x > piece.right) piece.right = x;
      if (y < piece.top) piece.top = y;
      if (y > piece.bottom) piece.bottom = y;
      const near = [x > 0 ? at - 1 : -1, x < width - 1 ? at + 1 : -1, y > 0 ? at - width : -1, y < height - 1 ? at + width : -1];
      for (const next of near) {
        if (next >= 0 && label[next] === -1 && isPart(data[next * 4 + 3])) {
          label[next] = piece.id;
          stack[top++] = next;
        }
      }
    }
    pieces.push(piece);
  }
  return { label, pieces };
}

// The cell a piece belongs to is the one holding its centre, so a figure crossing a line by a little is still whole
function cellOfPiece(piece: Piece, grid: number, side: number): number {
  const column = Math.min(grid - 1, Math.floor(piece.sumX / piece.area / side));
  const row = Math.min(grid - 1, Math.floor(piece.sumY / piece.area / side));
  return row * grid + column;
}

function drawnShare({ data, width, height }: Raw): number {
  let drawn = 0;
  for (let i = 3; i < data.length; i += 4) if (data[i] > DRAWN_ALPHA) drawn++;
  return drawn / (width * height);
}

// The share of the pixels along the lines between cells that are solid
function solidOnLines({ data, width, height }: Raw, grid: number): number {
  let solid = 0;
  let total = 0;
  const count = (x: number, y: number) => {
    total++;
    if (data[(y * width + x) * 4 + 3] >= SOLID_ALPHA) solid++;
  };
  for (let line = 1; line < grid; line++) {
    const x = Math.round((line * width) / grid);
    const y = Math.round((line * height) / grid);
    for (let at = 0; at < height; at++) count(x, at);
    for (let at = 0; at < width; at++) count(at, y);
  }
  return solid / total;
}

// Clears the big see-through clouds, in a picture whose figures are about `side` across. Only those open to the clear
// space round the drawing: a see-through part the drawing encloses is a window.
function clearHaze(raw: Raw, side: number) {
  const { data, width, height } = raw;
  const { label, pieces } = piecesOf(raw, (alpha) => alpha > 0 && alpha <= HAZE_ALPHA);
  const open = piecesOf(raw, (alpha) => alpha <= HAZE_ALPHA).label;
  const outside = new Set<number>();
  for (let x = 0; x < width; x++) outside.add(open[x]).add(open[(height - 1) * width + x]);
  for (let y = 0; y < height; y++) outside.add(open[y * width]).add(open[y * width + width - 1]);
  const reach = Math.max(1, Math.round(side * HAZE_THICK));
  const thick = new Int32Array(pieces.length);
  for (let y = reach; y < height - reach; y++) {
    for (let x = reach; x < width - reach; x++) {
      const at = y * width + x;
      const id = label[at];
      if (id !== -1 && label[at - reach] === id && label[at + reach] === id && label[at - reach * width] === id && label[at + reach * width] === id) thick[id]++;
    }
  }
  const least = side * side * HAZE_AREA;
  const cloud = new Uint8Array(width * height);
  let inCloud = 0;
  let inAll = 0;
  for (let at = 0; at < label.length; at++) {
    inAll += data[at * 4 + 3];
    if (label[at] !== -1 && thick[label[at]] >= least && outside.has(open[at])) {
      cloud[at] = 1;
      inCloud += data[at * 4 + 3];
    }
  }
  if (inCloud >= inAll * HAZE_MOST_OF_PICTURE) return;
  // The soft edge between a cloud and the drawing is the cloud's colour too, and would show as a pale outline
  const near = dilate(cloud, width, height, reach);
  for (let at = 0; at < near.length; at++) {
    if (near[at] && data[at * 4 + 3] < SOLID_ALPHA) data.fill(0, at * 4, at * 4 + 4);
  }
}

async function withoutFaint(png: Buffer): Promise<Buffer> {
  const raw = await rawOf(png);
  clearHaze(raw, raw.width);
  for (let i = 3; i < raw.data.length; i += 4) {
    if (raw.data[i] <= FAINT_ALPHA) raw.data.fill(0, i - 3, i + 1);
  }
  return pngOf(raw);
}

// A main pose as all of a sheet scene's frames show it: its picture at CELL_FILL of the same canvas, centred.
// It's never fed back into a main pose's edit, or each stage would shrink again.
export async function fitted(png: Buffer): Promise<Buffer> {
  const sharp = await loadSharp();
  const clean = await withoutFaint(png);
  const { width, height } = await sharp(clean).metadata();
  const innerWidth = Math.round(width * CELL_FILL);
  const innerHeight = Math.round(height * CELL_FILL);
  const left = Math.floor((width - innerWidth) / 2);
  const top = Math.floor((height - innerHeight) / 2);
  return sharp(await sharp(clean).resize(innerWidth, innerHeight).png().toBuffer())
    .extend({ left, top, right: width - innerWidth - left, bottom: height - innerHeight - top, background: { r: 0, g: 0, b: 0, alpha: 0 } })
    .png()
    .toBuffer();
}

// A frame cut from a sheet as a source for a later fix: back at the scale of a main pose's source, so a fix sees one
// size and fits its result once. What reached past CELL_FILL is lost here, and only here.
export async function unfitted(frame: Buffer): Promise<Buffer> {
  const sharp = await loadSharp();
  const inner = Math.round(FRAME_PX * CELL_FILL);
  const edge = Math.floor((FRAME_PX - inner) / 2);
  return sharp(frame).extract({ left: edge, top: edge, width: inner, height: inner }).resize(FRAME_PX, FRAME_PX).png().toBuffer();
}

// The image a sheet is an edit of: the fitted main pose in every cell
export async function startingSheet(main: Buffer, grid: number): Promise<Buffer> {
  const sharp = await loadSharp();
  const side = SHEET_PX / grid;
  const art = await sharp(main).resize(Math.round(side), Math.round(side)).png().toBuffer();
  const tiles = Array.from({ length: grid * grid }, (_, i) => ({ input: art, left: Math.round((i % grid) * side), top: Math.round(Math.floor(i / grid) * side) }));
  return sharp({ create: { width: SHEET_PX, height: SHEET_PX, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } }).composite(tiles).png().toBuffer();
}

export interface SheetReading {
  // Cell indexes that don't hold a usable drawing
  failedCells: number[];
  linesSolid: number;
}

// Whether a sheet came back as asked. Cells are judged against their main pose, not by shape or number of pieces,
// so a thin dart and a vase in pieces both pass.
export async function readSheet(sheet: Buffer, grid: number, main: Buffer): Promise<SheetReading> {
  const raw = await rawOf(sheet);
  const cells = Array.from({ length: grid * grid }, (_, i) => i);
  const linesSolid = solidOnLines(raw, grid);
  if (linesSolid > MOST_SOLID_ON_LINES) return { failedCells: cells, linesSolid };
  const side = raw.width / grid;
  const least = drawnShare(await rawOf(main)) * side * side * LEAST_SHARE_OF_MAIN;
  const drawn = cells.map(() => 0);
  for (const piece of piecesOf(raw).pieces) drawn[cellOfPiece(piece, grid, side)] += piece.area;
  return { failedCells: cells.filter((cell) => drawn[cell] < least), linesSolid };
}


// A mask grown by r pixels, as a square, in two passes
function dilate(mask: Uint8Array, width: number, height: number, r: number): Uint8Array {
  const across = new Uint8Array(width * height);
  for (let y = 0; y < height; y++) {
    let last = -Infinity;
    for (let x = 0; x < width; x++) {
      if (mask[y * width + x]) last = x;
      if (x - last <= r) across[y * width + x] = 1;
    }
    last = Infinity;
    for (let x = width - 1; x >= 0; x--) {
      if (mask[y * width + x]) last = x;
      if (last - x <= r) across[y * width + x] = 1;
    }
  }
  const out = new Uint8Array(width * height);
  for (let x = 0; x < width; x++) {
    let last = -Infinity;
    for (let y = 0; y < height; y++) {
      if (across[y * width + x]) last = y;
      if (y - last <= r) out[y * width + x] = 1;
    }
    last = Infinity;
    for (let y = height - 1; y >= 0; y--) {
      if (across[y * width + x]) last = y;
      if (last - y <= r) out[y * width + x] = 1;
    }
  }
  return out;
}

async function blurred(mask: Buffer, sigma: number): Promise<Buffer> {
  const sharp = await loadSharp();
  return sharp(mask, { raw: { width: FRAME_PX, height: FRAME_PX, channels: 1 } }).blur(sigma).toColourspace("b-w").raw().toBuffer();
}

// Keeps from a cell only what really differs from its main pose, and takes everything else from the main pose's own
// pixels, so a blink changes the eye and nothing else wobbles. A big change of pose is left whole. The threshold is
// done here, not in sharp: sharp runs threshold before blur whatever order they're called in, which made ghost images.
export async function pinToKey(cell: Buffer, key: Buffer): Promise<{ png: Buffer; pinned: boolean; share: number }> {
  const sharp = await loadSharp();
  const rawFrame = (png: Buffer) => sharp(png).resize(FRAME_PX, FRAME_PX).ensureAlpha().raw().toBuffer();
  const [a, b] = await Promise.all([rawFrame(cell), rawFrame(key)]);
  const total = FRAME_PX * FRAME_PX;
  const diff = Buffer.alloc(total);
  const cellOn = new Uint8Array(total);
  const keyOn = new Uint8Array(total);
  let drawn = 0;
  for (let i = 0; i < total; i++) {
    const at = i * 4;
    const inCell = a[at + 3] > DRAWN_ALPHA;
    const inKey = b[at + 3] > DRAWN_ALPHA;
    if (inCell) cellOn[i] = 1;
    if (inKey) keyOn[i] = 1;
    if (inCell || inKey) drawn++;
    const colour = inCell && inKey ? (Math.abs(a[at] - b[at]) + Math.abs(a[at + 1] - b[at + 1]) + Math.abs(a[at + 2] - b[at + 2])) / 3 : 0;
    diff[i] = Math.min(255, Math.max(Math.abs(a[at + 3] - b[at + 3]), colour * 1.4));
  }
  const smooth = await blurred(diff, PIN_BLUR);
  const keyNear = dilate(keyOn, FRAME_PX, FRAME_PX, PIN_MARGIN_PX);
  const cellNear = dilate(cellOn, FRAME_PX, FRAME_PX, PIN_MARGIN_PX);
  const changed = new Uint8Array(total);
  let count = 0;
  for (let i = 0; i < total; i++) {
    if (smooth[i] > PIN_THRESHOLD || (cellOn[i] && !keyNear[i]) || (keyOn[i] && !cellNear[i])) {
      changed[i] = 1;
      count++;
    }
  }
  const share = drawn ? count / drawn : 1;
  if (share >= PIN_WHOLE_FROM) return { png: cell, pinned: false, share };
  const grown = dilate(changed, FRAME_PX, FRAME_PX, PIN_GROW_PX);
  const mask = await blurred(Buffer.from(grown.map((on) => (on ? 255 : 0))), PIN_FEATHER);
  const out = Buffer.alloc(total * 4);
  for (let i = 0; i < total; i++) {
    const m = mask[i] / 255;
    const at = i * 4;
    const alpha = a[at + 3] * m + b[at + 3] * (1 - m);
    out[at + 3] = Math.round(alpha);
    if (alpha > 0) for (let c = 0; c < 3; c++) out[at + c] = Math.round((a[at + c] * a[at + 3] * m + b[at + c] * b[at + 3] * (1 - m)) / alpha);
  }
  return { png: await pngOf({ data: out, width: FRAME_PX, height: FRAME_PX }), pinned: true, share };
}

interface Square {
  png: Buffer;
  px: number;
}

function keptPieces(pieces: Piece[], side: number): Piece[] {
  if (!pieces.length) return [];
  const figure = pieces.reduce((a, b) => (b.area > a.area ? b : a));
  const gap = (p: Piece) => Math.max(figure.left - p.right, p.left - figure.right, figure.top - p.bottom, p.top - figure.bottom, 0);
  return pieces.filter((p) => p.area >= side * side * SPECK_AREA || gap(p) <= side * SPECK_GAP);
}

// One cell's own pieces on a clear square a little bigger than the frame. The cell's side maps to the frame's side.
async function cellSquare(raw: Raw, label: Int32Array, pieces: Piece[], cell: number, grid: number): Promise<Square> {
  const sharp = await loadSharp();
  const side = raw.width / grid;
  const pad = Math.round(side * CELL_MARGIN);
  const size = Math.round(side) + 2 * pad;
  const originX = Math.round((cell % grid) * side) - pad;
  const originY = Math.round(Math.floor(cell / grid) * side) - pad;
  const inside = (x: number, y: number) => x >= 0 && y >= 0 && x < raw.width && y < raw.height;
  const kept = new Set(keptPieces(pieces, side).map((p) => p.id));
  const mask = new Uint8Array(size * size);
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      if (inside(originX + x, originY + y) && kept.has(label[(originY + y) * raw.width + originX + x])) mask[y * size + x] = 1;
    }
  }
  const close = dilate(mask, size, size, FAINT_WITHIN_PX);
  const out = Buffer.alloc(size * size * 4);
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      if (!inside(originX + x, originY + y)) continue;
      const from = (originY + y) * raw.width + originX + x;
      const piece = label[from];
      const mine = piece === -1 ? close[y * size + x] === 1 : kept.has(piece);
      if (!mine || raw.data[from * 4 + 3] <= FAINT_ALPHA) continue;
      raw.data.copy(out, (y * size + x) * 4, from * 4, from * 4 + 4);
    }
  }
  const px = Math.round((FRAME_PX * size) / side);
  return { png: await sharp(out, { raw: { width: size, height: size, channels: 4 } }).resize(px, px).png().toBuffer(), px };
}

// How badly a picture, placed at (left, top), matches a reference of side `refSide`. Gives up past `limit`.
function misfit(pic: Buffer, picSide: number, ref: Buffer, refSide: number, left: number, top: number, limit: number): number {
  let sum = 0;
  for (let y = 0; y < refSide; y++) {
    for (let x = 0; x < refSide; x++) {
      const px = x - left;
      const py = y - top;
      const r = (y * refSide + x) * 4;
      const refAlpha = ref[r + 3];
      const onPic = px >= 0 && py >= 0 && px < picSide && py < picSide;
      const p = onPic ? (py * picSide + px) * 4 : 0;
      const alpha = onPic ? pic[p + 3] : 0;
      if (alpha < BARELY_DRAWN_ALPHA && refAlpha < BARELY_DRAWN_ALPHA) continue;
      const colour = alpha >= BARELY_DRAWN_ALPHA && refAlpha >= BARELY_DRAWN_ALPHA ? (Math.abs(pic[p] - ref[r]) + Math.abs(pic[p + 1] - ref[r + 1]) + Math.abs(pic[p + 2] - ref[r + 2])) / 3 : 0;
      sum += Math.min(Math.abs(alpha - refAlpha) + colour, ERROR_CAP);
    }
    if (sum > limit) return sum;
  }
  return sum;
}

// The scale and the place, at frame size, that best lay a square over the reference frame
async function bestPlace(square: Square, reference: Buffer, scales: number[]): Promise<{ scale: number; left: number; top: number; misfit: number }> {
  const sharp = await loadSharp();
  const ratio = SMALL_PX / FRAME_PX;
  const smallRef = await sharp(reference).resize(SMALL_PX, SMALL_PX).ensureAlpha().raw().toBuffer();
  const steps = Math.round(REACH * SMALL_PX);
  let coarse = { misfit: Infinity, scale: scales[0], dx: 0, dy: 0 };
  for (const scale of scales) {
    const side = Math.round(square.px * scale * ratio);
    const pic = await sharp(square.png).resize(side, side).ensureAlpha().raw().toBuffer();
    const centre = Math.round((SMALL_PX - side) / 2);
    for (let dy = -steps; dy <= steps; dy++) {
      for (let dx = -steps; dx <= steps; dx++) {
        const m = misfit(pic, side, smallRef, SMALL_PX, centre + dx, centre + dy, coarse.misfit);
        if (m < coarse.misfit) coarse = { misfit: m, scale, dx, dy };
      }
    }
  }
  const fullRef = await sharp(reference).resize(FRAME_PX, FRAME_PX).ensureAlpha().raw().toBuffer();
  const side = Math.round(square.px * coarse.scale);
  const pic = await sharp(square.png).resize(side, side).ensureAlpha().raw().toBuffer();
  const centre = Math.round((FRAME_PX - side) / 2);
  let fine = { misfit: Infinity, left: centre, top: centre };
  for (let dy = -FINE_REACH_PX; dy <= FINE_REACH_PX; dy++) {
    for (let dx = -FINE_REACH_PX; dx <= FINE_REACH_PX; dx++) {
      const left = centre + Math.round(coarse.dx / ratio) + dx;
      const top = centre + Math.round(coarse.dy / ratio) + dy;
      const m = misfit(pic, side, fullRef, FRAME_PX, left, top, fine.misfit);
      if (m < fine.misfit) fine = { misfit: m, left, top };
    }
  }
  return { scale: coarse.scale, left: fine.left, top: fine.top, misfit: coarse.misfit };
}

// A square, scaled, on a clear frame-sized canvas. A match is only a guide, so it stops where the drawing would leave
// the canvas: a frame that doesn't quite line up beats one missing a side. Only a drawing too big for the canvas is cut.
async function placed(square: Square, scale: number, left: number, top: number): Promise<Buffer> {
  const sharp = await loadSharp();
  const side = Math.round(square.px * scale);
  const scaled = await sharp(square.png).resize(side, side).png().toBuffer();
  const raw = await rawOf(scaled);
  let first = { x: side, y: side };
  let last = { x: -1, y: -1 };
  for (let y = 0; y < side; y++) {
    for (let x = 0; x < side; x++) {
      if (raw.data[(y * side + x) * 4 + 3] <= DRAWN_ALPHA) continue;
      first = { x: Math.min(first.x, x), y: Math.min(first.y, y) };
      last = { x: Math.max(last.x, x), y: Math.max(last.y, y) };
    }
  }
  const onCanvas = (at: number, low: number, high: number) => (low + at >= 0 && high + at < FRAME_PX ? at : high - low >= FRAME_PX ? at : low + at < 0 ? -low : FRAME_PX - 1 - high);
  const x = last.x < 0 ? left : onCanvas(left, first.x, last.x);
  const y = last.y < 0 ? top : onCanvas(top, first.y, last.y);
  const shownLeft = Math.max(0, x);
  const shownTop = Math.max(0, y);
  const shown = await sharp(scaled)
    .extract({ left: shownLeft - x, top: shownTop - y, width: Math.min(FRAME_PX, x + side) - shownLeft, height: Math.min(FRAME_PX, y + side) - shownTop })
    .toBuffer();
  return sharp({ create: { width: FRAME_PX, height: FRAME_PX, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } }).composite([{ input: shown, left: shownLeft, top: shownTop }]).png().toBuffer();
}

// Cuts cells out of a sheet as frames, lined up with the fitted main pose. A cell that left its place on purpose (a
// body thrown through the air) keeps where it is, at the sheet's scale. Cells listed only to help find the scale, like
// spare ones, are still returned; the caller drops them.
export async function cutCells(sheet: Buffer, grid: number, main: Buffer, cells: { cell: number; leftItsPlace: boolean }[]): Promise<Buffer[]> {
  const sharp = await loadSharp();
  const raw = await rawOf(sheet);
  const side = raw.width / grid;
  clearHaze(raw, side);
  const { label, pieces } = piecesOf(raw);
  const byCell: Piece[][] = Array.from({ length: grid * grid }, () => []);
  for (const piece of pieces) byCell[cellOfPiece(piece, grid, side)].push(piece);
  const reference = await sharp(main).resize(FRAME_PX, FRAME_PX).png().toBuffer();
  const squares = await Promise.all(cells.map(({ cell }) => cellSquare(raw, label, byCell[cell], cell, grid)));

  let best = { misfit: Infinity, scale: 1 };
  for (let i = 0; i < cells.length; i++) {
    if (cells[i].leftItsPlace) continue;
    const place = await bestPlace(squares[i], reference, SCALES);
    if (place.misfit < best.misfit) best = place;
  }
  const scale = Math.min(MOST_SCALE, Math.max(LEAST_SCALE, best.scale));

  const frames: Buffer[] = [];
  for (let i = 0; i < cells.length; i++) {
    if (cells[i].leftItsPlace) {
      const centre = Math.round((FRAME_PX - Math.round(squares[i].px * scale)) / 2);
      frames.push(await placed(squares[i], scale, centre, centre));
      continue;
    }
    const place = await bestPlace(squares[i], reference, [scale]);
    frames.push((await pinToKey(await placed(squares[i], scale, place.left, place.top), reference)).png);
  }
  return frames;
}
