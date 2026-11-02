import assert from "node:assert/strict";
import { test } from "node:test";
import sharp from "sharp";
import { fitted, readSheet, startingSheet } from "../frameSheet";

const SIDE = 1024;
const RED = 'fill="#c42"';

const pictureOf = (width: number, height: number, body: string) => sharp(Buffer.from(`<svg width="${width}" height="${height}">${body}</svg>`)).png().toBuffer();

// A sheet with what `draw` gives for each cell, drawn at that cell's place
function sheetOf(grid: number, draw: (cell: number, side: number) => string): Promise<Buffer> {
  const side = SIDE / grid;
  const cells = Array.from({ length: grid * grid }, (_, i) => `<g transform="translate(${(i % grid) * side} ${Math.floor(i / grid) * side})">${draw(i, side)}</g>`);
  return pictureOf(SIDE, SIDE, cells.join(""));
}

// A rect centred in its cell
const centred = (side: number, width: number, height = width) => `<rect x="${(side - width) / 2}" y="${(side - height) / 2}" width="${width}" height="${height}" ${RED}/>`;

const alphaAt = async (png: Buffer, x: number, y: number) => {
  const { data, info } = await sharp(png).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  return data[(y * info.width + x) * info.channels + 3];
};

async function boxOf(png: Buffer) {
  const { data, info } = await sharp(png).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  let left = info.width, right = -1, top = info.height, bottom = -1;
  for (let y = 0; y < info.height; y++) {
    for (let x = 0; x < info.width; x++) {
      if (data[(y * info.width + x) * 4 + 3] <= 96) continue;
      if (x < left) left = x;
      if (x > right) right = x;
      if (y < top) top = y;
      if (y > bottom) bottom = y;
    }
  }
  return { left, top, width: right - left + 1, height: bottom - top + 1 };
}

// A main pose: a 500 px square, which fitted is 435 px, or about 145 px in a cell of a 3x3 sheet
const mainPose = async () => fitted(await pictureOf(SIDE, SIDE, centred(SIDE, 500)));

test("fitted shrinks to 87%, centred, on the same canvas", async () => {
  const png = await fitted(await pictureOf(1000, 1000, centred(1000, 800)));
  const { width, height } = await sharp(png).metadata();
  assert.deepEqual([width, height], [1000, 1000]);
  const box = await boxOf(png);
  assert.ok(Math.abs(box.width - 696) <= 2, String(box.width));
  assert.ok(Math.abs(box.left - 152) <= 2, String(box.left));
  assert.ok(Math.abs(box.top - 152) <= 2, String(box.top));
});

test("fitted clears faint pixels", async () => {
  const png = await fitted(await pictureOf(1000, 1000, `${centred(1000, 400)}<rect x="500" y="100" width="100" height="100" fill="#000" fill-opacity="0.03"/>`));
  assert.equal(await alphaAt(png, 500, 190), 0);
  assert.ok((await alphaAt(png, 500, 500)) > 250);
});

test("a starting sheet is one copy per cell, on a clear 1024 px canvas", async () => {
  const sheet = await startingSheet(await mainPose(), 3);
  const { width, height } = await sharp(sheet).metadata();
  assert.deepEqual([width, height], [1024, 1024]);
  for (const x of [170, 512, 853]) for (const y of [170, 512, 853]) assert.ok((await alphaAt(sheet, x, y)) > 250, `${x},${y}`);
  for (const y of [170, 512, 853]) assert.equal(await alphaAt(sheet, 341, y), 0);
  for (const x of [170, 512, 853]) assert.equal(await alphaAt(sheet, x, 683), 0);
});

test("a good sheet passes", async () => {
  const reading = await readSheet(await sheetOf(3, (_, side) => centred(side, 145)), 3, await mainPose());
  assert.deepEqual(reading.failedCells, []);
  assert.ok(reading.linesSolid < 0.05, String(reading.linesSolid));
});

test("an empty cell fails, and only that cell", async () => {
  const reading = await readSheet(await sheetOf(3, (cell, side) => (cell === 4 ? "" : centred(side, 145))), 3, await mainPose());
  assert.deepEqual(reading.failedCells, [4]);
});

test("a cell drawn far too small fails", async () => {
  const reading = await readSheet(await sheetOf(3, (cell, side) => centred(side, cell === 7 ? 30 : 145)), 3, await mainPose());
  assert.deepEqual(reading.failedCells, [7]);
});

test("a thin subject passes", async () => {
  const dart = await fitted(await pictureOf(SIDE, SIDE, centred(SIDE, 300, 6)));
  const reading = await readSheet(await sheetOf(3, (_, side) => centred(side, 87, 2)), 3, dart);
  assert.deepEqual(reading.failedCells, []);
});

test("a subject in pieces passes", async () => {
  const pieces = (side: number) => [0, 1, 2, 3, 4, 5].map((i) => `<rect x="${10 + (i % 3) * 100}" y="${side / 2 - 100 + (i > 2 ? 110 : 0)}" width="60" height="60" ${RED}/>`).join("");
  const reading = await readSheet(await sheetOf(3, (_, side) => pieces(side)), 3, await mainPose());
  assert.deepEqual(reading.failedCells, []);
});

test("a figure crossing a line by 8 px passes", async () => {
  const crossing = (side: number) => `<rect x="${side - 137}" y="${(side - 145) / 2}" width="145" height="145" ${RED}/>`;
  const reading = await readSheet(await sheetOf(3, (cell, side) => (cell === 0 ? crossing(side) : centred(side, 145))), 3, await mainPose());
  assert.deepEqual(reading.failedCells, []);
});

test("an opaque background fails every cell", async () => {
  const solid = await pictureOf(SIDE, SIDE, `<rect width="${SIDE}" height="${SIDE}" fill="#fff"/>`);
  const reading = await readSheet(solid, 3, await mainPose());
  assert.ok(reading.linesSolid > 0.9, String(reading.linesSolid));
  assert.deepEqual(reading.failedCells, [0, 1, 2, 3, 4, 5, 6, 7, 8]);
});

test("a 2x2 sheet reads the same way", async () => {
  const main = await mainPose();
  assert.deepEqual((await readSheet(await sheetOf(2, (_, side) => centred(side, 218)), 2, main)).failedCells, []);
  assert.deepEqual((await readSheet(await sheetOf(2, (cell, side) => (cell === 3 ? "" : centred(side, 218))), 2, main)).failedCells, [3]);
});
