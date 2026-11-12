import { describe, expect, test } from "vitest";
import { APPS, boxOf, fromForm, toForm } from "./detectorsForm";

describe("detectors form", () => {
  test("an empty document is empty boxes, and sends nothing", () => {
    const f = toForm({});
    expect(Object.values(f).every((v) => v === "")).toBe(true);
    expect(fromForm(f)).toEqual({});
  });
  test("the document survives the form", () => {
    const doc = { instagram: { pager: ["new_pager", "clips_viewer_view_pager"], reelBy: ["Reel by ", "Reel de "] }, facebook: { author: ["%s की रील्स देखें"] } };
    expect(fromForm(toForm(doc))).toEqual(doc);
  });
  test("a label keeps the spaces at its ends, a view id doesn't", () => {
    const f = { ...toForm({}), "youtube.of": " of \n de ", "youtube.recycler": "  reel_recycler  \r\n\r\n" };
    expect(fromForm(f)).toEqual({ youtube: { of: [" of ", " de "], recycler: ["reel_recycler"] } });
  });
  test("an app with every box empty is left out", () => {
    expect(fromForm({ ...toForm({}), "snapchat.viewer": "opera_viewer", "instagram.pager": "\n\n" })).toEqual({ snapchat: { viewer: ["opera_viewer"] } });
  });
  test("a single stored text shows as one line; other things show as empty", () => {
    const f = toForm({ instagram: { pager: "one_name", video: 7, caption: [1, "ok"] }, youtube: "x" });
    expect(f["instagram.pager"]).toBe("one_name");
    expect(f["instagram.video"]).toBe("");
    expect(f["instagram.caption"]).toBe("ok");
    expect(f["youtube.recycler"]).toBe("");
  });
  test("every box has a built-in value to show, and a problem finds its box", () => {
    for (const a of APPS) for (const b of a.boxes) expect(b.builtIn.length).toBeGreaterThan(0);
    expect(boxOf("instagram.pager")).toBe("instagram.pager");
    expect(boxOf("instagram")).toBeNull();
    expect(boxOf("tiktok")).toBeNull();
  });
});
