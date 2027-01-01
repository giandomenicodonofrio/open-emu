#!/usr/bin/env bash
# Host-only synthetic fixture, no real emulation and no Android SDK needed.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
source "$root/experiments/ps2/upstream.env"
header="${1:-$root/.openemu-ps2/$ARMSX2_REV-api$PS2_ANDROID_API-ndk$PS2_NDK_VERSION/source/3rdparty/libretro}"
test -f "$header/libretro.h" || { echo "Pass the pinned ARMSX2 3rdparty/libretro directory" >&2; exit 1; }
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cc="${CC:-cc}"
flags=(-std=c11 -O2 -Wall -Wextra -Werror -I"$header")
fixture() {
  local name="$1"; shift
  "$cc" "${flags[@]}" -shared -fPIC "$@" "$root/tests/ps2_loader_fixture.c" -o "$work/$name.so"
}
fixture good
fixture play '-DFIXTURE_NAME="Play!"' -DFIXTURE_BLOCK_EXTRACT=false
fixture badplay '-DFIXTURE_NAME="Play!"'
fixture lifecycle -DFIXTURE_LIFECYCLE
fixture missing -DFIXTURE_MISSING_RUN
fixture api -DFIXTURE_API=99
fixture name '-DFIXTURE_NAME="Wrong"'
fixture fullpath -DFIXTURE_FULLPATH=false
fixture extension '-DFIXTURE_EXT="iso|chd2"'
"$cc" "${flags[@]}" "$root/experiments/ps2/core_loader.c" "$root/tests/ps2_loader_smoke.c" -ldl -o "$work/smoke"
"$work/smoke" "$work/good.so" "$work/missing.so" "$work/api.so" "$work/name.so" "$work/fullpath.so" "$work/extension.so" "$work/play.so" "$work/badplay.so"
"$cc" "${flags[@]}" "$root/experiments/ps2/core_loader.c" "$root/experiments/ps2/init_probe.c" "$root/experiments/ps2/probe.c" -ldl -pthread -o "$work/probe"
"$work/probe" "$work/good.so"
if "$work/probe" "$work/missing.so"; then echo "Missing export incorrectly accepted" >&2; exit 1; fi
mkdir -p "$work/system" "$work/save"
"$cc" "${flags[@]}" "$root/experiments/ps2/core_loader.c" "$root/experiments/ps2/init_probe.c" "$root/tests/ps2_init_smoke.c" -ldl -pthread -o "$work/init-smoke"
"$work/init-smoke" "$work/lifecycle.so" "$work/system" "$work/save"
"$work/probe" --init "$work/lifecycle.so" "$work/system" "$work/save"
touch "$work/disc.iso"
if "$work/probe" --boot "$work/lifecycle.so" "$work/system" "$work/save" "$work/disc.iso"; then echo "Host boot unexpectedly accepted" >&2; exit 1; fi
mkdir -p "$work/states"
"$cc" "${flags[@]}" "$root/experiments/ps2/state_store.c" "$root/tests/ps2_state_smoke.c" -lz -o "$work/state-smoke"
"$work/state-smoke" "$work/states"
python3 "$root/tests/test_ps2_core_verifier.py"
