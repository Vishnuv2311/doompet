# Living scenes: design

Date: 2026-10-29. Status: draft for the owner's review. Prototype: the Motion Lab artifact (https://claude.ai/artifact/Kb5k4pakTwnMbJDZg1uTUk, version 12), which the owner approved on 2026-10-29.

## Why

The owner tested the first user scenes and called them dead: "no life, no motion, only a static image changed each stage". A user scene today is 2 to 5 stills swapped at thresholds, a projectile on an arc and crack decals. The built-in pets feel alive because they were hand-animated; AI-made scenes have nothing comparable.

The goal is that a scene made from any description ("my dog, bees", "a pigeon, kids throw pebbles", "my car, stones") plays like a small cartoon: the victim visibly lives, every reel lands a hit that comes from somewhere and leaves a mark that fits the cause, it gets worse with every reel, and it ends in a clear defeated pose at the daily limit. User creativity is the only limit. Battery and heat stay a release gate.

## What the owner decided

These came from the owner while testing the lab. They are requirements, not suggestions.

1. **Same character to the end.** The victim is never swapped for another picture or emoji. The woken, hurt and final looks are AI edits of the start image.
2. **Damage on every reel, relative to the limit.** One glance tells how far through the day the user is. No jump at the end: the final state is the extreme of what came before.
3. **Damage follows the cause and stays where it lands.** A bee sting is a puffy welt with the stinger in it, on the nose or around the eyes; a pellet is a small welt with ruffled fur; a stone cracks glass or dents metal. Never tint the whole body for hits that land in one place (the owner called out a "red dog"). Two different thrown things never leave the same mark, even on the same victim.
4. **Alive, hurt and dead move differently**, and the AI picks the moves per victim.
5. **No common-sense mistakes.** A hit always changes what the victim is doing: a sleeping cat jolts awake, may doze off again only until it is hurt, and never sleeps through a hit. An unaware victim does not flinch. Things have no tears or breath unless they have a face. Nothing smiles while hurt.
6. **Natural endings.** Nothing turns upside down unless the user asks for it. An upright victim falls on its side, a lying one goes limp, a thing collapses or melts. The end pose comes from the AI final image, not from rotating the start image.
7. **Every hit comes from somewhere visible.** The AI infers a thrower when the user doesn't name one ("kids throw pebbles" is a kid's hand; "a toy plunger arrow" is a toy bow). It appears small at a random screen edge, winds up and throws or fires. Nothing appears in the middle of the reel. Things that come on their own (bees, rain, lightning, falling bamboo) have no thrower.
8. **Thrown things are small in flight** (about 16 dp; see "Calls made") and come from a random screen edge; drops come from the top. This replaces the earlier "spawn 30 to 40 px outside the widget".
9. **The AI fills in what the user left out**: size, weight, sharpness, heat, wetness of the thrown thing, the victim's material and colours, where hits land, what many hits on one spot do, what stays, how it ends. It shows the user what it decided.
10. **Any subject**: animals, people (generic, never a real identifiable person), cars, objects, food, brains.
11. **Idle motion**: about 10 s of movement after each reel, then sleep. An opt-in "always on" setting (1 to 2 fps) with a battery warning.
12. **Server recipe model: OpenAI** with the existing key (not Claude). The lab's recipes were written by Claude, so the OpenAI version must be re-tested against the same test prompts.
13. **One credit buys a whole living scene**, all of its images (up to 8).
14. **Battery: measure first.** Build the engine, measure on the Pixel 8 profile build, then cut frame rate or effects until it fits. The current budget (0.5 s CPU per 10 s while scrolling fast, 0.85 s ceiling, zero redraws at rest) stays the gate.
15. **Redoing images: free, limited.** Each scene includes 3 single-image redos for free; 1 credit buys 3 more. A recipe edit that needs an image the job didn't make (asleep needs WOKEN, adding a thrower needs THROWER, turning "stays" on needs STAYS, a new damage kind needs a new MARK) uses the same allowance. Redoing VICTIM counts as one redo but also remakes WOKEN, HURT and FINAL, which are edits of it.
16. **Real people, including the user's own face, are allowed.** Our AI keeps the likeness from the photo. The user may submit such a scene to the marketplace, where the manual review decides whether it is allowed. This replaces the earlier spec's blanket "no identifiable real person in the marketplace": review is now case by case. Children and sexual or hateful content stay refused at moderation, as today.
17. **Our AI makes only living scenes**, replacing today's stage-still job, and keeps the style choice (Cartoon, Clay, Pixel, Photo) for all of a scene's images. The lab tested only cartoon, so the other three styles are part of the re-test.
18. **The widget is 80 dp** (today it is 132 dp).

## Goals

- Our AI turns a photo or description into a living scene in one job: a recipe plus all of its images.
- A new renderer in the overlay plays any recipe: idle, sleep and wake, thrower, flight, impact, local damage, things that stay, per-reel body change, hurt stage, finale, after-death motion.
- Packs carry the recipe, so shared and marketplace scenes play the same everywhere.
- Every recipe passes code checks for contradictions before it is used, on the server and again on import.

## Non-goals (this version)

- AI frame sequences for motions the primitives can't express ("the fish jumps out of the bowl"). The recipe keeps a `needsFrames` list so the builder can say what was left out; generating frames is later.
- Your AI (ChatGPT/Gemini) producing recipes. Your AI packs keep working as today's stage-still scenes (schema 1). How Your AI gets recipes is a later design.
- Face rigs (nod, blink, look) on a user's own face photo.
- Sound.
- Rewriting the built-in pets: they keep their Lottie poses.

## Anti-goals

- A scene that looks alive in screenshots but heats the phone. If it can't fit the budget it ships with less motion, not more CPU.
- Scripts or code in packs. Recipes are data: enums, numbers and points, validated like any untrusted input.
- A second big image pipeline. The images keep coming from the existing Our AI job, with more slots.

## The recipe

A recipe is the data the renderer plays. Its shape is the lab's (the "Recipe" box and `packJson` in the lab show it); field names below are the lab's.

| Part | Fields | Notes |
|---|---|---|
| Story | before, hit, after, day, end; checks; inferred | Plain text. Shown in the builder so the user sees what the AI decided. Never used by the renderer. |
| Subject | subject, life (CREATURE or OBJECT) | |
| State | start (AWAKE or ASLEEP), dozesOff, zzzFrom (point) | Asleep: eyes shut, slow breathing, Zzz. A hit wakes it (❗, a small jump, looks around). It dozes off again about 2 to 4 s after a hit while below hurt.from. |
| Thrower | art slot, action (THROW, SHOOT, DROP, FLICK, SWING, NONE), faces (LEFT, RIGHT, UP_RIGHT, UP_LEFT, FRONT), size | Peeks in at the volley's screen edge, slides in, winds up (about 380 ms), lets go, follows through, slides out about 650 ms after the last release. One thrower per volley; quick reels queue throws 300 ms apart. |
| Thrown | art slot, arrives (THROW_ARC, SHOOT, DROP, SLIDE_IN, FLY_IN, PUNCH_IN, ZAP), spin, pointFirst, tip, size, target (point or none), then (BOUNCE, SWALLOW, FLY_OFF, RETRACT, VANISH, AUTO) | THROW_ARC, SHOOT, DROP and FLY_IN cross the screen from a random edge far enough from the target (drops from the top) at a steady speed (1.3, 2.6, 1.5 and 0.9 screen widths a second), 220 to 900 ms. PUNCH_IN and SLIDE_IN start just outside the widget. |
| Impact | burst (NONE, DUST, SPARKS, FEATHERS, STARS, SWEAT), afraid, hitStop, flash, shake, squash | |
| Damage | kind, cause, where (1 to 4 points), color, size, swells, redness, mark art slot | kind sets behaviour only (swell, redness, how marks add up); the look is the AI-made mark image. Marks are drawn where shots land, clipped to the body, capped (24). A spot hit again grows. |
| Stays | mode (STICK, ANCHOR, STACK_TOP, STACK_SIDE, PILE, SCATTER, NONE), at, size, cap, art slot | Things that physically remain (feathers, shells, luggage, stuck arrows), separate from damage. |
| Moves | idle (move, speed, effect, at), hurt (from, move, effect, at), dead (move) | idle: NONE, VIBRATE, BREATHE, BOB, FLOAT, TALK, WAG, LOOK, NOD. hurt: NONE, PANT, WOBBLE, SHIVER, SAG, SPUTTER. dead: STILL, ROCK, TWITCH, FAINT, SPUTTER. Effects: EXHAUST, WISP, SWEAT, GLOW, DIZZY, SMOKE, STEAM, TEARS. |
| Per reel | body (NONE, SINK, INFLATE, SHRINK, TILT), amount, at, colour (NONE, SOOT, GREY), smokeFrom | Whole-body colour only for whole-body causes (soot, a fried brain). |
| Finale | transition (TIP_OVER, SLUMP, COLLAPSE, FLATTEN, POP, BURY, FLIP), then (NONE, FLAME, STARS, SMOKE, FLAG, SPARK, TOMBSTONE, GHOST), at | With a final image (always, for Our AI scenes) the transition is a short give-way (squash, dust, shake) and the final image takes over in its own pose. Marks, stuck things and the per-reel body change stop at the swap, because the final image already shows them. |
| Image prompts | victim, woken (ASLEEP only), hurt, final, thrown, mark, stays, thrower | Used by the server only. |
| needsFrames | list of text | What the primitives can't show. Shown in the builder; nothing is generated. |

Eye and mouth overlays (drawn lids, open eyes over shut art, X_X, gasp and frown) existed in the lab only to stand in for missing images. With AI images they are not needed: the woken, hurt and final images show the face. They are left out of the app.

### Logic checks (code, not AI)

Ported from the lab's `logicGuard`, run on the server after the model answers and again in `PackReader` on import. Each fix produces a sentence the builder shows ("Fixed: a thing with no face can't sleep, so it starts awake").

- A thing without a face can't be ASLEEP; asleep, the idle move is BREATHE, FLOAT or NONE.
- A thing without a face loses tears, sweat, breathing and talking (PANT becomes SAG, FAINT becomes STILL).
- Local damage never comes with a whole-body BRUISE tint, or a SOOT tint unless the damage is SCORCH.
- A thrown thing that flies off or pulls back can't also stay on the body; one that bounces off ends in a PILE, not stuck.
- SWALLOW needs a target point.
- DROP damage points move up to the top of the body in their column.
- FLIP on a creature only if the user's words ask for it ("upside down", "on its back", "belly up", "legs in the air"); otherwise TIP_OVER, or SLUMP for a picture wider than tall (aspect 1.18 or more). TIP_OVER on such a picture becomes SLUMP. The final image prompt is rewritten to match.

### The second look

After the first answer and the code checks, the server asks the model a second time with a plain-words description of what the engine will show (the lab's `describe`) and asks for `{problems, fix}`. A fix is merged by allow-listed top-level keys only, never `__proto__`, `constructor` or `prototype`. If the second call fails, the scene still goes ahead with the code checks; the builder says the second look didn't run.

## Server (Our AI)

`functions/src` today: `startJob` reserves 1 credit and queues `generateJob`, which screens the words and photo, makes START, middles, END, PROJECTILE and MARK with `gpt-image-2.5-flare` (edits of the photo or of START), screens the results, stores them and pushes.

Changes:

1. **Recipe step first.** `generateJob` sends the user's words (and the photo if allowed by the model) to the OpenAI text model with the lab's prompt (`aiPrompt` in the lab: story, checks, inferred, the options, the COMMON SENSE rules, JSON reply). Then it runs the code checks and the second look. The result is validated like untrusted input (the lab's `fromAi`: known enums only, numbers clamped, text trimmed). The model id is a new `RECIPE_MODEL` string param next to `IMAGE_MODEL`.
2. **New slot list** (`prompts.ts`): VICTIM (from the photo), WOKEN (if ASLEEP), HURT and FINAL (edits of VICTIM), THROWN, MARK, STAYS, THROWER (fresh). Prompts are built from the recipe's image prompts plus the existing style rules and SAME_FRAME. The thrown prompt adds "pointing straight up" when pointFirst. Real outputs from the lab run are in the scratchpad and show the edits keep the character.
3. **Rate limits.** The OpenAI account allows 20 images a minute. A job makes up to 8, so concurrent jobs must queue; retry 429s with backoff (the lab script waited 8 to 16 s).
4. **Credits.** Still 1 credit per job. Refund when no image was billed, or when a required slot fails (see "Calls made"). Moderation on the recipe text too (the story and prompts), not only the user's words. `startJob` takes a free description (instead of the 60-character subject and thrown fields), an optional photo, and the style.
5. **Cost.** About 8 images at medium quality plus two text calls. The owner chose 1 credit; the credit-pack prices in Play Console must be checked against this (the spec's rule: $4.99 of credits funds at most $1 of backend cost).
6. **Output.** The job document gets the recipe JSON alongside the image paths. `ResultsWorker` downloads both.

## Pack format

Schema 2. A schema 1 pack (stage stills) keeps working with today's renderer; a schema 2 pack carries `recipe.json` and named slots:

- `manifest.json`: format, schema 2, minRenderer 2, id, name, revision, files with SHA-256, and slot names to files: victim, woken?, hurt?, final, thrown, mark?, stays?, thrower?.
- `recipe.json`: the recipe without image prompts or story (those stay on the device that made it; the spec says private prompts are not exported). Story and inferred may be exported only if the user chooses to share them.
- Images: WebP, transparent. Size limits stay; entry count rises to fit 8 images plus the recipe.

`PackReader` rejects unknown enums, out-of-range numbers and points, missing required slots, and runs the logic checks (fixes are applied, not rejected). `PackFormatTest` gets hostile schema 2 cases.

## Renderer (overlay)

A new `Target` implementation, `LivingTargetView`, plays a schema 2 scene; `PetTargetView` and `StillTargetView` stay. The engine is a port of the lab's `stepNew`, `poseNew` and `draw` code, split so the logic is plain Kotlin under `scene/` (JVM-tested like `SceneLogic`) and only drawing lives in the View.

What changes in the overlay:

- **Volley band becomes edge-to-target.** Shots now cross from a screen edge, so the volley window spans from the chosen edge to the widget, not just a band at the widget's height. It is still added only for a volley and removed when it settles, still not touchable or focusable, and still a single window. If a full-width or full-height band costs too much in the measurements, the fallback is the lab's earlier near-widget spawn (`launcherSpot`).
- **Thrower** is drawn in the same volley window.
- **Idle window.** After each counted reel the target animates at a low rate for 10 s, then sleeps (zero redraws). Opt-in always-on at 1 to 2 fps is a setting with a battery warning.
- **Frame rates** stay the FrameClock's: about 24 fps while something flies, 15 for reactions, the idle rate otherwise. The lab measured a sleeping cat at about 39 frames (0.35 s CPU) per hit including waking and dozing off. The thrower and longer flights add frames; that is what the measurement phase decides.
- **Decoded art.** Up to 8 images, decoded once at display size: the four looks at the widget size, the small things at their drawn size. The 4 MiB budget is checked in the measurement phase.
- **MotionPolicy** still turns motion off in battery saver, with the screen off and from thermal status moderate up: hits then update the look instantly with no flight, thrower or idle.
- **Accessibility:** every new view sets `IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS`; animation stays inside the overlay's own drawing.

## Builder (app screens)

- The user gives a photo and/or a description. Our AI returns the recipe and images; the builder shows the story ("What happens"), "What the AI worked out that you didn't say", the logic fixes, and a live preview of the scene at real size.
- The user can change recipe fields from the lab's lists (the lab's "Recipe" panel) and redo a single image (decision 15). A redo is a new server callable, `redoSlot(jobId, slot)`, that checks the allowance, makes the one image (and its dependants for VICTIM) and screens it.
- A scene made from a photo of a person shows a note when shared: marketplace review decides whether it is published (decision 16).
- The existing slot tray and Your AI flow keep producing schema 1 scenes. Our AI's stage-still kit is removed (decision 17).

## Build order

1. **Engine core, JVM-tested.** Port the lab's logic to `scene/` (state machine for sleep and wake, hurt weight, damage placement, residue placement, finale timing, launcher timing, edge choice, logic checks, describe). Tests mirror the lab's suites: `logic-test`, `end-test`, `damage-test`, `thrower-test`.
2. **LivingTargetView plus the volley changes**, playing scenes built from the lab's 18 real-image test scenes (their images and recipes, bundled as debug-only test assets).
3. **Measure.** Pixel 8, profile build, Reels, the same method as today's numbers. Cut until it fits: idle rate, thrower linger, edge flights, particles. Record the numbers in CLAUDE.md.
4. **Pack schema 2**: reader, store, export, import, hostile-zip tests.
5. **Server**: recipe step with OpenAI, logic checks, second look, new slots, rate-limit queueing, recipe in the job result.
6. **Re-test recipes.** Run the lab's 18 test prompts through the OpenAI recipe step and compare with the Claude-written recipes: same logic checks pass, damage specific to the cause, natural endings, a thrower where one belongs.
7. **Builder screens.**

## Calls made in writing this (the owner can overrule)

- **Partial failures deliver what was made.** VICTIM, FINAL and THROWN are required; if one of them fails the job fails and the credit is refunded even though images were billed. WOKEN, HURT, MARK, STAYS and THROWER are optional: a failed or flagged one is dropped (the renderer falls back: no woken swap, no hurt swap, the stock mark for the damage kind, no stays, no thrower) and the user can redo it without using a redo from the allowance. The job's status gains "made with gaps".
- **Damage spreads across the limit.** With a cap of 24 marks, the marks shown are `count` up to a limit of 24, and `floor(count × 24 / limit)` above it, so the 24th mark lands at the limit whatever the limit and never more than one arrives per reel. Swelling, per-reel body change and the hurt swap all follow `count / limit`. The lab only tested a limit of 10; the app's default is 30 and the maximum 500, so per-reel steps would run out early and break decision 2.
- **Full opacity.** The vision doc's 70% resting opacity is not part of this version.
- **The 80 dp widget applies to every scene** (pets, the car and schema 1 scenes too), so the app has one widget size. Their art is decoded at the smaller size, which also lowers decoded memory.
- **Thrown things in flight are about 16 dp**, the larger of 20% of the widget and 16 dp, so they stay visible at 80 dp without crossing the reel as big objects. The thrower is about 28 dp (35% of the widget).
- **The 10 s idle window applies to living scenes only.** Pets, the car and schema 1 scenes keep today's `LifeScheduler`. The always-on setting applies to living scenes only and says so.
- **Points are placed on the made image.** The recipe step runs before any image exists, so after VICTIM is made, one small vision call with the VICTIM image returns the recipe's points (where hits land, Zzz, mouth target, smoke, eyes if any). The code checks then snap them to the body outline. Order: recipe, VICTIM, points, the other slots in parallel.
- **Re-test pass rule (build step 6).** OpenAI's recipes for the lab's 18 prompts must pass every code check with no fixes needed on at least 15 of 18, have damage specific to the cause in all 18, and a thrower wherever the Claude recipe had one. The owner then plays all 18 in a debug build and signs off before the builder screens start. If they fall short, iterate on the prompt first, then try a stronger `RECIPE_MODEL`.

## Left to the builder

- How the lab's JavaScript maps onto Kotlin classes and files.
- Exact frame-rate and timing values after measurement, within the budget.
- Whether the volley window is one band or a rectangle from the edge to the widget.
- WebP quality and decode sizes, within the 4 MiB budget.

## Open questions for the owner

None blocking the start. To decide before the server step: the OpenAI text model id for `RECIPE_MODEL`, and whether credit-pack prices change after the cost is measured (8 images per scene plus 3 free redos).

Policy note on decision 16: Google Play's policies on user-generated content and on depicting real people still apply to what the marketplace publishes, so the review guidelines must cover consent and harassment before the marketplace opens.
