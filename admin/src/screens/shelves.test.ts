import { describe, expect, test } from "vitest";
import type { ListingView } from "../../../functions/src/adminTypes";
import { move, shelfId, shelfProblem, usedBy } from "./shelves";

describe("shelves", () => {
  test("a shelf's id comes from its label", () => {
    expect(shelfId("Wild Animals!")).toBe("wild-animals");
    expect(shelfId("  Cars  ")).toBe("cars");
    expect(shelfId("x".repeat(50)).length).toBe(30);
  });
  test("a cut id never ends in a dash", () => {
    expect(shelfId("a".repeat(29) + " bbb")).toBe("a".repeat(29));
  });
  test("a label with no letters or digits gives no id", () => expect(shelfId("!!!")).toBe(""));
  test("moving a shelf renumbers them", () =>
    expect(move([{ id: "a", label: "A", order: 1 }, { id: "b", label: "B", order: 5 }], "b", -1)).toEqual([{ id: "b", label: "B", order: 1 }, { id: "a", label: "A", order: 2 }]));
  test("moving the first one up keeps the order and renumbers 1..n", () => {
    const list = [{ id: "a", label: "A", order: 1 }, { id: "b", label: "B", order: 5 }];
    expect(move(list, "a", -1)).toEqual([{ id: "a", label: "A", order: 1 }, { id: "b", label: "B", order: 2 }]);
  });
  test("moving the last one down changes nothing", () => {
    const list = [{ id: "a", label: "A", order: 1 }, { id: "b", label: "B", order: 2 }];
    expect(move(list, "b", 1)).toEqual(list);
  });
  test("moving an unknown id changes nothing", () => {
    const list = [{ id: "a", label: "A", order: 1 }];
    expect(move(list, "zzz", 1)).toEqual(list);
  });
  test("how many live listings a shelf holds", () =>
    expect(usedBy([{ sets: ["a", "b"] }, { sets: ["a"] }] as ListingView[])).toEqual({ a: 2, b: 1 }));
  describe("shelfProblem", () => {
    const taken = ["animals", "cars"];
    test("a good new name has no problem", () => expect(shelfProblem("Vehicles", taken)).toBeNull());
    test("an empty name, or one with no letters or digits, is refused", () => {
      expect(shelfProblem("   ", taken)).toMatch(/letters or digits/);
      expect(shelfProblem("!!!", taken)).toMatch(/letters or digits/);
    });
    test("all and rest are reserved", () => {
      expect(shelfProblem("All", taken)).toBe("That name can't be used.");
      expect(shelfProblem("rest", taken)).toBe("That name can't be used.");
    });
    test("a name whose id is already saved is refused", () => expect(shelfProblem("Animals!", taken)).toBe("That shelf is already there."));
    test("a name whose id matches a shelf just added is refused", () => expect(shelfProblem("cars", [...taken, "vehicles"])).toBe("That shelf is already there."));
    test("a name over 30 characters is refused", () => expect(shelfProblem("y ".repeat(16), taken)).toMatch(/at most 30/));
  });
});
