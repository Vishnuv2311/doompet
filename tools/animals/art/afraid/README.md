# Afraid / imminent-hit sprites

Created with the built-in `image_gen` tool, editing the existing healthy characters. All pet artwork is generator output. The selected versions are cat v3, dog v2, bunny v2 and panda v1; earlier drafts are retained in `source/`. Exact prompts and references are recorded in `prompts.json`.

Final files: `../cat_afraid.png`, `../dog_afraid.png`, `../bunny_afraid.png`, `../panda_afraid.png`. Each is a 512×568 RGBA PNG with every outer border pixel at alpha 0. They show wide open eyes, tiny pupils, raised brows, an open gasp and two raised forepaws; each has exactly four limbs. No tears or bandages.

`preview.png` is a 1:1 contact sheet on a light background. Rows: cat, dog, bunny, panda. Columns: healthy | afraid | existing pain. Healthy is the untouched atlas crop `(0, 0, 512, 568)`; pain is `(512, 568, 1024, 1024)`, translated vertically to align visible feet, without resizing. The source reference crops are retained in `reference/`.

## Placement and measurement

Head height is a manually inspected crown-to-chin measurement **excluding ears**, with the same landmarks applied to each healthy and generated character. Approximate measurements are recorded in `measurements.json`; they are estimates, not automatic anatomical segmentation. This avoids treating folded bunny ears as a change in head scale.

| Animal | Healthy head height | Afraid head height | Ratio | Foot baseline y |
|---|---:|---:|---:|---:|
| Cat | 242 px | 242.02 px | 1.0000 | 518 |
| Dog | 234 px | 234.21 px | 1.0009 | 530 |
| Bunny | 201 px | 201.05 px | 1.0003 | 534 |
| Panda | 261 px | 260.77 px | 0.9991 | 536 |

Generated originals were cropped with 10 source pixels of clearance around the visible pet, uniformly downsampled with macOS `sips` (integer rounding only), then placed through transparent crop padding. No pet pixels were drawn, painted, warped, or procedurally generated. PIL was used for cropping, measurements and verification, including composing the review contact sheet. `working/` retains the intermediate crops and resized images.

`../afraid-bounds.json` contains exact **alpha > 0** bounds, `[left, top, right, bottom]`, with right and bottom exclusive, for all four finals and healthy cells. The original atlases have faint nonzero alpha outside the animals, so their raw bounds can reach the cell edges. Those values are intentionally preserved rather than substituted with estimated silhouettes. Placement uses alpha ≥ 8 to locate the visible pet; this threshold is for measurement only and is never applied to alter an image's alpha. Faint antialiasing may extend a few pixels beyond the visible foot baseline.

All generator results and final sprites were inspected with `view_image`. Final verification checked dimensions, RGBA mode, fully transparent borders, no clipping, open-eyed fear expression, four-limb anatomy, baseline alignment and the same-scale healthy/afraid/pain comparison.
