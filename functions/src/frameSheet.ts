// What the server does with a sprite sheet: many frames drawn on one image, so one image pays for all of them. A sheet
// is an edit of a starting sheet, its main pose in every cell, which sets where each copy sits and how big it is.

// Loaded on first use, as in frameImage.ts: a native module that fails mustn't take functions that never touch a picture
const loadSharp = () => import("sharp").then((m) => m.default);

// A main pose takes this share of its canvas, so a pose has room to reach past it
export const CELL_FILL = 0.87;
const SHEET_PX = 1024;
// A pixel counts as drawn above this alpha
const DRAWN_ALPHA = 96;
// The model leaves a faint haze round what it draws
const FAINT_ALPHA = 16;
const SOLID_ALPHA = 250;
// A cell holds at least this share of what its main pose has in a cell, whatever shape it's in
const LEAST_SHARE_OF_MAIN = 0.3;
// A figure may cross a line between cells by a little; an opaque patch or merged figures fill far more of them
const MOST_SOLID_ON_LINES = 0.05;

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

function piecesOf({ data, width, height }: Raw): { label: Int32Array; pieces: Piece[] } {
  const total = width * height;
  const label = new Int32Array(total).fill(-1);
  const pieces: Piece[] = [];
  const stack = new Int32Array(total);
  for (let start = 0; start < total; start++) {
    if (label[start] !== -1 || data[start * 4 + 3] <= DRAWN_ALPHA) continue;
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
        if (next >= 0 && label[next] === -1 && data[next * 4 + 3] > DRAWN_ALPHA) {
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

async function withoutFaint(png: Buffer): Promise<Buffer> {
  const raw = await rawOf(png);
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

