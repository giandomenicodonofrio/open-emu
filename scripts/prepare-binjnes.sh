#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
dest="$root/app/src/main/cpp/vendor/binjnes"
revision=e2f5871a28ff189daa82b70be9324a42e2aaf9fd
if [ ! -f "$dest/.openemu-revision" ] || [ "$(cat "$dest/.openemu-revision")" != "$revision" ]; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  curl -fsSL --retry 3 "https://codeload.github.com/binji/binjnes/tar.gz/$revision" -o "$tmp/source.tar.gz"
  mkdir -p "$tmp/source"
  tar -xzf "$tmp/source.tar.gz" --strip-components=1 -C "$tmp/source"
  printf '%s' "$revision" > "$tmp/source/.openemu-revision"
  rm -rf "$dest"
  mv "$tmp/source" "$dest"
fi
test -f "$dest/src/emulator.c"
