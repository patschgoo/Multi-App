#!/usr/bin/env bash
# Fails the build if a native library in the APK still has debug info (picked size 1B): in Dec 2026 the 7-Zip
# library shipped unstripped (16.6 MB instead of 2.7 MB) because the build had no NDK to strip with.
set -u
apk="$1"; d=$(mktemp -d)
unzip -q -o "$apk" 'lib/*' -d "$d" 2>/dev/null || { echo "No native libraries in $apk"; exit 0; }
re="${NDK_DIR:-}/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"; [ -x "$re" ] || re=readelf
bad=0
for so in $(find "$d/lib" -name '*.so' | sort); do
  name="${so#$d/}"; size=$(stat -c %s "$so")
  if "$re" -SW "$so" 2>/dev/null | grep -q '\.debug_info'; then
    bad=$((bad+1)); echo "::error::$name still has debug info ($((size/1024)) KB). Is the NDK set (ndkVersion)?"
  else
    echo "OK stripped: $name ($((size/1024)) KB)"
  fi
done
exit $bad
