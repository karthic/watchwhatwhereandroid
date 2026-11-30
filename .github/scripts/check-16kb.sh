#!/usr/bin/env bash
# Google Play: apps targeting Android 15+ must support 16 KB memory pages. That only matters for
# native libraries (.so): each must be 16 KB aligned in the APK (zip) and its ELF LOAD segments
# must be aligned to at least 2**14. A Kotlin-only app has none, which this script reports.
# Usage: check-16kb.sh <apk> [<aab>]
set -euo pipefail

apk="$1"
aab="${2:-}"
bt=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)
fail=0

check_so_dir() {
  local dir="$1"
  while IFS= read -r so; do
    # Program headers: every LOAD segment's alignment must be >= 0x4000.
    while read -r align; do
      if (( align < 16384 )); then
        echo "::error::$so has a LOAD segment aligned to $align bytes (needs 16384)"
        fail=1
      fi
    done < <(readelf -lW "$so" | awk '$1=="LOAD"{print strtonum($NF)}')
  done < <(find "$dir" -name '*.so')
}

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

count=$(unzip -l "$apk" | grep -c '\.so$' || true)
if [[ "$count" -eq 0 ]]; then
  echo "APK: no native libraries, nothing to align."
else
  echo "APK: $count native libraries"
  "$bt/zipalign" -c -P 16 -v 4 "$apk" > "$tmp/zipalign.txt" || { cat "$tmp/zipalign.txt"; echo "::error::APK zip alignment is not 16 KB"; fail=1; }
  unzip -q "$apk" 'lib/*' -d "$tmp/apk"
  check_so_dir "$tmp/apk"
fi

if [[ -n "$aab" && -f "$aab" ]]; then
  acount=$(unzip -l "$aab" | grep -c '\.so$' || true)
  if [[ "$acount" -eq 0 ]]; then
    echo "AAB: no native libraries."
  else
    echo "AAB: $acount native libraries"
    unzip -q "$aab" 'base/lib/*' -d "$tmp/aab" || true
    check_so_dir "$tmp/aab"
  fi
fi

if [[ "$fail" -ne 0 ]]; then
  exit 1
fi
echo "16 KB page size: OK"
