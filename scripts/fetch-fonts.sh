#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
BASE=https://raw.githubusercontent.com/rastikerdar/vazirmatn/v33.003
DEST="$ROOT/app/src/main/assets/fonts"
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
for weight in Regular Medium Bold; do
  curl --fail --location --retry 3 "$BASE/fonts/ttf/Vazirmatn-$weight.ttf" -o "$TMP/vazirmatn_${weight,,}.ttf"
done
curl --fail --location --retry 3 "$BASE/OFL.txt" -o "$TMP/OFL.txt"
python3 - "$TMP" <<'PY'
import pathlib,sys
for p in pathlib.Path(sys.argv[1]).glob('*.ttf'):
    assert p.stat().st_size>10000 and p.read_bytes()[:4]==b'\x00\x01\x00\x00', p
PY
mkdir -p "$DEST"; cp "$TMP"/* "$DEST/"
