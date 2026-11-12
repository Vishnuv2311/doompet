import { describe, expect, test } from "vitest";
import type { ThreadView } from "../../../functions/src/adminTypes";
import { appendPage, inTab, kindLabel, lastWriter, phoneLine } from "./threadList";

const t = (id: string, status: string, over: Partial<ThreadView> = {}): ThreadView => ({
  id, kind: "bug", status, lastFrom: "user", appVersion: "2.0", sdk: 36, model: "Pixel 8", createdAt: 1, lastAt: 2, canPush: true, ...over,
});

describe("threads", () => {
  test("kinds have plain labels, unknown ones are Other", () => {
    expect(kindLabel("bug")).toBe("Bug");
    expect(kindLabel("idea")).toBe("Idea");
    expect(kindLabel("other")).toBe("Other");
    expect(kindLabel("zzz")).toBe("Other");
  });
  test("tabs filter by status, All keeps everything", () => {
    const list = [t("a", "new"), t("b", "read"), t("c", "done")];
    expect(inTab(list, "new").map((x) => x.id)).toEqual(["a"]);
    expect(inTab(list, "read").map((x) => x.id)).toEqual(["b"]);
    expect(inTab(list, "done").map((x) => x.id)).toEqual(["c"]);
    expect(inTab(list, "all")).toHaveLength(3);
  });
  test("a next page is added without repeating a thread", () => {
    const merged = appendPage([t("a", "new"), t("b", "new")], [t("b", "new"), t("c", "new")]);
    expect(merged.map((x) => x.id)).toEqual(["a", "b", "c"]);
  });
  test("who wrote last", () => {
    expect(lastWriter("user")).toBe("They wrote last");
    expect(lastWriter("dev")).toBe("You wrote last");
  });
  test("phone details", () => expect(phoneLine(t("a", "new"))).toBe("App 2.0 · Android API 36 · Pixel 8"));
});
