#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_HOME:?}"
: "${ANDROID_NDK_HOME:?}"
zipalign="$ANDROID_HOME/build-tools/35.0.0/zipalign"
objdump="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-objdump"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
for apk in "$@"; do
  "$zipalign" -c -P 16 4 "$apk"
  rm -rf "$tmp/lib"; unzip -q "$apk" 'lib/*/*.so' -d "$tmp"
  while IFS= read -r -d '' so; do
    case "$so" in */arm64-v8a/*|*/x86_64/*) ;; *) continue ;; esac
    "$objdump" -p "$so" | awk '/LOAD / {seen++; split($NF,a,"\\*\\*"); if (a[2]+0 < 14) bad=1} END {exit (bad || !seen)}' || { echo "16K ELF alignment failed: $so"; exit 1; }
  done < <(find "$tmp/lib" -name '*.so' -print0)
done
