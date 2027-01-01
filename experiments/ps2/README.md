# PS2 integration — phase 0: isolated core build

Status: isolated build recipe, ABI loader, init/deinit diagnostic and opt-in
private debug packaging implemented. Real ARM64 build and device validation
pending. Default seven-console distribution unchanged.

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

The default probe only dlopens the core and checks ABI and content contract.
Pass --init to additionally register diagnostic callbacks and invoke
retro_init/retro_deinit; this does not initialize guest JIT, render, boot
firmware or open a game. No external app is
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
be closed and reopened without retaining stale pointers. The default C probe and experimental JNI init diagnostic share the loader.

    bash scripts/test-ps2-loader.sh /path/to/pinned/ARMSX2/3rdparty/libretro

The host test builds synthetic shared objects with deliberate ABI failures;
these are not ARMSX2 binaries or gameplay tests. The Android recipe also builds libopenemu_ps2_probe_jni.so and stages both
native libraries with a hash-checked static acceptance record. No actual JNI
execution, process isolation, GPU negotiation or guest execution is validated.

## Phase 1 — private initialization diagnostic

After preparing the seven standard cores and running the PS2 build recipe,
use the project's normal Gradle invocation with -PexperimentalPs2=true and
assembleDebug. This is a private developer APK with application ID
io.openemu.mobile.ps2dev, launcher label Open Emu PS2 Dev and version suffix
-ps2-dev; it installs alongside
the ordinary app and has separate data. Do not distribute before license audit.
The debug source set alone packages the two verified native libraries. Normal
builds and release variants do not include them. Open Settings > Diagnostics >
PS2 diagnostics and run the test. The non-exported activity uses a separate
:ps2 process (same app UID, not a security sandbox) and a single worker thread.
The native diagnostic uses private system/save directories, logging, legacy
option defaults and neutral input/audio/video callbacks. It explicitly refuses
unsupported GPU/VFS/rumble interfaces; retro_load_game and retro_run are never
called. A returned report means only that init/deinit returned, not that hardware
checks, BIOS or gameplay succeeded. Native failures may terminate :ps2; inspect
adb logcat -s OpenEmuPS2 for core logs. The next gate is a real ARM64 build and
on-device execution before expanding to BIOS/resources and rendering.

For the CLI initialization diagnostic on the device, create absolute system and
save directories under /data/local/tmp/openemu-ps2 and invoke:

    adb shell /data/local/tmp/openemu-ps2/ps2-probe --init /data/local/tmp/openemu-ps2/libarmsx2_libretro.so /data/local/tmp/openemu-ps2/system /data/local/tmp/openemu-ps2/save


## Phase 2 — BIOS and runtime resources

The private debug diagnostic imports user-owned retail console ROM0 through
Android's document picker. A 4–8 MiB bound, ROMDIR/ROMVER structure, retail
region/type and date checks screen the dump; SHA-256 deduplicates and verifies
the inventory. These checks do not certify authenticity or boot compatibility.
Development/arcade and PS1 firmware, optional ROM1/ROM2/NVM files and archives
are not supported in this phase. Select automatic (first valid digest in
lexical order) or a specific image; only active.bin is staged in system/pcsx2/bios
before the probe. Removal clears the staged copy and returns a deleted manual
selection to automatic. No BIOS is bundled or uploaded. Up to 32 images are stored.

The build packs tracked upstream bin/resources into a deterministic ZIP,
checks its SHA-256 at Gradle configuration, and installs it into
system/pcsx2/resources through a bounded staging directory. BIOS and saves
are separate. The entire directory is replaced rather than overlaying stale
resources. This remains a private debug package pending license audit.
Install a host JDK 17 for the firmware fixture in addition to the prior tools.

    bash scripts/test-ps2-firmware.sh

The fixture synthesizes ROMDIR records without copyrighted firmware. It tests
metadata, invalid dumps, deduplication, selection, resource extraction and path
traversal rejection. The init diagnostic still does not boot firmware or games.
