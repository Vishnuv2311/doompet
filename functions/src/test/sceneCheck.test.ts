import assert from "node:assert/strict";
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { join, resolve } from "node:path";
import { test } from "node:test";
import { sceneProblems } from "../sceneCheck";

// docs/scene-format is the format's one definition: this check and the phone's reader must agree on its examples
const examples = resolve(__dirname, "../../../docs/scene-format/examples");
// The scenes every build ships, and the test scenes of debug builds (often none, so the folder may be missing)
const builtIn = resolve(__dirname, "../../../app/src/main/assets/builtin");
const labScenes = resolve(__dirname, "../../../app/src/labScenes/assets/scenes");
const expected: Record<string, string> = JSON.parse(readFileSync(join(examples, "broken/expected.json"), "utf8"));

const jsonIn = (dir: string) => readdirSync(join(examples, dir)).filter((f) => f.endsWith(".json"));
const read = (path: string) => JSON.parse(readFileSync(path, "utf8"));
const minimal = () => read(join(examples, "valid/minimal.json"));

test("valid examples have no problems", () => {
  const files = jsonIn("valid");
  assert.ok(files.length > 0);
  for (const f of files) assert.deepEqual(sceneProblems(read(join(examples, "valid", f))), [], f);
});

test("every broken example is refused with its reason", () => {
  for (const dir of ["broken/shape", "broken/references"]) {
    for (const f of jsonIn(dir)) {
      const reasons = sceneProblems(read(join(examples, dir, f))).join("; ");
      assert.ok(reasons.includes(expected[f]), `${f}: "${reasons}" should contain "${expected[f]}"`);
    }
  }
});

test("every bundled scene has no problems", () => {
  const dirs = (root: string) => (existsSync(root) ? readdirSync(root).map((d) => join(root, d)) : []);
  const scenes = [...dirs(builtIn), ...dirs(labScenes)];
  assert.ok(scenes.length > 0);
  for (const dir of scenes) assert.deepEqual(sceneProblems(read(join(dir, "scene.json"))), [], dir);
});

test("a name's length counts UTF-16 units, as the phone does", () => {
  assert.deepEqual(sceneProblems({ ...minimal(), name: "🐈".repeat(30) }), []);
  assert.ok(sceneProblems({ ...minimal(), name: "🐈".repeat(31) }).join().includes("name: 1 to 60"));
});
