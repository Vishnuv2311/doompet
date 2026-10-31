# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

DoomPet is a single-module Android app (`:app`, package `dev.vishnuv.realitycheck`). A small overlay "victim" sits on top of reel apps and takes a hit for every reel the user scrolls; it reaches its final state (a wrecked car, a dead pet) at the daily limit. Branch `rebuild/scenes` is a from-scratch rewrite around this scene engine; the first release's code is kept on `feature/doom-scroll` for reference. The product spec, owner decisions and roadmap (user-made scenes, Our AI / Your AI generation, `.doompet` packs, curated marketplace) are in `.agent/spec.md` (untracked).

Stack: Kotlin, custom Views for the overlay, Jetpack Compose (Material 3) for app screens, Hilt, Room, DataStore, Lottie (core, View-based) and Firebase Analytics/Crashlytics. `minSdk` 26, `compile`/`targetSdk` 36, Java 21. AGP 9 with built-in Kotlin (no `kotlin-android` plugin; the `kotlin.compose` plugin's version sets the Kotlin version). Dependency versions live in `gradle/libs.versions.toml`.

## Commands

```bash
./gradlew assembleDebug                 # build debug APK
./gradlew installDebug                  # install on connected device/emulator
./gradlew installProfile                # release code (R8, not debuggable) signed with the debug key; profileable
./gradlew bundleRelease                 # signed, minified AAB
./gradlew testDebugUnitTest             # JVM unit tests
./gradlew testDebugUnitTest --tests "dev.vishnuv.realitycheck.reel.DetectorsTest"   # single test class
./gradlew lint
(cd functions && npm test)              # server: compile and run its tests (also runs before every deploy)
firebase deploy --only functions        # needs functions/.env; OPENAI_API_KEY is a Secret Manager secret
```

Measure CPU and battery on the `profile` build, never on debug (debug code is unoptimized). After reinstalling, Android may leave the accessibility service enabled but unbound; toggle it off and on (in Settings, or by rewriting `enabled_accessibility_services`).

JVM unit tests cover reel detection (replaying real `uiautomator` dumps from `app/src/test/resources/dumps/` through `DumpNode`), counting, read pacing, and all scene logic (stages, volleys, arcs, decals, motion policy, pet poses, stuck arrows), and frame scenes (file validation, stage and clip timing, geometry, and `FramePlayer` played with a fake clock).

Release signing reads `keystore.properties` from the repo root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). If that file is missing, the release build is left unsigned. Release builds use R8, so code that relies on reflection needs keep rules in `app/proguard-rules.pro`.

## Architecture

**Battery is a release gate.** The overlay runs on top of reel apps for hours. Budgets for the built-in scenes (Pixel 8, profile build, Reels): at most 0.5 s of DoomPet CPU per 10 s while scrolling fast (0.85 s is the ceiling), zero redraws at rest, zero accessibility events caused by animation. Frame scenes play at their file's frame rates by default (battery is the user's choice, through each scene's "Frames shown"); phone battery saver plays them at their fewest frames. Memory is the hard limit for every scene: a frame scene has at most 300 frames and holds at most 8 MiB of decoded frames. Measured 2026-10-30 (Instagram Reels, a hit every ~4 s, CPU s per 10 s, mean): car 0.45, cat 0.46, a 64-frame scene 0.67, 24 frames 0.57, 4 frames 0.38. Long runs of distinct frames re-decode constantly: a 300-frame stress scene measured 1.04, over the 0.85 ceiling, which frame scenes may be by the owner's decision. Per hit, the 64-frame scene costs about 0.25 s at full and 0.15 s in battery saver (a run at a hit every ~6 s); the car 0.16 s. Watching one reel 0.07 with no redraws, 0.29 with "Keep scenes moving". Late frames: under 2% for frame scenes, 4% for the car. Power state is read at each show and hit, so a change in battery saver takes effect at the next reel. The older numbers (car 0.50 s, cat 0.38 s at a hit every ~2.6 s) used a different pace. To measure over adb: no `uiautomator dump` while measuring (it disconnects accessibility services; leave the reel app and come back after one), and read today's count before and after each run.

**`reel/`, detection (pure Kotlin, JVM-tested).** `ReelNode` abstracts an accessibility node; `ReelDetector.fingerprint` identifies the reel on screen or returns null. Detectors look nodes up by view ID (one binder call) and walk only small, capped subtrees, because every node read is served on the reel app's UI thread. `InstagramDetector` uses `clips_viewer_view_pager` and the most visible `clips_video_container` ("Reel by …") plus the caption; `YouTubeShortsDetector` uses the channel button inside `reel_player_overlay_root` plus the duration from `reel_time_bar`. The YouTube comments panel hides the channel, so nothing is counted there. View IDs belong to the other apps and drift with their updates. `ReelCounter` counts a reel once per day per app (hashes only; fingerprints contain captions and must never be logged). `ReadPacer` reads a swipe once it settles (400 ms) and a playing video at most every 1.5 s.

**`service/ReelService`** (AccessibilityService). It listens only for window changes until a reel app is in front, then also for scrolls and content changes. It decides which app is in front by asking for the active window's package after window changes settle (150 ms), because keyboards, toasts and launcher animations send window events too. The keyboard and System UI count as staying inside the reel app; DoomPet's own screens count as leaving (its overlays are never the active window). Tree reads run on the `reel-reader` thread, the overlay on the main thread, and DB writes in coroutines. On each counted reel it reads power state once (screen, battery saver, thermal status); there are no receivers and no polling. `MotionPolicy` turns motion off with the screen off or from thermal status moderate up, and keeps it off for 60 s after the phone ran hot; battery saver gives FEWEST (frame scenes play their fewest frames, the built-in scenes stop).

**`overlay/`, the scene engine.**
- `SceneOverlay` owns the windows (`TYPE_ACCESSIBILITY_OVERLAY`, not focusable, not touchable). The target window stays while a reel app is in front. A band window across the screen at the target's height exists only during a volley.
- `FrameClock` drives volleys at about 30 fps (each frame asks for the next with a delay rather than waking on every vsync) and stops scheduling once everything settles.
- `VolleyPlanner` keeps one volley on screen: rapid scrolling adds up to 3 shots, and further hits only update the count.
- A `Target` is what gets hit; a `Projectile` is what flies (it spins, or points along its path).
- `StillTargetView`: user-scene targets. Stage images run intact to final (`stageFor`), with crack decals (`decalPoints`, capped at 24) placed where shots land.
- `PetTargetView`: the four built-in pets.
- The widget is 80 dp (`SceneOverlay.TARGET_DP`) for every scene. `ReelService` and the builder's preview drive any scene through `ScenePlayer`; `PreparedScene.player` makes a `SceneOverlay` or a `FrameOverlay`.
- `scene/frames/`: frame scenes. The phone is a player: a scene is a `scene.json` plus frame pictures, and nothing about any one scene is coded in the app. The design is `docs/superpowers/specs/2026-10-30-frame-scenes-design.md`.
  - `SceneFile` is the format and its checks (structure only, never what a scene shows). Clips are runs of frame ids at a frame rate; stages start at fractions of the daily limit, the last at the limit (the end); an optional throw names the thrower and thrown clips, the allowed screen edges and the path.
  - `FramePlayer` (pure Kotlin) decides what shows when, from the file, today's count and the limit: the stage changes when a shot lands, up to 3 shots at once, held frames don't redraw.
  - Every frame has a weight (1 to 100, 100 if the file has none). The "Frames shown" slider (saved per scene, `frames_shown:<ref>`) keeps the top N frames and each clip's top frame; `FramesShown.kt` rewrites the clips so a skipped entry plays the kept frame before it. Clips keep their length; the player and the file don't change.
  - `FrameOverlay` owns two windows. The target window around the widget stays while a reel app is in front. The volley window, from the volley's edge to the widget, exists only during a volley. `FrameTargetView` and `FrameVolleyView` only draw what the player says. `FrameArt` keeps frames compressed and decodes them at their drawn size into a bounded cache.
  - After each reel the scene moves for 10 s, then holds its frame; each time it appears (a reel app comes to the front) it moves for 4 s. The "Keep scenes moving" setting (`living_always_on`) keeps it moving. With motion off a hit only moves the stage, and stops any idle or keep-moving motion until the next animated hit.
  - `MotionPolicy` gives FULL, FEWEST (battery saver) or OFF (screen off, hot phone). With FEWEST, `FramePlayer.fewest` plays every clip from the scene's fewest-frames copy (same clip lengths, so it can switch mid-volley); the built-in scenes treat FEWEST as OFF.
  - The earlier recipe engine (`scene/living/`, played from the Motion Lab prototype in `tools/motion-lab/`, which stays as a record) lives on branch `archive/recipe-engine`.
- Test scenes live in `app/src/labScenes/assets/scenes/<id>/`: `python3 tools/frames/from_lab.py <id>...` makes few-frame scenes from the Motion Lab's pictures, and `node tools/frames/make.mjs <plan>` makes AI scenes from a plan in `tools/frames/plans/` (each frame has a prompt and a weight; a re-run uses the cached pictures in `tools/frames/out/`, so changing only weights or clips costs nothing). Only debug and profile builds include them; pick them under "Test scenes" (`SceneRef.Lab`, `lab:<id>`), and use the Preview button there.
- `Scenes.prepare` turns a `SceneRef` (built-in `SceneChoice` or installed pack) into a `Scene`; the service rebuilds the overlay when the choice changes.
- Every overlay view sets `IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS`. Animation must stay inside the overlay's own drawing (no window or layout changes per frame).

**Built-in pets.** The owner wants these shipped. Never delete their assets: `res/raw/animal_*.json`, `arrow.json`, the `drawable-nodpi` sprites, `tools/animals`, `tools/weapons`.
- **Art:** `tools/animals/generate_lottie.py` writes `res/raw/animal_*.json`. All pets share the markers `idle_0`..`idle_4`, `hit`, `death`, `dead` and `afraid`.
- **Rendering:** `PoseRenderer` loads a pet's Lottie only to render a pose (the middle frame of a marker) into a bitmap at display size, or to play death. The Lottie embeds an atlas of about 6 MB. A `LottieDrawable` outside a View has no image loader, so `PoseRenderer.load` decodes the embedded base64 images itself.
- **Poses (`petPose`):** stages `idle_0`..`idle_4` before the limit and `dead` from it. `afraid` shows while a shot is incoming, but only for upright stages (up to `idle_2`).
- **Death:** plays once when the pet dies in view. A pet that is already dead at start shows `dead` directly. Raising the limit above today's count revives it.
- **Stuck arrows:** a dead pet shows one arrow tail per reel counted today (capped at `MAX_STUCK_ARROWS`), at the body points in `overlay/StuckArrowPoints.kt`. That file is generated by `tools/animals/generate_stuck_points.py` from the dead-pose art; re-run the script when that art or its placement in `generate_lottie.py` changes.
- **Projectile:** the flying arrow is `arrow.json` drawn once into a bitmap. The art stands upright, head at the top.

**Car scene.** `res/drawable-nodpi/scene_car_intact.png`, `scene_car_final.png`, `scene_stone.png` and `scene_crack.png` were generated with Codex (transparent PNGs). `scene_car_intact.png` and `scene_car_final.png` must stay aligned (same camera, scale and baseline) so the swap doesn't jump.

**User scenes (`pack/`, `ui/builder/`).** A user scene is a `.doompet` pack: a zip with `manifest.json` (format, schema major, `minRenderer`, revision, template `THROW_ARC`, 2-5 stage images intact to final, projectile image with `SPIN` or `ALONG_PATH` plus the art's angle, optional decal, hit region as fractions, and a SHA-256 per file) and its PNG/WebP images.
- **Reading:** `PackReader` treats every pack as untrusted. It allows only whitelisted flat names, rejects duplicates, counts sizes while inflating (a zip's own size fields can lie), requires every file to be listed and hashed, reads image sizes from PNG/WebP headers without decoding, and rejects unknown schemas or templates. Bad input becomes `PackRead.Rejected`, never a crash. Keep it pure Kotlin: `PackFormatTest` builds hostile zips on the JVM.
- **Storage:** `PackStore` (also JVM-tested) installs atomically (a `.tmp` directory, then rename) under a fresh local id in `noBackupFilesDir/packs`, and lists, exports and deletes packs. File lookups can't leave a pack's directory.
- **Building:** `PackCompiler` decodes picked images at a bounded size (EXIF rotation via `ImageDecoder` on API 28+), re-encodes them as WebP and runs the result through `PackReader` before installing, like any shared pack. The builder lists the required slots (Start, Final, What gets thrown) before the optional ones and says what still blocks Save.
- **Importing:** imports come from the Import button (system file picker) or a VIEW intent. Only `content://` URIs that aren't this app's own FileProvider are accepted. The user sees every image in the pack before it is installed. Sharing exports to `cacheDir/shared/` and hands it out through FileProvider (`${applicationId}.files`).
- **Selection:** the picked scene is a `SceneRef` (a built-in name, or `pack:<local id>`). `Scenes.prepare` decodes off the main thread and returns a `PreparedScene` whose views are created on the main thread (views and their `FrameClock` need its Choreographer). A missing or broken pack falls back to the cat.

**Our AI (`cloud/`, `functions/`, `firebase/`).** The paid path: the server makes a scene's images from the user's photo for one credit.
- **App:** `Account` (Google Sign-In through Credential Manager, credits read from `users/{uid}`, push token saved on every signed-in start), `Shop` (Play Billing packs `credits_5`/`_15`/`_40`, redeemed through the `redeemPurchase` function and then consumed; an unredeemed purchase is retried on the next start), `OurAi` (downscales the photo, uploads it to `uploads/{uid}/{jobId}`, calls `startJob` with a client-made job id so a retry doesn't pay twice, follows `jobs/{id}`), `ResultsWorker` (WorkManager copies a finished job's images into `ImageInbox`; started by the FCM push or, if missed, on the next builder open). A made image's file name carries its slot, which the tray offers first. `AppCheckSetup` differs per build type: a debug provider (its token must be registered in the Firebase console) for debug, Play Integrity for profile and release.
- **Server (`functions/src/index.ts`, Node 22, `us-central1`):** `startJob` reserves a credit and queues `generateJob`, which screens the words and photo with OpenAI moderation, makes each image (edits of the photo or of earlier stages; `prompts.ts` decides which), screens the results, stores them under `results/` and pushes. A failure refunds the credit only if no image was billed; moderation refusals count toward pausing the account. `revokeVoided` (daily) takes back credits of voided purchases; `cleanUp` (daily) deletes photos, images and jobs after 7 days. Credits, jobs and purchases are written only by the server; `firebase/*.rules` let the app read its own documents, upload its own photo and set its push token. `IMAGE_MODEL`/`IMAGE_QUALITY` live in `functions/.env`.
- **Setup that isn't in the repo:** Blaze plan, Firestore `(default)` and Storage in `us-central1`, Google sign-in with the debug, release and Play signing SHA-1s, the Google Play Android Developer API enabled, the compute service account invited in Play Console (financial data, manage orders), App Check with Play Integrity, and the OpenAI secret. Missing any of these fails at runtime, not at deploy.

**Data.** The Room database `reality_check_db` started over at version 1 for the rewrite: `ReelDay(day, packageName, count)`. Schemas are exported to `app/schemas/`. `increment` uses insert-ignore plus update in one transaction, because `ON CONFLICT … DO UPDATE` needs SQLite 3.24 (API 30) and `minSdk` is 26. Older builds left the database at version 4, so a downgrade drops the tables (Play had no users). Any future schema change needs a version bump and a real migration. Settings (daily limit, scene choice) live in the Preferences DataStore `settings`.

**UI.** `ui/MainActivity` (Compose) shows whether tracking is on (re-checked on every resume, because Android can turn the service off after updates or force stops), today's count against the limit, and the scene picker.

## Repo notes

The app was renamed from RealityCheck to DoomPet. The package (`dev.vishnuv.realitycheck`), the Room database name `reality_check_db`, the Firebase project `reality-check-36679` and the keystore alias keep the old name on purpose: this rewrite ships as an update to the same Play listing.

`key.jks`, `keystore.properties` and `app/google-services.json` are committed to git. `app/release/` (the built AAB) and `.agent/` are untracked.
