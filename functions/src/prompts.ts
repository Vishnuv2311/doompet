// The art styles a frame scene can be drawn in, and what every frame must be. The prompts are built on the server
// from these, so a client can't send arbitrary prompt text.

export type Style = "CARTOON" | "CLAY" | "PIXEL" | "PHOTO";

export const STYLE_WORDS: Record<Style, string> = {
  CARTOON: "Bold flat cartoon sticker",
  CLAY: "Cute 3D clay figure",
  PIXEL: "Chunky pixel art",
  PHOTO: "Realistic, close to the photo",
};

// What every frame of a frame scene must be, whichever way it's made
export const FRAME_RULES = "Transparent background: nothing else in the picture, no ground, shadow, text or frame. No blood or gore.";
