import { describe, expect, test } from "vitest";
import type { SceneReportView } from "../../../functions/src/adminTypes";
import { inReportTab, newSinceLine, reportReasonLabel, reportTally } from "./sceneReportList";

const r = (jobId: string, reviewed: boolean, at = 1): SceneReportView => ({
  jobId, reason: "other", count: 1, reasons: { other: 1 }, anonCount: 0, anonReasons: {}, at, reviewed, newSinceReview: 0, gone: false, description: null, style: null, pack: null,
});

describe("scene reports", () => {
  test("tabs split by reviewed, newest first", () => {
    const list = [r("a", false, 1), r("b", true, 5), r("c", false, 9)];
    expect(inReportTab(list, "review").map((x) => x.jobId)).toEqual(["c", "a"]);
    expect(inReportTab(list, "reviewed").map((x) => x.jobId)).toEqual(["b"]);
  });
  test("a report reported again after review is back in To review, saying how many are new", () => {
    const reopened = { ...r("d", false, 3), newSinceReview: 2 };
    expect(inReportTab([reopened], "review").map((x) => x.jobId)).toEqual(["d"]);
    expect(newSinceLine(reopened)).toBe("2 new reports since you reviewed it");
    expect(newSinceLine({ ...reopened, newSinceReview: 1 })).toBe("1 new report since you reviewed it");
    expect(newSinceLine(r("e", false))).toBeNull();
  });
  test("labels cover the app's reasons, unknown ones show as they are", () => {
    expect(reportReasonLabel("real_person")).toBe("A real person");
    expect(reportReasonLabel("sexual")).toBe("Sexual");
    expect(reportReasonLabel("violent")).toBe("Violent");
    expect(reportReasonLabel("copied")).toBe("Copied");
    expect(reportReasonLabel("zzz")).toBe("zzz");
  });
  test("the tally puts the most common first and skips zeros", () => {
    expect(reportTally({ other: 1, sexual: 3, hate: 0 })).toBe("3 sexual, 1 other");
    expect(reportTally({})).toBe("");
    // The market's reports take the same six reasons as the app's scene reports
    expect(reportTally({ real_person: 2, other: 1 })).toBe("2 a real person, 1 other");
  });
});
