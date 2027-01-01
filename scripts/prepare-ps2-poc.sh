#!/usr/bin/env bash
# Explicit developer-only Android ARM64 core build. No APK, no BIOS, no ROMs.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
source "$root/experiments/ps2/upstream.env"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -n "$sdk" || { echo "Set ANDROID_HOME to an installed Linux Android SDK" >&2; exit 1; }
ndk="$sdk/ndk/$PS2_NDK_VERSION"
cmake_dir="$sdk/cmake/$PS2_CMAKE_VERSION/bin"
llvm="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
for exe in "$cmake_dir/cmake" "$llvm/llvm-readelf" "$llvm/aarch64-linux-android${PS2_ANDROID_API}-clang"; do
  test -x "$exe" || { echo "Missing tool: $exe" >&2; exit 1; }
done
export PATH="$cmake_dir:$PATH"
command -v ninja >/dev/null
command -v git >/dev/null
command -v python3 >/dev/null
jobs="${PS2_JOBS:-2}"
[[ "$jobs" =~ ^[1-9][0-9]*$ ]] || { echo "PS2_JOBS must be positive" >&2; exit 1; }
# Use a revision/toolchain-specific workspace. No changes to the existing PSP bundle.
out="$root/.openemu-ps2/$ARMSX2_REV-api$PS2_ANDROID_API-ndk$PS2_NDK_VERSION"
src="$out/source"
prefix="$out/deps"
build="$out/build"
result="$out/result"
mkdir -p "$out" "$prefix" "$result"
# Invalidate packaging on every attempted build, including failed source/tests.
rm -f "$result/verified.json"
if [ ! -d "$src/.git" ]; then
  git init "$src"
  git -C "$src" remote add origin https://github.com/ARMSX2/ARMSX2.git
  git -C "$src" fetch --depth 1 origin "$ARMSX2_REV"
  git -C "$src" checkout --detach FETCH_HEAD
fi
test "$(git -C "$src" rev-parse HEAD)" = "$ARMSX2_REV"
test -z "$(git -C "$src" status --porcelain --untracked-files=no)" || { echo "Tracked ARMSX2 sources modified" >&2; exit 1; }
git -C "$src" submodule update --init --recursive
bash "$root/scripts/test-ps2-loader.sh" "$src/3rdparty/libretro"
bash "$root/scripts/test-ps2-firmware.sh"
bash "$root/scripts/test-ps2-disc.sh"
# Upstream's pinned recipe builds its dependency sources with static PIC.
# The recipe uses getconf for parallelism; CMake core compilation is bounded below.
# Re-run the recipe so a partially prepared prefix is never accepted as complete.
(cd "$out" && ANDROID_NDK="$ndk" ANDROID_ABI=arm64-v8a ANDROID_API="$PS2_ANDROID_API" \
  bash "$src/.github/workflows/scripts/android/build-dependencies.sh" "$prefix")
cmake -S "$src" -B "$build" -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM="android-$PS2_ANDROID_API" \
  -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_PREFIX_PATH="$prefix" -DCMAKE_FIND_ROOT_PATH="$prefix" \
  -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DCMAKE_DISABLE_PRECOMPILE_HEADERS=ON \
  -DENABLE_LIBRETRO=ON -DENABLE_QT_UI=OFF -DENABLE_SDL_FRONTEND=OFF \
  -DENABLE_GSRUNNER=OFF -DENABLE_TESTS=OFF -DENABLE_RECOMPILER_TEST_HOOKS=OFF \
  -DENABLE_SETCAP=OFF -DUSE_BACKTRACE=OFF -DX11_API=OFF -DWAYLAND_API=OFF \
  -DUSE_OPENGL=ON -DUSE_GLES=ON -DUSE_VULKAN=ON \
  -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,defs"
cmake --build "$build" --target pcsx2-libretro --parallel "$jobs"
core="$build/bin/armsx2_libretro.so"
test -f "$core"
cp "$core" "$result/libarmsx2_libretro.so"
"$llvm/aarch64-linux-android${PS2_ANDROID_API}-clang" -std=c11 -O2 -Wall -Wextra -Werror \
  -I"$src/3rdparty/libretro" "$root/experiments/ps2/core_loader.c" "$root/experiments/ps2/init_probe.c" "$root/experiments/ps2/gles_boot.c" "$root/experiments/ps2/state_store.c" "$root/experiments/ps2/probe.c" -ldl -llog -lEGL -lGLESv3 -landroid -laaudio -lz -pthread -o "$result/ps2-probe"
"$llvm/aarch64-linux-android${PS2_ANDROID_API}-clang" -std=c11 -O2 -Wall -Wextra -Werror -shared -fPIC \
  -I"$src/3rdparty/libretro" "$root/experiments/ps2/core_loader.c" "$root/experiments/ps2/init_probe.c" "$root/experiments/ps2/gles_boot.c" "$root/experiments/ps2/state_store.c" "$root/experiments/ps2/android_probe_jni.c" \
  -ldl -llog -lEGL -lGLESv3 -landroid -laaudio -lz -pthread -Wl,-z,defs -o "$result/libopenemu_ps2_probe_jni.so"
cp "$src/COPYING.GPLv3" "$result/"
cp "$src/bin/docs/ThirdPartyLicenses.html" "$result/"
# Record resolved source revisions; upstream dependency tags are not a full immutable lock.
python3 - "$out" "$ARMSX2_REV" "$PS2_NDK_VERSION" "$PS2_CMAKE_VERSION" "$PS2_ANDROID_API" <<'PY'
import json, pathlib, subprocess, sys
out = pathlib.Path(sys.argv[1])
repos = [out / "source"]
repos += sorted({p.parent for p in (out / "deps-build").rglob(".git")})
data = {"upstream": sys.argv[2], "ndk": sys.argv[3], "cmake": sys.argv[4], "android_api": int(sys.argv[5]), "sources": {}}
for repo in repos:
    data["sources"][str(repo.relative_to(out))] = subprocess.check_output(["git", "-C", str(repo), "rev-parse", "HEAD"], text=True).strip()
(out / "result" / "source-revisions.json").write_text(json.dumps(data, indent=2) + "\n")
PY
python3 "$root/scripts/verify-ps2-core.py" --readelf "$llvm/llvm-readelf" \
  --core "$result/libarmsx2_libretro.so" --report "$result/core-static.json"
# Stage only tracked upstream resources, no firmware or games.
python3 "$root/scripts/pack-ps2-resources.py" "$src" "$result/assets/ps2/armsx2-resources.zip"
# Stage only the exact statically checked core and matching JNI diagnostic.
python3 - "$result" "$ARMSX2_REV" "$root" <<'PY'
import hashlib, json, pathlib, shutil, sys
root = pathlib.Path(sys.argv[1])
report = json.loads((root / "core-static.json").read_text())
dest = root / "jniLibs" / "arm64-v8a"
if dest.exists():
    shutil.rmtree(dest)
dest.mkdir(parents=True)
for name in ("libarmsx2_libretro.so", "libopenemu_ps2_probe_jni.so"):
    shutil.copyfile(root / name, dest / name)
def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()
if digest(dest / "libarmsx2_libretro.so") != report["sha256"]:
    raise SystemExit("Staged PS2 core hash mismatch")
report["jni_sha256"] = digest(dest / "libopenemu_ps2_probe_jni.so")
report["resources_sha256"] = digest(root / "assets" / "ps2" / "armsx2-resources.zip")
report["upstream"] = sys.argv[2]
# Invalidate staged JNI when the frontend source changes, even with same upstream pin.
source = pathlib.Path(sys.argv[3])
bridge = hashlib.sha256()
for path in sorted((source / "experiments" / "ps2").glob("*")):
    if path.suffix not in {".c", ".h"}:
        continue
    bridge.update(path.name.encode("utf-8") + b"\0" + path.read_bytes())
report["bridge_sha256"] = bridge.hexdigest()
tmp = root / "verified.json.tmp"
tmp.write_text(json.dumps(report, indent=2) + "\n")
tmp.replace(root / "verified.json")
PY
echo "Static ABI checks passed: $result"
echo "Next: run ps2-probe on an API 28+ ARM64 device; optional private debug APK via -PexperimentalPs2=true. Boot probe available via --boot; experimental player via local opt-in APK."
