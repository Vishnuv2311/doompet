# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

DoomPet is a single-module Android app (`:app`, package `dev.vishnuv.realitycheck`). A small overlay "victim" sits on top of reel apps and takes a hit for every reel the user scrolls; it reaches its final state (a wrecked car, a dead pet) at the daily limit. Branch `rebuild/scenes` is a from-scratch rewrite around this scene engine; the first release's code is kept on `feature/doom-scroll` for reference. The product spec, owner decisions and roadmap (user-made scenes, Our AI / Your AI generation, `.doompet` packs, curated marketplace) are in `.agent/spec.md` (untracked).

Stack: Kotlin, custom Views for the overlay, Jetpack Compose (Material 3) for app screens, Hilt, Room, DataStore, Lottie (core, View-based) and Firebase Analytics/Crashlytics. `minSdk` 26, `compile`/`targetSdk` 35, Java 21. AGP 9 with built-in Kotlin (no `kotlin-android` plugin; the `kotlin.compose` plugin's version sets the Kotlin version). Dependency versions live in `gradle/libs.versions.toml`.

## Commands

```bash
./gradlew assembleDebug                 # build debug APK
./gradlew installDebug                  # install on connected device/emulator
./gradlew installProfile                # release code (R8, not debuggable) signed with the debug key; profileable
./gradlew bundleRelease                 # signed, minified AAB
./gradlew testDebugUnitTest             # JVM unit tests
./gradlew testDebugUnitTest --tests "dev.vishnuv.realitycheck.reel.DetectorsTest"   # single test class
./gradlew lint
```

Measure CPU and battery on the `profile` build, never on debug (debug code is unoptimized). After reinstalling, Android may leave the accessibility service enabled but unbound; toggle it off and on (in Settings, or by rewriting `enabled_accessibility_services`).

JVM unit tests cover reel detection (replaying real `uiautomator` dumps from `app/src/test/resources/dumps/` through `DumpNode`), counting, read pacing, and all scene logic (stages, volleys, arcs, decals, motion policy, pet poses, stuck arrows).

Release signing reads `keystore.properties` from the repo root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). If that file is missing, the release build is left unsigned. Release builds use R8, so code that relies on reflection needs keep rules in `app/proguard-rules.pro`.

## Architecture

**Battery is a release gate.** The overlay runs on top of reel apps for hours. Budgets (Pixel 8, profile build, Reels): at most 0.5 s of DoomPet CPU per 10 s while scrolling fast (0.85 s is the ceiling), zero redraws at rest, about 4 MiB of decoded art, zero accessibility events caused by animation. Measured at the time of writing: car 0.50 s, cat 0.38 s per 10 s while scrolling fast, about 0.01 s while watching one reel.

**`reel/`, detection (pure Kotlin, JVM-tested).** `ReelNode` abstracts an accessibility node; `ReelDetector.fingerprint` identifies the reel on screen or returns null. Detectors look nodes up by view ID (one binder call) and walk only small, capped subtrees, because every node read is served on the reel app's UI thread. `InstagramDetector` uses `clips_viewer_view_pager` and the most visible `clips_video_container` ("Reel by …") plus the caption; `YouTubeShortsDetector` uses the channel button inside `reel_player_overlay_root` plus the duration from `reel_time_bar`. The YouTube comments panel hides the channel, so nothing is counted there. View IDs belong to the other apps and drift with their updates. `ReelCounter` counts a reel once per day per app (hashes only; fingerprints contain captions and must never be logged). `ReadPacer` reads a swipe once it settles (400 ms) and a playing video at most every 1.5 s.

**`service/ReelService`** (AccessibilityService). It listens only for window changes until a reel app is in front, then also for scrolls and content changes. It decides which app is in front by asking for the active window's package after window changes settle (150 ms), because keyboards, toasts and launcher animations send window events too. The keyboard and System UI count as staying inside the reel app; DoomPet's own screens count as leaving (its overlays are never the active window). Tree reads run on the `reel-reader` thread, the overlay on the main thread, and DB writes in coroutines. On each counted reel it reads power state once (screen, battery saver, thermal status); there are no receivers and no polling. `MotionPolicy` turns motion off in battery saver, with the screen off, or from thermal status moderate up, and keeps it off for 60 s after the phone ran hot.

**`overlay/`, the scene engine.**
- `SceneOverlay` owns the windows (`TYPE_ACCESSIBILITY_OVERLAY`, not focusable, not touchable). The target window stays while a reel app is in front. A band window across the screen at the target's height exists only during a volley.
- `FrameClock` drives volleys at about 30 fps (each frame asks for the next with a delay rather than waking on every vsync) and stops scheduling once everything settles.
- `VolleyPlanner` keeps one volley on screen: rapid scrolling adds up to 3 shots, and further hits only update the count.
- A `Target` is what gets hit; a `Projectile` is what flies (it spins, or points along its path).
- `StillTargetView`: user-scene targets. Stage images run intact to final (`stageFor`), with crack decals (`decalPoints`, capped at 24) placed where shots land.
- `PetTargetView`: the four built-in pets.
- `Scenes.build` assembles a `Scene` from a `SceneChoice`; the service rebuilds the overlay when the choice changes.
- Every overlay view sets `IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS`. Animation must stay inside the overlay's own drawing (no window or layout changes per frame).

**Built-in pets.** The owner wants these shipped. Never delete their assets: `res/raw/animal_*.json`, `arrow.json`, the `drawable-nodpi` sprites, `tools/animals`, `tools/weapons`.
- **Art:** `tools/animals/generate_lottie.py` writes `res/raw/animal_*.json`. All pets share the markers `idle_0`..`idle_4`, `hit`, `death`, `dead` and `afraid`.
- **Rendering:** `PoseRenderer` loads a pet's Lottie only to render a pose (the middle frame of a marker) into a bitmap at display size, or to play death. The Lottie embeds an atlas of about 6 MB. A `LottieDrawable` outside a View has no image loader, so `PoseRenderer.load` decodes the embedded base64 images itself.
- **Poses (`petPose`):** stages `idle_0`..`idle_4` before the limit and `dead` from it. `afraid` shows while a shot is incoming, but only for upright stages (up to `idle_2`).
- **Death:** plays once when the pet dies in view. A pet that is already dead at start shows `dead` directly. Raising the limit above today's count revives it.
- **Stuck arrows:** a dead pet shows one arrow tail per reel counted today (capped at `MAX_STUCK_ARROWS`), at the body points in `overlay/StuckArrowPoints.kt`. That file is generated by `tools/animals/generate_stuck_points.py` from the dead-pose art; re-run the script when that art or its placement in `generate_lottie.py` changes.
- **Projectile:** the flying arrow is `arrow.json` drawn once into a bitmap. The art stands upright, head at the top.

**Car scene.** `res/drawable-nodpi/scene_car_intact.png`, `scene_car_final.png`, `scene_stone.png` and `scene_crack.png` were generated with Codex (transparent PNGs). `scene_car_intact.png` and `scene_car_final.png` must stay aligned (same camera, scale and baseline) so the swap doesn't jump.

**Data.** The Room database `reality_check_db` started over at version 1 for the rewrite: `ReelDay(day, packageName, count)`. Schemas are exported to `app/schemas/`. `increment` uses insert-ignore plus update in one transaction, because `ON CONFLICT … DO UPDATE` needs SQLite 3.24 (API 30) and `minSdk` is 26. Older builds left the database at version 4, so a downgrade drops the tables (Play had no users). Any future schema change needs a version bump and a real migration. Settings (daily limit, scene choice) live in the Preferences DataStore `settings`.

**UI.** `ui/MainActivity` (Compose) shows whether tracking is on (re-checked on every resume, because Android can turn the service off after updates or force stops), today's count against the limit, and the scene picker.

## Repo notes

The app was renamed from RealityCheck to DoomPet. The package (`dev.vishnuv.realitycheck`), the Room database name `reality_check_db`, the Firebase project `reality-check-36679` and the keystore alias keep the old name on purpose: this rewrite ships as an update to the same Play listing.

`key.jks`, `keystore.properties` and `app/google-services.json` are committed to git. `app/release/` (the built AAB) and `.agent/` are untracked.
