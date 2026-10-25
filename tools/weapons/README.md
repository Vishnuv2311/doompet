# Storybook toy weapon sprites

These sprites were illustrated with the built-in `image_gen.imagegen` tool using
`tools/animals/art/approved-review.png` and `tools/animals/art/cat.png` as style
references. All artwork pixels come from the image generator. Python/Pillow only
crops, resizes, places the generated images on canvases, assembles the review
sheet, and verifies the exports; it does not draw any artwork.

## Final files

Every file below exists both in `tools/weapons/art/` and in
`app/src/main/res/drawable-nodpi/`. The two copies are byte-identical.

| Filename | Size, width × height | Contents |
| --- | --- | --- |
| `weapon_bow.png` | 384 × 384 px | Warm wooden shortbow, coral grip, cream string, nocked upright arrow |
| `weapon_blaster.png` | 384 × 384 px | Sky-blue and cream toy ray blaster, coral dial, upward emitter |
| `weapon_machine_gun.png` | 384 × 384 px | Sage and cream hand-crank toy, four upward barrels, wooden handle |
| `projectile_bolt.png` | 96 × 192 px | Isolated upward blue energy capsule with cream-white core |
| `projectile_pellet.png` | 96 × 192 px | Peach foam ball in the upper half, short faint downward motion trail |
| `effect_puff.png` | 192 × 192 px | Soft cream cloud puff |

All six are PNG RGBA with real alpha transparency. The entire outer border has
alpha 0, with at least 6% transparent padding on each side. Content is centred
except for the intentionally upper-half pellet. Weapons and projectiles point
straight up. Source aspect ratios and generated shading/alpha are preserved.

## Sources and review

- `art/source/weapon_bow.png`, `weapon_blaster.png`, `weapon_machine_gun.png`,
  and `effect_puff.png` are the untouched 1254 × 1254 generator outputs.
- `art/source/projectile_bolt.png` and `projectile_pellet.png` are the untouched
  887 × 1774 generator outputs.
- `art/source/projectile_bolt_rejected_01.png` and
  `effect_puff_rejected_01.png` retain the first attempts, rejected because they
  included an unwanted blaster alongside the effect. They are not app resources.
- `art/prompts.json` records the exact submitted prompts, tool name, references,
  transparency setting, accepted source files, and rejected attempts.
- `art/preview.png` is a 1320 × 640 contact sheet. Its upper half uses `#FAF6F0`
  and its lower half uses `#202028`. Columns follow the table above. Each half
  shows a larger review copy and a small copy below it: weapon canvases are 64 px
  high, projectile canvases 24 px high, and puff canvas 28 px high. These are
  pixel-size readability previews, not device screenshots or dp measurements.
- `art/validation.json` records exact export sizes, alpha bounds, crop rectangles,
  placement, border checks, and duplicate-copy checks.
- `prepare_sprites.py` reproduces all exports, the preview, and validation report
  from the saved generated sources. It requires Python 3 and Pillow.

## Replacing artwork

1. Use the built-in image generator with both pet references and the relevant
   prompt from `art/prompts.json`. Request actual transparent alpha. Keep shapes
   simple, toy-like, warm and softly illustrated; weapons must point up.
2. Inspect the generated PNG. Reject painted backgrounds, text, clipping,
   realistic/military styling, incorrect orientation, or extra objects. For a
   projectile or puff, generate only the isolated effect.
3. Save the unmodified accepted output to its matching `art/source/` path.
   Record the exact prompt, references, and any changed source metadata in
   `art/prompts.json`. Preserve rejected attempts separately if useful.
4. Run `python3 -B tools/weapons/prepare_sprites.py` from the repository root
   using an interpreter with Pillow installed. The script writes only beneath
   `tools/weapons/` and `app/src/main/res/drawable-nodpi/`.
5. Inspect every exported sprite and `art/preview.png`. Check both background
   colours and the small copies. Keep the filenames and dimensions in the table
   stable so Android resource identifiers remain unchanged.

The trim measurement ignores distant almost invisible alpha speckles (alpha
values at or below 8) and includes four source pixels of margin around the
measured content. This affects the crop bounds only: no pixels are repainted and
no alpha-removal or background-replacement operation is applied. Crops are
resized proportionally with Lanczos and placed on fully transparent canvases.
The pellet is scaled to about 68 px wide and placed at y=24 to keep its ball in
the upper half; recheck that placement if its source composition changes.

## Verification

All accepted originals and final exports were visually inspected. The contact
sheet was reviewed at large and small sizes on both backgrounds. Automated
checks passed for PNG format, RGBA mode, exact dimensions, fully transparent
borders, minimum padding, nonempty artwork, and byte-identical Android copies.
No app code was changed. Device rendering was not tested for this artwork task.
