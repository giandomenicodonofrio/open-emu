# PS2 integration — phase 0: isolated core build

Status: build recipe, verification tooling and experimental ABI/JNI loader implemented; real ARMSX2 binary
and on-device loading not yet validated. No PS2 entry in the app, no new JNI
library in the APK, no change to default seven-console distribution.

## Build locally (Linux x86_64)

Install git, Python 3.11+, ninja, build-essential, ca-certificates, flex, bison,
nasm and pkg-config; set ANDROID_HOME to the SDK. Install the two side-by-side
tools without replacing Open Emu's existing PSP/retro toolchain:

    sdkmanager "ndk;29.0.14206865" "cmake;3.31.6"
    bash scripts/prepare-ps2-poc.sh

The upstream revision is fixed in upstream.env. The recipe follows the upstream
Android Libretro CI configuration (API 28, ARM64, static PIC dependencies,
CMake target pcsx2-libretro). It invokes the upstream source dependency builder;
dependencies use upstream tags and their resolved commit IDs are recorded.
PS2_JOBS controls only the core build; upstream dependency build parallelism
uses the host CPU count. A clean workspace is recommended for final validation.

Output lives under .openemu-ps2/<revision>-api28-ndk29.0.14206865/result.
verified.json is only a static ELF acceptance record; it checks architecture,
16KiB page compatibility, required Libretro exports, and shared dependency
allowlist. source-revisions.json records dependency commits. No binary upload
or distribution is configured. To run the verifier tests:

    python3 tests/test_ps2_core_verifier.py

## Runtime smoke test (user-owned ARM64 Android 9+ device)

After the build succeeds, from the result directory:

    adb shell mkdir -p /data/local/tmp/openemu-ps2
    adb push libarmsx2_libretro.so ps2-probe /data/local/tmp/openemu-ps2/
    adb shell chmod 700 /data/local/tmp/openemu-ps2/ps2-probe
    adb shell /data/local/tmp/openemu-ps2/ps2-probe /data/local/tmp/openemu-ps2/libarmsx2_libretro.so

This probe only dlopens the core, resolves all 22 mandatory frontend exports,
and checks Libretro API/identity and ISO/CHD full-path contract. It does not
initialize JIT, render, boot firmware, or open a game. No external app is
required for the final product; adb is a development-only smoke test.

## Integration constraints

- Root core revision: https://github.com/ARMSX2/ARMSX2/tree/241f9aa1709b9422ee2a4a388d1a73311dd66cbc
- Separate isolated PS2 process; gate by API 28 and ARM64 before native loading.
- Upstream needs a real full path for content; ISO/CHD imports and disk staging
  must be designed for multi-gigabyte images.
- Upstream system root is <system>/pcsx2; BIOS under bios/, runtime resources
  under resources/, with memory cards and settings managed by the core.
- No BIOS or game images supplied. Import the user's lawfully obtained BIOS.
- GPU context negotiation, dynamic geometry/timing, DualShock 2 with two
  independent sticks and extra buttons require a dedicated bridge. Do not
  reuse the PSP bridge blindly. Video and controls stay separate, and enlarging
  video must not shrink or move the controls.
- ARMSX2 is GPLv3. Existing Open Emu code is GPL-2.0-or-later; before shipping a
  combined binary, select compatible terms and audit every linked component,
  resource and dependency (including PPSSPP). Publish exact corresponding
  source, patches, build instructions and applicable notices. Captured
  revisions alone do not fulfill source distribution obligations.
- No automatic workflow on develop. A manual local build is the first gate.

## Phase 1 — experimental ABI/JNI foundation

The shared C loader rejects missing symbols, incompatible API versions, wrong
identity and incompatible content contracts before publishing a handle. It can
be closed and reopened without retaining stale pointers. The C probe and the
experimental JNI adapter use the same loader; neither calls retro_init.

    bash scripts/test-ps2-loader.sh /path/to/pinned/ARMSX2/3rdparty/libretro

The host test builds synthetic shared objects with deliberate ABI failures;
these are not ARMSX2 binaries or gameplay tests. The Android recipe also builds
libopenemu_ps2_probe_jni.so, but does not package it or the Java class in the APK.
No JNI execution, process isolation, GPU negotiation or guest execution has been
validated. The next gate remains the real ARM64 build and device dlopen, then
an opt-in private :ps2 process with a complete environment callback contract.
