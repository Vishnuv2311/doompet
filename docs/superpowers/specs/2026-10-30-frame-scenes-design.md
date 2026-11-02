# Frame scenes: design

Date: 2026-10-30. Status: draft for the owner's review. Replaces the recipe engine of `docs/superpowers/specs/2026-10-29-living-scenes-design.md` (build steps 1 and 2 of that design were built; that code is kept on branch `archive/recipe-engine`, commit `1045eec`).

## Why

The living-scenes engine plays a recipe: the AI picks from fixed menus that the app's code implements (8 idle moves, 5 hurt moves, 5 dead moves, 7 ways to arrive, 8 effects, 16 stock particles, 7 endings, 4 per-reel body changes), and the code moves about 8 still pictures around. Every scene is built from the same parts. It can't move one part of the body (a tail, an eye, a mouth), can't do a move that isn't on the menu (a cat swatting the book away), can't change smoothly over the day (ice cream melting), and can't end in a way nobody coded (exploding into pieces).

The owner wants the phone to act like a video player: it plays whatever animation the AI made, and nothing about any particular scene is coded in the app. Users can make any kind of animation; their imagination is the only limit.

## What the owner decided

Requirements, from the conversation on 2026-10-30.

1. **The phone is a player.** One scene file describes the whole animation. The app has no built-in moves, effects, endings or particles for these scenes.
2. **Frame by frame, like a video.** A scene's animation is pictures shown in sequence. The owner chose this over cutting an AI picture into puppet pieces, and over shapes the AI draws, after seeing live demos of all three.
3. **The user chooses the number of frames, and that sets the detail.** With few frames, the AI makes only the frames that matter: key poses that swap. With more, it makes a detailed, video-like animation. The AI decides how to spend the budget across idle motion, hit reactions, damage stages and the end. Damage changes as often as the frames allow.
4. **Price follows what OpenAI charges us per frame.** The rate isn't fixed now. The owner will set it later in an admin portal (a separate project). The app shows the credit cost before the user pays: more frames, or dearer ones, cost more credits; cheaper ones cost fewer.
5. **Only the game is fixed.** Each counted reel is one hit, damage grows toward the daily limit, and the victim reaches its end at the limit. The scene file says what plays while idle, on a hit, at each stage of the day, and at the end.
6. **The throw still crosses the screen.** The thrower and the thrown thing are small clips of their own. The scene file says which screen edge they come from, the path and the speed. Only the victim's frames live at the widget; there is no full-screen video over the reel.
7. **Battery is the user's choice.** Heavy scenes are not banned. Users who care about battery cut back with each scene's "Frames shown" slider; there is no separate Save battery switch (decided 2026-10-30). So for frame scenes the CPU budget in `CLAUDE.md` (0.5 s per 10 s while scrolling fast) no longer caps the default: by default a scene plays at the frame rates its file sets. Phone battery saver plays every frame scene at its fewest frames (decided 2026-10-30). `CLAUDE.md` says so. The built-in pets and the car keep today's budget, and stop moving in battery saver as before.
8. **No sense checks on what the user asked for.** If the user asks for nonsense, they get it. Where the user said nothing, the AI uses common sense (a sleeping cat wakes when hit).
9. **The scene file is data, never code.** It is a JSON file of instructions the player understands, plus pictures. What users make is their own responsibility.
10. **Your AI stays.** The app gives the user a prompt for their own ChatGPT or Gemini. Their AI makes the frames and the JSON, and the user imports them.
11. **Redos are in this version, frame by frame.** When a frame of an Our AI scene comes out wrong, the user selects it and only that frame is made again, charged as one frame. The rest of the scene is not remade. The user can also choose to remake the whole scene from scratch, charged as a new scene.
12. **A published skill, later.** Users will be able to load a skill into their coding agent or AI (Claude Code, Codex and the like) that makes our scene file. It will be published in a public GitHub repo under the owner's account (Vishnuv2311), MIT licence, with a link from the app. It is not part of this version (see Non-goals).
13. **Every frame has a weight, and the user can show fewer frames.** Each frame in `scene.json` carries a weight from 1 to 100 (higher = more important for a meaningful animation). A user who made a 100-frame scene can later choose to show only 40; the app keeps the 40 highest-weight frames and skips the rest, so the animation still makes sense and uses less battery. (Decided 2026-10-30.)
14. **The frame player replaces the recipe engine** on `rebuild/scenes`. The recipe engine stays on `archive/recipe-engine`.
15. **The built-in pets and the car stay as they are.** Their assets must never be deleted (`res/raw/animal_*.json`, `arrow.json`, the `drawable-nodpi` sprites, `tools/animals`, `tools/weapons`).

Earlier decisions that still stand: the widget is 80 dp for every scene; real people, including the user's own face, are allowed, and marketplace review decides case by case; the marketplace is curated, with every submission approved by hand.

## Goals

- One player in the overlay that plays any scene file: idle, hits, stages of damage, the end, and throws from a screen edge.
- Our AI turns a photo and/or description, plus a frame count, into a scene file in one paid job.
- Your AI produces the same file, and the app imports it.
- Packs carry the scene file, so shared and marketplace scenes play the same on every phone.

## Non-goals (this version)

- The admin portal. Until it exists, the per-frame rate is a server setting changed by hand.
- Sound.
- Scenes that react to touch (the overlay can't be touched).
- Editing single frames by hand in the app.
- Converting the built-in pets or the car to frames.
- The skill (decision 12). This version writes the format reference and example scenes it will be built from.

## Anti-goals

- Code or scripts in scene files.
- App rules that override what the user asked for.
- A full-screen video over the reel.
- A scene that plays differently on another phone. The player is deterministic from the file, the count and the limit.

## The scene file

A scene is a pack (`.doompet` zip, a new schema) holding `scene.json`, the frame images (WebP with transparency), and the manifest with a SHA-256 for every file, under the existing `PackReader` rules (flat whitelisted names, sizes counted while inflating, every file listed and hashed, image sizes read from headers).

`scene.json` describes:

- **Clips.** A named sequence of frames with a frame rate, and whether it loops. A clip may repeat or hold frames (frame 3 for 400 ms), so a low budget can still have timing.
- **Stages of the day.** An ordered list. Each stage starts at a fraction of the daily limit (0 for the first), and the last one, the end, starts at the limit itself. Each stage names:
  - an **idle** clip, played while nothing is happening;
  - a **hit** clip, played when a reel lands a hit in this stage;
  - an optional **enter** clip, played instead of the hit clip when a hit moves the victim into this stage (for the end, this is the death).

  Fractions keep the file working at any limit (1 to 500). A cheap scene might have 3 stages; a rich one 20.
- **The stage box.** Victim frames cover a square larger than the widget, so smoke, sparks or a falling flag can spill outside it. The file says the square's size relative to the 80 dp widget and where the widget sits inside it. The square must fit the target window the overlay already uses (0.5 widths left of the widget to 2 right, 0.7 above to 1.6 below).
- **The throw** (optional; things that come on their own, like bees, have no thrower):
  - **thrower:** a clip, its size, which edges it may come from (any, left, right, top, bottom), and the frame at which it lets go;
  - **thrown:** a clip (spinning, flapping, glowing), its size, and the path from the edge to a point on the victim: a straight line or an arc of a given height, with a travel time, and whether the picture turns to follow the path;
  - **after:** what the thrown thing does on arrival: vanish, or play a short clip along a second path (bounce off, fall to the ground).
- **Frame weights:** an optional list of weights, one per frame, 1 to 100. The AI gives the frames that tell the story (calm, flinch, hurt look, fall, dead pose) the highest weights, the frames that make a motion readable the middle ones, and in-betweens that only add smoothness the lowest. A file without weights counts every frame as 100. A clip's key frame must carry the clip's highest weight, since at the fewest frames each clip shows only that one: a hit clip that ends on the calm pose gives its flinch 100 too, or at the fewest the hit shows only the calm pose.
- **Credits and text:** name, the description it was made from, and which AI made it. Private prompts stay on the device that made the scene, as today.

Validation checks structure only: references resolve, numbers are in range, frame and file counts are under the caps. It never judges what the scene shows.

## The player (overlay)

Kept from today: `ReelService` drives it through `ScenePlayer`; the target window around the widget stays while a reel app is in front; a volley window from the chosen edge to the target window exists only during a throw; `FrameClock` asks for each next frame with a delay; `MotionPolicy` still stops motion in battery saver, with the screen off and when the phone runs hot. Every overlay view sets `IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS`, and animation stays inside the overlay's own drawing.

Rules:

- **Stage from the count.** The stage is the last one whose start is at or below `count / limit`. Recomputed on each reel, on a new limit, and at midnight.
- **A counted reel with motion on** starts a throw. The thrower comes in from an edge the file allows (picked at random), plays its clip, and lets go at its release frame. The thrown thing flies its path. On arrival the victim plays its stage's enter or hit clip, then that stage's idle. Up to 3 throws can be on screen; further reels still count and move the stage, but add no throws (today's `VolleyPlanner` rule).
- **With motion off**, a reel just moves the stage, and the victim shows the first frame of the new stage's idle clip.
- **Idle.** After each reel the idle clip plays for 10 s, then the victim holds a frame and nothing redraws. Each time a reel app comes to the front it plays for 4 s. "Keep scenes moving" (exists today) keeps it playing.
- **Frame rate.** By default every clip plays at its own frame rate, including while "Keep scenes moving" is on, for as long as a reel app is in front.
- **Battery saver** (the phone's): frame scenes play their fewest frames, with throws and hit reactions kept; screen off and a hot phone still stop motion. There is no DoomPet Save battery switch.
- **Frames shown.** Each scene has a "Frames shown" slider ("40 of 100"), saved per scene on the phone; it never changes the file. The app keeps the top N frames by weight (ties: the earlier frame), and always keeps each clip's highest-weight frame (ties: the clip's earlier entry), so no moment goes blank; that sets the slider's minimum. A skipped frame's time goes to the kept frame before it (a clip whose first entries are skipped starts on its first kept frame), so clips keep their length: hits land and falls finish at the same moments, only less smoothly, and fewer picture changes mean fewer redraws. Phone battery saver plays every frame scene at that minimum.
- **Frames stay compressed** in memory and are decoded at display size as they play, so a long scene doesn't fill memory. Memory is the one hard limit whatever the settings say, because running out of it crashes the overlay: the decoded frames held at once stay under 8 MiB, and a scene has at most 300 frames (both set in step 4). Measurement showed no need to decode ahead.

## Making scenes

### Our AI (server)

`startJob` takes the description, an optional photo, the frame count, and the credit price the user saw. It refuses the job if the current rate gives a different price, so the user never pays more than they were shown. Then `generateJob`:

1. **Plans the scene.** The text model writes the scene file without the pictures: stages, clips, how many frames each clip gets (within the budget), the throw, a weight for every frame, and a prompt for every frame or clip. It follows the user. Where the user said nothing, it uses common sense and the earlier lessons (each thrown thing leaves its own mark where it lands; damage grows through the day and never jumps at the end; endings fall naturally; the victim stays the same character).
2. **Makes the frames.** Either the image model draws each frame as an edit of the victim's first frame (which keeps the character), or a video model makes each clip from that first frame and the server takes frames from it. Which one runs is a server setting. Video comes with a solid background, so it is made on a plain key colour that the server removes. The image model returns transparent pictures directly.
   What the first 88 test frames (gpt-image-2.5-flare edits, `tools/frames/make.mjs`) showed:
   - The image model drifts in scale and position between frames, so a smooth idle jitters. Image-model frames need an alignment step (fit each frame's visible box to frame 0's), or smooth motion takes the video path.
   - 3 of 88 frames came back with opaque white patches where the background should be clear. Before accepting a frame, the server checks that its borders are transparent and remakes it if not.
   - The widget sits 8 dp from the screen's left edge, so art more than about 0.1 widget widths left of the widget is off screen. The planner's prompt says so.
3. **Screens** words and results with OpenAI moderation, as today.
4. **Packs** the scene file and frames and stores them; `ResultsWorker` downloads the pack.

Credits:

- **What counts as a frame:** every distinct picture the scene shows, whether it belongs to the victim, the thrower, the thrown thing or the after clip. Holding or repeating a frame is free, because it costs us nothing.
- **Image or video per job.** The server picks the method from the frame count: below a threshold it uses the image model, from it the video model. The threshold is a server setting. Each method has its own per-frame rate setting. For video, that rate is OpenAI's per-second price divided by the frames we keep per second.
- `credits = ceil(frames × rate of the chosen method)`. The rates are server settings that the future admin portal will edit. The app gets the price for a frame count from a callable before showing it. This version has no quality or size tiers: the user picks only the frame count.
- **Failures.** A frame that fails to generate is retried. If it still fails, the job fails and every credit comes back, even for frames already billed. If moderation refuses the words or any picture, the job fails with no refund and counts toward pausing the account, as today. Violence is the exception (owner's decision, 2026-11-02, after OpenAI flagged "people throwing stones at my car" at a violence score of 0.2): alone it passes below a score of 0.9, and from there it is refused with no strike.
- OpenAI's limit of 20 pictures a minute means jobs queue, with retries and backoff on 429s.

Redos:

- **The unit is a frame.** The user selects one or more bad frames, and the server remakes only those from the kept plan and prompts. Each is made by the image model as an edit of the victim's first frame, guided by its neighbours in the clip, so it matches the frames around it. This applies even when the scene's frames came from a video. The user may add a note ("keep the same dog face").
- **Price:** the selected frames at the image model's per-frame rate, shown before paying, through the same price callable and with the same refund rules as a job.
- **From scratch:** the user can also remake the whole scene. That is a new job at the full price for its frame count, using the same description and photo unless the user changes them, and it replaces the scene when it arrives.
- **What the server keeps:** each Our AI job's plan, prompts and frames, after the job ends, so a redo can repack the scene. Today's 7-day clean-up stays for the uploaded photo, and the job's results are kept for 30 days.
- A redo produces a new revision of the same pack. The phone replaces the installed scene, and the old revision is discarded.
- Scenes from Your AI have no server redo; the user remakes them in their own AI.

### Your AI

- **One source of truth.** The scene file format is written once, as a reference with examples. The app's Your AI prompt is built from it, and the later skill will be too.
- **Chat AIs** can't build a zip. For them, the builder takes the JSON the AI wrote (pasted) plus the frames the user downloaded (picked from the gallery), and builds the pack.

## Builder (app screens)

- **Create with Our AI:** a photo and/or description, a frame-count control with the credit price updating live, then Make. It shows progress, then a real-size preview with Throw, Throw 3 and Start over (today's preview dialog).
- **Redo:** on an Our AI scene, its clips as rows of frames (each row can also play as a loop). The user selects the bad frames, sees the price, adds an optional note, and remakes them. A "Remake whole scene" button shows the full price. The preview then shows the new revision.
- **Your AI:** a copy-prompt button and an import screen (a pack file, or pasted JSON plus picked frames). The user sees every frame before the pack is installed, as today.
- **Test scenes:** debug and profile builds list the bundled test scenes, as today.

## What happens to existing code

- **Removed from `rebuild/scenes`:** `scene/living/` (recipe, sim, moves, particles, logic checks), `LivingTargetView`, `LivingVolleyView`, `LivingArt`, `EffectArt`, the 18 recipe test scenes in `app/src/labScenes`, and the stage-still user packs (schema 1) with their builder slot tray. Play had no users, so no migration.
- **Kept:** the overlay windows and `LivingOverlay`'s window handling, `FrameClock`, `ScenePlayer`, `PreparedScene`, `MotionPolicy`, `VolleyPlanner`, the "Keep scenes moving" setting, `PackReader`/`PackStore` infrastructure, the Our AI client (`Account`, `Shop`, `OurAi`, `ResultsWorker`, `ImageInbox`), the server's job, credit and moderation infrastructure, the built-in pets and the car.
- `tools/motion-lab` stays as a record.

## Build order

1. **Format and player core, JVM-tested:** the scene file model and its validation, stage from count, clip timing, throw path maths, volley timing.
2. **Test scenes:** three or more scenes in the new format made with real AI: one cheap (about 8 frames), one medium (about 24), one rich (64 or more), with a throw. Bundled for debug and profile builds only.
3. **Player views and overlay,** replacing the recipe views. Preview dialog. Remove the recipe engine.
4. **Measure** on the Pixel 8 profile build, as for today's numbers: CPU per 10 s while scrolling fast, decoded memory, frames per hit. Set the frame-count cap and the decoded-frame cap from the results. Record them in `CLAUDE.md`. Done 2026-10-30 (plan `2026-10-30-frame-measure.md`): CPU s per 10 s while scrolling (a hit every ~4 s), mean: car 0.45, cat 0.46, a 64-frame scene 0.67 (0.15 s per hit in battery saver, from a slower run, against about 0.25 at full; the car 0.16), 24 frames 0.57, 4 frames 0.38, a 300-frame stress scene 1.04 (over the 0.85 ceiling, allowed by decision 7), 600 frames 0.84; watching one reel 0.07 with no redraws, 0.29 with "Keep scenes moving". Late frames under 2% for frame scenes, 4% for the car. Caps: 300 frames, 8 MiB of decoded frames, no decoding ahead.
5. **Pack format:** reader, store, import and export, with hostile-zip tests for the new schema. Built 2026-10-31 (plan `2026-10-31-frame-pack-format.md`), JVM-tested and checked on a Pixel 8 on 2026-11-01 (import, Preview, Frames shown, Share, re-import), but not yet played over a reel app: schema 2 sits beside schema 1 until step 7 removes it; caps of 1 MiB per file and 32 MiB per pack; `docs/scene-format/` holds the JSON Schema, the reference and the examples.
6. **Server:** planning step, frame making (image model, and video model with key-colour removal), rate setting and price callable, the pack as the job's output, keeping results for redos, and the redo callable. Built 2026-11-01 (plan `2026-11-01-frame-scene-server.md`), tested on the emulators with a fake OpenAI, deployed 2026-11-02, and two 8-frame scenes made on real models the same day from job documents written by hand. Neither has played on a phone yet; photo input and redo haven't run on real models. No video path, since OpenAI removed its Videos API (see the calls below). The jobs run beside the stage-still ones until step 7 moves the builder over.
7. **Builder screens,** including redo. Built 2026-11-02 (plan `2026-11-02-builder-screens.md`): JVM-tested, not yet run on a phone or against the real server from the app. Frame counts offered: 10, 20 or 30. Schema 1 and its slot builder are removed from the app; the server's `startJob` and `generateJob` stay deployed for builds already on the Play internal track.

## Calls made in writing this (the owner can overrule)

- **Failed jobs refund in full; refusals don't.** If no playable scene is delivered for a technical reason, every credit comes back, even when frames were already billed. Today's rule refunds only if nothing was billed, which is harsh when a job pays for many frames. A moderation refusal keeps today's rule (no refund once anything was billed, and it counts toward pausing the account), so refused prompts can't be retried for free. A scene is never delivered with gaps.
- **Redos are paid from the first one.** The living-scenes design's 3 free redos are not carried over: a redo costs its frames.
- **A redone frame is always made by the image model,** even in a scene made from video, since one frame can't be cut from a new video that matches its neighbours.
- **Redos are available for 30 days** after a scene is made, then the server deletes the job's results. The scene itself stays on the phone.
- **Styles stay.** Our AI keeps the style choice (Cartoon, Clay, Pixel, Photo) as an input to the planner and the frame prompts.
- **The format has one definition.** A JSON Schema for `scene.json` in the repo is the single definition. `PackReader` (Kotlin) enforces it and is tested against a set of valid and broken example packs. The later skill's checker will run the same examples, so the two can't drift apart.
- **The user never pays more than the price they saw.** If the rate changes between the quote and Make, the job is refused and the app shows the new price.
- **Moderation stays on Our AI.** OpenAI's terms require it for images we generate on our key. The app adds no content rules of its own.
- **Marks are baked into the frames.** Damage is not stamped on by the player; whatever the frames show is the damage. This is what keeps the player free of scene-specific code.
- **Stages start at fractions of the limit**, not at fixed reel numbers, so one file works at any limit.
- **No video path (2026-11-01).** OpenAI removed its Videos API and every `sora-2` model on 2026-09-24 and names no replacement, so every frame comes from the image model: one rate, no threshold, no key-colour removal. The lines above about video and the image or video choice describe what would apply if a video model came back, and another vendor's would be a new decision.
- **A frame still touching the edge after 2 remakes is kept (2026-11-01),** not failed. Failing would refund every time, so a scene that fills its square could never be made and could be asked for again for free. A rare real patch can reach the user, who can redo that frame.
- **Alignment is per frame (2026-11-01).** Fitting every frame's box to frame 0's, as first proposed, shrank a real test bird and lifted its feet whenever its head moved. The planner marks each frame `box` (drift only, within 5%), `base` (feet to its source's feet) or `none`.
- **Test scenes are made with the real pipeline's models,** using a local script in `tools/` and the existing OpenAI key (read via `firebase functions:secrets:access`, never printed).

## Left to the builder

- Exact JSON field names and nesting, within the concepts above.
- How frames are stored in the pack: one file per frame, a strip per clip, or animated WebP. This must respect `PackReader`'s limits.
- The decode strategy and look-ahead size.
- Caps (maximum frames, file sizes, clip length, frame rate), set from the measurements in step 4.
- Which video model, if any, after a cost and quality test.

## Open questions for the owner

None.

Policy note: Google Play's rules on user-generated content and on depicting real people still apply to what the marketplace publishes. The review guidelines must cover consent and harassment before the marketplace opens.
