import { readdirSync, readFileSync, statSync } from "node:fs";
import { join } from "node:path";
import { expect, test } from "vitest";

function walk(dir: string): string[] {
  return readdirSync(dir).flatMap((n) => {
    const p = join(dir, n);
    return statSync(p).isDirectory() ? walk(p) : [p];
  });
}
const sources = walk("src")
  .filter((p) => !/\.test\.tsx?$/.test(p))
  .map((p) => [p, readFileSync(p, "utf8")] as const);

test("there are sources to check", () => expect(sources.length).toBeGreaterThan(3));

test("no screen renders text as HTML", () => {
  for (const [name, text] of sources) expect(text, name).not.toMatch(/dangerouslySetInnerHTML|innerHTML|outerHTML|insertAdjacentHTML/);
});

test("the browser never talks to Firestore or Storage", () => {
  for (const [name, text] of sources) expect(text, name).not.toMatch(/firebase\/(firestore|storage|database)/);
});
