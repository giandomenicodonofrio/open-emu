#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
dest="$root/app/src/main/cpp/vendor/sameboy"
revision=ea667ad79aa28409f034b1fd6da7304e1844750d
if ! command -v rgbasm >/dev/null || ! command -v rgblink >/dev/null || ! command -v rgbgfx >/dev/null; then
  echo "Install RGBDS 1.0.x and put rgbasm, rgblink and rgbgfx on PATH." >&2
  exit 1
fi
if [ ! -f "$dest/.openemu-revision" ] || [ "$(cat "$dest/.openemu-revision")" != "$revision" ]; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  curl -fsSL --retry 3 "https://codeload.github.com/LIJI32/SameBoy/tar.gz/$revision" -o "$tmp/source.tar.gz"
  mkdir -p "$tmp/source"
  tar -xzf "$tmp/source.tar.gz" --strip-components=1 -C "$tmp/source"
  make -C "$tmp/source" build/bin/BootROMs/cgb_boot.bin
  python3 - "$tmp/source" <<'PY'
import pathlib, sys
root=pathlib.Path(sys.argv[1])
data=(root/'build/bin/BootROMs/cgb_boot.bin').read_bytes()
assert 0 < len(data) <= 0x900, len(data)
(root/'openemu_boot.h').write_text('static const unsigned char openemu_cgb_boot[] = {'+','.join(map(str,data))+'};\n')
PY
  printf '%s' "$revision" > "$tmp/source/.openemu-revision"
  rm -rf "$dest"
  mv "$tmp/source" "$dest"
fi
test -s "$dest/openemu_boot.h"
