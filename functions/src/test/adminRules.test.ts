import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { allowedFile, decisionProblem, flagged, marketConfigProblems, submissionView, threadView } from "../adminRules";
import { parseMarketConfig } from "../marketEdit";

test("what counts as flagged", () => {
  const clean = { name: false, idea: false, frames: [], copied: { frames: 0, listings: [] } };
  assert.equal(flagged(clean), false);
  assert.equal(flagged({ ...clean, name: "violence" }), true);
  assert.equal(flagged({ ...clean, idea: true }), true);
  assert.equal(flagged({ ...clean, frames: [{ frame: 3, flag: "sexual" }] }), true);
  assert.equal(flagged({ ...clean, copied: { frames: 2, listings: ["l1"] } }), true);
  assert.equal(flagged(undefined), false);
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
    for (const f of ["admin", "adminMarket", "adminConfig", "adminRules", "adminSettings", "adminInbox", "adminFile", "marketEdit"]) require("./lib/" + f + ".js");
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
