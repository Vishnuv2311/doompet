# Contributing

Thanks for helping. Contributions are accepted under the Apache License 2.0 (`LICENSE`); artwork under `LICENSE-ASSETS`.

Before you open a pull request:

- Tests pass: `./gradlew testDebugUnitTest lint`, `(cd functions && npm test)` and `(cd admin && npm test)` for the parts you touched. iPhone changes: the `xcodebuild ... test` line in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).
- Read [CLAUDE.md](CLAUDE.md) for the part you change. It's the architecture document and records why things are the way they are.

Rules the code depends on:

- **Battery is a release gate.** The overlay runs over reel apps for hours. Budgets for the built-in scenes (Pixel 8, profile build, Instagram Reels): at most 0.5 s of DoomPet CPU per 10 s while scrolling fast, zero redraws at rest, zero accessibility events caused by animation. Measure on `./gradlew installProfile`, never on a debug build.
- **Detectors read other apps' screens on those apps' UI thread.** Look nodes up by view id, walk only small capped subtrees, and expect the ids to change with the apps' updates.
- **Never log or store a reel's text.** Fingerprints hold captions; only their hash is kept.
- **Never commit a dump of a real feed.** Run `python3 tools/dumps/scrub.py <dump.xml>` first (add any label the test needs to `tools/dumps/keep.txt` before you scrub), and check the result for names by eye.
- **Packs are untrusted.** `PackReader` stays pure Kotlin and JVM-tested.
- **No reel numbers in statistics.** No counts, limits, package names or captions in any event.
- **Strings** go in `app/src/main/res/values/strings_*.xml`.

Reporting a reel app that isn't counted: use the "Reel not counted" issue form.
