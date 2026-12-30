#!/usr/bin/env bash
# Build the ARM64 PSP bundle for the default combined APK.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -n "$sdk" || { echo "Set ANDROID_HOME to the Android SDK"; exit 1; }
ndk="$sdk/ndk/28.2.13676358"
cmake="$sdk/cmake/3.22.1/bin/cmake"
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
test -x "$cmake"; test -x "$bin/aarch64-linux-android23-clang++"
out="$root/.openemu-psp"
source_dir="${PPSSPP_SOURCE:-$out/source}"
build_dir="${PPSSPP_BUILD:-$out/build}"
mkdir -p "$out"
if [ -f "$source_dir/.openemu-source-revision" ] && [ ! -e "$source_dir/.git" ]; then
  revision="$(cat "$source_dir/.openemu-source-revision")"
  [[ "$revision" =~ ^[0-9a-f]{40}$ ]]
  test -f "$source_dir/libretro/libretro.h"
else
  if [ ! -d "$source_dir/.git" ]; then
    git clone --depth 1 --branch v1.19.3 --recurse-submodules --shallow-submodules https://github.com/hrydgard/ppsspp.git "$source_dir"
  fi
  test "$(git -C "$source_dir" describe --tags --exact-match HEAD)" = v1.19.3
  revision="$(git -C "$source_dir" rev-parse HEAD)"
fi
python3 "$root/scripts/patch-ppsspp.py" "$source_dir"
if [ -z "${PPSSPP_BUILD:-}" ]; then
  "$cmake" -S "$source_dir" -B "$build_dir" -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-23 \
    -DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
    -DLIBRETRO=ON -DHEADLESS=OFF -DUNITTEST=OFF \
    -DUSE_DISCORD=OFF -DUSE_ARMIPS=OFF -DUSE_MINIUPNPC=OFF \
    -DUSE_SYSTEM_LIBPNG=OFF -DUSE_SYSTEM_FFMPEG=OFF
  "$cmake" --build "$build_dir" --target ppsspp_libretro -j2
fi
core="$(find "$build_dir" -name 'ppsspp_libretro_android.so' -print -quit)"
test -n "$core"
"$bin/llvm-readelf" -h "$core" | grep AArch64
rm -rf "$out/jniLibs" "$out/assets"
libs="$out/jniLibs/arm64-v8a"
assets="$out/assets/psp-system/PPSSPP"
mkdir -p "$libs" "$assets"
cp "$core" "$libs/libppsspp_libretro.so"
"$bin/aarch64-linux-android23-clang++" -std=c++17 -O2 -Wall -Wextra -Werror -fPIC -shared -static-libstdc++ \
  -I"$source_dir" "$root/experiments/psp/psp_bridge.cpp" "$root/experiments/psp/android_jni.cpp" \
  -ldl -lEGL -lGLESv3 -landroid -o "$libs/libopenemu_psp_bridge.so"
"$bin/aarch64-linux-android23-clang++" -std=c++17 -O2 -Wall -Wextra -Werror -fPIC -shared -static-libstdc++ \
  "$root/experiments/psp/android_vulkan_probe.cpp" -ldl -landroid -o "$libs/libopenemu_vulkan_probe.so"
if "$bin/llvm-readelf" -d "$core" | grep -q 'libc++_shared.so'; then
  cp "$ndk/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$libs/"
fi
cp -a "$source_dir/assets/." "$assets/"
find "$assets" -name .git -type f -delete
for license in COPYING LICENSE.TXT; do
  test ! -f "$source_dir/$license" || cp "$source_dir/$license" "$assets/"
done
printf '%s\n' "$revision" > "$assets/UPSTREAM_COMMIT.txt"
cp "$source_dir/LICENSE.TXT" "$out/assets/OPENEMU-GPL-COPYING.txt"
cp "$root/DISTRIBUTION.md" "$out/assets/OPENEMU-DISTRIBUTION-LICENSE.md"
echo "Prepared ARM64 internal PSP bundle in $out"
