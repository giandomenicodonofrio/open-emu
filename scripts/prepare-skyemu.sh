#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
dest="$root/app/src/main/cpp/vendor/skyemu"
revision=v5
if [ ! -f "$dest/.openemu-revision" ] || [ "$(cat "$dest/.openemu-revision")" != "$revision" ]; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  curl -fsSL --retry 3 "https://codeload.github.com/skylersaleh/SkyEmu/tar.gz/refs/tags/$revision" -o "$tmp/source.tar.gz"
  mkdir -p "$tmp/source"
  tar -xzf "$tmp/source.tar.gz" --strip-components=1 -C "$tmp/source"
  printf '%s' "$revision" > "$tmp/source/.openemu-revision"
  rm -rf "$dest"
  mv "$tmp/source" "$dest"
fi
test -f "$dest/src/libretro.c"
python3 "$root/scripts/patch-skyemu.py" "$dest"
python3 "$root/scripts/patch-skyemu.py" "$dest"

# Only native sources are compiled. Remove unrelated Gradle wrapper binaries
# shipped with the standalone SkyEmu/SDL Android examples. Never execute them.
# Keep Gradle's wrapper validation enabled for our own project.
find "$dest" -type f -name 'gradle-wrapper.jar' -print -delete
