# Pet picker behaviour frames

Eight generated RGBA PNGs, 384×384, also copied byte-for-byte to
`app/src/main/res/drawable-nodpi/`. Each pet has exactly two final frames.
Art was created by the built-in `image_gen.imagegen` tool from the approved
character references. Exact prompts, references and selection decisions are in
`prompts.json`; untouched generator outputs are in `source/`.

`preview.png`: rows are cat, panda, dog, bunny; columns are frame 1, frame 2,
and a 50/50 alignment overlay on a light background. No pet artwork was drawn
or repainted with code. The `*-alignment-reference.png` files are cropped and
resized generator frames used as inputs to refinement calls.

## Cropping and verification

Run `/usr/bin/python3 tools/animals/behaviours/prepare.py` (Pillow required).
One global margin crop establishes two equal contiguous source cells. Cell
pitch is measured from stationary feet. Both cells then use the SAME guard
rectangle, union alpha bounding box, resize and placement. No frame is fitted
to its individual alpha bounds. The shared guard crop discards outer generator
specks; alpha values are preserved. Faint alpha=1 specks can remain inside the
art rectangle, so both strict and visible alpha bounds are recorded.

All eight files pass: RGBA, 384×384, every border pixel alpha=0, identical
resource copies, and bottom alpha bound y=346 (90.1% height). At least 24 px
padding surrounds the pair's longest extent; narrower poses retain more space.

Bounding-box differences below are frame 2 minus frame 1 in pixels, ordered
left, top, right, bottom. Full coordinates are in `verification.json`.

| Pair | Strict alpha > 0 | Visible alpha > 1 |
| --- | --- | --- |
| Cat | (0, 0, 0, 0) | (0, 12, 0, 0) |
| Panda | (0, 0, 0, 0) | (0, 0, 0, 0) |
| Dog | (-3, 0, 1, 0) | (-5, 4, 39, 0) |
| Bunny | (0, 0, 0, 0) | (0, 0, 0, 0) |

The cat's upper extent changes with its ear twitch; the dog's right extent
changes with the tail swing. Bounding-box agreement is not proof of identical
interior pixels: minor generated fur/shading and facial variation remains,
most noticeably in the panda and dog. Their fixed feet share the baseline;
the overlay exposes the remaining variation. No app source code was changed.
