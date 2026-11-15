import { readFileSync } from "node:fs";
import { describe, expect, test } from "vitest";
import { APPS, boxOf, changes, fromForm, toForm } from "./detectorsForm";

// A saved box replaces the app's own list, so a box must show all of it: someone who pastes what they see and adds
// one id mustn't switch a built-in id off (YouTube 21.45 is found only by the overlay's second id).
describe("the built-in view ids shown are the app's", () => {
  const kotlin = readFileSync("../app/src/main/java/dev/vishnuv/realitycheck/reel/DetectorConfig.kt", "utf8");
  const inApp = [...kotlin.matchAll(/ViewIds\(("[^)]*")\)/g)].map((m) => JSON.stringify([...m[1].matchAll(/"([^"]*)"/g)].map((s) => s[1])));
  const shown = APPS.flatMap((a) => a.boxes.filter((b) => b.kind === "id").map((b) => JSON.stringify(b.builtIn)));
  test("the app's file was read", () => expect(inApp.length).toBeGreaterThan(8));
  test("every list in the app is shown whole", () => expect(inApp.filter((l) => !shown.includes(l))).toEqual([]));
  test("every list shown is one the app has", () => expect(shown.filter((l) => !inApp.includes(l))).toEqual([]));
});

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

describe("what a save changes", () => {
  const saved = { instagram: { pager: ["a"] }, youtube: { recycler: ["r"] }, facebook: { viewer: ["v"] } };
  test("names the apps that change and the ones that go back to built-in", () => {
    const next = { instagram: { pager: ["a", "b"] }, facebook: { viewer: ["v"] }, snapchat: { viewer: ["s"] } };
    expect(changes(saved, next)).toEqual({ changed: ["Instagram", "Snapchat"], builtIn: ["YouTube"] });
  });
  test("nothing changed is nothing listed", () => expect(changes(saved, saved)).toEqual({ changed: [], builtIn: [] }));
  test("an app that was empty and still is, isn't listed", () => expect(changes({}, { youtube: { of: [" of "] } })).toEqual({ changed: ["YouTube"], builtIn: [] }));
  test("emptying everything sends every saved app back to built-in", () => expect(changes(saved, {})).toEqual({ changed: [], builtIn: ["Instagram", "YouTube", "Facebook"] }));
  test("snapchat's page is a label, kept as typed", () => {
    expect(fromForm({ ...toForm({}), "snapchat.page": "Spotlight snap, \nb" })).toEqual({ snapchat: { page: ["Spotlight snap, ", "b"] } });
  });
});
