import assert from "node:assert/strict";
import { test } from "node:test";
import sharp from "sharp";
import { FRAME_PX } from "../frameImage";
import { cutCells, fitted, pinToKey, readSheet, startingSheet } from "../frameSheet";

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

// A solid figure with a big faint cloud behind it, as the model drew frame 8 of a real vase
const clouded = (body: string) => pictureOf(SIDE, SIDE, `<rect x="100" y="100" width="800" height="500" fill="#fff" fill-opacity="0.11"/>${body}`);
const fittedAt = (at: number) => Math.round(SIDE / 2 + (at - SIDE / 2) * 0.87);

test("fitted clears a big faint cloud", async () => {
  const out = await fitted(await clouded(`<rect x="362" y="362" width="300" height="300" ${RED}/>`));
  assert.equal(await alphaAt(out, fittedAt(800), fittedAt(200)), 0);
});

test("fitted clears a big faint cloud right up to the drawing", async () => {
  const out = await fitted(await clouded(`<rect x="362" y="362" width="300" height="300" ${RED}/>`));
  assert.equal(await alphaAt(out, fittedAt(512), fittedAt(352)), 0);
  assert.ok((await alphaAt(out, fittedAt(512), fittedAt(512))) > 250);
});

test("fitted clears a more solid halo", async () => {
  const out = await fitted(await pictureOf(SIDE, SIDE, `<rect x="262" y="262" width="500" height="500" fill="#ccc" fill-opacity="0.4"/><rect x="362" y="362" width="300" height="300" ${RED}/>`));
  assert.equal(await alphaAt(out, fittedAt(300), fittedAt(300)), 0);
  assert.equal(await alphaAt(out, fittedAt(512), fittedAt(352)), 0);
});

test("fitted clears the soft edge a cloud leaves on the drawing", async () => {
  const halo = `<rect x="262" y="262" width="500" height="500" fill="#ccc" fill-opacity="0.4"/>`;
  const edge = `<rect x="358" y="358" width="308" height="308" fill="#ccc" fill-opacity="0.7"/>`;
  const out = await fitted(await pictureOf(SIDE, SIDE, `${halo}${edge}<rect x="362" y="362" width="300" height="300" ${RED}/>`));
  // Shrinking blends a trace of the drawing's edge in here; the soft edge itself would be about 178
  assert.ok((await alphaAt(out, fittedAt(512), fittedAt(360))) < 16);
  assert.ok((await alphaAt(out, fittedAt(512), fittedAt(372))) > 250);
});

test("fitted keeps a soft edge when there's no cloud", async () => {
  const out = await fitted(await pictureOf(SIDE, SIDE, `<rect x="358" y="358" width="308" height="308" fill="#ccc" fill-opacity="0.7"/><rect x="362" y="362" width="300" height="300" ${RED}/>`));
  assert.ok((await alphaAt(out, fittedAt(512), fittedAt(360))) > 100);
});

test("fitted keeps a whole figure drawn see-through", async () => {
  const out = await fitted(await pictureOf(SIDE, SIDE, `<rect x="212" y="212" width="600" height="600" ${RED} fill-opacity="0.35"/>`));
  assert.ok((await alphaAt(out, fittedAt(512), fittedAt(512))) > 60);
});

test("fitted keeps a see-through window the drawing encloses", async () => {
  const out = await fitted(await pictureOf(SIDE, SIDE, `<rect x="212" y="212" width="600" height="600" ${RED}/><rect x="312" y="312" width="400" height="400" fill="#000" style="mix-blend-mode:normal"/>`).then(async (solid) => {
    const { data, info } = await sharp(solid).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
    for (let y = 312; y < 712; y++) for (let x = 312; x < 712; x++) data[(y * info.width + x) * 4 + 3] = 90;
    return sharp(data, { raw: { width: info.width, height: info.height, channels: 4 } }).png().toBuffer();
  }));
  assert.ok((await alphaAt(out, fittedAt(512), fittedAt(512))) > 80);
});

test("fitted keeps something half see-through", async () => {
  const out = await fitted(await pictureOf(SIDE, SIDE, `<rect x="212" y="212" width="600" height="600" fill="#fff" fill-opacity="0.5"/>`));
  assert.ok((await alphaAt(out, fittedAt(512), fittedAt(512))) > 100);
});

test("fitted keeps a thin faint line", async () => {
  const out = await fitted(await pictureOf(SIDE, SIDE, `<rect x="362" y="362" width="300" height="300" ${RED}/><rect x="100" y="200" width="800" height="4" fill="#fff" fill-opacity="0.15"/>`));
  assert.ok((await alphaAt(out, fittedAt(500), fittedAt(202))) > 16);
});

test("fitted keeps a small faint puff", async () => {
  const out = await fitted(await pictureOf(SIDE, SIDE, `<rect x="362" y="362" width="300" height="300" ${RED}/><rect x="100" y="100" width="70" height="70" fill="#fff" fill-opacity="0.15"/>`));
  assert.ok((await alphaAt(out, fittedAt(135), fittedAt(135))) > 16);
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

// Cutting. At FRAME_PX a 3x3 cell's side is 384 px, so a 145 px figure becomes about 163 px, and so does the main pose.

const near = (actual: number, expected: number, within: number) => assert.ok(Math.abs(actual - expected) <= within, `${actual} isn't within ${within} of ${expected}`);
const stay = (cell: number) => ({ cell, leftItsPlace: false });

async function mostAlpha(png: Buffer, x0: number, y0: number, x1: number, y1: number) {
  const { data, info } = await sharp(png).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  let most = 0;
  for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) most = Math.max(most, data[(y * info.width + x) * 4 + 3]);
  return most;
}

test("a frame is frame-sized", async () => {
  const [frame] = await cutCells(await sheetOf(3, (_, side) => centred(side, 145)), 3, await mainPose(), [stay(0)]);
  const { width, height } = await sharp(frame).metadata();
  assert.deepEqual([width, height], [FRAME_PX, FRAME_PX]);
});

test("a shifted cell lands on the main pose", async () => {
  const main = await mainPose();
  const shifted = (cell: number, side: number) => `<rect x="${(side - 145) / 2 + (cell === 0 ? 12 : 0)}" y="${(side - 145) / 2 + (cell === 0 ? 12 : 0)}" width="145" height="145" ${RED}/>`;
  const [frame] = await cutCells(await sheetOf(3, shifted), 3, main, [stay(0)]);
  const box = await boxOf(frame);
  const target = await boxOf(await sharp(main).resize(FRAME_PX).png().toBuffer());
  near(box.left, target.left, 2);
  near(box.top, target.top, 2);
});

test("cells come back in the order asked for", async () => {
  const main = await mainPose();
  const sheet = await sheetOf(3, (cell, side) => (cell === 8 ? `<rect x="20" y="130" width="300" height="80" ${RED}/>` : centred(side, 145)));
  const [wide, calm] = await cutCells(sheet, 3, main, [stay(8), stay(0)]);
  assert.ok((await boxOf(wide)).width > 300);
  near((await boxOf(calm)).width, 163, 4);
});

test("a figure crossing its cell line by 20 px stays whole", async () => {
  const crossing = (cell: number, side: number) => (cell === 0 ? `<rect x="${side - 125}" y="${(side - 145) / 2}" width="145" height="145" ${RED}/>` : centred(side, 145));
  // The other cell gives the sheet its scale: a cell this far off is no guide
  const [frame] = await cutCells(await sheetOf(3, crossing), 3, await mainPose(), [stay(0), stay(4)]);
  near((await boxOf(frame)).width, 163, 3);
});

test("what the next cell drew doesn't show in this one", async () => {
  const [frame] = await cutCells(await sheetOf(3, (_, side) => centred(side, 145)), 3, await mainPose(), [stay(0)]);
  assert.equal(await mostAlpha(frame, 376, 150, 383, 230), 0);
});

test("a far tiny speck goes", async () => {
  const body = (cell: number, side: number) => centred(side, 145) + (cell === 0 ? `<rect x="10" y="10" width="10" height="10" ${RED}/>` : "");
  const [frame] = await cutCells(await sheetOf(3, body), 3, await mainPose(), [stay(0)]);
  assert.equal(await mostAlpha(frame, 0, 0, 40, 40), 0);
});

test("a nearby motion line stays", async () => {
  // 8 px from the figure's right edge, which is at about 243 px in the cell
  const body = (cell: number, side: number) => centred(side, 145) + (cell === 0 ? `<rect x="251" y="130" width="4" height="80" fill="#000"/>` : "");
  const [frame] = await cutCells(await sheetOf(3, body), 3, await mainPose(), [stay(0)]);
  assert.ok((await mostAlpha(frame, 278, 170, 292, 200)) > 96);
});

test("faint haze far from the figure is cleared", async () => {
  const body = (cell: number, side: number) => centred(side, 145) + (cell === 0 ? `<rect x="5" y="5" width="60" height="60" fill="#000" fill-opacity="0.2"/>` : "");
  const [frame] = await cutCells(await sheetOf(3, body), 3, await mainPose(), [stay(0)]);
  assert.equal(await mostAlpha(frame, 0, 0, 60, 60), 0);
});

test("a big faint cloud in a cell goes, right up to the figure", async () => {
  const main = await fitted(await pictureOf(SIDE, SIDE, `<rect x="362" y="362" width="300" height="300" ${RED}/>`));
  const sheet = await sheetOf(3, (_, side) => `<rect x="20" y="20" width="${side - 40}" height="${side - 40}" fill="#fff" fill-opacity="0.11"/>${centred(side, 150)}`);
  const [frame] = await cutCells(sheet, 3, main, [{ cell: 4, leftItsPlace: true }]);
  assert.equal(await alphaAt(frame, FRAME_PX / 2, 100), 0);
});

test("one scale for the sheet, from the best-fitting cell", async () => {
  // Calm cells drawn at 96%, and one big pose that would fool a search of its own
  const body = (cell: number, side: number) => (cell === 8 ? `<rect x="20" y="120" width="300" height="100" ${RED}/>` : centred(side, 139));
  const [calm, big] = await cutCells(await sheetOf(3, body), 3, await mainPose(), [stay(0), stay(8)]);
  near((await boxOf(calm)).width, 163, 5);
  // 300 px x 1.125 to the frame's scale x 1.04 for the calm cells
  near((await boxOf(big)).width, 351, 6);
});

test("lining up never pushes a pose off the canvas", async () => {
  // A wide pose just fits the frame, and its best match with the main pose would slide it past the edge
  const body = (cell: number, side: number) => (cell === 8 ? `<rect x="5" y="130" width="330" height="60" ${RED}/>` : centred(side, 145));
  const [, wide] = await cutCells(await sheetOf(3, body), 3, await mainPose(), [stay(0), stay(8)]);
  near((await boxOf(wide)).width, 371, 3);
});

test("the scale goes no higher than 1.04", async () => {
  const [frame] = await cutCells(await sheetOf(3, (_, side) => centred(side, 101)), 3, await mainPose(), [stay(0)]);
  assert.ok((await boxOf(frame)).width <= 120, String((await boxOf(frame)).width));
});

test("the scale goes no lower than 0.92", async () => {
  const [frame] = await cutCells(await sheetOf(3, (_, side) => centred(side, 188)), 3, await mainPose(), [stay(0)]);
  assert.ok((await boxOf(frame)).width >= 192, String((await boxOf(frame)).width));
});

test("a cell that left its place gets no shift of its own", async () => {
  const off = (cell: number, side: number) => (cell === 0 ? `<rect x="${(side - 145) / 2 + 20}" y="${(side - 145) / 2}" width="145" height="145" ${RED}/>` : centred(side, 145));
  const [frame] = await cutCells(await sheetOf(3, off), 3, await mainPose(), [{ cell: 0, leftItsPlace: true }, stay(1)]);
  near((await boxOf(frame)).left, 133, 3);
});

test("a cell that left its place isn't pinned", async () => {
  const main = await mainPose();
  const shade = (cell: number, side: number) => (cell === 0 ? `<rect x="${(side - 145) / 2}" y="${(side - 145) / 2}" width="145" height="145" fill="#2a7"/>` : centred(side, 145));
  const [frame] = await cutCells(await sheetOf(3, shade), 3, main, [{ cell: 0, leftItsPlace: true }, stay(1)]);
  const { data } = await sharp(frame).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  const middle = (FRAME_PX / 2) * FRAME_PX * 4 + (FRAME_PX / 2) * 4;
  assert.deepEqual([...data.subarray(middle, middle + 3)], [0x22, 0xaa, 0x77]);
});

// Pinning

const pixel = async (png: Buffer, x: number, y: number) => {
  const { data, info } = await sharp(png).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  const at = (y * info.width + x) * 4;
  return [...data.subarray(at, at + 4)];
};
const frameOf = (body: string) => pictureOf(FRAME_PX, FRAME_PX, body);

// A body with an eye. The cell's body sits 1 px over, as a redrawn one does.
const eyed = (dx: number, eye: string) => frameOf(`<rect x="${50 + dx}" y="50" width="280" height="280" fill="#888"/><circle cx="150" cy="120" r="14" fill="${eye}"/>`);

test("a small change keeps the key's own pixels everywhere else", async () => {
  const key = await eyed(0, "#f80");
  const { png, pinned } = await pinToKey(await eyed(1, "#08f"), key);
  assert.equal(pinned, true);
  assert.deepEqual(await pixel(png, 300, 300), await pixel(key, 300, 300));
  // The key's edge, where the cell's body doesn't reach
  assert.deepEqual(await pixel(png, 50, 300), await pixel(key, 50, 300));
});

test("the change itself comes from the cell", async () => {
  const cell = await eyed(1, "#08f");
  const { png } = await pinToKey(cell, await eyed(0, "#f80"));
  assert.deepEqual(await pixel(png, 150, 120), await pixel(cell, 150, 120));
});

// A body with a head that moves from one side to the other
const headed = (headX: number) => frameOf(`<rect x="40" y="170" width="300" height="170" fill="#888"/><circle cx="${headX}" cy="100" r="40" fill="#567"/>`);

test("no ghost of what moved", async () => {
  const { png, pinned } = await pinToKey(await headed(300), await headed(80));
  assert.equal(pinned, true);
  assert.equal((await pixel(png, 80, 100))[3], 0);
  assert.ok((await pixel(png, 300, 100))[3] > 250);
});

// Sharp runs threshold before blur whatever order they're called in, which once made a wide soft mask: old and new blended
test("nothing moved leaves a soft ring of itself", async () => {
  const { png } = await pinToKey(await headed(300), await headed(80));
  assert.ok((await pixel(png, 80 - 38, 100))[3] < 8, "the old head's edge shows through");
  assert.ok((await pixel(png, 80 + 38, 100))[3] < 8, "the old head's edge shows through");
});

test("the mask has only a thin soft edge", async () => {
  const key = await headed(80);
  const cell = await headed(300);
  const [a, b, c] = await Promise.all([key, cell, (await pinToKey(cell, key)).png].map((p) => sharp(p).ensureAlpha().raw().toBuffer()));
  let blended = 0;
  let drawn = 0;
  for (let i = 0; i < c.length; i += 4) {
    if (a[i + 3] > 96 || b[i + 3] > 96) drawn++;
    const off = (d: Buffer) => Math.abs(c[i + 3] - d[i + 3]) > 8;
    if (off(a) && off(b)) blended++;
  }
  assert.ok(blended / drawn < 0.02, String(blended / drawn));
});

test("new thin ink away from the drawing counts as change", async () => {
  const line = `<rect x="350" y="200" width="2" height="60" fill="#000"/>`;
  const key = await frameOf(`<rect x="40" y="170" width="300" height="170" fill="#888"/>`);
  const { png, pinned } = await pinToKey(await frameOf(`<rect x="40" y="170" width="300" height="170" fill="#888"/>${line}`), key);
  assert.equal(pinned, true);
  assert.ok((await pixel(png, 350, 230))[3] > 96);
});

test("drift along outlines doesn't count as change", async () => {
  const { share } = await pinToKey(await eyed(2, "#f80"), await eyed(0, "#f80"));
  assert.ok(share < 0.05, String(share));
});

test("a big change is left whole", async () => {
  const cell = await frameOf(`<rect x="20" y="20" width="340" height="340" fill="#2a7"/>`);
  const { png, pinned } = await pinToKey(cell, await frameOf(`<rect x="150" y="150" width="80" height="80" fill="#888"/>`));
  assert.equal(pinned, false);
  assert.ok(png.equals(cell));
});
