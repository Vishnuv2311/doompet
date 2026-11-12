import { describe, expect, test } from "vitest";
import type { SceneReportView } from "../../../functions/src/adminTypes";
import { inReportTab, sceneReasonLabel, sceneTally } from "./sceneReportList";

const r = (jobId: string, reviewed: boolean, at = 1): SceneReportView => ({
  jobId, reason: "other", count: 1, reasons: { other: 1 }, anonCount: 0, anonReasons: {}, at, reviewed, gone: false, description: null, style: null, pack: null,
});

describe("scene reports", () => {
  test("tabs split by reviewed, newest first", () => {
    const list = [r("a", false, 1), r("b", true, 5), r("c", false, 9)];
    expect(inReportTab(list, "review").map((x) => x.jobId)).toEqual(["c", "a"]);
    expect(inReportTab(list, "reviewed").map((x) => x.jobId)).toEqual(["b"]);
  });
  test("labels cover the app's reasons, unknown ones show as they are", () => {
    expect(sceneReasonLabel("real_person")).toBe("A real person");
    expect(sceneReasonLabel("copied")).toBe("Copied");
    expect(sceneReasonLabel("zzz")).toBe("zzz");
  });
  test("the tally puts the most common first and skips zeros", () => {
    expect(sceneTally({ other: 1, sexual: 3, hate: 0 })).toBe("3 sexual, 1 other");
    expect(sceneTally({})).toBe("");
  });
});
