// Every function loads index.js when its instance starts, and most have 256 MiB. googleapis alone costs about 130 MiB,
// enough to get a cold instance killed mid-request, so it must load only in the two functions that use it.
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { join } from "node:path";
import { test } from "node:test";

const INDEX = join(__dirname, "..", "index.js");

// In a fresh process, so no other test's imports count
function inFreshNode(script: string): string {
  return execFileSync(process.execPath, ["-e", `const index = require(${JSON.stringify(INDEX)}); ${script}`], { encoding: "utf8" }).trim();
}

test("starting an instance doesn't load the heavy libraries", () => {
  const loaded = inFreshNode(`
    const heavy = Object.keys(require.cache).filter((f) => /node_modules[\\/\\\\](googleapis|sharp)[\\/\\\\]/.test(f));
    console.log([...new Set(heavy.map((f) => f.match(/node_modules[\\/\\\\](googleapis|sharp)/)[1]))].join(","));
  `);
  assert.equal(loaded, "");
});

test("the functions that load googleapis have the memory for it", () => {
  const memory = inFreshNode(`console.log(index.redeemPurchase.__endpoint.availableMemoryMb, index.revokeVoided.__endpoint.availableMemoryMb);`);
  assert.equal(memory, "512 512");
});
