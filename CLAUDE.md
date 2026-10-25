# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

RealityCheck is a single-module Android app (`:app`, package `dev.vishnuv.realitycheck`). It is an app blocker: the user sets a daily time limit for chosen apps, and once a limit is exceeded a full-screen overlay with custom text or an image covers that app. Stack: Kotlin, Jetpack Compose (Material 3), Hilt, Room, Navigation Compose, Coil, and Firebase Analytics/Crashlytics. `minSdk` 26, `compile`/`targetSdk` 35, Java 21. Dependency versions live in `gradle/libs.versions.toml`. `.agent/plan.md` holds the original feature brief and task status.

## Commands

```bash
./gradlew assembleDebug                 # build debug APK
./gradlew installDebug                  # install on connected device/emulator
./gradlew bundleRelease                 # signed, minified AAB (R8 + resource shrinking on)
./gradlew testDebugUnitTest             # JVM unit tests
./gradlew testDebugUnitTest --tests "dev.vishnuv.realitycheck.ExampleUnitTest"   # single test class
./gradlew connectedDebugAndroidTest     # instrumented tests (needs a device)
./gradlew lint
```

JVM unit tests cover usage tracking (`service/`) and Doom Scroll detection, counting, health rules, settings, overlay geometry and the view model (`doomscroll/`). Detector tests replay real `uiautomator` dumps from `app/src/test/resources/dumps/`. Instrumented tests: `data/MigrationTest` (Room 1→2) and `doomscroll/AnimalRenderCheck`, which renders every pet's key frames with lottie-android into `Android/data/<pkg>/files/render/` for visual review.

Release signing reads `keystore.properties` from the repo root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). If that file is missing, the release build is left unsigned. Because release builds use R8, any code that relies on reflection needs keep rules in `app/proguard-rules.pro`.

## Architecture

**Runtime flow:** `MainActivity` checks three permissions on every `ON_RESUME`: Usage Access (checked through AppOps), Draw Over Other Apps (`Settings.canDrawOverlays`), and Notifications (API 33+). The check lives in `util/PermissionUtils`. While any permission is missing, a dialog sends the user to the matching system settings screen, one permission at a time. Once all three are granted, the activity calls `startForegroundService(UsageTrackerService)` again on each resume.

**`service/UsageTrackerService`** is the blocking engine. It is a Hilt `@AndroidEntryPoint` foreground service of type `specialUse`, and the manifest declares the subtype property this type requires.
- Every 3 seconds it finds the foreground app by scanning `UsageEvents` from the last 10 minutes for the latest `ACTIVITY_RESUMED`. It then compares that app's `totalTimeInForeground` since local midnight against `TrackedApp.limitMinutes`.
- It never blocks its own package or `com.android.systemui`.
- The overlay is a `ComposeView` added through `WindowManager` as `TYPE_APPLICATION_OVERLAY`. A Service has no lifecycle owner of its own, so the view gets a hand-built `MyLifecycleOwner` (LifecycleOwner and SavedStateRegistryOwner) attached to its view tree. Keep that setup if you change the overlay, or Compose will crash.
- The "Take a Break" button removes the overlay and launches the HOME intent.

**Data:** Room database `reality_check_db`, version 2, schemas exported to `app/schemas/`; `MIGRATION_1_2` adds `reel_day_counts`. Entities: `TrackedApp` (keyed by `packageName`: limit, motivational text, optional `imageUri`, enabled flag) and `ReelDayCount` (day × package). Any schema change needs a version bump and a real migration. Access goes DAO → singleton repository → ViewModels and services. Doom Scroll settings (enabled, daily reel limit, per-app toggles, animal, overlay position/size, `diedOnDay`) live in DataStore `doom_scroll_settings`. Hilt wiring is in `di/DatabaseModule`.

**Doom Scroll (`doomscroll/`)** counts reels and shows a pet that an arrow hits per reel.
- `service/ReelCounterService` is an AccessibilityService. `onAccessibilityEvent` only queues the package name; a throttled collector (300 ms) reads `rootInActiveWindow` and runs the per-app detector from `detect/Detectors`. Android may disable the service after app updates or force-stops; the Doom Scroll tab re-checks on resume.
- Detectors (`detect/`) work on the `ReelNode` abstraction so they can be tested on the JVM. Each returns a fingerprint for the visible reel; view IDs belong to the other apps and drift with their updates. YouTube and Instagram are verified on a device; TikTok, Snapchat and X are marked Experimental. X has no reels tab: `XDetector` treats its `VideoTab` viewer as the feed and never counts the video it was opened on, only videos reached by swiping. Snapchat fingerprints only the visible `opera_content_index` page (the pager keeps neighbours in the tree).
- `ReelCounter` (process singleton) counts a reel once per day per `package|fingerprint`. `AnimalHealth` maps count/limit to 5 hurt stages; death is locked for the day via `diedOnDay`, so raising the limit never revives the pet.
- `service/AnimalOverlayController` owns `TYPE_ACCESSIBILITY_OVERLAY` windows: the draggable, pinch-resizable pet (tap shows today's count), a full-screen untouchable arrow layer that exists only while arrows fly, and the count bubble. The pet hides while App Limits' block overlay covers the app (`service/BlockState`). Compose views in services need `View.attachServiceLifecycle()` from `service/ServiceLifecycleOwner.kt`.
- Fingerprints contain reel captions; detection logs are debug-only.

**Pet art:** `tools/animals/generate_lottie.py` writes `res/raw/animal_*.json` from the illustrated atlases in `tools/animals/art/` (see its README). All pets share markers `idle_0`..`idle_4`, `hit`, `death`, `dead`; `DEATH_SEQUENCE_MS` must match the `death` span.

**UI:** Navigation is declared inline in `MainActivity`'s `NavHost`, and the routes are in `ui/navigation/Screen.kt`. A bottom bar switches between the two top-level tabs, App Limits and Doom Scroll (`doomscroll/ui/DoomScrollScreen`); Config and the overlay editor open without it:
- `AppListScreen` lists the launchable non-system apps from PackageManager (which needs `QUERY_ALL_PACKAGES`), combined with today's usage and the tracked-app Flow. It supports search and sorting.
- `ConfigScreen` (`config/{packageName}`) edits the limit, text, and image, and can save or remove the timer.
- `OverlayEditorScreen` (`overlay_editor/{packageName}?imageUri=`) is a canvas editor with a background color or image and text layers you can drag, pinch, and rotate. It keeps its own undo/redo history in `OverlayEditorViewModel`. On save, it captures the canvas through a `graphicsLayer` as a JPEG in `filesDir` and returns the `file://` URI to `ConfigScreen` through `previousBackStackEntry.savedStateHandle["overlayUri"]`.
- Setting an image clears the motivational text: the overlay shows either the image or the text, never both.
- `ConfigViewModel` and `AppListViewModel` use `@HiltViewModel`. `OverlayEditorViewModel` is a plain `ViewModel` obtained with `viewModel()`.

## Repo notes

`key.jks`, `keystore.properties`, and `app/google-services.json` are committed to git. `app/release/` (the built AAB) and `.agent/` are untracked.
