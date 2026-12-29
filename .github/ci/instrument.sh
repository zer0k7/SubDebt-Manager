#!/usr/bin/env bash
set -euo pipefail
mkdir -p install
for filename in app-debug.apk app-debug-androidTest.apk app-debug.apk.sha256; do
  mapfile -t hits < <(find ci-apks -type f -name "$filename")
  [[ ${#hits[@]} == 1 ]] || { echo "Expected one $filename"; exit 1; }
  cp "${hits[0]}" "install/$filename"
done
(cd install && sha256sum -c app-debug.apk.sha256)
adb logcat -c || true
adb install -r install/app-debug.apk
adb install -r install/app-debug-androidTest.apk
: > instrumentation.txt
: > emulator-logcat.txt
set +e
timeout --signal=TERM 600 adb shell am instrument -w -r -e timeout_msec 120000 com.subdebt.app.phase1test.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tr -d '\r' | tee instrumentation.txt
INST_RC=${PIPESTATUS[0]}
set -e
adb logcat -d -v time > emulator-logcat.txt || true
echo "=== INSTRUMENT EXIT CODE: $INST_RC ==="
if [[ $INST_RC -ne 0 ]]; then
  echo "=== INSTRUMENTATION TAIL ==="
  tail -n 80 instrumentation.txt || true
  echo "=== LOGCAT ERRORS/TESTRUNNER ==="
  grep -E "TestRunner|AndroidRuntime|FATAL|ANR |am_crash|System\.err|subdebt" emulator-logcat.txt | tail -n 120 || true
  exit 1
fi
if grep -Eq 'FAILURES!!!|INSTRUMENTATION_(FAILED|ABORTED)|Process crashed|shortMsg=|Error type [0-9]+|INSTRUMENTATION_STATUS_CODE: -[12]' instrumentation.txt; then
  echo "=== LOGCAT ERRORS/TESTRUNNER ==="
  grep -E "TestRunner|AndroidRuntime|FATAL|ANR |am_crash|System\.err|subdebt" emulator-logcat.txt | tail -n 120 || true
  exit 1
fi
grep -Eq 'OK \([1-9][0-9]* tests?\)' instrumentation.txt
