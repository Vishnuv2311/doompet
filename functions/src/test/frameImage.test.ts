import assert from "node:assert/strict";
import { test } from "node:test";
import sharp from "sharp";
import { align, bordersClear, FRAME_PX, toFrameWebp, visibleBox } from "../frameImage";

// A transparent 1024 px picture with one opaque rectangle
function rect(w: number, h: number, x: number, y: number): Promise<Buffer> {
  const svg = `<svg width="1024" height="1024"><rect x="${x}" y="${y}" width="${w}" height="${h}" fill="#cc4422"/></svg>`;
  return sharp(Buffer.from(svg)).png().toBuffer();
}

test("a fully transparent border passes, a white patch on the edge fails", async () => {
  assert.equal(await bordersClear(await rect(400, 400, 312, 312)), true);
  assert.equal(await bordersClear(await rect(200, 1024, 0, 0)), false);
});

test("art that only touches one edge a little still passes", async () => {
  assert.equal(await bordersClear(await rect(50, 300, 487, 724)), true);
});

test("box mode moves and scales a small drift to the source's visible box", async () => {
  const source = await rect(400, 400, 312, 312);
  const box = await visibleBox(await align(await rect(416, 416, 340, 300), source, "box"));
  const want = { left: 312, top: 312, width: 400, height: 400 };
  for (const k of ["left", "top", "width", "height"] as const) assert.ok(Math.abs(box![k] - want[k]) <= 2, `${k}: ${box![k]}`);
});

test("box mode keeps the aspect ratio of a small drift", async () => {
  const wide = await visibleBox(await align(await rect(416, 400, 300, 300), await rect(400, 400, 312, 312), "box"));
  assert.ok(Math.abs(wide!.width / wide!.height - 1.04) < 0.01, JSON.stringify(wide));
});

// Real frames: a raised or lowered head changes the box a lot, and fitting it shrank the bird and lifted its feet
test("box mode treats a real change of shape as a pose, and moves it without scaling", async () => {
  const box = await visibleBox(await align(await rect(600, 200, 50, 100), await rect(400, 400, 312, 312), "box"));
  assert.deepEqual(box, { left: 212, top: 512, width: 600, height: 200 });
});

test("base mode moves only: bottom-centre matches, the size doesn't change", async () => {
  const source = await rect(400, 400, 312, 312);
  const box = await visibleBox(await align(await rect(600, 200, 50, 100), source, "base"));
  assert.deepEqual(box, { left: 212, top: 512, width: 600, height: 200 });
});

test("base mode lines up the feet, so a head leaning out doesn't slide them", async () => {
  const source = await rect(200, 400, 400, 300);
  const svg = `<svg width="1024" height="1024"><rect x="420" y="320" width="200" height="400" fill="#c42"/><rect x="220" y="320" width="200" height="100" fill="#c42"/></svg>`;
  const box = await visibleBox(await align(await sharp(Buffer.from(svg)).png().toBuffer(), source, "base"));
  assert.ok(Math.abs(box!.left - 200) <= 1, `left ${box!.left}`);
  assert.equal(box!.top + box!.height, 700);
});

test("art moved past the edge is clipped, not an error", async () => {
  const box = await visibleBox(await align(await rect(1000, 100, 0, 0), await rect(100, 100, 0, 900), "base"));
  assert.equal(box!.top, 900);
  assert.equal(box!.left, 0);
  assert.ok(box!.width < 1000);
});

test("none returns the same bytes", async () => {
  const png = await rect(100, 100, 0, 0);
  assert.equal(await align(png, await rect(50, 50, 500, 500), "none"), png);
});

test("an empty frame comes back unchanged instead of throwing", async () => {
  const empty = await rect(0, 0, 0, 0);
  assert.equal(await align(empty, await rect(50, 50, 500, 500), "box"), empty);
  assert.equal(await align(await rect(50, 50, 500, 500), empty, "box").then((b) => b.length > 0), true);
});

test("toFrameWebp gives a 384 px RIFF/WEBP with alpha", async () => {
  const webp = await toFrameWebp(await rect(400, 400, 312, 312));
  assert.equal(webp.toString("latin1", 0, 4), "RIFF");
  assert.equal(webp.toString("latin1", 8, 12), "WEBP");
  const meta = await sharp(webp).metadata();
  assert.equal(meta.width, FRAME_PX);
  assert.equal(meta.height, FRAME_PX);
  assert.equal(meta.hasAlpha, true);
});
