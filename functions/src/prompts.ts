// What Our AI makes for a scene, mirroring the app's prompt kit (ui/builder/PromptKit.kt): the same slots,
// in the same order, with the same rules. The app sends only these fields; the prompts are built here so
// a client can't send arbitrary prompt text.

export type Slot =
  | "START" | "START_ALT"
  | "MIDDLE_1" | "MIDDLE_1_ALT"
  | "MIDDLE_2" | "MIDDLE_2_ALT"
  | "MIDDLE_3" | "MIDDLE_3_ALT"
  | "END" | "PROJECTILE" | "MARK";

export type Style = "CARTOON" | "CLAY" | "PIXEL" | "PHOTO";
export type Life = "CREATURE" | "OBJECT" | "STILL";

export interface Kit {
  // What's in the photo, in the user's words: "my red car"
  subject: string;
  // What gets thrown at it: "stones"
  thrown: string;
  style: Style;
  // 0..3 images between Start and Final
  middles: number;
  blinks: boolean;
  life: Life;
  // The thrown thing flies nose first, so it is drawn pointing up
  alongPath: boolean;
}

export const STYLE_WORDS: Record<Style, string> = {
  CARTOON: "Bold flat cartoon sticker",
  CLAY: "Cute 3D clay figure",
  PIXEL: "Chunky pixel art",
  PHOTO: "Realistic, close to the photo",
};

// What every frame of a frame scene must be, whichever way it's made
export const FRAME_RULES = "Transparent background: nothing else in the picture, no ground, shadow, text or frame. No blood or gore.";

const MIDDLES: Slot[] = ["MIDDLE_1", "MIDDLE_2", "MIDDLE_3"];
const ALT: Partial<Record<Slot, Slot>> = {
  START: "START_ALT", MIDDLE_1: "MIDDLE_1_ALT", MIDDLE_2: "MIDDLE_2_ALT", MIDDLE_3: "MIDDLE_3_ALT",
};
const PARENT: Partial<Record<Slot, Slot>> = Object.fromEntries(Object.entries(ALT).map(([k, v]) => [v, k]));

// How hurt each in-between image is, for 1, 2 or 3 of them
const DAMAGE = [
  ["about half wrecked"],
  ["hit a few times, a little damaged", "badly damaged, barely holding up"],
  ["hit a few times, a little damaged", "clearly damaged", "badly damaged, barely holding up"],
];

export const MAX_TEXT = 60;

// Rejects anything the app would never send. Returns the cleaned kit.
export function parseKit(raw: unknown): Kit {
  const r = (raw ?? {}) as Record<string, unknown>;
  const text = (v: unknown, name: string) => {
    if (typeof v !== "string" || !v.trim() || v.length > MAX_TEXT) throw new Error(`Bad ${name}`);
    return v.trim();
  };
  const style = r.style as Style;
  const life = r.life as Life;
  if (!(style in STYLE_WORDS)) throw new Error("Bad style");
  if (!["CREATURE", "OBJECT", "STILL"].includes(life)) throw new Error("Bad life");
  const middles = r.middles;
  if (typeof middles !== "number" || !Number.isInteger(middles) || middles < 0 || middles > 3) throw new Error("Bad middles");
  return {
    subject: text(r.subject, "subject"),
    thrown: text(r.thrown, "thrown"),
    style,
    middles,
    blinks: r.blinks === true,
    life,
    alongPath: r.alongPath === true,
  };
}

// The slots to make, in order: Start, the in-betweens (each followed by its blink frame), Final, what is
// thrown, the mark. A still scene gets no blink frames.
export function slotsFor(kit: Kit): Slot[] {
  const blinks = kit.blinks && kit.life !== "STILL";
  const stages: Slot[] = ["START", ...MIDDLES.slice(0, kit.middles)];
  return [...stages.flatMap((s) => (blinks ? [s, ALT[s]!] : [s])), "END", "PROJECTILE", "MARK"];
}

export function parentOf(slot: Slot): Slot | undefined {
  return PARENT[slot];
}

const RULES = (kit: Kit) =>
  `${STYLE_WORDS[kit.style]} style. Transparent background: nothing else in the picture, no ground, ` +
  "shadow, text or frame. Damage fits what it is: a thing gets dents, cracks and scuffs; a creature gets " +
  "bruises, bandages and a tired look. Cartoonish, no blood or gore.";

const SAME_FRAME = "Keep exactly the same camera, angle, size and position as the given image, so they line up when swapped.";

// The prompt for one slot. Start and the thrown thing and mark are made fresh; every other stage is an edit
// of the Start image, and a blink frame an edit of its stage.
export function promptFor(kit: Kit, slot: Slot): string {
  const rules = RULES(kit);
  const parent = PARENT[slot];
  if (parent) {
    const change = kit.life === "CREATURE" ? "with its eyes closed" : "with one small detail changed, like a light switched on or a flag flipped";
    return `The given image, unchanged except ${change}. ${SAME_FRAME} ${rules}`;
  }
  switch (slot) {
    case "START":
      return `${kit.subject} from the photo, untouched, whole and centered, filling about 80% of a square image, ` +
        `clearly the same ${kit.subject.replace(/^my /, "")}. ${rules}`;
    case "END":
      return `The same ${kit.subject} at the end, defeated by ${kit.thrown}: completely wrecked if it's a thing, ` +
        `knocked out flat with X eyes if it's a creature. ${SAME_FRAME} ${rules}`;
    case "PROJECTILE":
      return `A single one of the ${kit.thrown} on its own, centered, filling most of a square image` +
        `${kit.alongPath ? ", pointing straight up" : ""}. ${rules}`;
    case "MARK":
      return `The small mark one of the ${kit.thrown} leaves where it hits (a crack, dent, splat or bruise), ` +
        `on its own, centered in a square image. ${rules}`;
    default: {
      const damage = DAMAGE[kit.middles - 1][MIDDLES.indexOf(slot)];
      return `The same ${kit.subject}, ${damage} by ${kit.thrown}. ${SAME_FRAME} ${rules}`;
    }
  }
}

// Which image a slot is made from: the user's photo, the Start image, its stage, or nothing (made fresh)
export function sourceOf(slot: Slot): "photo" | "start" | "parent" | "none" {
  if (slot === "START") return "photo";
  if (PARENT[slot]) return "parent";
  if (slot === "PROJECTILE" || slot === "MARK") return "none";
  return "start";
}
