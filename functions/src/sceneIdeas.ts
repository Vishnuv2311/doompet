// The ideas Our AI offers someone who doesn't know what to make. Once a day the text model writes a pool, and the app
// shows a few at random, so no one's tap costs a model call. A pool that comes back thin or fails leaves the old one.

import { enoughWords } from "./sceneWords";

export interface SceneIdea {
  label: string;
  words: string;
}

export const IDEAS_ASKED = 100;
// Fewer good ones than this means something went wrong: keep what's there
export const MIN_POOL = 40;
// A chip is one line, and tapping it fills the words field
const MAX_LABEL = 36;
const MAX_WORDS = 120;
// Moderation calls at once
const SCREEN_BATCH = 10;

export const IDEAS_SCHEMA = {
  type: "object",
  additionalProperties: false,
  required: ["ideas"],
  properties: {
    ideas: {
      type: "array",
      items: {
        type: "object",
        additionalProperties: false,
        required: ["label", "words"],
        properties: { label: { type: "string" }, words: { type: "string" } },
      },
    },
  },
} as const;

export const IDEAS_INSTRUCTIONS = `You write scene ideas for DoomPet. A tiny cartoon victim sits on top of a phone's reel apps, and something hits it for every reel the person scrolls. At their daily limit it is wrecked. The scene should make them feel bad about scrolling and laugh a little.

Write ${IDEAS_ASKED} different ideas. Each has:
- label: at most ${MAX_LABEL} characters, the victim, " · ", then what hits it. Example: "A snowman · snowballs"
- words: at most ${MAX_WORDS} characters, two short sentences. Example: "A snowman. Kids throw snowballs at it."

Rules for every idea:
- One victim with a face or a personality, simple enough to read at thumb size: an animal, a creature, or a loved object.
- One thing that flies in again and again from outside the picture.
- The victim can get visibly worse with each hit, and ends up hurt, cold, wet or sad, looking at the viewer. Never an ending that could look asleep, calm or peaceful.
- A cartoon. No blood or gore, and no guns or knives.
- No people or children as the victim. No real people, brands, famous characters or places. No politics, religion, sex, drugs or alcohol.
- Everyday, funny and surprising. Vary the victims and what hits them, and don't lean on one theme.

The input lists ideas already in use. Don't repeat those victims with the same thing hitting them.`;

export interface IdeaDeps {
  // The current document, or undefined
  read: () => Promise<unknown>;
  write: (doc: { ideas: SceneIdea[]; at: number }) => Promise<void>;
  ask: (instructions: string, input: string) => Promise<unknown>;
  // True when it mustn't be offered; "violence" is the job screen's own refusal, so it's out here too
  flagged: (text: string) => Promise<boolean | "violence">;
  now: () => number;
}

const key = (text: string) => text.toLowerCase().replace(/[^\p{L}\p{N}]+/gu, " ").trim();

// Whatever the model sent, as ideas a chip can show and a job can read. Repeats go, within the list and of `used`.
export function goodIdeas(raw: unknown, used: readonly SceneIdea[] = []): SceneIdea[] {
  const list = (raw as { ideas?: unknown } | null | undefined)?.ideas;
  if (!Array.isArray(list)) return [];
  const seen = new Set(used.map((i) => key(i.label)));
  const good: SceneIdea[] = [];
  for (const item of list) {
    const label = typeof item?.label === "string" ? item.label.trim() : "";
    const words = typeof item?.words === "string" ? item.words.trim() : "";
    if (label.length > MAX_LABEL || words.length > MAX_WORDS) continue;
    if (!label.includes(" · ") || !enoughWords(words) || /[\r\n]/.test(label + words)) continue;
    if (seen.has(key(label))) continue;
    seen.add(key(label));
    good.push({ label, words });
  }
  return good;
}

// Writes a new pool and returns its size, or returns 0 and leaves the old pool
export async function refreshIdeas(deps: IdeaDeps): Promise<number> {
  const current = goodIdeas(await deps.read());
  const input = current.length ? `Already in use:\n${current.map((i) => i.label).join("\n")}` : "None in use yet.";
  const fresh = goodIdeas(await deps.ask(IDEAS_INSTRUCTIONS, input), current);
  const passed: SceneIdea[] = [];
  for (let i = 0; i < fresh.length; i += SCREEN_BATCH) {
    const batch = fresh.slice(i, i + SCREEN_BATCH);
    // A screen that fails says nothing, so that idea isn't offered
    const verdicts = await Promise.all(batch.map((idea) => deps.flagged(`${idea.label}\n${idea.words}`).catch(() => true as const)));
    passed.push(...batch.filter((_, at) => verdicts[at] === false));
  }
  if (passed.length < MIN_POOL) return 0;
  await deps.write({ ideas: passed, at: deps.now() });
  return passed.length;
}
