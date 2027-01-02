#!/usr/bin/env bash
# Isolated Android ARM64 Libretro build. No BIOS or game assets.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
source "$root/experiments/ps2/play-upstream.env"
sdk="$(printenv ANDROID_SDK_ROOT || printenv ANDROID_HOME || true)"
test -n "$sdk" || { echo "Android SDK not configured" >&2; exit 1; }
ndk="$sdk/ndk/$PLAY_NDK_VERSION"
cmake_dir="$sdk/cmake/$PLAY_CMAKE_VERSION/bin"
llvm="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
for exe in "$cmake_dir/cmake" "$cmake_dir/ninja" "$llvm/llvm-readelf" "$llvm/llvm-strip"; do
  test -x "$exe" || { echo "Missing tool: $exe" >&2; exit 1; }
done
jobs="${PLAY_JOBS:-2}"
[[ "$jobs" =~ ^[1-9][0-9]?$ ]] || { echo "Invalid PLAY_JOBS" >&2; exit 1; }
base="$root/.openemu-play/$PLAY_REV-api$PLAY_ANDROID_API-ndk$PLAY_NDK_VERSION"
mkdir -p "$base"
# Work in a fresh source tree to avoid untracked files or stale build outputs.
work="$(mktemp -d "$base/work-XXXXXX")"
trap 'rm -rf "$work"' EXIT
rm -f "$base/result/verified.json"
src="$work/source"
build="$work/build"
git init "$src"
git -C "$src" remote add origin https://github.com/jpd002/Play-.git
git -C "$src" fetch --depth 1 origin "$PLAY_REV"
git -C "$src" checkout --detach FETCH_HEAD
test "$(git -C "$src" rev-parse HEAD)" = "$PLAY_REV"
git -C "$src" submodule sync --recursive
git -C "$src" submodule update --init --recursive --depth 1
git -C "$src" submodule status --recursive > "$work/submodules.txt"
test -s "$work/submodules.txt"
test -z "$(git -C "$src" status --porcelain --untracked-files=all)"
git -C "$src" submodule foreach --recursive 'test -z "$(git status --porcelain --untracked-files=all)"'
if grep -Eq '^[-+U]' "$work/submodules.txt"; then
  echo "Submodule revision mismatch" >&2; exit 1
fi
# Follow the pinned upstream Libretro build recipe, restricted to ARM64.
# Explicitly request 16 KiB ELF alignment; verify actual LOAD segments below.
"$cmake_dir/cmake" -S "$src" -B "$build" -G Ninja \
  -DBUILD_LIBRETRO_CORE=ON -DBUILD_PLAY=OFF -DBUILD_TESTS=OFF -DENABLE_AMAZON_S3=OFF \
  -DANDROID_ABI=arm64-v8a -DANDROID_NDK="$ndk" \
  -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
  -DANDROID_NATIVE_API_LEVEL="$PLAY_ANDROID_API" -DANDROID_STL=c++_static \
  -DANDROID_TOOLCHAIN=clang -DCMAKE_MAKE_PROGRAM="$cmake_dir/ninja" \
  -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,max-page-size=16384"
"$cmake_dir/cmake" --build "$build" --target play_libretro --parallel "$jobs"
core="$build/Source/ui_libretro/play_libretro_android.so"
test -s "$core"
mkdir -p "$work/result"
"$llvm/llvm-strip" --strip-unneeded -o "$work/result/libplay_libretro.so" "$core"
python3 "$root/scripts/verify-ps2-core.py" --readelf "$llvm/llvm-readelf" \
  --core "$work/result/libplay_libretro.so" --report "$work/result/elf.json"
cp "$src/License.txt" "$work/result/License.txt"
cp "$work/submodules.txt" "$work/result/submodules.txt"
printf '%s\n' "$PLAY_REV" > "$work/result/UPSTREAM_COMMIT.txt"
python3 "$root/scripts/package-play-source.py" --source "$src" --output "$work/result" --revision "$PLAY_REV" --normalize-zlib
python3 - "$work/result" "$PLAY_REV" "$PLAY_NDK_VERSION" "$PLAY_CMAKE_VERSION" "$PLAY_ANDROID_API" <<'PY'
import hashlib
import json
from pathlib import Path
import sys
out = Path(sys.argv[1])
report = json.loads((out / "elf.json").read_text())
report.update(core="Play!", upstream=sys.argv[2], ndk=sys.argv[3],
              cmake=sys.argv[4], android_api=int(sys.argv[5]),
              bios="HLE (upstream contract; runtime unverified)",
              submodule_manifest_sha256=hashlib.sha256((out / "submodules.txt").read_bytes()).hexdigest(),
              license_sha256=hashlib.sha256((out / "License.txt").read_bytes()).hexdigest(),
              notices_sha256=hashlib.file_digest((out / "THIRD-PARTY-NOTICES.zip").open("rb"), "sha256").hexdigest(),
              source_archive_sha256=hashlib.file_digest((out / "Play-corresponding-source.tar.gz").open("rb"), "sha256").hexdigest())
(out / "verified.json").write_text(json.dumps(report, indent=2) + "\n")
PY
# Package an opt-in debug-only Android diagnostic bundle.
mkdir -p "$work/result/jniLibs/arm64-v8a" "$work/result/assets/ps2/play"
cp "$work/result/libplay_libretro.so" "$work/result/jniLibs/arm64-v8a/"
cp "$work/result/License.txt" "$work/result/submodules.txt" "$work/result/UPSTREAM_COMMIT.txt" "$work/result/THIRD-PARTY-NOTICES.zip" "$work/result/assets/ps2/play/"
# Synthetic dual-core ABI contract tests, using the exact Play! header.
bash "$root/scripts/test-ps2-loader.sh" "$src/Source/ui_libretro/ext"
rm -rf "$base/result"
mv "$work/result" "$base/result"
echo "Play! static build and synthetic loader checks completed: $base/result"
