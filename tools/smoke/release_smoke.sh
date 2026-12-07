#!/usr/bin/env bash
# Starts the release code (the minified profile build) on an emulator and fails on any crash. R8 strips what
# nothing seems to use, so a missing keep rule (Hilt, Room, DataStore, kotlinx.serialization, Firebase, Lottie)
# only shows up at runtime; neither the JVM tests nor the R8 build itself catch it.
#
# Usage: tools/smoke/release_smoke.sh [apk]   (default: app/build/outputs/apk/profile/app-profile.apk)
# Build it with `./gradlew assembleProfile -PnoStats`: each run is a fresh install that turns tracking on, so a
# build that reports would count as an install and a new user in Analytics and in Meta's ad numbers.
# Uses $ANDROID_SERIAL or the only device. Run on an emulator, never the shared Pixel 8: it uninstalls the app.
# The phone's whole log streams to $SMOKE_OUT (app/build/smoke) while it runs; a failed step adds what the phone
# showed (focus, lock screen, screenshot) and, when the emulator stops answering, the host's side of it.
set -euo pipefail
APK="${1:-app/build/outputs/apk/profile/app-profile.apk}"
PKG=dev.vishnuv.realitycheck
SERVICE="$PKG/$PKG.service.ReelService"
OUT="${SMOKE_OUT:-app/build/smoke}"
mkdir -p "$OUT"
# Every adb call gives up after $ADB_LIMIT seconds: an emulator that drops off leaves adb "waiting for device"
# forever (CI, 2026-12-07)
ADB_LIMIT="${ADB_LIMIT:-120}"
adb() {
  command adb ${ANDROID_SERIAL:+-s "$ANDROID_SERIAL"} "$@" &
  local pid=$! ticks=0
  while kill -0 "$pid" 2>/dev/null; do
    if (( ticks >= ADB_LIMIT * 5 )); then
      kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true
      echo "smoke: adb $1 got no answer within $ADB_LIMIT s" >&2; return 124
    fi
    sleep 0.2; ticks=$((ticks + 1))
  done
  wait "$pid"
}

# Refuses a build that reports, when the SDK's aapt2 is at hand to read the APK's manifest
aapt2="$(ls "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"/build-tools/*/aapt2 2>/dev/null | tail -1 || true)"
if [[ -n "$aapt2" ]]; then
  manifest="$("$aapt2" dump xmltree --file AndroidManifest.xml "$APK")"
  if grep -A1 firebase_analytics_collection_enabled <<<"$manifest" | grep -q 'value(0x[0-9a-f]*)=true'; then
    echo "This build reports statistics; refusing. Build it with: ./gradlew assembleProfile -PnoStats" >&2; exit 2
  fi
else
  echo "smoke: no aapt2 found, so not checked that this build was made with -PnoStats" >&2
fi

qemu="$(adb shell getprop ro.kernel.qemu | tr -d '\r')$(adb shell getprop ro.boot.qemu | tr -d '\r')"
if [[ "$qemu" != *1* ]]; then
  echo "Not an emulator; refusing (this uninstalls $PKG)." >&2; exit 2
fi

adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install -r "$APK" >/dev/null
adb logcat -c -b crash || true
adb logcat -c || true
# The whole log, kept on this computer as it comes, so the last lines survive an emulator that drops off
command adb ${ANDROID_SERIAL:+-s "$ANDROID_SERIAL"} logcat -b all -v threadtime > "$OUT/logcat-live.txt" 2>&1 &
LIVE=$!
trap 'kill "$LIVE" 2>/dev/null || true' EXIT

step() { echo "smoke: $*"; }
alive() { adb shell pidof "$PKG" >/dev/null 2>&1; }
crashed() { adb logcat -d -b crash | grep -q "Process: $PKG"; }
# What the phone showed when a step failed: the focused window and the lock screen in the job's log; those, the
# activity stack, a screenshot and the whole log in $OUT. An emulator that stopped answering gets the host's view
# instead: adb's device list, the emulator's process, and the last lines the phone logged.
diagnose() {
  echo "smoke: adb sees:"; command adb devices -l 2>&1 | sed 's/^/  /' || true
  if ! ADB_LIMIT=10 adb get-state >/dev/null 2>&1; then
    echo "smoke: the emulator doesn't answer. Its process on this computer:"
    ps -eo pid,etime,rss,args 2>/dev/null | grep -E "[q]emu-system|[e]mulator" | cut -c1-160 | sed 's/^/  /' || echo "  (none)"
    echo "smoke: the phone's last log lines (all of them in $OUT/logcat-live.txt):"
    tail -40 "$OUT/logcat-live.txt" | cut -c1-220 | sed 's/^/  /' || true
    return 0
  fi
  echo "smoke: what the phone showed (all of it in $OUT)"
  adb shell dumpsys window > "$OUT/window.txt" 2>&1 || true
  grep -E "mCurrentFocus|mFocusedApp|KeyguardShowing|mShowingLockscreen" "$OUT/window.txt" | sed 's/^ */  /' | head -8 || true
  adb shell dumpsys activity activities > "$OUT/activities.txt" 2>&1 || true
  adb exec-out screencap -p > "$OUT/screen.png" 2>/dev/null || true
  adb logcat -d > "$OUT/logcat.txt" 2>&1 || true
  adb logcat -d -b crash > "$OUT/crash.txt" 2>&1 || true
  grep -E "ANR in|FATAL EXCEPTION|Displayed $PKG|Start proc [0-9]+:$PKG" "$OUT/logcat.txt" | tail -10 | sed 's/^/  /' || true
}
fail() { echo "FAILED: $*"; diagnose; exit 1; }
check() {
  if crashed; then echo "FAILED after: $1"; adb logcat -d -b crash | sed -n "/Process: $PKG/,+30p"; diagnose; exit 1; fi
}
# am start -W returns once the app's first frame shows; give up after $1 seconds
launch() { local ADB_LIMIT="$1"; adb shell am start -W -n "$PKG/.ui.MainActivity" >/dev/null 2>&1; }

# Wake the screen and lift a lock screen, if there is one
adb shell input keyevent KEYCODE_WAKEUP || true
adb shell wm dismiss-keyguard || true

step "cold start"
launch 120 || fail "the app's first screen didn't show within 120 s"
sleep 8; check "cold start"
alive || fail "not running after start"

step "rotate"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
adb shell settings put system user_rotation 0; sleep 3
check "rotation"

step "reel service on"
adb shell settings put secure enabled_accessibility_services "$SERVICE"
adb shell settings put secure accessibility_enabled 1
sleep 6; check "the reel service starting"
# Android 8 lists the service by its label in dumpsys accessibility, not its package; the binding shows on every version
bound() { adb shell dumpsys accessibility | grep -q "$PKG" || adb shell dumpsys activity services "$SERVICE" | grep -q ConnectionRecord; }
bound || fail "the reel service didn't bind"

step "back to the app, then home"
launch 60 || fail "the app didn't come back within 60 s"; sleep 4
adb shell input keyevent KEYCODE_HOME; sleep 3
check "switching apps with the service on"

step "background work (DailyCheck)"
# WorkManager's jobs run now, whatever their schedule
NS=androidx.work.systemjobscheduler
for id in $(adb shell dumpsys jobscheduler | grep -oE "JOB $NS:u0a[0-9]+/[0-9]+: .*@$PKG/" | sed -E "s|JOB $NS:u0a[0-9]+/([0-9]+):.*|\1|" | sort -u); do
  adb shell cmd jobscheduler run -n "$NS" -f "$PKG" "$id" >/dev/null 2>&1 || true
done
sleep 8; check "background work"

adb shell settings put secure enabled_accessibility_services '""' || true
echo "smoke: passed"
