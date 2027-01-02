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

## Real boot gate (develop)

The manual Android APK workflow now accepts ps2_core_only=true. Dispatch it
on develop, not main (e.g. gh workflow run android.yml --ref develop -f
ps2_core_only=true). It runs only the ARMSX2 native build and host gates,
not the ordinary seven-core APK job. No automatic develop triggers and no
PS2 binaries uploaded before distribution audit. The workflow report is
not evidence of device boot.

For a locally built core, stage the user's own valid firmware as
<system>/pcsx2/bios/active.bin and extract the staged resources ZIP into
<system>/pcsx2/resources. On an ARM64 Android 9+ device run the CLI with
absolute paths to the .so, system, save and a lawfully obtained ISO/CHD:

    adb shell /data/local/tmp/openemu-ps2/ps2-probe --boot /data/local/tmp/openemu-ps2/libarmsx2_libretro.so /data/local/tmp/openemu-ps2/system /data/local/tmp/openemu-ps2/save /data/local/tmp/openemu-ps2/game.iso

The new boot mode creates an EGL pbuffer and a dedicated 2048×2048 framebuffer with GLES 3.1+, selects OpenGL at
1x, negotiates shared hardware context, invokes load_game, context_reset,
up to 600 retro_run calls, unload_game, context_destroy and deinit. It
requires actual hardware frame callbacks and successful pixel readback,
not Null GS placeholder frames. The report counts frame callbacks and audio
frames, but CLI audio is discarded and controls neutral; use the opt-in Android player for interactive testing.
Native calls may block or crash on an unsupported driver: run in a dedicated
process and use a bounded external test timeout. No tested device result yet.

## First interactive PS2 player (opt-in developer APK)

Home > PlayStation 2 opens firmware management, private ISO/CHD import and a
local game chooser. Import streams to disk with SHA-256 deduplication, a 9 GiB
limit, free-space reserve and header screening. No archives or unified library
insertion yet. The non-exported landscape player runs in :ps2, sharing the
single native worker with the diagnostic. Start requires a staged valid BIOS,
resources and a real surface. It supplies a GLES framebuffer and fits the core's
hardware frame within the independent SurfaceView, without resizing controls.
Initial virtual DS2 buttons, two sticks and AAudio 48 kHz stereo output are
implemented. Audio is nonblocking and may drop samples. Stop/background unloads
the VM; no automatic resume or Vulkan frontend yet.

No Android or ARM64 run has verified this path. Do not call it a stable emulator
or publish a standard eight-core APK until the release gates pass. Local test:

    bash scripts/test-ps2-disc.sh

The developer APK remains opt-in (-PexperimentalPs2=true), not the ordinary
main APK. It uses a separate application ID to protect existing app data.

The staged JNI marker also includes a digest of the C/header bridge sources;
Gradle rejects a stale bundle after a bridge code change.

## Persistence and controller pass

Memory cards use the upstream shared system/pcsx2/memcards folder, not the
Libretro save RAM API. ARMSX2 creates and formats its own cards. The manager
supports default file slots Mcd001.ps2 and Mcd002.ps2, raw 8 MiB NAND + spare/ECC
(8,650,752 bytes), with explicit export and import after native unload. Size
validation is not a full filesystem or ECC check. Existing supported cards
are copied to uniquely named local backups before replacement. Cards of other
sizes or folder-card configurations are not managed by this UI. Backups are
local; export separately to protect against uninstall. An interrupted SAF
export may leave an incomplete document. No card is accessed concurrently
with a running VM by the frontend.

Quick save/load is available from the player once real hardware frames arrive.
The owner thread executes the pinned core's serialize/unserialize between
retro_run calls. The quick state is bounded to 68 MiB, length/CRC checked,
written via fsync and atomic rename, and separated by exact disc identifier,
BIOS hash and core source revision. Same revision does not guarantee all
future build configurations are compatible. One slot only; not a substitute
for in-game memory card saves. No automatic resume. Loading a state can
replace current unsaved progress. The restore result is reported to the UI.

Initial physical gamepad mapping uses standard Android key codes, hats,
triggers and two analog sticks with deadzones, independent of touch sources.
Only port 1 is mapped; no device-specific remapping, rumble or Smart Touch yet.
Host fixtures for state atomicity/CRC, card preservation and pad math are
registered in the existing PS2 preparation tests; real ARM64 validation is
still required.

## Combined experimental APK pipeline

The normal Android APK workflow now builds ARMSX2 before the existing cores and
assembles with -PexperimentalPs2=true -PcombinedPs2=true. Version 0.14.0-experimental
uses the original application ID and version code 61; minimum Android 9. The PS2
system tile appears alongside PSP and opens the dedicated BIOS/disc/player hub.
ZIP and package identity checks must pass before publishing the APK. The PS2-only
manual workflow remains a diagnostic mode. Local opt-in without combinedPs2 still
uses the separate .ps2dev ID. The combined build is not validated gameplay; do not
uninstall an existing app unless saves are safely exported. Same signing certificate
is needed for in-place upgrades. The source archive includes actual checked-out
ARMSX2 and dependency sources and packaged GPLv3 notices. Full license review and
device tests are outstanding. Earlier descriptions of seven-core-only default CI
are superseded by this section.


## Play! HLE (v0.15.0)
Pinned upstream: https://github.com/jpd002/Play-/commit/fcca0c4ad8dc6cbc4f182194a067247a9c564f7c
The upstream README explicitly states that a built-in HLE BIOS is used and external BIOS files are neither required nor supported. The upstream Android Libretro recipe uses NDK 25.2.9519653 and CMake 3.31.1. `bash scripts/prepare-play-poc.sh` builds only ARM64 (API 28, static C++ runtime, 16 KiB link alignment), checks ELF exports/dependencies/alignment with the existing static gate, and exercises synthetic loader fixtures. The existing manual Android APK PS2-only option runs both isolated core experiments, without changing normal APK publication. The Play! binary remains local to the build runner; only diagnostics and revision/license metadata are uploaded. Build success is not claimed before CI.
 
The loader adds an explicit Play! identity mode (fullpath, ISO/CHD, block_extract=false), retaining the original ARMSX2-only API. Neither the APK nor the runtime player is switched to Play! yet. Upstream requests GLES3 and depth, reports 44100 Hz audio, and initializes Android paths from EXTERNAL_STORAGE: the frontend needs a private path adaptation, appropriate framebuffer and lifecycle/audio handling before first-frame validation. Core-specific persistent state paths and third-party license inventory are required before distribution. No BIOS, firmware or games are bundled.

Play! build hardening: the isolated checkout must be clean with a nonempty pinned recursive submodule manifest. The build disables optional Amazon S3 support and records SHA-256 of the upstream license and submodule manifest alongside the ELF hash. No BIOS, cloud credentials or remote game source is required. Actual ARM64 compilation and on-device runtime verification remain pending.

## Play! local packaging diagnostic
After successful ARMSX2 and Play! preparation, build locally with `gradle -PexperimentalPs2=true -PexperimentalPlay=true :app:assembleDebug`. The opt-in is forbidden for combined distribution; the existing debug app ID suffix remains `.ps2dev`. The Play! native binary, license, root revision and submodule list are checked against the pinned report before inclusion. The PS2 hub exposes an explicit no-BIOS attach/identity check, not initialization or boot. ARMSX2 launch stays disabled without a validated selected BIOS. Play! private directories under `ps2-play/` are reserved for later runtime integration; no existing BIOS or memory cards are migrated. Full dependency license review and runtime testing are required before public distribution.

## Play! offscreen boot diagnostic (v0.15.2)
The opt-in local debug APK exposes `Test Play! boot (no BIOS, offscreen)` for an imported ISO/CHD. It selects the Play! identity explicitly, scopes EXTERNAL_STORAGE to app-private ps2-play for the upstream Android path provider, and restores it after teardown. The process-wide environment override is serialized by the existing PS2 gate; there is no ARMSX2 BIOS/resource preparation. The offscreen EGL context requires GLES 3.2 and a depth attachment; three hardware-frame callbacks with readback and no GL error within 180 retro_run calls qualify as a diagnostic pass, not visible gameplay. Input is neutral, audio discarded and states disabled. Individual native calls may block indefinitely, so this is not a wall-clock timeout or a stable player. A private :ps2 process shares the app UID, not a security sandbox. No actual ARM64 device boot or full license audit has been performed. Ordinary ARMSX2 rendering and APK publication remain unchanged.

## Play! interactive local experiment (v0.15.3)
The opt-in local debug APK adds an explicit `Play with Play! (no BIOS, experimental)` entry. The existing player passes the selected engine to the private JNI session, uses the same fixed-width DS2 control columns and aspect-fit surface, and preserves the offscreen diagnostic. Play! requests GLES 3.2 with depth, nominal frontend pacing using CLOCK_MONOTONIC and the upstream AV contract (44.1 kHz stereo, nominal 60 Hz), and shares session-token stop/input handling. AAudio is nonblocking; audio can be unavailable or drop samples, no resampling or audio-focus handling yet. Quick states are intentionally disabled for HLE; persistent Play! files remain under its separate private root. No automatic fallback or production distribution. Stop is cooperative between native calls, so a hung upstream call is not forcibly interrupted. Actual builds, frame pacing, gameplay, audio, control mapping, small-screen layout and lifecycle need real-device testing.

## Automatic engine selection (v0.15.4)
The PS2 hub offers Play imported game (automatic / saved engine), Game engine preferences, and explicit one-session engine shortcuts. Automatic chooses ARMSX2 if bundled and a selected valid BIOS exists, otherwise Play! if the opt-in experimental bundle is installed. No eligible engine is reported clearly; explicit per-disc choices never silently fall back. Overrides are private atomic files keyed by the exact imported digest and extension; resetting Automatic removes the file. The worker rechecks the disc, engine availability and BIOS inventory before launch; native entry points still enforce their prerequisites. Play! confirmation remains mandatory, quick states remain disabled and standard combined APK behavior is unchanged.

## Play! virtual memory cards
The pinned upstream DefaultAppConfig and PS2VM use `Play Data Files/vfs/mc0` and `mc1` under the private Play! root. Unlike ARMSX2, these are directory-backed virtual cards, not raw 8 MiB images. The hub exports/restores slot-specific Open Emu Play! ZIP backups, capped at 32 MiB expanded and 2048 entries. Restore stages a validated directory and preserves the previous slot; export/clear that backup before a subsequent restore. Missing current slot after an interrupted rename is recovered before boot. No card migration or alternative upstream config paths are supported. Worker-only while VM unloaded. Quick states remain disabled because the pinned Libretro serializer directly accesses the running VM and GS without a synchronized pause; owner-thread invocation alone does not ensure consistency. Full state support needs an upstream synchronization fix and device tests. ZIP path/format validation does not establish that guest save contents are valid.

## Dual PS2 experimental APK (v0.15.6 packaging)
The Android APK workflow exposes the manual `dual_ps2` input (leave `ps2_core_only` off). Normal main pushes now request the nine-core experimental APK, and manual dual_ps2 defaults to true. Disable it explicitly only for the eight-core diagnostic fallback. A dual build uses the same application ID, versionCode 62, versionName 0.15.0-dual-experimental, and requires Android 9+ ARM64. It builds and strips the pinned Play! library, archives tracked source including recursive submodules and inventories tracked notice files, verifies hashes in Gradle and checks exact packaged binary and notice bytes again before artifact publication. Corresponding source contains a Play-bundle with the source tarball, manifest, and notices. This is a development build, not a stable release; no full linked-license audit or Android runtime test is claimed. A later standard versionCode 61 cannot update the dual APK in place. Persistent signature compatibility is required for upgrades. Quick states remain disabled for Play!.

The normal main pipeline builds Play! before ARMSX2 to fail early if HLE cannot be compiled. The APK gate rejects duplicate ZIP paths, any non-ARM64 native library, and mismatched Play! source/toolchain/API/export provenance. There is no automatic BIOS-only fallback on a failed build. This applies when the change reaches main; develop remains free of automatic push builds.

CI hotfix: the pinned libchdr/zlib 1.3.1 CMake recipe renames its tracked zconf.h to zconf.h.included for out-of-tree builds. After linking, restore only that header if the libchdr gitlink revision and exact original bytes match. Then enforce clean root and recursive worktrees before source packaging. Other edits remain fatal. The first dual-core build passed native compilation and the ELF gate but failed this source gate; Android packaging and gameplay are still unverified.

## Library-first troubleshooting
The PS2 hub shows the imported disc library and an always-visible operation status, import bytes, actionable empty-state prompt, and copyable failure/diagnostic dialogs. Firmware and native probes live under Advanced settings. The player starts on the first valid foreground surface after game selection, and polls atomic HLE startup phases (library, EGL, VM, load, renderer, first frame, teardown). A waiting message after 15 seconds is advisory, not a timeout or crash recovery. No change to core compatibility or native stop guarantees; real-device reproduction remains necessary.

## PS2 library and ISO platform routing
The PS2 screen uses Open Emu design tokens, a simple availability header, game cards with direct Play and Options, an empty-state card and a collapsed advanced section. The Play! warning is shown once before first launch. ISO import checks ISO9660 root records and SYSTEM.CNF BOOT2 (PS2), BOOT (PS1) or PSP_GAME plus UMD_DATA.BIN (PSP); unknown images are refused rather than guessed. The scan is limited to 64 MiB of metadata address space; nonstandard layouts can be unidentified. CHD is routed to PS2 by supported format and v5 header, not proven platform identity. Reimport a misclassified external ISO via the main + Import action to remove its old PSP link only after a successful private PS2 copy. Original document bytes are never deleted by this repair. Actual Android UI and gameplay validation pending.
