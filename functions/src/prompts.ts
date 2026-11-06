// The art styles a frame scene can be drawn in, and what every frame must be. The prompts are built on the server
// from these, so a client can't send arbitrary prompt text.

// The app's KitStyle names, in its order. The first four are the original ones; old builds send only those.
export const STYLES = [
  "CARTOON", "CLAY", "PIXEL", "ANIME", "SOFT_ANIME", "FILM_3D", "COMIC",
  "CHIBI", "MANGA", "POP_ART", "KAWAII", "SKETCH", "CRAYON",
  "WATERCOLOUR", "OIL", "WOODBLOCK", "MADHUBANI", "STAINED_GLASS", "GRAFFITI",
  "PLUSH", "BRICKS", "BLOCKS", "LOW_POLY", "PAPER", "ORIGAMI",
  "NEON", "VAPORWAVE", "PHOTO",
] as const;

export type Style = (typeof STYLES)[number];

export const STYLE_WORDS: Record<Style, string> = {
  CARTOON: "Bold flat cartoon sticker",
  CLAY: "Cute 3D clay figure",
  PIXEL: "Chunky pixel art",
  ANIME: "Anime TV show",
  SOFT_ANIME: "Soft hand-painted anime film with gentle colours",
  FILM_3D: "Glossy 3D animated family film",
  COMIC: "American comic book with halftone dots",
  CHIBI: "Chibi with a huge head",
  MANGA: "Black and white manga ink",
  POP_ART: "Pop art with bold flat colours",
  KAWAII: "Kawaii sticker with a thick white outline",
  SKETCH: "Pencil sketch",
  CRAYON: "Wax crayon child's drawing",
  WATERCOLOUR: "Loose watercolour",
  OIL: "Thick oil painting",
  WOODBLOCK: "Japanese woodblock print",
  MADHUBANI: "Indian Madhubani folk art",
  STAINED_GLASS: "Stained glass",
  GRAFFITI: "Spray paint graffiti",
  PLUSH: "Soft plush toy",
  BRICKS: "Built from plastic toy bricks",
  BLOCKS: "Blocky voxel game cubes",
  LOW_POLY: "Low poly 3D",
  PAPER: "Layered paper cutout",
  ORIGAMI: "Folded origami paper",
  NEON: "Glowing neon lines",
  VAPORWAVE: "Vaporwave pastel 80s",
  PHOTO: "Realistic, close to the photo",
};

// What every frame of a frame scene must be, whichever way it's made
export const FRAME_RULES = "Transparent background: nothing else in the picture, no ground, shadow, text or frame. No blood or gore.";
