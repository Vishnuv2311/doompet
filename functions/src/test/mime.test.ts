import assert from "node:assert/strict";
import { test } from "node:test";
import { imageType } from "../mime";

test("image type comes from the first bytes, and anything else is rejected", () => {
  assert.equal(imageType(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])), "image/png");
  assert.equal(imageType(Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00])), "image/jpeg");
  assert.equal(imageType(Buffer.concat([Buffer.from("RIFF"), Buffer.alloc(4), Buffer.from("WEBPVP8 ")])), "image/webp");
  assert.throws(() => imageType(Buffer.from("GIF89a")));
  assert.throws(() => imageType(Buffer.alloc(0)));
});
