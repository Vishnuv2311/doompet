import { expect, test } from "vitest";
import type { SubmissionView } from "../../../functions/src/adminTypes";
import { approveInput, fixFor, fixInput, reasonLabel, REASONS, shelfOptions } from "./decision";

const sub = { id: "s1", name: "Cat", idea: "A cat", sets: [], rank: 0 } as unknown as SubmissionView;
test("an untouched approval sends only the decision", () => expect(approveInput(sub, { name: "Cat", idea: "A cat", sets: [], rank: "0" })).toEqual({ id: "s1", status: "approved" }));
test("an approval sends what changed", () => expect(approveInput(sub, { name: "Wet Cat", idea: "A cat", sets: ["animals"], rank: "3" })).toEqual({ id: "s1", status: "approved", name: "Wet Cat", sets: ["animals"], rank: 3 }));
test("a rank that isn't a whole number stops it", () => expect(approveInput(sub, { name: "Cat", idea: "A cat", sets: [], rank: "1.5" })).toEqual({ problem: "Rank is a whole number." }));
test("each publish problem has its fix", () => {
  expect(fixFor("name").action).toBe("edit");
  expect(fixFor("not_checked").action).toBe("requeue-checking");
  expect(fixFor("no_handle").action).toBe("requeue-waiting");
  expect(fixFor("broken").action).toBe("refuse");
});
test("a shelf the config no longer has is listed, checked, so it can be cleared", () => {
  const shelves = [{ id: "animals", label: "Animals" }];
  expect(shelfOptions(shelves, ["gone", "animals"])).toEqual([
    { id: "animals", label: "Animals" },
    { id: "gone", label: "gone (not a shelf any more)" },
  ]);
  expect(shelfOptions(shelves, [])).toEqual([{ id: "animals", label: "Animals" }]);
});
test("a fix for shelves always sends the shelves, and never a status", () => {
  const stuck = { ...sub, sets: ["gone"], publishProblem: "sets" } as unknown as SubmissionView;
  expect(fixInput(stuck, { name: "Cat", idea: "A cat", sets: ["gone"], rank: "0" })).toEqual({ id: "s1", sets: ["gone"] });
  expect(fixInput(stuck, { name: "Cat", idea: "A cat", sets: [], rank: "0" })).toEqual({ id: "s1", sets: [] });
  expect(fixInput(sub, { name: "Cat", idea: "A cat", sets: [], rank: "0" })).toEqual({ id: "s1" });
});
test("a refusal reason shows its label", () => {
  expect(reasonLabel("real_person_no_consent")).toBe("A real person without consent");
  expect(reasonLabel("odd")).toBe("odd");
});
test("the reasons are the contract's", () => expect(REASONS.map((r) => r.value)).toEqual(["copied", "real_person_no_consent", "sexual", "violent", "hate", "broken", "other"]));
