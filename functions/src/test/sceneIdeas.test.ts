import assert from "node:assert/strict";
import { test } from "node:test";
import { goodIdeas, IdeaDeps, MIN_POOL, refreshIdeas, SceneIdea } from "../sceneIdeas";

const idea = (n: number): SceneIdea => ({ label: `Victim ${n} · things`, words: `Victim ${n}. Things hit it.` });
const ideas = (count: number) => Array.from({ length: count }, (_, n) => idea(n));

function deps(over: Partial<IdeaDeps> = {}) {
  const written: { ideas: SceneIdea[]; at: number }[] = [];
  const all: IdeaDeps = {
    read: async () => undefined,
    write: async (doc) => { written.push(doc); },
    ask: async () => ({ ideas: ideas(MIN_POOL) }),
    flagged: async () => false,
    now: () => 1234,
    ...over,
  };
  return { all, written };
}

test("a good pool is written with its time", async () => {
  const { all, written } = deps();
  assert.equal(await refreshIdeas(all), MIN_POOL);
  assert.equal(written[0].ideas.length, MIN_POOL);
  assert.equal(written[0].at, 1234);
});

test("a thin pool leaves the old one", async () => {
  const { all, written } = deps({ ask: async () => ({ ideas: ideas(MIN_POOL - 1) }) });
  assert.equal(await refreshIdeas(all), 0);
  assert.equal(written.length, 0);
});

test("a failed model call leaves the old one", async () => {
  const { all, written } = deps({ ask: async () => { throw new Error("down"); } });
  await assert.rejects(refreshIdeas(all));
  assert.equal(written.length, 0);
});

test("anything flagged, and anything whose screening failed, isn't offered", async () => {
  const { all, written } = deps({
    ask: async () => ({ ideas: ideas(MIN_POOL + 3) }),
    flagged: async (text) => {
      if (text.startsWith("Victim 0 ")) return true;
      if (text.startsWith("Victim 1 ")) return "violence";
      if (text.startsWith("Victim 2 ")) throw new Error("down");
      return false;
    },
  });
  assert.equal(await refreshIdeas(all), MIN_POOL);
  const labels = written[0].ideas.map((i) => i.label);
  for (const n of [0, 1, 2]) assert.ok(!labels.includes(idea(n).label));
});

test("the model is told what's in use, and repeats of it are dropped", async () => {
  let input = "";
  const { all, written } = deps({
    read: async () => ({ ideas: [idea(0)] }),
    ask: async (_rules, text) => { input = text; return { ideas: ideas(MIN_POOL + 1) }; },
  });
  await refreshIdeas(all);
  assert.ok(input.includes(idea(0).label));
  assert.ok(!written[0].ideas.some((i) => i.label === idea(0).label));
});

test("only ideas a chip can show and a job can read are kept", () => {
  const ok = { label: "A kettle · marbles", words: "A kettle. Marbles rain on it." };
  const kept = goodIdeas({
    ideas: [
      ok,
      { label: "a kettle  ·  MARBLES", words: ok.words }, // A repeat
      { label: "No separator here", words: ok.words },
      { label: `${"x".repeat(40)} · y`, words: ok.words },
      { label: "A pot · peas", words: "w".repeat(121) },
      { label: "A pan · peas", words: "1 2 3" },
      { label: "A cup · peas", words: "A cup.\nPeas." },
      { label: 3, words: ok.words },
      null,
    ],
  });
  assert.deepEqual(kept, [ok]);
});

test("a document of the wrong shape is no ideas", () => {
  for (const raw of [undefined, null, "x", {}, { ideas: "x" }]) assert.deepEqual(goodIdeas(raw), []);
});
