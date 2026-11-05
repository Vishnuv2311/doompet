# Baby · mosquitoes (the default scene)

The scene new users start on: a baby bitten by a mosquito for every reel, sicker at each stage, very sick at the limit. It is a frame scene built into the app at `app/src/main/assets/builtin/baby/` (`SceneChoice.BABY`).

- `art/`: the source pictures, drawn by Codex's image generation (2026-11-05) on a white background, 1024 px, stored as WebP at quality 95. `f00`..`f15` are the baby (same pose, camera and scale in every one), `m0`..`m3` the mosquito (flying wings up, wings down, diving, flying away full).
- `build.mjs`: cuts out the white background, makes the 384 px frames and the 256 px mosquito frames (flipped to face left as it comes in), and writes `scene.json` with the clips, stages and throw.

```bash
node tools/baby/build.mjs tools/baby/art app/src/main/assets/builtin/baby
```

It needs `functions/node_modules` (for `sharp`): run `npm install` in `functions/` first.

## The story

| Stage | From | Idle (when the user stops) | Hit (each reel) |
|---|---|---|---|
| 0 | 0 | happy, giggling, pacifier (f00, f01) | first bite, pacifier pops out (f02) |
| 1 | 0.25 | scratching a bump, pouting (f03, f04) | crying (f05) |
| 2 | 0.5 | sniffling, rubbing an eye, glancing at the viewer, 2 mosquitoes (f06, f07) | crying at the viewer (f08) |
| 3 | 0.75 | fever, thermometer, arms up to the viewer, 3 mosquitoes (f09, f10) | bawling (f11) |
| 4 | 1 | very sick: blanket, ice pack, pleading eyes, 4 mosquitoes (f13, f15) | weak wail (f14); entered through f12 |

The hit clip is the loud part; the idle loop is quieter, so the baby calms a little while the user stops scrolling. Keep it a cartoon: no blood, no hospital, never limp or still.

## Redrawing a frame

Ask Codex (`codex exec -i art/f00.png ...`) to edit from `art/f00.png` (or `art/f15.png` for the last stage), keeping the same face, onesie, sitting pose, camera, scale and position, on a plain white background with no floor shadow. Save it under the same name in `art/`, then run the build. Check alignment by overlaying the new frame on its neighbours before shipping.
