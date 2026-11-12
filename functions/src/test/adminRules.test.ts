import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { decisionProblem, flagged, marketConfigProblems, submissionView } from "../adminRules";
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
    for (const f of ["admin", "adminMarket", "adminConfig", "adminRules", "adminSettings", "marketEdit"]) require("./lib/" + f + ".js");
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
