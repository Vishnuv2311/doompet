// Which frames of a plan go on which sprite sheet. A frame others edit is a main pose and gets an image of its own;
// the rest are cells, each drawn on a sheet that starts as its main pose in every cell. Frames that play in sequence
// stay on one sheet where they fit, so they come from one picture. Pure, so a resumed run packs the same way.

import { FRAME_RULES, Style, STYLE_WORDS } from "./prompts";
import type { ScenePlan } from "./scenePlan";

// Beyond this, cells go too small to hold their detail
const MOST_CELLS = 9;

export interface Sheet {
  // Where its picture is stored, stable across runs
  key: string;
  main: number;
  grid: 2 | 3;
  // A frame id per cell, read left to right then top to bottom; null is a spare cell
  cells: (number | null)[];
}

export interface Packing {
  mains: number[];
  // Cells alone on their main pose, or left over from its sheets: a sheet of one would cost the same and draw it smaller
  singles: number[];
  sheets: Sheet[];
}

// What keeps a cheap scene cheap: images a plan may ask for, main poses plus sheets
export const maxImages = (frames: number) => Math.ceil(frames * 0.4) + 3;
// What a job may spend once remakes count too. At it, only the first try of each image is still made.
export const imageCeiling = (frames: number) => Math.ceil(maxImages(frames) * 1.5);

export const imagesFor = (p: Packing) => p.mains.length + p.singles.length + p.sheets.length;

// Each clip's cells, in the order the clips first show them, under the main pose they edit
function cellsByMain(plan: ScenePlan, isMain: (id: number) => boolean): Map<number, number[][]> {
  const seen = new Set<number>();
  const byMain = new Map<number, number[][]>();
  for (const clip of plan.clips) {
    const inClip = new Map<number, number[]>();
    for (const id of clip.frames) {
      if (seen.has(id) || isMain(id)) continue;
      seen.add(id);
      const main = plan.frames[id].from!;
      inClip.set(main, [...(inClip.get(main) ?? []), id]);
    }
    for (const [main, cells] of inClip) byMain.set(main, [...(byMain.get(main) ?? []), cells]);
  }
  return byMain;
}

// Fills sheets clip by clip. A clip that doesn't fit starts a new sheet; one too big for any sheet is split.
function groupCells(clips: number[][]): number[][] {
  const groups: number[][] = [];
  let current: number[] = [];
  const flush = () => {
    if (current.length) groups.push(current);
    current = [];
  };
  for (const clip of clips) {
    if (current.length + clip.length > MOST_CELLS) flush();
    for (let at = 0; at < clip.length; at += MOST_CELLS) {
      if (current.length === MOST_CELLS) flush();
      current = [...current, ...clip.slice(at, at + MOST_CELLS)];
    }
  }
  flush();
  return groups;
}

export function packSheets(plan: ScenePlan): Packing {
  const edited = new Set(plan.frames.map((f) => f.from));
  const isMain = (id: number) => plan.frames[id].from === null || edited.has(id);
  const mains = plan.frames.map((_, id) => id).filter(isMain);
  const byMain = cellsByMain(plan, isMain);
  const singles: number[] = [];
  const sheets: Sheet[] = [];
  for (const main of mains) {
    let sheetsHere = 0;
    for (const cells of groupCells(byMain.get(main) ?? [])) {
      if (cells.length === 1) {
        singles.push(cells[0]);
        continue;
      }
      const grid = cells.length <= 4 ? 2 : 3;
      const spare = Array.from({ length: grid * grid - cells.length }, () => null);
      sheets.push({ key: `${main}-${sheetsHere++}`, main, grid, cells: [...cells, ...spare] });
    }
  }
  return { mains, singles, sheets };
}

export function sheetPrompt(plan: ScenePlan, sheet: Sheet, style: Style): string {
  const cells = sheet.cells.map((id, i) => `Cell ${i + 1}: ${id === null ? "no change at all" : plan.frames[id].prompt}.`).join("\n");
  return `The given image is a sprite sheet for animation: ${sheet.cells.length} copies of one picture in a strict grid of ${sheet.grid} columns and ${sheet.grid} rows, read left to right then top to bottom. Edit it into the frames of an animation by changing each copy only as its cell says below.
Keep every copy in its exact place and at its exact size. It stays on exactly the same spot unless its cell says otherwise, and every part its cell doesn't mention stays exactly as it is in the given image: same outline, same colours, same details. Keep the same character, art style, camera and angle in every cell, and every copy keeps facing the same way as in the given image, whatever it is doing. Nothing touches or crosses into a neighbouring cell. Draw no grid lines, numbers, labels or borders.
${cells}
${STYLE_WORDS[style]} style. ${FRAME_RULES}`;
}
