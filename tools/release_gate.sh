#!/usr/bin/env bash
# The checks CI runs before a release, for when CI can't run (or before tagging). Stops at the first failure.
# The instrumented tests and the release smoke need a running emulator: set ANDROID_SERIAL to run them, else they're
# skipped and the script says so. The rules and job tests need Java 21 (JAVA_HOME_21) and Node 24.12+.
set -euo pipefail
cd "$(dirname "$0")/.."

step() { printf '\n== %s\n' "$*"; }

step "Android: unit tests, lint, R8 build"
./gradlew testDebugUnitTest lintDebug assembleProfile

if [[ -n "${ANDROID_SERIAL:-}" ]]; then
  step "Android: instrumented tests and release smoke on $ANDROID_SERIAL"
  ./gradlew connectedDebugAndroidTest
  # The smoke's build reports nothing, so its fresh install doesn't count as one
  ./gradlew assembleProfile -PnoStats
  tools/smoke/release_smoke.sh
else
  step "SKIPPED instrumented tests and release smoke (no ANDROID_SERIAL)"
fi

step "Server: unit tests"
(cd functions && npm test)

step "Server: jobs, market and rules on the emulators"
(cd functions && npm run test:emulator)

step "Admin website: tests and build"
(cd admin && npm test && npm run build)

step "All checks passed (the iPhone app's tests aren't run here: see the xcodebuild line in CLAUDE.md)"
