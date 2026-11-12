import { expect, test } from "vitest";
import { clipMs, frameAt, stageClips } from "./timeline";
import type { Pack } from "./readPack";

const clip = { frames: [4, 4, 7], fps: 2 };

test("a clip's frames in time", () => {
  expect(clipMs(clip)).toBe(1500);
  expect([0, 499, 500, 1000, 1499].map((t) => frameAt(clip, t, false))).toEqual([4, 4, 4, 7, 7]);
  expect(frameAt(clip, 9000, false)).toBe(7);
  expect(frameAt(clip, 1500, true)).toBe(4);
});

const pack: Pack = {
  name: "x",
  frames: [],
  clips: { a: clip, b: clip, c: clip },
  stages: [{ from: 0, idle: "a", hit: "b" }, { from: 0.5, idle: "a", enter: "c" }, { from: 1, idle: "a" }],
  thrown: null,
  thrower: null,
};

test("a stage offers its idle, and its hit and enter when it has them", () => {
  expect(stageClips(pack, 0)).toEqual([{ label: "Idle", clip: "a", loop: true }, { label: "Hit", clip: "b", loop: false }]);
  expect(stageClips(pack, 1)).toEqual([{ label: "Idle", clip: "a", loop: true }, { label: "Enter", clip: "c", loop: false }]);
  expect(stageClips(pack, 2)).toEqual([{ label: "Idle", clip: "a", loop: true }]);
  expect(stageClips(pack, 9)).toEqual([]);
});
