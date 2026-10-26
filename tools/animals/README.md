# Illustrated pets

The owner-approved character sheet is `art/approved-review.png`. The four PNG
atlases were created with the built-in image-generation tool using that reference;
the complete prompts are retained in `art/prompts.json`. The revised final death
cutouts and their prompts are `art/*_dead.png` and `art/death-prompts.json`.

Each original atlas contains healthy, blink, worried, hurt, flinch and curled
resting poses in reading order. The sleeping-looking sixth cell is no longer used;
a separate sideways collapsed, cross-eyed death illustration replaces it.
The PNGs have real alpha; RGB colours in transparent pixels are
not part of the visible artwork. Keep these originals when revising the designs.

Run `python3 tools/animals/generate_lottie.py` from the repository root to regenerate
the four Android raw resources. No Python packages are required. Every JSON embeds
one living-pose atlas and one death cutout (halved on the way in: the original has
far more detail than the pet is ever drawn at, and the app keeps the decoded bitmap in memory). The result works offline
without an image loader, external paths or a new Android dependency.

The animations combine illustrated poses with grounded breathing, short blinks,
gentle sway and a compact impact recoil. These are raster-backed Lottie animations,
not separately rigged vector ears, limbs or fur. Their composition remains 512 px
square. The existing marker names and frame spans are preserved, so health/counting
logic and the pet picker continue to use the same resources. The death sequence
leans into a sideways collapse, settles, then stays completely still, with slack
paws and X-shaped eyes. It has no smile, breathing, blink or sleeping pose. The
existing daily-limit/death semantics are not changed.

The source artwork does not use mathematically equal rows: the crop boundary is
y=568. Visible alpha bounds and a shared per-animal scale align all paws to y=470.
If artwork is replaced, remeasure those bounds and review all pose transitions.

Visual verification uses the official `diffusionstudio/lottie` Skottie player.
Copy each generated JSON to a separate `public/projects/realitycheck/scene-N/lottie.json`.
Inspect frames 0, 53, 180, 360, 480, 600, 723, 740, 780, 800 and 981, plus playback
and the idle loop boundaries. Check clipping, transparency, pose alignment, blink
transitions and the final still pose over both light and dark backgrounds.

## Verification for this revision

- Reviewed all six poses in the official player and checked animated playback.
- `art/animation-preview.png` shows healthy and hurt frames;
  `art/happy-to-death-preview.png` shows healthy and final dead frames. Both are
  Skottie renders, not concept sheets. Source artwork and prompts are in `art/`.
- Verified PNG alpha, exact marker spans, a single visible pose at every frame,
  deterministic generation, and exact resource inclusion in the debug APK.
- Verified the replacement death artwork in the official player. Independently
  rendered frames 922, 923, 940, 960 and 981 are pixel-identical for every animal;
  the final loop contains no breathing, blinking or residual transform motion.
- `:app:assembleDebug` completed. Two existing theme compilation issues were
  corrected: the obsolete `dynamicColor` preview argument and the missing
  `ExperimentalTextApi` opt-in for variable fonts.
- The full unit-test task is blocked during compilation by the pre-existing
  `OverlayReactionsTest.kt` references to unimplemented `shouldPlayReaction` and
  `DEATH_SEQUENCE_MS`. That test was not changed as part of this artwork update.
- Device rendering/performance has not been tested. The four raster-backed
  resources total about 13.4 MB before APK compression; each pet shares one decoded
  1536x1024 atlas among its living poses plus a separate final death cutout.

## Afraid pose

`art/<animal>_afraid.png` (512x568, same scale as an atlas top-row cell) is the panicked face
shown while an arrow is incoming: wide eyes with pinpoint pupils, raised brows, gasping mouth,
ears back, paws raised. `art/afraid-bounds.json` holds its alpha bounds; prompts and a
healthy | afraid | pain comparison are in `art/afraid/`. The generator appends an `afraid`
marker (frames 982-1042) after `dead`, so no earlier marker span changes.
