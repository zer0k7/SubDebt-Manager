#!/usr/bin/env bash
set -euo pipefail
mkdir -p install
for filename in app-debug.apk app-debug-androidTest.apk app-debug.apk.sha256; do
  mapfile -t hits < <(find ci-apks -type f -name "$filename")
  [[ ${#hits[@]} == 1 ]] || { echo "Expected one $filename"; exit 1; }
  cp "${hits[0]}" "install/$filename"
done
(cd install && sha256sum -c app-debug.apk.sha256)
adb install -r install/app-debug.apk
adb install -r install/app-debug-androidTest.apk
adb shell am instrument -w com.subdebt.app.phase1test.test/androidx.test.runner.AndroidJUnitRunner | tr -d '\r' | tee instrumentation.txt
if grep -Eq 'FAILURES!!!|INSTRUMENTATION_(FAILED|ABORTED)|Process crashed|shortMsg=|Error type [0-9]+' instrumentation.txt; then
  exit 1
fi
grep -Eq '^OK \([1-9][0-9]* tests?\)' instrumentation.txt
