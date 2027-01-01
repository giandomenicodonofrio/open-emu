#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
pkg="$root/app/src/main/java/io/openemu/mobile"
javac -d "$work" "$pkg/Ps2Bios.java" "$pkg/Ps2BiosStore.java" "$pkg/AuthorizedRomDownload.java" "$pkg/Ps2DiscStore.java" "$root/tests/Ps2DiscSmoke.java"
java -Djava.io.tmpdir="$work" -cp "$work" io.openemu.mobile.Ps2DiscSmoke
