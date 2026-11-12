import { describe, expect, test } from "vitest";
import { flagsByFrame, frameLabel } from "./frameFlags";

const names = ["f000.webp", "f001.webp", "f002.webp"];

describe("flagged frames", () => {
  test("a frame is found by its file name and numbered from 1", () => {
    expect(frameLabel("f001.webp", names)).toBe("Frame 2");
    expect(frameLabel("f000.webp", names)).toBe("Frame 1");
  });
  test("a frame the pack doesn't have is shown by its name", () => {
    expect(frameLabel("f009.webp", names)).toBe("Frame f009.webp");
    expect(frameLabel("f001.webp")).toBe("Frame f001.webp");
  });
  test("each frame gets its own flags in plain words", () => {
    const at = flagsByFrame([{ frame: "f002.webp", flag: "violence" }, { frame: "f000.webp", flag: "flagged" }, { frame: "gone.webp", flag: "flagged" }], names);
    expect(at).toEqual([["flagged"], [], ["violence only"]]);
  });
});
