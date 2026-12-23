#!/usr/bin/env bash
# build.sh <name> <options for variant.py>: one Docs+ release APK
set -euo pipefail
n=$1; shift; d="$RUNNER_TEMP/v"
git clone -q https://github.com/patschgoo/docs-.git "$d"; git -C "$d" checkout -q 18ea824
mkdir -p apks logs; python3 t/variant.py "$d" "$@"
(cd "$d" && chmod +x gradlew && ./gradlew assembleRelease) > logs/$n.txt 2>&1 || { grep -E '^e: |ERROR|wrong|not|> ' logs/$n.txt | head -40; exit 1; }
cp "$d/app/build/outputs/apk/release/app-release.apk" apks/$n.apk; ls -l apks/$n.apk
