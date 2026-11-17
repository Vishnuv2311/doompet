# DoomPet

A small pet sits on top of your reel apps and takes a hit for every reel you scroll. At your daily limit it's in a bad way. Stop scrolling and it calms down.

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01_hook.png" alt="DoomPet over a reel" width="260">

[Get it on Google Play](https://play.google.com/store/apps/details?id=dev.vishnuv.realitycheck) · [doompet.web.app](https://doompet.web.app/) · [Privacy](https://doompet.web.app/privacy/)

This repository holds everything: the Android app, the iPhone app, the Firebase backend, the admin website and the tools that make the art.

## How counting works

On Android, DoomPet is an accessibility service. That is the only way an app can see that a reel changed in another app.

- **What it reads.** Window changes in every app, so it knows which app is in front (App Limits needs this too, which is why `res/xml/reel_service.xml` lists no `packageNames`). It reads the screen only while a supported reel app is in front: Instagram, YouTube (and YouTube Kids), Snapchat, Facebook, TikTok, and the Lite versions of TikTok, Instagram and Facebook. It looks up a few view ids and reads the author and caption of the reel on screen.
- **What it keeps.** A hash of each reel's author and caption, in memory, so a reel counts once a day, and a count per day in a local database. The text itself is never stored or logged.
- **What leaves the phone.** No reel counts, captions, daily limits or package names. The statistics events (Firebase Analytics and Crashlytics, `stats/StatEvent.kt`) carry none of them. Once a day per reel app, one event says whether counting worked in it, with that app's name and version; the one event about a day's reels is `limit_reached`, at most once a day, with no number; a saved App Limit sends its minutes, never the app. The privacy page lists every event.

The iPhone app works differently: Apple doesn't let apps see other apps' screens, so it uses Screen Time's App Limits and minutes instead of reels.

[CLAUDE.md](CLAUDE.md) is the architecture document: the detectors, the battery budget, the scene engine, the backend and every decision behind them.

## Build

Needs JDK 21 and the Android SDK (`compileSdk` 37).

```bash
./gradlew assembleDebug            # debug APK
./gradlew installDebug             # install on a phone or emulator
./gradlew testDebugUnitTest        # JVM unit tests
./gradlew lint
(cd functions && npm ci && npm test)   # server tests
(cd admin && npm ci && npm test)       # admin website tests
```

The iPhone app (Xcode 26, iOS 26):

```bash
xcodebuild -project ios/DoomPet.xcodeproj -scheme DoomPet -destination 'platform=iOS Simulator,name=iPhone 17 Pro' test
```

A debug build signs with your own debug key and talks to DoomPet's Firebase project, so the parts that need the server (below) refuse it until you run your own.

## What works without the backend

Works on its own: counting reels, the built-in scenes, App Limits and block screens, Your AI (make a scene with any AI you use), importing `.doompet` packs, the widget and the notes.

Needs a Firebase project: Our AI (scenes made on the server, paid with credits), the market, credit packs, Talk to DoomPet and remote config.

## Running your own

1. Change `applicationId` in `app/build.gradle.kts` and the app's name and icon. The DoomPet name and icon aren't licensed for forks (see `NOTICE`).
2. Make a Firebase project, add your Android app, and replace `app/google-services.json`. Register your debug App Check token in the console.
3. Blank the ids in `app/src/main/res/values/meta.xml` (Meta's SDK then stays off) or use your own.
4. Set up the backend as CLAUDE.md's "Setup that isn't in the repo" paragraphs list: Firestore and Storage, `config/pricing`, the OpenAI secret, App Check, Play Billing products. The documents the server and the app share are in `docs/` (`remote-config.md`, `pricing-settings.md`, `market-review.md`, `feedback.md`).
5. Release builds read `keystore.properties` from the repo root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); without it the release build is left unsigned.

iPhone: set your own team, bundle ids and App Group in the Xcode project. Screen Time (Family Controls) needs Apple's approval for distribution.

Some tools call paid APIs with the maintainer's accounts and won't run for you as they are: `tools/frames/*.mjs`, `tools/motion-lab/real/gen.mjs`, `tools/frames/market/publish.mjs`.

## Scene packs

A scene is a `scene.json` and its frames in a `.doompet` zip. The format is defined in [docs/scene-format/](docs/scene-format/), with a JSON Schema and examples.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Security problems: [SECURITY.md](SECURITY.md).

## Licence

Code: Apache License 2.0 ([LICENSE](LICENSE)). The pets, scenes, icon and store art: CC BY-NC 4.0 ([LICENSE-ASSETS](LICENSE-ASSETS)). The DoomPet name and icon aren't licensed ([NOTICE](NOTICE)). Fonts and libraries: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
