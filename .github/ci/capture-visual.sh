#!/usr/bin/env bash
set -euo pipefail

PROFILE="${1:?profile required}"
WM_SIZE="${2:-reset}"
WM_DENSITY="${3:-reset}"
ROTATION="${4:-0}"

adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings put global anr_show_background 0
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation "$ROTATION"
adb shell wm size "$WM_SIZE"
adb shell wm density "$WM_DENSITY"
sleep 4
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb shell input keyevent 4 || true

DEBUG_APK="$(find visual-apks -type f -name 'app-debug.apk' | head -n 1)"
TEST_APK="$(find visual-apks -type f -name 'app-debug-androidTest.apk' | head -n 1)"
test -n "$DEBUG_APK"
test -n "$TEST_APK"

adb install -r "$DEBUG_APK"
adb install -r "$TEST_APK"

mkdir -p "visual-screenshots/$PROFILE"

pull_pngs() {
  adb exec-out run-as com.subdebt.app.phase1test tar -cf - -C files visual_screenshots 2>/dev/null \
    | tar -xf - -C "visual-screenshots/$PROFILE/" --strip-components=1 2>/dev/null || true
}

adb shell pm clear com.subdebt.app.phase1test
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb shell am instrument -w -r \
  -e class com.subdebt.nativeapp.VisualScreenshotTest#captureEmptyAndOnboarding \
  -e visual_capture true \
  -e profile "$PROFILE" \
  -e phase empty \
  com.subdebt.app.phase1test.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tr -d '\r' | tee "visual-${PROFILE}-empty.txt"
pull_pngs

adb shell pm clear com.subdebt.app.phase1test
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb shell am instrument -w -r \
  -e class com.subdebt.nativeapp.VisualScreenshotTest#capturePopulatedMatrix \
  -e visual_capture true \
  -e profile "$PROFILE" \
  -e phase populated \
  com.subdebt.app.phase1test.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tr -d '\r' | tee "visual-${PROFILE}-populated.txt"
pull_pngs

ls -la "visual-screenshots/$PROFILE"
grep -Eq '^OK \(' "visual-${PROFILE}-empty.txt"
grep -Eq '^OK \(' "visual-${PROFILE}-populated.txt"
