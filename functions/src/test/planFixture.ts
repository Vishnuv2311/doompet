import { ScenePlan } from "../scenePlan";

// A plan that passes every check, spending n frames (4 or more): the victim calm, its small moves, the dead
// pose, and the thrown thing, which is a new picture
export function goodPlan(n: number): ScenePlan {
  const idle = Array.from({ length: n - 2 }, (_, i) => i);
  return {
    name: "Pigeon",
    frames: [
      { prompt: "PROMPT-calm pigeon", from: null, weight: 100, align: "none" },
      ...idle.slice(1).map((i) => ({ prompt: `PROMPT-move ${i}`, from: 0, weight: 50, align: "box" as const })),
      { prompt: "PROMPT-dead pigeon", from: 0, weight: 100, align: "base" },
      { prompt: "PROMPT-pebble", from: null, weight: 100, align: "none" },
    ],
    clips: [
      { name: "calm", frames: idle, fps: 4 },
      { name: "flinch", frames: [1, 0], fps: 8 },
      { name: "dead", frames: [n - 2], fps: 1 },
      { name: "pebble", frames: [n - 1], fps: 1 },
    ],
    stages: [
      { from: 0, idle: "calm", hit: "flinch", enter: null },
      { from: 1, idle: "dead", hit: null, enter: null },
    ],
    box: null,
    throw: {
      edges: null,
      thrower: null,
      thrown: { clip: "pebble", size: 0.12, to: { x: 0.5, y: 0.5 }, lift: 0.3, ms: 700, turns: false },
      after: null,
    },
  };
}
