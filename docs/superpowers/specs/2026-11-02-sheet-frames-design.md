# Sheet frames and Ultra Thinking: design

Date: 2026-11-02. Status: draft for the owner's review. Builds on `docs/superpowers/specs/2026-10-30-frame-scenes-design.md`, whose scene file, pack and player don't change.

## Why

An Our AI frame scene pays for one image per frame, and each image comes back at 1024 px and is shrunk to 384 px, so 86% of the pixels we pay for are thrown away. The owner asked whether many frames could be drawn on one image and cut apart, so one image pays for many frames. A trial on the real model says yes. The cheaper scenes can sell for fewer credits, and the owner doubts anyone would pay today's prices.

Sheets are a little less accurate than one image per frame, so the owner wants both: sheets by default, and today's method for users who pay more for accuracy.

## What the owner decided

From the conversation on 2026-11-02.

1. **Both methods stay.** Today's one-image-per-frame method is kept, as well as sheets.
2. **The app calls the choice "Ultra Thinking".** It is off by default. Off makes the scene from sheets. On makes each frame on its own, more accurately.
3. **Sheets cost less, Ultra Thinking costs more.** Credits for 10 / 20 / 30 frames: sheets 1 / 2 / 3, Ultra Thinking 2 / 4 / 6. That is a rate of 0.1 and 0.2 credits per frame through the existing `creditsFor`. The owner first chose 0.05 (1 / 1 / 2) and changed it to 0.1 on 2026-11-02 after the proof run, when a 20-frame scene cost ₹24 to ₹29 instead of the ₹18 estimated.
4. **There is no trial.** An earlier mention of one was a slip.
5. **The first fix of a sheet scene is free for now, up to 3 frames.** After that, fixes are paid as normal. The owner will revisit choices like this once the app is live and they can see how it performs, so it is a server setting, not something built in.
6. **The owner controls all pricing from the admin portal.** The app can't be changed after release without an update, so nothing about price may be fixed in it. The numbers in decisions 3 and 5 are the starting values.

Earlier decisions that still stand: the price is shown before the user pays and they never pay more than they saw; the admin portal is a separate project; a redo remakes only the chosen frames and, apart from decision 5, is paid from the first one.

The owner also asked about Shorebird, to update the app without a release. It can't do that here: Shorebird patches Flutter's Dart code and DoomPet is native Kotlin, and Google Play's policy bans an app from downloading its own executable code. Server settings are what make this design changeable after release.

## What the trial showed

Run 2026-11-02 on `gpt-image-2.5-flare`, medium quality, 1024x1024, 22 sheets, about ₹49 by token count. It rebuilt the 64-frame pigeon (`tools/frames/plans/pebblepigeon.json`). Everything is on the owner's machine in `tools/frames/out/sheettrial/` (gitignored): the sheets, `today_vs_sheets.gif`, and the scripts in `scripts/`. `sheet_cut.mjs` and `full_scene.mjs` are the working cutter to port. The result is lab scene `pigeonsheet`, uncommitted.

- **Cost:** a sheet bills exactly 439 output tokens, the same as one frame. An edit costs about $0.023 (₹2.2). The pigeon took 16 images instead of 64: about ₹33 against ₹138, before planning and remakes.
- **Layout:** every sheet had the right number of figures, and the 16 sheets checked by eye were in the right order.
- **Accuracy:** sending one picture and asking for nine redrew the body in every cell, so it wobbled. Sending a starting sheet fixed most of that. 3x3 holds up; 4x4 goes soft, with wrong eye colours.
- **Facing:** without a rule in the prompt, hit poses flipped to face the other way. With the rule, 1 cell of 58 still twisted round (frame 58, "falling back").
- **Steadiness, today against sheets** (overlap from step to step at phone size, higher is steadier; colour change, lower is steadier):

| Clip | Overlap | Colour change |
|---|---|---|
| `idle0` | 0.851 / 0.785 | 0.079 / 0.071 |
| `idle1` | 0.881 / 0.842 | 0.084 / 0.062 |
| `idle2` | 0.934 / 0.931 | 0.074 / 0.038 |
| `hit2` | 0.712 / 0.627 | 0.165 / 0.173 |
| `dead` | 0.949 / 0.972 | 0.066 / 0.013 |

**What it didn't test:** the clay, pixel and photo styles; a real photo; 10, 20 and 30 frame scenes, which are the only sizes the app offers; the planner (the pigeon's plan was written for single images and regrouped by hand). The price rests on estimates for those sizes: about 6, 8 and 10 images, ₹13, ₹18 and ₹22.

## Goals

- A new Our AI scene is made from sheets unless the user turns Ultra Thinking on, and is charged the lower rate.
- With Ultra Thinking on, the job runs exactly as it does today, at the higher rate.
- A sheet scene is a normal schema 2 pack that plays, shares and redoes like any other.
- Every price the user sees or pays comes from one server document that the admin portal edits.

## Non-goals

- Changes to `scene.json`, the pack format, `PackReader`, `FramePlayer` or the overlay. The phone can't tell how a scene was made.
- A trial, or free credits.
- Putting main poses on sheets. It would save more on small scenes, but it is untested.
- Larger canvases or other quality settings.
- An automatic check for flipped or wrong cells. The one tried in the trial failed: it missed the flipped frames and flagged a rotating pebble. See "Bad frames".
- Building the admin portal. This work gives it the document to edit and `docs/pricing-settings.md` to build from.
- Shorebird or any other way of changing the app's code without a release.

## Anti-goals

Even if it technically works, this has failed if:

- A rate, an offered frame count or a pack's credits is fixed in the app, so changing it needs a release.

- Ultra Thinking scenes get any worse or change at all, apart from their price.
- A delivered frame has a ghost image or a visible seam.
- A sheet job's optional spending goes past the ceiling below, or a plan asks for more pictures than the budget.
- A user pays more than the price they saw, or pays twice for a retried job.

## How a sheet scene is made

The job is `runScene`, as today: claim, screen the words and photo, plan, make, deliver, with the same refund rules, re-queue at 25 minutes, sweep and clean-up. Only the planning rules and the making step differ. The job document gets `ultra: boolean`. A job document without it was made per frame, as today's are.

### Main poses and cells

Any frame another frame edits is a **main pose**, and so is any frame with `from: null`. Every other frame is a **cell**. No schema change is needed: `from` already says all of this.

In sheet mode the planner gets extra instructions: use as few main poses as the story needs (the victim calm, each stage of damage, the end, the first picture of a thrower and of a thrown thing); a main pose edits the previous main pose, so damage carries forward; every other frame edits a main pose and never another cell.

### Packing

`packSheets(plan)` is a pure function, so a resumed run packs the same way:

- Each main pose's cells go on its sheets in the order the clips first show them.
- A clip stays on one sheet where it fits, so frames that play in sequence come from one picture.
- At most 9 cells a sheet. 5 to 9 cells use 3x3; 2 to 4 use 2x2 (each cell has more pixels); spare cells are asked for as "no change at all".
- A main pose with one cell makes that frame as a single edit, not a sheet.

### The picture budget

A plan may use at most `ceil(frames x 0.4) + 3` images, main poses plus sheets (10 frames: 7, 20: 11, 30: 15). `planProblems` refuses a plan over this in words the planner can act on, and it goes back through the existing repairs. This is what keeps a cheap scene cheap.

**The ceiling.** Every paid image call counts, remakes included, in `images` on the job document, so the count survives a re-queue. A sheet job may spend up to 1.5 times its budget, rounded up (10 frames: 11 images, 20: 17, 30: 23), about ₹24, ₹37 and ₹51, which stays under each price. The ceiling stops optional spending: at it, no more remakes or single-edit fallbacks are made, of any picture. The first try of each image the plan needs is always made. Ultra jobs count their images and have no ceiling.

### Making the pictures

1. **Main poses** first, each after the frame it edits, one image each, through the existing `makePicture` and `align`. The aligned model output is saved in `src/` as today and is what later edits start from. It has no margin.
2. **The fitted picture.** A frame shows a main pose at 87% of its canvas, centred, with faint pixels (alpha 16 or less) cleared. This gives poses room to reach past it. This is a pure function of the saved picture and is never fed back into a main pose's edit.
3. **The starting sheet.** The main pose's fitted picture, resized to one cell, in every cell of a clear 1024x1024 canvas. No grid lines.
4. **The sheet.** One edit of the starting sheet, at the same model, size and quality as today:

```
The given image is a sprite sheet for animation: {n} copies of one {subject} in a strict grid of {g} columns and {g} rows, read left to right then top to bottom. Edit it into the frames of an animation by changing each copy only as its cell says below.
Keep every copy in its exact place and at its exact size. It stays on exactly the same spot unless its cell says otherwise, and every part its cell doesn't mention stays exactly as it is in the given image: same outline, same colours, same details. Keep the same character, art style, camera and angle in every cell, and every copy keeps facing the same way as in the given image, whatever it is doing. Nothing touches or crosses into a neighbouring cell. Draw no grid lines, numbers, labels or borders.
Cell 1: {the frame's prompt}.
...
{style words} style. {RULES}
```

The plan has no subject word, so the builder words the first line to work without one or asks the planner for it.

5. **Saved at once.** The sheet is saved to `sceneData/{uid}/{jobId}/sheets/` as soon as it comes back, so a re-queued run cuts it again without paying again. It is screened with `refuseIfFlagged` as one picture.
6. **The layout check** replaces `bordersClear` for sheets. It judges each cell against its main pose, so thin subjects and things in pieces pass. Everything drawn in the cell (all its pieces, alpha above 96) must be at least 30% of the area the main pose takes in a cell, and the lines between cells must be clear: at most 5% of the pixels along them solid. A figure crossing a line by a few pixels passes; an opaque patch or merged figures don't. Set the 5% against the trial's sheets, which should all pass.

   A sheet that fails is remade once. After that, the cells that failed are made as single edits while the job is under the ceiling. Past the ceiling, a failed cell's frame shows its main pose's fitted picture, so the scene still plays and the user can fix that frame. This never fails the job.
7. **Cutting and lining up,** per frame, as in `sheet_cut.mjs`:
   - Connected pieces go to the cell holding their centre, so a figure crossing a cell line by a few pixels is still whole. A speck is dropped (under 0.3% of the cell's area and more than 8% of its side from the figure). Faint pixels are kept only within 10 px of a kept piece.
   - The cell's side maps to the frame's side (384 px).
   - **One scale per sheet,** taken from the cell that best matches the main pose, held to 0.92-1.04. A per-cell scale makes the victim pulse; a median over the cells shrinks it on sheets of big poses.
   - **A shift per cell,** up to 8%, by the lowest capped pixel difference against the main pose. The cap (96 per pixel) stops what really moved from outvoting what stayed.
   - A cell whose plan says `align: "none"` takes the sheet's scale but no shift of its own, because it left its place on purpose.
8. **Pinning.** What didn't change comes from the main pose's own pixels, so the body can't wobble. Differences are blurred (sigma 4) and thresholded at 80, which removes thin drift along outlines; ink that appears or goes more than 6 px from the other picture's drawing counts as change however thin (motion lines). That area is grown by 8 px and feathered by sigma 1.2. If 42% or more of the drawing changed, the cell is kept whole. **Threshold in code, not in sharp: sharp runs `threshold` before `blur` whatever order they're called in, and that made ghost images in the trial.**
9. **Each frame** is saved like any other: `src/` PNG, then the WebP last, `framesDone` going up as they land. A sheet with all its frames saved is skipped on a re-queue.

`deliver`, `buildPack` and `sceneFromPlan` don't change. Weights, clips and stages mean what they do today.

### Bad frames

Prompt rule, layout check, and the user's own eye. A flipped or wrong cell that passes the layout check reaches the user, who sees it in Preview and can pay to fix it with Fix frames. The owner accepted that sheets are less accurate and that Ultra Thinking is the accurate choice. The proof run below decides whether this is good enough.

## Prices

All pricing lives in the Firestore document `config/pricing`, which the admin portal edits. The server reads it on every call and the app holds no copy, so a change applies at the next call with no release.

| Field | Meaning | Starting value |
|---|---|---|
| `creditsPerSheetFrame` | Credits per frame, Ultra Thinking off | 0.1 |
| `creditsPerFrame` | Credits per frame, Ultra Thinking on | 0.2 |
| `creditsPerRedoFrame` | Credits per frame, Fix frames | 0.2 |
| `freeFixFrames` | Frames the first fix of a sheet scene doesn't charge for | 3 |
| `frameStops` | Frame counts Our AI offers | 10, 20, 30 |
| `defaultFrames` | The one picked at first | 20 |
| `packs` | Play product id to `{credits, offered}` | `credits_5`: 5, `credits_15`: 15, `credits_40`: 40, all offered |

**Bad or missing values.** A job or quote refuses with "Our AI isn't available right now" if the rate it needs is missing or isn't positive. Stops must be whole numbers from `MIN_FRAMES` to `MAX_FRAMES`, and the default must be one of them; a bad list means `ourAiOptions` offers no frame counts, so Make stays disabled and offers Try again, and a bad default means the first stop is picked. A missing or zero `freeFixFrames` means no free fix. A missing `packs` means the shop offers nothing.

**Calls.**

- New `ourAiOptions` (App Check, no sign-in, since the shop can show before sign-in) returns `{frameStops, defaultFrames, packs}`, with only offered packs. It never returns rates.
- `sceneQuote {frames, redo, ultra, jobId}`: a new scene's rate is picked by `ultra`, and absent means false. A redo uses `creditsPerRedoFrame` and needs `jobId`, because its price depends on that scene (see Redos).
- `startSceneJob` takes `ultra` the same way, reads the rate inside the transaction, and refuses with `PriceChanged` as today, which also covers the portal changing a rate while the user is looking at the price. A changed choice is a different job id on the app's side, so a retry can't pay twice.
- `redeemPurchase` reads the pack from `packs`, whether offered or not. The `PRODUCTS` constants go, on the server and in `Shop`. A product not listed is refused, and the purchase stays unconsumed and is retried at the next start, as an unredeemed purchase is today. So the portal must never delete a pack that has ever been sold, only set `offered` to false.

**What the portal can't set.** A pack's real money price and its product id are made in Play Console. The portal only says how many credits a product gives and whether it's offered.

**Writing the document.** `firebase/firestore.rules` keeps `config` closed to the app. How the portal gets write access is the portal project's choice. `docs/pricing-settings.md` holds the table and rules above for that project to build from.

Set the settings and deploy in this order: add every new field while `creditsPerFrame` stays as it is, deploy the functions, set `creditsPerFrame` to 0.2, then install the app. Play has no users of this path yet.

## Redos

Today's `startRedo`, one single edit per chosen frame, for both kinds of scene. It is charged at `creditsPerRedoFrame`, because each remade frame costs a full image whichever method made the scene: at the starting rate, 1 to 5 frames cost 1 credit.

In a sheet scene the remade frame goes through the fitted picture (87%) after `align`, so it matches its neighbours, and it stays unpinned because the user asked for it to change. A redo of a main pose doesn't remake its cells, the same as today's frames that edit it.

**The free fix.** The first redo of a sheet scene doesn't charge for its first `freeFixFrames` frames. The price is `creditsFor` of the remaining frames, or 0 if none remain: picking 2 frames is free, and picking 5 pays for 2, which is 1 credit. The free fix is then used, even if it covered fewer than 3 frames. A job records this as `freeFixUsed`, set in the `startRedo` transaction, which also checks the price and skips the credit check at price 0. Ultra scenes and jobs without `ultra` have no free fix. A whole remake is a new job at its normal price, with its own free fix.

A redo that fails in a way that would refund gives the free fix back and doesn't report credits returned if none were paid. A redo refused by moderation after a billed picture stays used, the same as today's refund rule.

## The app

- `OurAiTab`: under Frames, a row with "Ultra Thinking" and a switch, with this small text: "Makes each frame one by one, more accurately." It makes no claim about price, since the portal sets that. Flipping it refreshes the price on the Make button.
- `MakeViewModel` gets its frame counts and default from `ourAiOptions`. Until they arrive, or if the call fails, Make stays disabled and offers Try again, as a failed price does today. The small text under Frames becomes "More frames move more smoothly.", because sheets cost the same at 10 and 20 frames.
- `Shop` asks `ourAiOptions` which packs to show, then Play for their real prices. If that fails it shows no packs, and retries on the next refresh. "Added N credits" comes from the server's answer.
- `MakeState.ultra`, false by default. It resets with the rest of the state for a new scene. Remaking a whole scene keeps that scene's choice (`prefill`), and the user can still change it.
- `ids.idFor` includes `ultra`. `OurAi.quote` and `OurAi.startScene` pass it. `parseSceneJob` reads it, and absent means true, since those jobs were made per frame. `RedoViewModel.quoteWhole` passes the job's value.
- `RedoViewModel` passes the job's id when it asks for a redo's price, and allows a price of 0. The Fix frames button says the fix is free at that price.
- `SCENE_FRAME_STOPS` and `DEFAULT_SCENE_FRAMES` stay only for Your AI, which costs nothing and isn't priced, under a name that says so.
- Nothing else in the app changes. The rates stay off the phone: the price comes only from `sceneQuote`.

## Proof run

The gate for the release, once the server path works on the emulators: real scenes on the real models, run locally through `runScene` on the emulators with the real OpenAI key, so nothing is deployed and production isn't touched until the owner has watched them. Four scenes, about 32 images and ₹70, at most about ₹140 at the ceilings. The trial's subjects were all chunky, so these include thin things and things that break apart:

| Style | Frames | From |
|---|---|---|
| Cartoon | 10 | words: a red balloon, kids throw darts at it, it pops at the end |
| 3D clay | 20 | words: a clay vase, arrows hit it, it shatters at the end |
| Pixel art | 30 | words: a small robot, people throw spanners at it |
| Like the photo | 20 | a real photo: the owner's choice, or a free stock photo of a pet if they have none |

For each, record images used against the budget and ceiling, the cost, how many sheets failed the layout check, and every frame that is visibly wrong, and check at full size for ghosts and seams. Play them on the phone, including the throw: in the trial the fitted hand's forearm stopped short of its canvas edge, which might show as a floating arm. The owner watches them.

**Stop and ask the owner if** a photo scene loses the person's or thing's likeness, if any style shows more than 1 wrong frame in 10, or if the images used run well above the estimates, since the prices rest on those.

## Testing

- Pure tests, in `functions/src/test`: `packSheets` (clips kept together, sizes, spare cells, single-cell main poses, same answer twice); the budget in `planProblems`; both rates in `quote`; the cutter on synthetic sheets drawn with sharp (a figure crossing a cell line, a speck, recovering a known shift and scale); pinning keeps a main pose's pixels exactly outside the changed area, with a regression test that its mask has only a thin soft edge (the ghost bug).
- Emulator tests, with a fake OpenAI that draws a sheet of figures from the prompt's grid: a whole sheet job; a re-queue after a sheet was saved pays nothing more; a failed layout check remakes and then falls back to single edits; the ceiling stops remakes and fallbacks; refund rules; a redo on a sheet scene; an Ultra job behaves as today. The free fix: 2 frames free, 5 frames pays for 2, the second redo pays in full, a refunded failure gives it back, Ultra scenes have none, and `freeFixFrames` at 0 turns it off. Settings: each bad or missing value in `config/pricing` gives its stated result; changing a rate changes the next quote and makes a stale price refuse; `ourAiOptions` hides unoffered packs and never returns rates; a pack set to not offered still redeems; a pack not listed is refused.
- App: `parseSceneJob`, the price refresh on flipping the switch, a redo price of 0, frame counts from the server, and the shop with server packs and with the call failing.

## Calls made by Claude, not the owner

- Main poses, cells, sheet sizes, the picture budget and ceiling, what happens at the ceiling, the layout check, the 87% fit and every number in the cutter. The cutter's numbers come from the trial on one cartoon scene.
- Redos starting at the Ultra Thinking rate, with their own setting.
- Treating frame counts and credit packs as pricing, so they move to `config/pricing`.
- The picture budget and ceiling staying in server code: they guard our cost, not the user's price, and a server deploy changes them without an app release.
- How the free fix counts: picking more than 3 frames pays only for the extra ones, and one use spends it even if it covered fewer than 3.
- No automatic bad-frame check in this version; the proof run tests that choice.
- The switch's place and small text.
- The stopping rules in the proof run.

## Left to the builder

- Where the code lives (a new `functions/src/frameSheet.ts` is the obvious home), and how the two making paths share code.
- How the Ultra path stays untouched while `makeFrames` gains a sheet path.
- CPU per sheet in the 2 GiB function, and whether cuts run at once or in turn.
- Whether lab scene `pigeonsheet` is committed or dropped once the proof run is done.
- Updating `CLAUDE.md` when it's built.
