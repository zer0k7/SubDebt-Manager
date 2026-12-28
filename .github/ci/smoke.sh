#!/usr/bin/env bash
set -euo pipefail
apk="dist/SubDebt-preview-${GITHUB_RUN_NUMBER}.apk"
test -s "$apk"
(cd dist && sha256sum -c SHA256SUMS.txt)
adb install "$apk"
pkg=com.subdebt.app.preview
component=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$pkg" | tr -d '\r' | tail -1)
[[ "$component" == "$pkg/"* ]]
adb shell am start -W -n "$component" | tr -d '\r' | tee launch.txt
grep -q '^Status: ok' launch.txt
sleep 5
adb shell pidof "$pkg" | grep -E '[0-9]+'
