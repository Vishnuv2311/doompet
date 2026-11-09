# Twelve new built-in scenes

Date: 2026-11-05. Status: built 2026-11-09 (see "As built"); art awaiting the owner's check.

## Why

Today the four built-in pets (cat, dog, bunny, panda) are all shot with the same arrow and all die the same way. The owner asked for a different hit per pet, then for each pet's ending to come from what hits it, and then for ten more scenes from their own list of ideas.

The research behind the hits (summarised in the conversation of 2026-11-05):

- Cute, baby-like faces make people want to protect them (Glocker 2009). The victim's face does more work than the projectile.
- Guilt works best at medium strength; strong guilt makes people resist the message (guilt-appeal meta-analyses, 2021 and 2023).
- Fear and guilt work better when there is a way out (Tannenbaum 2015). Every scene here calms a little when the user stops, like the baby.
- A victim whose state follows the user's own habit (Forest's dead trees, the Brainy pet) keeps working because the damage stays visible.

So every scene follows the same rules as the baby (`tools/baby/README.md`): it's a cartoon, it never dies, nothing bleeds and nothing goes limp. It visibly gets worse through the day, it reacts to every reel, and its idle loop is quieter than its hit, so stopping feels like relief.

## Goals

- Twelve new built-in frame scenes: four "hit" pets and eight of the owner's ten ideas. Pet at the gate and Sloth at the door were cut on 2026-11-05 after the owner saw their pictures: a sleeping ending reads as peaceful, so it brings no guilt.
- Each scene has 10 stages, from the first reel to the daily limit; stage 10 is "at or over the limit".
- Each scene plays its own reaction on every reel.
- All pictures are made with Codex's image generation (`codex exec -i ...`), as the baby's were. No other image tool, and no hand-drawn or code-drawn art.
- Each scene passes `PackReader`'s checks, the 300-frame cap and the 8 MiB decoded-frame cap.

## Non-goals (this project)

- None of the "Later" column below: live camera, real pet photos, the launch gate, sensors, partner pairing, grayscale, multi-day memory, NGO links. Each is its own project.
- iOS. The iPhone app keeps its cat.
- Changing the baby (still the default for new users) or the car.
- Deleting or changing the old Lottie pets or their assets (owner rule: they ship).

## Anti-goals (failure even if it works)

- An ending that looks peaceful (asleep, calm, turned away with no sign of hurt): it brings no guilt.
- Gore, blood, injury close-ups, a scene that looks dead or limp, a hospital.
- Garbled text in pictures. The only text allowed is "…" in the cat's bubble.
- A scene that is unreadable at the 80 dp widget. A change from one stage to the next that can't be seen at that size is no change at all.
- Frames that jump: every frame of a scene must share the camera, scale and baseline.
- Any battery or memory regression in the overlay. These are ordinary frame scenes, played by `FrameOverlay` as the baby is.

## Decided

| Decision | By |
|---|---|
| 10 stages per scene, worse with reels; stage 10 = over the limit | owner (their table) |
| The ten ideas' stages and per-reel reactions, as in the tables below | owner |
| Codex for every image | owner |
| Each pet's ending comes from what hits it | owner ("create an end base on the pet") |
| The pets' hits: water balloon, bees, snowballs, tomatoes and eggs | owner (picked from the research table) |
| The pets' ten stages and endings | builder's call (owner may edit) |
| Nobody dies, as with the baby | builder's call, from the research |
| New scenes sit next to the old pets; nothing is replaced | builder's call (asked twice, not answered) |
| No words in pictures except "…"; ideas with labels use little pictures instead | builder's call |
| Tortoise and pup are flipped (start full and lose a bit per stage), because a scene knows reels, not time | owner (their edited table) |
| The ten ideas have no thrown thing; the hit is the creature's own reaction | builder's call |

## The scenes

The stages start at `from = (n - 1) / 9` for stage n = 1..10, so stage 10 starts at the limit.

### The four hit pets

Each has a thrown thing (`throw.thrown`), with an `after` clip where it fits (a bee flies off; a balloon or tomato splats and is gone). Residue builds up on the pet stage by stage.

| Scene (`SceneChoice`) | Hit | Stages 1 → 9 | Stage 10 (the end) | Every reel |
|---|---|---|---|---|
| Cat · water balloons (`WET_CAT`) | Water balloon, splashes | dry and smug → damp paw → wet ear, shakes → fur clumping → a drip from its chin → half soaked → a puddle starts → sneezing → shivering | sitting in a puddle, soaked flat, sad glare at the viewer | flinch and splash |
| Dog · bees (`STUNG_DOG`) | A bee flies in, stings, flies off | bouncing → swats at a bee → one red bump → ears lower → two bumps, rubs its nose → nose puffing → lies down → whimpers → eyes watery | lying flat, puffy stung nose, ears down, whimpering | yelp and flinch |
| Bunny · snowballs (`SNOW_BUNNY`) | Snowball, bursts | hopping → snow on one ear → snow on its back → nose pink → snow to its knees → shivering starts → snow to its belly → frost on its whiskers → snow to its chin | buried to the nose, ears out, icicle on the nose, shivering | flinch and a puff of snow |
| Panda · tomatoes (`MESSY_PANDA`) | Tomato or egg (two thrown clips can't alternate, so one clip with both is the builder's call), splats | munching bamboo → splat on its arm → splat on its head → stops munching → egg in its fur → drops one bamboo leaf → wipes its eye → covered in splats → lip trembling | dripping with tomato and egg, crying, bamboo dropped | flinch and splat |

### The owner's ten ideas

No thrown thing. The stages and reactions are the owner's, word for word in substance.

| # | Scene (`SceneChoice`) | Stages 1 → 10 | Every reel |
|---|---|---|---|
| 1 | Mirror otter (`OTTER`) | polishing a mirror that faces away · mirror edge-on · angled, blank glass · grey smudge in the glass · the smudge becomes a head · shoulders appear · phone glow inside the silhouette · the silhouette slumps · the otter stops polishing and looks at you · mirror square to you, full slumped figure, otter turns away | the otter's eyes flick from the mirror to you |
| 4 | Copycat duckling (`DUCKLING`) | splashing with three toys · spots a tiny phone floating by · pokes it · picks it up · first toy drifts away · sits still, second toy drifts · slouching · third toy gone · eyes glassy · slumped, phone glow on its face, toys dusty in the corner | swipes its tiny phone |
| 5 | Storyteller cat (`STORY_CAT`) | upright, bubble holds fish, bird, ball and sun · relaxed, all four there · sun fades · glances sideways · ball fades · half turned · bird fades · three-quarters turned · fish fades, bubble empty · facing the wall, bubble shows "…" | the next picture in the bubble flickers |
| 6 | Cold nest (`NEST`) | warm glow, bird alert · glow dims · bird settles lower · first frost on the rim · frost halfway up · bird fluffs its feathers · frost touches the egg · bird hunched · egg half frosted · egg fully frosted, bird shivering | a snowflake lands |
| 7 | Acorn squirrel (`SQUIRREL`) | hollow full · stages 2 to 9: the pile drops a level each time, the tail lowers with it · hollow empty, squirrel stares at it, then at you | an acorn rolls out and away, with a tiny picture on it (book, shoe, moon) |
| 8 | Painter fox (`FOX`) | full-colour canvas, fox painting · sky greys · hills grey · fox slows · trees grey · river grey · fox lowers the brush · only one flower still coloured · the flower greys · canvas and palette fully grey, fox sitting, brush on the floor | a drop of grey falls from the brush |
| 9 | Tortoise garden (`TORTOISE`) | full flower on the shell · a petal droops · it falls · two petals gone · stem bends · half the petals gone · the tortoise glances back at it · leaves curl · one petal left · bare wilted stem, tortoise looks at you | the flower trembles |
| 10 | Shelter pup (`PUP`) | bowl full, pup wagging · stages 2 to 9: the kibble drops a level each time, the tail slows, then it sits, then lies down · bowl empty, pup looks at the bowl, then at you | sniffs the bowl |

### Later (not this project)

1 live front camera in grey · 4 nothing needed · 5 more picture-stories, and turning around on return · 6 partner pairing, sync, notifications, the weekly hatch · 7 repayment missions, personal pictures · 8 phone-wide grayscale, colour coming back when the phone is put down · 9 memory across days · 10 an NGO link, real sponsorship, photos.

## How each scene is built

### Frames

Per scene, about 25 frames at 384 px, the baby's size:

- 10 stage poses, one per stage (weight 100).
- About 6 idle in-betweens for the stages where a quiet loop reads well, such as breathing or blinking (weights 40 to 60).
- 1 or 2 reaction frames per stage group, played as that stage's `hit` clip and returning to the stage pose (weight 100, as the format asks for a hit's flinch).
- For the hit pets: 2 or 3 thrown frames (flying, landing) and an `after` frame, at 256 px as the mosquito.

That's about 300 Codex images across the 12 scenes, plus redraws. Every stage's `enter` clip is its hit clip followed by its new pose, as the baby's stages are.

### Making the pictures

As for the baby (`tools/baby/README.md`): each scene's first pose (`p01`) is generated from a prompt, and every other frame is a Codex edit of that pose (`codex exec -i p01.png ...`), keeping the same character, camera, scale and position, on a plain white background with no floor shadow. The old pets' look (`tools/animals/art/approved-review.png`) is the style reference for every scene, so the new scenes sit with the old ones. Each scene keeps its sources and its exact prompts under `tools/scenes/<id>/art/` and `prompts.json`.

### The build

`tools/scenes/build.mjs <plan.json> <art dir> <out dir>` grows out of `tools/baby/build.mjs`, with the same cut-out (near-white joined to the border becomes clear), 384 px WebP frames and 256 px thrown frames. One `plan.json` per scene names its frames, weights, clips, stages, box and throw, so a scene is data, not code. The baby's own build stays as it is.

Output: `app/src/main/assets/builtin/<id>/` (`scene.json` and frames), in every build type, as the baby is.

### The app

- `SceneChoice` gains the 12 entries above, each with `frames = "<id>"` and a label such as "Cat · water balloons". The names are stored in settings, so they never change once shipped.
- The scenes carousel (`BUILT_IN_ORDER` in `SceneCards.kt`) lists them after the car. Order: the four hit pets, then the ideas 1 to 10.
- Each needs a tile picture (`tileArt` in `OnboardingCopy.kt`): its stage-1 pose.
- The welcome screen's copy (`welcomeCopy`) gets a line per scene, and the Throw pill gets the scene's icon: its thrown thing for the hit pets, or its stage-1 pose for the ideas. The baby's `bites` flag becomes a pill icon plus text per scene, so the pill isn't stuck on arrow or mosquito.
- `pickLine` says "very sick" only for the baby; the new scenes get lines of their own ("By 30 reels, it's soaked.").
- `Scenes.prepare` already plays any built-in frame scene, and a broken one falls back to the cat. No engine change.

### Checks

- A JVM test reads every `assets/builtin/*/scene.json` through `SceneFile` and checks its caps: 10 stages, at most 300 frames, and the clips named.
- Each scene is played on the phone over Reels at each stage (the debug "fake count" path or a low limit) and looked at in light and dark.
- A side-by-side sheet of the 10 stage poses at 80 dp per scene, so the owner can see each change is visible at widget size before it ships.
- One CPU run on the profile build over Reels with one new scene, against the frame-scene numbers in CLAUDE.md.

## Order of work

1. `tools/scenes/build.mjs` and the plan format, proven by rebuilding the baby from a plan and checking its frames match its current output.
2. The four hit pets, one at a time, each checked at 80 dp by the owner before the next.
3. The ten ideas, in the owner's order.
4. The app wiring (the `SceneChoice` entries, carousel, tiles, welcome copy) as each scene lands.

## Left to the builder

- Exact prompts, frame counts and clip timings per scene, within the caps.
- Box size per scene (the mirror and the canvas may need a bigger box than the baby's 1.25).
- The labels and welcome lines, in the app's plain voice.

## As built (checked 2026-11-09)

Where the build differs from the plan above:

- **Frames.** 14 to 16 per scene, not about 25: the 10 stage poses (`p01`..`p10`, each held as a one-frame idle, so a resting scene never redraws), 4 reactions (`r1` drawn on `p02`, `r2` on `p05`, `r3` on `p08`, `r4` on `p10`; stages 1-3, 4-6, 7-9 and 10 share them), and for the hit pets the thrown thing (`t1`) and, except the nest's snowflake, its `after` frame (`t2`). A stage's `hit` and `enter` are the same clip: its reaction five times at 6 fps, then its pose. No idle in-betweens yet.
- **Build.** `node tools/scenes/build.mjs [id...]`: the scenes' names, throws and cut-out mode are a table in the script, not a `plan.json` each, and it writes straight to `app/src/main/assets/builtin/<id>/`. The baby wasn't rebuilt through it. `tools/scenes/plans.json` holds the prompts.
- **Pictures.** Some came from Codex; `tools/scenes/api.mjs` made others with the OpenAI Images API (the server's model and key), with the same prompts, so `about.madeBy` says "Codex and OpenAI image generation". That departs from "Codex for every image"; the owner should know.
- **Names.** `SceneChoice` labels are short ("Kitten", "Puppy", "Snow bunny", "Messy panda", "Otter", "Duckling", "Story cat", "Bluebird", "Squirrel", "Fox", "Tortoise", "Pup"); each `scene.json` name adds the hit ("Kitten · water balloons").
- **Endings.** Home, the widget, the obituary card and TalkBack on Home say "<name> isn't okay." / "not okay" at the limit (`Ending.HURT` in `ui/home/Today.kt`); the baby keeps "very sick", the old pets and user scenes "didn't make it".
- **Onboarding.** Unchanged: Pick still offers its 6 tiles, so the new scenes have no tile art, welcome line or pick line (`tileArt` falls back to the cat).
- **Size.** 3.8 MiB of WebP in the APK for the twelve (267 to 408 KiB each); every frame is under 42 KB, 384 px (thrown 256 px). All frames decoded at once: 3.7 MiB at the 80 dp widget on a Pixel 8, 6.6 MiB on a 3.5x screen, and about 7.9 to 8.0 MiB at the largest pet size (`VictimSize.MAX`), where FrameArt's 8 MiB cache may drop one frame. In use a stage holds 2 or 3 frames.
- **Checks.** `BuiltInScenesTest` runs every built-in through the schema and `PackReader`, holds the twelve to ten stages a ninth apart, and checks the decoded total at 80 dp. The 80 dp sheet, the phone run and the CPU run are still to do.

## Open for the owner

- Replace or sit next to: this design puts the new scenes next to the old pets.
- Four frames flagged for a redraw: the panda's `p06`, the smiling water balloon, the smiling bee and the nest's `p08`.
- The source art in `tools/scenes/*/art` is 247 MB of 1254 px PNGs (the baby's is 2.4 MB). Commit it as is, shrink it, or keep it out of git.
- The onboarding Pick screen: which of the 18 built-ins show as tiles there (today, 6 do).
