#!/usr/bin/env bash
# Checks every native library in the APK for 16 KB pages (picked 9B): each LOAD segment must be aligned to
# 2**14 or more, else phones with 16 KB memory pages (newer Android 15/16 devices) can't load it.
# Warns and lists failing libraries; does not fail the build.
set -u
apk="$1"; d=$(mktemp -d)
unzip -q -o "$apk" 'lib/*' -d "$d" 2>/dev/null || { echo "No native libraries in $apk"; exit 0; }
bad=0; total=0
for so in $(find "$d/lib" -name '*.so' | sort); do
  total=$((total+1))
  name="${so#$d/}"
  min=$(readelf -lW "$so" 2>/dev/null | awk '$1=="LOAD"{print $NF}' | sort -u | while read -r a; do printf '%d\n' "$a"; done | sort -n | head -1)
  if [ -z "$min" ] || [ "$min" -lt 16384 ]; then
    bad=$((bad+1)); echo "::warning::16 KB: $name is aligned to ${min:-?} bytes (needs 16384)"
  else
    echo "OK 16 KB: $name"
  fi
done
echo "16 KB check: $((total-bad)) of $total native libraries OK"
{ echo "### 16 KB pages"; echo "$((total-bad)) of $total native libraries are 16 KB aligned."; } >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
exit 0
