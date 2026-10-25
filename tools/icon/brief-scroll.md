# DoomPet launcher icon — round 2: 10 variants of the "scroll arrow" concept

Use your built-in image generator (image_gen) to create 10 variants of ONE chosen icon concept for
DoomPet, an Android app. Save each accepted, unmodified generator output as PNG to
`tools/icon/art/scroll/scroll_NN_<slug>.png` (NN = 01..10). Record the exact prompt submitted for
each in `tools/icon/art/scroll/prompts.json`. Do not touch any other files. Do NOT modify app
resources. Do not draw anything with code; all pixels come from the generator.

## What the app does
DoomPet stops doomscrolling. While the user scrolls Reels / Shorts / TikTok, every reel fires a
little toy arrow at the user's cute pet (cat, dog, bunny or panda); too many reels and the pet gets
hurt. Guilt, but cute — never gory.

## The chosen concept (attached image `tools/icon/art/variants/icon_07_scroll_arrow.png`)
A rounded cream smartphone, seen front-on, with cat ears poking up from its top edge (the phone IS
the pet). The screen shows a stack of chunky chevrons; a toy arrow with a coral/pink fletching is
stuck into the screen, "pinning" the scroll. Deep teal background, warm cream foreground, flat
graphic take on the app's soft picture-book style (thin warm brown-grey outlines, light shading).

## REQUIRED change for every variant
The chevrons must point UP (like ^ ^ ^), because on Reels/Shorts the user swipes UP to get the next
video. The reference has them pointing down — that is wrong; flip them. The arrow still pins the
scroll (stuck into the screen / chevron stack).

## Shared rules (all 10)
- Square, OPAQUE full-bleed background: a FLAT solid colour (no gradient, no texture) so the
  icon can be rescaled and padded afterwards. Centre the subject with some background on every
  side. Do NOT reject or regenerate an image because of subject size or framing — scaling to the
  adaptive-icon safe zone is done later in post-processing.
- Save each accepted image to its `scroll/` path IMMEDIATELY after generating it, before starting
  the next variant. `scroll_01_classic_up.png` and `scroll_02_vertical_pin.png` already exist:
  skip them and generate 03..10.
- Bold, simple, readable at 48 dp on a home screen. Few small details, thick confident shapes.
- No text, letters, numbers, logos, watermark, border, rounded-corner frame or device bezel mockup.
- Toy arrow only: no realistic weapon, no blood.

## The 10 variants
1. `classic_up` — faithful to the reference, chevrons flipped UP (three chevrons), arrow coming in
   from the right, stuck in the middle chevron. Deep teal background.
2. `vertical_pin` — the arrow flies straight DOWN from above the phone, against the scroll
   direction, and is stuck into the top chevron — "stopping" the upward scroll. Teal background.
3. `cat_face_phone` — same, but the phone's top area also has two small worried cat eyes and a tiny
   mouth above the screen, so the phone clearly reads as a kitten. Midnight-navy background.
4. `puppy_ears` — floppy golden puppy ears hanging off the top corners of the phone instead of cat
   ears. Chevrons up, arrow from the left. Warm coral background.
5. `bunny_ears` — tall grey-and-pink bunny ears on top, one bent over. Chevrons up, arrow from the
   right. Lavender/purple background.
6. `panda_ears` — round black panda ears, phone body black-and-cream like a panda. Chevrons up.
   Mint-green background.
7. `bandaged` — the cat-ear phone with a small bandage on one corner and a single tear near the top,
   arrow stuck in the screen, chevrons up. Slightly sad mood. Deep teal background.
8. `tilted_dynamic` — phone tilted ~12°, chevrons up with a little motion swoosh suggesting fast
   upward scrolling, arrow pinning it mid-swoosh. Energetic. Orange-red background.
9. `flat_minimal` — most minimal, logo-like version: pure flat shapes, no shading, 2–3 colours
   only (cream phone, teal background, coral arrow + ears inner), two chevrons up, very thick
   strokes. Should look great as a monochrome silhouette too.
10. `screen_glow` — dark charcoal background, the phone's screen glows soft teal like late-night
    scrolling, cream chevrons up on the glowing screen, coral arrow stuck in it, cat ears catching
    the glow. Moody but cute.

Generate all 10. If an output has chevrons pointing down, text, a frame, a checkerboard, clipped
key content or gore, regenerate it. When done, list the saved files.
