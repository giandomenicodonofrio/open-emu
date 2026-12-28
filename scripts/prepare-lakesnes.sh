#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
dest="$root/app/src/main/cpp/vendor/lakesnes"
revision=9db90b86e46a377609305e298dd92d71cd1d4c8a
if [ ! -f "$dest/.openemu-revision" ] || [ "$(cat "$dest/.openemu-revision")" != "$revision" ]; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  curl -fsSL --retry 3 "https://codeload.github.com/angelo-wf/LakeSnes/tar.gz/$revision" -o "$tmp/source.tar.gz"
  mkdir -p "$tmp/source"
  tar -xzf "$tmp/source.tar.gz" --strip-components=1 -C "$tmp/source"
  printf '%s' "$revision" > "$tmp/source/.openemu-revision"
  rm -rf "$dest"
  mv "$tmp/source" "$dest"
fi
test -f "$dest/snes/snes.c"
