# Third-party notices

DoomPet's own code is under the Apache License 2.0 (`LICENSE`) and its artwork under `LICENSE-ASSETS`. This file lists what comes from others.

## Fonts (SIL Open Font License 1.1)

Bundled in `app/src/main/res/font/`, with each licence text in `app/src/main/assets/licenses/fonts/`:

| Font | Licence text |
|---|---|
| Anton | `anton.txt` |
| Courier Prime | `courier_prime.txt` |
| Dancing Script | `dancing_script.txt` |
| Instrument Serif | `instrument_serif.txt` |
| Inter | `inter.txt` |
| Lora | `lora.txt` |
| Manrope | `manrope.txt` |
| Playfair Display | `playfair_display.txt` |

The iPhone app bundles Manrope too: `ios/Shared/Fonts/Manrope.ttf`, licence `ios/Shared/Fonts/Manrope-OFL.txt`.

## Android libraries

Fetched by Gradle at build time, not stored in this repository (versions in `gradle/libs.versions.toml`):

- Apache License 2.0: AndroidX (Activity, Compose, Material 3, Core, Credentials, DataStore, Hilt, Lifecycle, Room, WorkManager), Kotlin coroutines and serialization, Dagger Hilt, Lottie (Airbnb), json-schema-validator (networknt, tests only), LeakCanary (debug builds only).
- Eclipse Public License 1.0: JUnit 4 (tests only).
- Under Google's or Meta's own terms, as binaries: Firebase (Analytics, App Check, Auth, Crashlytics, Firestore, Functions, Messaging, Storage), Google Play Billing, Play In-App Review, Play In-App Update, Play services OSS licences, Sign in with Google (`googleid`), Credential Manager's Play services module, and Meta's `facebook-core`.

## Server and admin site

Fetched by npm (versions in each `package.json` and `package-lock.json`):

- `functions/`: `firebase-admin`, `googleapis`, `openai` (Apache License 2.0); `firebase-functions`, `fflate` (MIT); `sharp` (Apache License 2.0), whose prebuilt libvips binary is under the LGPL 3.0.
- `admin/`: React, React DOM (MIT); Firebase JS SDK (Apache License 2.0); `fflate` (MIT).

## Facts read from other projects

- The view ids and viewer rules for TikTok, TikTok Lite, Instagram Lite and Facebook Lite (`reel/Detectors.kt`, `reel/DetectorConfig.kt`, `PlayerReelsTest.kt`) were read from Scrolless (github.com/DuarteBarbosaDev/Scrolless, GPL-3.0) and its pull requests 216 and 217, on 2026-11-11 to 13. They are facts about those apps, written in DoomPet's own code; no Scrolless code or files are included.
- The detector changes of 3.0.2 (`docs/reel-compatibility-3.0.2.md`) were checked against the detectors of Curbox (github.com/curbox-app/curbox-android, GPL-3.0) and Zenith (github.com/1372Slash/Zenith, GPL-3.0), and Scrolless's Facebook viewer rule, on 2026-11-21. Only facts about the reel apps (package names, view ids, labels) were taken; no code or files from them are included.
- The reel apps' view ids and labels belong to those apps and change with their updates.
