import assert from "node:assert/strict";
import { test } from "node:test";
import { runSteps } from "../steps";

test("every step runs", async () => {
  const ran: string[] = [];
  await runSteps([
    ["a", async () => void ran.push("a")],
    ["b", async () => void ran.push("b")],
  ]);
  assert.deepEqual(ran, ["a", "b"]);
});

test("a failed step leaves the rest to run, then the run fails", async () => {
  const ran: string[] = [];
  await assert.rejects(
    runSteps([
      ["a", async () => { throw new Error("secret detail"); }],
      ["b", async () => void ran.push("b")],
      ["c", async () => { throw new TypeError("x"); }],
      ["d", async () => void ran.push("d")],
    ]),
    // Names the steps, never what they threw
    (e: Error) => e.message === "Clean-up steps failed: a, c",
  );
  assert.deepEqual(ran, ["b", "d"]);
});
