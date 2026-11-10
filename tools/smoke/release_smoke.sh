#!/usr/bin/env bash
# Starts the release code (the minified profile build) on an emulator and fails on any crash. R8 strips what
# nothing seems to use, so a missing keep rule (Hilt, Room, DataStore, kotlinx.serialization, Firebase, Lottie)
# only shows up at runtime; neither the JVM tests nor the R8 build itself catch it.
#
# Usage: tools/smoke/release_smoke.sh [apk]   (default: app/build/outputs/apk/profile/app-profile.apk)
# Uses $ANDROID_SERIAL or the only device. Run on an emulator, never the shared Pixel 8: it uninstalls the app.
set -euo pipefail
APK="${1:-app/build/outputs/apk/profile/app-profile.apk}"
PKG=dev.vishnuv.realitycheck
SERVICE="$PKG/$PKG.service.ReelService"
adb() { command adb ${ANDROID_SERIAL:+-s "$ANDROID_SERIAL"} "$@"; }

qemu="$(adb shell getprop ro.kernel.qemu | tr -d '\r')$(adb shell getprop ro.boot.qemu | tr -d '\r')"
if [[ "$qemu" != *1* ]]; then
  echo "Not an emulator; refusing (this uninstalls $PKG)." >&2; exit 2
fi

adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install -r "$APK" >/dev/null
adb logcat -c -b crash || true

step() { echo "smoke: $*"; }
alive() { adb shell pidof "$PKG" >/dev/null 2>&1; }
crashed() { adb logcat -d -b crash | grep -q "Process: $PKG"; }
check() {
  if crashed; then echo "FAILED after: $1"; adb logcat -d -b crash | sed -n "/Process: $PKG/,+30p"; exit 1; fi
}

step "cold start"
adb shell am start -W -n "$PKG/.ui.MainActivity" >/dev/null
sleep 8; check "cold start"
alive || { echo "FAILED: not running after start"; exit 1; }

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
bound || { echo "FAILED: the reel service didn't bind"; exit 1; }

step "back to the app, then home"
adb shell am start -W -n "$PKG/.ui.MainActivity" >/dev/null; sleep 4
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
