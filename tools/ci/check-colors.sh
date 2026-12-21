#!/usr/bin/env bash
# Picked look 9B: screens use the app's status colours (com.multiapp.ui.Status: GUT, ACHTUNG, FEHLER), which are
# readable in Hell and Dunkel, instead of fixed greens and reds. This check fails the build when a screen gets a new
# fixed status green or red. Colours that are not a status (an area's own colour, a list colour, the compass needle,
# map markers …) and were there before are listed in tools/ci/colors-baseline.txt.
#
#   bash tools/ci/check-colors.sh            check
#   bash tools/ci/check-colors.sh --update   write the baseline again (after removing fixed colours, or for a real non-status colour)
set -euo pipefail
cd "$(dirname "$0")/../.."
dir=app/src/main/java/com/multiapp/screens
base=tools/ci/colors-baseline.txt
# Material greens and reds that are used for "ok" and "error"
hex='0xFF(2E7D32|388E3C|43A047|4CAF50|1B5E20|66BB6A|8FD6A6|7BD88F|1E7A3C|E5484D|D32F2F|C62828|E53935|F44336|B00020|EF5350)'

count() {
  { grep -rnoiE "$hex" --include='*.kt' "$dir" || true; } | awk -F: '{ f=$1; sub("^'"$dir"'/", "", f); print f, "0xFF" toupper(substr($3, 5)) }' | sort | uniq -c | awk '{ print $2, $3, $1 }'
}

if [ "${1:-}" = "--update" ]; then
  { echo "# file colour count — fixed greens/reds in screens that are not a status colour (written by check-colors.sh --update)"; count; } > "$base"
  echo "Baseline written: $base"; exit 0
fi

fail=0
while read -r f c n; do
  allowed=$(awk -v f="$f" -v c="$c" '$1 == f && $2 == c { print $3 }' "$base" 2>/dev/null)
  allowed=${allowed:-0}
  if [ "$n" -gt "$allowed" ]; then
    echo "::error file=$dir/$f::$c appears $n× (allowed $allowed). Use com.multiapp.ui.Status.GUT / ACHTUNG / FEHLER .fg() or .bg() instead of a fixed green or red."
    fail=1
  fi
done < <(count)
if [ "$fail" = 1 ]; then
  echo "New fixed status colours in screens. If it really is no status colour, run: bash tools/ci/check-colors.sh --update"
  exit 1
fi
echo "OK: no new fixed status greens or reds in screens"
