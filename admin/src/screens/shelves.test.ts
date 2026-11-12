import { describe, expect, test } from "vitest";
import type { ListingView } from "../../../functions/src/adminTypes";
import { move, shelfId, usedBy } from "./shelves";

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
  test("moving the first one up changes nothing", () => {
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
});
