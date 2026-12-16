#!/usr/bin/env bash
set -Eeuo pipefail

APK="app/build/outputs/apk/debug/app-debug.apk"
PACKAGE="com.couchretro.hub"

test -s "$APK"
adb devices -l
adb wait-for-device

# The emulator runner waits for boot; allow ADB a short settling period.
for attempt in $(seq 1 30); do
  state="$(adb get-state 2>/dev/null || true)"
  if [ "$state" = "device" ]; then
    break
  fi
  sleep 2
done
test "$(adb get-state)" = "device"
test "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1"

# Run the Compose instrumentation suite on the booted Android TV emulator.
./gradlew --no-daemon connectedDebugAndroidTest

adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r "$APK"
adb shell am force-stop "$PACKAGE"
adb shell monkey -p "$PACKAGE" 1

launched=false
for attempt in $(seq 1 30); do
  if adb shell pidof "$PACKAGE" >/dev/null 2>&1; then
    launched=true
    break
  fi
  sleep 2
done

if [ "$launched" != "true" ]; then
  echo "CouchRetro did not remain running after launch on Android TV."
  adb logcat -d -t 2000
  exit 1
fi

echo "CouchRetro process is running on the Android TV emulator."
# Exercise the primary D-pad directions and ensure navigation does not crash
# or send the activity to the background.
for key in KEYCODE_DPAD_RIGHT KEYCODE_DPAD_DOWN KEYCODE_DPAD_LEFT KEYCODE_DPAD_UP; do
  adb shell input keyevent "$key"
  sleep 1
  if ! adb shell pidof "$PACKAGE" >/dev/null 2>&1; then
    echo "CouchRetro exited after $key."
    adb logcat -d -t 2000
    exit 1
  fi
done

activity_state="$(adb shell dumpsys activity activities | tr -d '\r')"
if ! printf '%s\n' "$activity_state" | grep -E 'mResumedActivity|topResumedActivity' | grep -q "$PACKAGE"; then
  echo "CouchRetro is no longer the resumed activity after D-pad navigation."
  printf '%s\n' "$activity_state" | grep -E 'mResumedActivity|topResumedActivity' || true
  adb logcat -d -t 2000
  exit 1
fi

adb exec-out screencap -p > android-tv-emulator.png
test -s android-tv-emulator.png
