#!/usr/bin/env bash
# Runs on a booted emulator (CI, or locally with `emulator -avd chat2cal` running).
#  1. Instrumented tests: Compose UI checks and the real Calendar Provider round trip.
#  2. Smoke test of the MINIFIED release build (signed with the debug key): it must start,
#     accept a shared message and a shared screenshot, and not crash.
# Expects these to be built first:
#   ./gradlew assembleDebug assembleDebugAndroidTest assembleRelease -PsmokeSigning=debug
set -euo pipefail
PKG=com.vicariousvision.chattocalendar
APK=app/build/outputs/apk/release/app-release.apk

echo "==> Instrumented tests"
./gradlew connectedDebugAndroidTest -PsmokeSigning=debug

echo "==> Release smoke test"
adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.READ_CALENDAR
adb shell pm grant "$PKG" android.permission.WRITE_CALENDAR
adb logcat -c

adb shell am start -W -n "$PKG/.MainActivity"
sleep 5
adb shell am start -W -a android.intent.action.SEND -t text/plain \
  --es android.intent.extra.TEXT "'Braai at Siphos on Saturday 3-5pm'" -n "$PKG/.MainActivity"
sleep 5

# A small PNG pushed to the device, shared as an image (exercises ML Kit text recognition under R8).
printf '\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x02\x00\x00\x00\x90wS\xde\x00\x00\x00\x0cIDATx\x9cc\xf8\xff\xff?\x00\x05\xfe\x02\xfe\xa7\x35\x81\x84\x00\x00\x00\x00IEND\xaeB`\x82' > /tmp/smoke.png
adb push /tmp/smoke.png /sdcard/Download/smoke.png >/dev/null
adb shell am start -W -a android.intent.action.SEND -t image/png \
  --eu android.intent.extra.STREAM file:///sdcard/Download/smoke.png -n "$PKG/.MainActivity" || true
sleep 5

adb logcat -d > smoke-logcat.txt
if grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG" smoke-logcat.txt; then
  echo "::error::The release build crashed. See smoke-logcat.txt"
  exit 1
fi
adb shell pidof "$PKG" >/dev/null || { echo "::error::The app is not running after the smoke test"; exit 1; }
echo "Smoke test passed."
