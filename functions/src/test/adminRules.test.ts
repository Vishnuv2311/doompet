import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { allowedFile, appConfigProblems, decisionProblem, detectorIssues, detectorProblems, flagged, marketConfigProblems, pricingProblems, sceneReportOpen, sceneReportView, submissionView, threadView } from "../adminRules";
import { parseMarketConfig } from "../marketEdit";
import { pricingFields } from "../adminSettings";
import { fileErrorOf } from "../adminFile";
import { APP_MAX_VERSION, MAX_VERSION, type PricingDoc } from "../adminTypes";
import { parsePricing } from "../pricing";

test("what counts as flagged", () => {
  const clean = { name: false, idea: false, frames: [], copied: { frames: 0, listings: [] } };
  assert.equal(flagged(clean), false);
  assert.equal(flagged({ ...clean, name: "violence" }), true);
  assert.equal(flagged({ ...clean, idea: true }), true);
  assert.equal(flagged({ ...clean, frames: [{ frame: "f003.webp", flag: true }] }), true);
  assert.equal(flagged({ ...clean, frames: [{ frame: "f003.webp", flag: "violence" }] }), true);
  assert.equal(flagged({ ...clean, copied: { frames: 2, listings: ["l1"] } }), true);
  assert.equal(flagged(undefined), false);
});

test("a check's flagged frames are read by name, as market.ts writes them", async () => {
  // Built exactly as checkSubmission builds it: every frame screened, the ones not false kept
  const verdicts: Record<string, boolean | "violence"> = { "f000.webp": false, "f001.webp": true, "f002.webp": false, "f003.webp": "violence" };
  const results = Object.keys(verdicts).map((n) => ({ frame: n, flag: verdicts[n] }));
  const frames = results.filter((r) => r.flag !== false);
  const screening = { name: false, idea: "violence", frames, copied: { frames: 0, listings: [] } };
  const v = submissionView("s1", { screening });
  assert.deepEqual(v.screening, {
    name: false, idea: "violence",
    frames: [{ frame: "f001.webp", flag: "flagged" }, { frame: "f003.webp", flag: "violence" }],
    copiedFrames: 0, copiedListings: [],
  });
  assert.equal(v.flagged, true);
});

test("a flagged frame entry that isn't one is dropped", () => {
  const frames = [{ frame: "f000.webp", flag: false }, { frame: "f001.webp", flag: "sexual" }, { frame: 3, flag: true }, { flag: true }, "f002.webp", { frame: "f004.webp", flag: "violence" }];
  const v = submissionView("s1", { screening: { name: false, idea: false, frames, copied: { frames: 0, listings: [] } } });
  assert.deepEqual(v.screening!.frames, [{ frame: "f004.webp", flag: "violence" }]);
});

test("a reviewed scene report opens again when more people report it", () => {
  const view = (doc: Record<string, unknown>) => {
    const v = sceneReportView("j1", { reason: "other", at: Timestamp.fromMillis(1), ...doc }, undefined);
    return [v.reviewed, v.newSinceReview, sceneReportOpen(doc)];
  };
  assert.deepEqual(view({ count: 2, anonCount: 1 }), [false, 0, true]);
  assert.deepEqual(view({ count: 2, anonCount: 1, reviewed: true, reviewedTotal: 3 }), [true, 0, false]);
  assert.deepEqual(view({ count: 3, anonCount: 1, reviewed: true, reviewedTotal: 3 }), [false, 1, true]);
  assert.deepEqual(view({ count: 2, anonCount: 3, reviewed: true, reviewedTotal: 3 }), [false, 2, true]);
  assert.deepEqual(view({ count: 1, reviewed: true, reviewedTotal: 1 }), [true, 0, false]);
  // Missing numbers are 0: a mark with no total yet reopens at the first count
  assert.deepEqual(view({ reviewed: true }), [true, 0, false]);
  assert.deepEqual(view({ count: 1, reviewed: true }), [false, 1, true]);
  assert.deepEqual(view({ count: 1, reviewed: false, reviewedTotal: 5 }), [false, 0, true]);
  assert.equal(sceneReportOpen(undefined), true);
});

test("a file error is logged by its name and code, never its message", () => {
  const path = "submissions/u-secret/00000000-0000-4000-8000-000000000001/run1/clean.doompet";
  const withCode = Object.assign(new Error(`No such object: ${path} Bearer tok`), { code: 404 });
  assert.equal(fileErrorOf(withCode), "Error:404");
  assert.equal(fileErrorOf(Object.assign(new TypeError(path), { code: "ECONNRESET" })), "TypeError:ECONNRESET");
  assert.equal(fileErrorOf(new RangeError(path)), "RangeError");
  assert.equal(fileErrorOf(path), "unknown");
  assert.equal(fileErrorOf(null), "unknown");
  for (const e of [withCode, new RangeError(path)]) assert.equal(fileErrorOf(e).includes("u-secret"), false);
});

test("a view never carries the creator or the hashes", () => {
  const v = submissionView("s1", { uid: "u1", uploadMd5: "m", cleanHashes: ["a"], frameHashes: ["b"], name: "Cat", status: "waiting", at: Timestamp.fromMillis(5) });
  for (const key of ["uid", "uploadMd5", "cleanHashes", "frameHashes"]) assert.equal(key in v, false);
  assert.equal(v.at, 5);
});

test("a view names the first still without listing storage", () => {
  const files = "submissions/umaker/00000000-0000-4000-8000-000000000001/run1/";
  assert.equal(submissionView("s1", { files }).firstStill, `${files}s0.webp`);
  assert.equal(submissionView("s1", {}).firstStill, null);
  assert.equal(submissionView("s1", { files: "submissions/x" }).firstStill, null);
  assert.equal(submissionView("s1", { files: 5 }).firstStill, null);
});

test("a decision's checks", () => {
  const stored = { name: "Cat", idea: "", status: "waiting" };
  const shelves = new Set(["animals"]);
  assert.equal(decisionProblem({ status: "approved" }, stored, shelves), null);
  assert.equal(decisionProblem({ status: "approved", sets: ["animals"], rank: 2 }, stored, shelves), null);
  assert.match(decisionProblem({ status: "approved", sets: ["gone"] }, stored, shelves)!, /shelves/);
  assert.match(decisionProblem({ status: "approved", name: " Cat" }, stored, shelves)!, /name/);
  assert.match(decisionProblem({ status: "approved", reason: "other" }, stored, shelves)!, /reason/);
  assert.match(decisionProblem({ status: "refused" }, stored, shelves)!, /reason/);
  assert.match(decisionProblem({ status: "refused", reason: "ugly" }, stored, shelves)!, /reason/);
  assert.match(decisionProblem({ status: "refused", reason: "other", note: "x".repeat(301) }, stored, shelves)!, /300/);
  assert.match(decisionProblem({ status: "live" }, stored, shelves)!, /approved or refused/);
});

test("the admin files load no sharp, openai or googleapis", () => {
  // A fresh process, so no other test file has loaded them first
  const script = `
    for (const f of ["admin", "adminMarket", "adminConfig", "adminRules", "adminSettings", "adminInbox", "adminFile", "marketEdit", "pricing"]) require("./lib/" + f + ".js");
    const bad = Object.keys(require.cache).filter((p) => /\\/node_modules\\/(sharp|openai|googleapis)\\//.test(p));
    console.log(JSON.stringify(bad));`;
  const out = execFileSync(process.execPath, ["-e", script], { cwd: process.cwd(), encoding: "utf8" });
  assert.deepEqual(JSON.parse(out.trim().split("\n").pop()!), []);
});

const goodConfig = { termsVersion: 1, maxWaiting: 3, maxPerDay: 10, collections: [{ id: "animals", label: "Animals", order: 1 }] };
test("market settings the site accepts are read back whole by the server", () => {
  assert.deepEqual(marketConfigProblems(goodConfig), []);
  assert.deepEqual(parseMarketConfig(goodConfig), goodConfig);
});
test("market settings the site refuses", () => {
  const bad = (change: object) => marketConfigProblems({ ...goodConfig, ...change }).length > 0;
  assert.ok(bad({ maxWaiting: 0 }));
  assert.ok(bad({ maxPerDay: 0 }));
  assert.ok(bad({ termsVersion: 1.5 }));
  assert.ok(bad({ termsVersion: -1 }));
  assert.ok(bad({ collections: [{ id: "all", label: "All", order: 1 }] }));
  assert.ok(bad({ collections: [{ id: "rest", label: "Rest", order: 1 }] }));
  assert.ok(bad({ collections: [{ id: "a", label: "A", order: 1 }, { id: "a", label: "B", order: 2 }] }));
  assert.ok(bad({ collections: [{ id: "Animals", label: "Animals", order: 1 }] }));
  assert.ok(bad({ collections: [{ id: "a", label: " A", order: 1 }] }));
  assert.ok(bad({ collections: [{ id: "a", label: "x".repeat(31), order: 1 }] }));
  assert.ok(bad({ collections: [{ id: "a", label: "A", order: 1.5 }] }));
  assert.ok(bad({ collections: Array.from({ length: 51 }, (_, i) => ({ id: `c${i}`, label: "C", order: i })) }));
  assert.ok(marketConfigProblems(null).length > 0);
});

const fid = "3f0c2a4e-8d1b-4f6a-9b7e-2c5d8e1f4a70";
test("only a reviewer's files can be opened", () => {
  for (const ok of [`submissions/u1/${fid}/run1/clean.doompet`, `submissions/u1/${fid}/run1/s0.webp`, "market/abc-1/r2.doompet", "market/abc-1/r2/s3.webp", `results/u1/${fid}/r1.doompet`])
    assert.equal(allowedFile(ok), true, ok);
  for (const no of [`submissions/u1/${fid}.doompet`, `submissions/u1/${fid}/run1/../../x`, `submissions/u1/${fid}/run1/clean.doompet/`, `sceneData/u1/${fid}/plan.json`, `uploads/u1/${fid}`, "market/abc/r2/../r1.doompet", `results/u1/${fid}/r1.doompet?x`, `submissions/u1/${fid}/run1/s64.webp`, "", 7, null])
    assert.equal(allowedFile(no), false, String(no));
});

test("a thread's view never carries the secret or the token", () => {
  const v = threadView("t1", { secretHash: "h", pushToken: "tok", dayKey: 1, dayCount: 2, kind: "bug", status: "new", lastFrom: "user", appVersion: "2.0", sdk: 36, model: "Pixel 8", createdAt: Timestamp.fromMillis(1), lastAt: Timestamp.fromMillis(2) });
  assert.deepEqual(v, { id: "t1", kind: "bug", status: "new", lastFrom: "user", appVersion: "2.0", sdk: 36, model: "Pixel 8", createdAt: 1, lastAt: 2, canPush: true });
  assert.equal(threadView("t2", { pushToken: null }).canPush, false);
});

const start = { creditsPerSheetFrame: 0.1, creditsPerFrame: 0.2, creditsPerRedoFrame: 0.2, freeFixFrames: 3, freeSceneFrames: 10, frameStops: [10, 20, 30], defaultFrames: 20,
  packs: { credits_5: { credits: 5, offered: true }, credits_15: { credits: 15, offered: true }, credits_40: { credits: 40, offered: true } },
  waitMinutes: { "10": [2, 6], "20": [5, 15], "30": [20, 45] } };
test("the starting prices pass, and the server reads every one of them", () => {
  assert.deepEqual(pricingProblems(start, start), []);
  const p = parsePricing(start);
  assert.deepEqual([p.sheetRate, p.ultraRate, p.redoRate, p.freeFixFrames, p.freeSceneFrames, p.frameStops, p.defaultFrames], [0.1, 0.2, 0.2, 3, 10, [10, 20, 30], 20]);
  assert.deepEqual(Object.keys(p.packs), Object.keys(start.packs));
  assert.deepEqual(p.waitMinutes, { 10: [2, 6], 20: [5, 15], 30: [20, 45] });
});
test("prices the site refuses", () => {
  const bad = (change: object) => pricingProblems({ ...start, ...change }, start).length > 0;
  assert.ok(bad({ creditsPerFrame: 0 }));
  assert.ok(bad({ creditsPerFrame: "0.2" }));
  assert.ok(bad({ frameStops: [] }));
  assert.ok(bad({ frameStops: [3, 20] }));
  assert.ok(bad({ frameStops: [20, 20] }));
  assert.ok(bad({ defaultFrames: 25 }));
  assert.ok(bad({ freeFixFrames: -1 }));
  assert.ok(bad({ freeSceneFrames: -1 }));
  assert.ok(bad({ freeSceneFrames: 1.5 }));
  assert.ok(bad({ freeSceneFrames: undefined }));
  assert.ok(!bad({ freeSceneFrames: 0 }));
  assert.ok(bad({ packs: { credits_5: { credits: 5, offered: true } } })); // two packs deleted
  assert.ok(bad({ packs: { ...start.packs, credits_5: { credits: 0, offered: true } } }));
  assert.ok(bad({ packs: { ...start.packs, "Bad Id": { credits: 1, offered: true } } }));
  assert.ok(bad({ waitMinutes: { "10": [6, 2] } }));
  assert.ok(bad({ waitMinutes: { "3": [1, 2] } }));
  assert.ok(bad({ waitMinutes: { "010": [1, 2] } }));
  assert.ok(bad({ waitMinutes: { "10": [0, 2] } }));
  assert.equal(pricingProblems(null, start).length > 0, true);
});
test("deleting a pack says why", () => {
  assert.deepEqual(pricingProblems({ ...start, packs: { credits_5: start.packs.credits_5, credits_15: start.packs.credits_15 } }, start), ["A pack can't be deleted. Stop offering it instead."]);
});
test("a pack can stop being offered", () => assert.deepEqual(pricingProblems({ ...start, packs: { ...start.packs, credits_5: { credits: 5, offered: false } } }, start), []));
test("with no document yet, any pack list passes the deletion rule", () => assert.deepEqual(pricingProblems(start, null), []));
test("pack ids start as Play's do, including a __proto__ key from JSON", () => {
  for (const id of ["_x", ".x", "__proto__"]) {
    const packs = JSON.parse(`{"${id}": {"credits": 1, "offered": true}}`);
    const problems = pricingProblems({ ...start, packs }, null);
    assert.equal(problems.length, 1, id);
    assert.match(problems[0], /starts with a lowercase letter or digit/);
  }
  assert.deepEqual(pricingProblems({ ...start, packs: { "1.x_y": { credits: 1, offered: true } } }, null), []);
});
test("edge values the site accepts read back with the same meaning", () => {
  const cases: [string, object][] = [
    ["no free fix", { freeFixFrames: 0 }],
    ["a stop of 300", { frameStops: [10, 300], defaultFrames: 300, waitMinutes: {} }],
    ["unsorted stops", { frameStops: [30, 10, 20] }],
    ["a tiny rate", { creditsPerSheetFrame: 1e-9 }],
    ["extra keys inside a pack", { packs: { ...start.packs, credits_5: { credits: 5, offered: true, note: "x" } } }],
    ["no wait times", { waitMinutes: {} }],
  ];
  for (const [name, change] of cases) {
    const doc = { ...start, ...change } as unknown as PricingDoc;
    assert.deepEqual(pricingProblems(doc, start), [], name);
    const saved = pricingFields(doc);
    const p = parsePricing(saved);
    assert.deepEqual(p.frameStops, [...doc.frameStops].sort((a, b) => a - b), name);
    assert.deepEqual(saved.frameStops, p.frameStops, name);
    assert.equal(p.defaultFrames, doc.defaultFrames, name);
    assert.deepEqual([p.sheetRate, p.ultraRate, p.redoRate, p.freeFixFrames], [doc.creditsPerSheetFrame, doc.creditsPerFrame, doc.creditsPerRedoFrame, doc.freeFixFrames], name);
    assert.deepEqual(Object.fromEntries(Object.entries(p.packs).map(([id, k]) => [id, k.credits + ":" + k.offered])), Object.fromEntries(Object.entries(doc.packs).map(([id, k]) => [id, k.credits + ":" + k.offered])), name);
    assert.deepEqual(Object.keys(p.waitMinutes).length, Object.keys(doc.waitMinutes).length, name);
    assert.deepEqual(Object.keys(p.packs).length, Object.keys(doc.packs).length, name);
  }
});

// The JSON block of docs/remote-config.md
const EXAMPLE = {
  instagram: { pager: ["clips_viewer_view_pager"], video: ["clips_video_container"], caption: ["clips_caption_component"], reelBy: ["Reel by "] },
  youtube: { recycler: ["reel_recycler"], overlay: ["reel_player_overlay_root"], timeBar: ["reel_time_bar"], channel: ["Go to channel "], of: [" of "] },
  snapchat: { container: ["spotlight_container"], viewer: ["opera_viewer"], page: ["opera_content_index"], survey: ["spotlight_cta_survey"] },
  facebook: { viewer: ["Reels tab details", "Reel details"], author: ["View %s's reels"] },
};

test("the documented detectors pass", () => assert.deepEqual(detectorProblems(EXAMPLE), []));
test("detectors the site refuses", () => {
  const bad = (d: unknown) => detectorProblems(d).length > 0;
  assert.ok(bad({ vine: {} }));
  assert.ok(bad({ instagram: { pager: [] } }));
  assert.ok(bad({ instagram: { pager: ["a", "b", "c", "d", "e"] } }));
  assert.ok(bad({ instagram: { pager: ["has space"] } }));
  assert.ok(bad({ instagram: { pager: "clips_viewer_view_pager", other: ["x"] } }));
  assert.ok(bad({ youtube: { of: ["x".repeat(61)] } }));
  assert.ok(bad({ facebook: { author: ["View reels"] } }));
  assert.ok(bad({ facebook: { author: ["%s %s"] } }));
  assert.ok(bad({ facebook: { author: [" %s "] } }));
});
test("an empty document is fine", () => assert.deepEqual(detectorProblems({}), []));
test("detector limits match the app's reader", () => {
  const ok = (d: unknown) => detectorProblems(d).length === 0;
  const bad = (d: unknown) => detectorProblems(d).length > 0;
  assert.ok(ok({ instagram: { pager: ["a", "b", "c", "d"] } }));
  assert.ok(ok({ instagram: { pager: ["x".repeat(100)] } }));
  assert.ok(bad({ instagram: { pager: ["x".repeat(101)] } }));
  assert.ok(ok({ youtube: { of: ["x".repeat(60)] } }));
  assert.ok(ok({ youtube: { of: Array.from({ length: 30 }, (_, i) => `l${i}`) } }));
  assert.ok(bad({ youtube: { of: Array.from({ length: 31 }, (_, i) => `l${i}`) } }));
  assert.ok(bad({ youtube: { of: ["   "] } }));
  assert.ok(bad({ youtube: { of: ["a\nb"] } }));
  assert.ok(bad({ youtube: { of: ["a\u0085b"] } }));
  assert.ok(ok({ facebook: { viewer: ["Reels टैब की जानकारी"], author: ["%s की रील्स देखें", "Ver reels de %s"] } }));
  assert.ok(bad({ facebook: { viewer: [] } }));
  assert.ok(bad({ instagram: "x" }));
  assert.ok(bad(null));
  assert.ok(bad([]));
});
test("each detector problem names the box it belongs to", () => {
  const issues = detectorIssues({ instagram: { pager: [] }, facebook: { author: ["View reels"] }, vine: {} });
  assert.deepEqual(issues.map((i) => i.field).sort(), ["facebook.author", "instagram.pager", "vine"]);
});
test("the app settings' checks", () => {
  assert.deepEqual(appConfigProblems({ minVersion: 0, nudgeVersion: 6, repoUrl: "https://github.com/Vishnuv2311/RealityCheck" }), []);
  for (const bad of [{ minVersion: -1, nudgeVersion: 0 }, { minVersion: 1.5, nudgeVersion: 0 }, { minVersion: 0, nudgeVersion: 0, repoUrl: "http://github.com/a/b" }, { minVersion: 0, nudgeVersion: 0, repoUrl: "https://github.com/" }])
    assert.ok(appConfigProblems(bad).length > 0);
});
test("the app settings' limits", () => {
  const p = (c: object) => appConfigProblems({ minVersion: 0, nudgeVersion: 0, ...c });
  assert.deepEqual(p({ minVersion: 1000000 }), []);
  assert.ok(p({ minVersion: 1000001 }).length > 0);
  assert.ok(p({ nudgeVersion: -1 }).length > 0);
  assert.ok(p({ nudgeVersion: "6" }).length > 0);
  assert.deepEqual(p({ repoUrl: "https://github.com/a" }), []);
  assert.deepEqual(p({ repoUrl: "https://github.com/a/b/tree/main" }), []);
  assert.ok(p({ repoUrl: "https://github.com//b" }).length > 0);
  assert.ok(p({ repoUrl: "https://github.com/a b" }).length > 0);
  assert.ok(p({ repoUrl: "https://gitlab.com/a/b" }).length > 0);
  assert.ok(appConfigProblems(null).length > 0);
});

test("snapchat's page is a description prefix (a label list), as the app reads it", () => {
  const ok = (page: unknown) => detectorProblems({ snapchat: { page } }).length === 0;
  assert.ok(ok(["opera_content_index"]));
  assert.ok(ok(["Spotlight snap, "]), "a prefix with a space and punctuation");
  assert.ok(ok(["x".repeat(60)]));
  assert.ok(!ok(["x".repeat(61)]), "61 characters are dropped by the app, so refused");
  assert.ok(ok(Array.from({ length: 30 }, (_, i) => `p${i}`)), "more than 4 entries, up to 30");
  assert.ok(!ok(Array.from({ length: 31 }, (_, i) => `p${i}`)));
  assert.ok(!ok(["  "]));
  assert.ok(!ok([]));
  assert.ok(detectorProblems({ snapchat: { viewer: ["has space"] } }).length > 0, "the other Snapchat boxes stay view ids");
});
test("the app's version limit and the site's differ on purpose", () => {
  assert.equal(MAX_VERSION, 1000000);
  assert.equal(APP_MAX_VERSION, 2100000000);
});
