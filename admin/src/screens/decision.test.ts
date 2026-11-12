import { expect, test } from "vitest";
import type { SubmissionView } from "../../../functions/src/adminTypes";
import { approveInput, fixFor, REASONS } from "./decision";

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
test("the reasons are the contract's", () => expect(REASONS.map((r) => r.value)).toEqual(["copied", "real_person_no_consent", "sexual", "violent", "hate", "broken", "other"]));
