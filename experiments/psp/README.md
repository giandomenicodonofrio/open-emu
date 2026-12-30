# Experimental internal PSP player

Open Emu now builds a **single-APK ARM64** variant by default. The native
PPSSPP libretro core is packaged together with the JNI bridge and required
assets. It runs in a private app process, not another installed application.
The default APK contains the PSP core and never launches external PPSSPP.

## Build locally (Linux, Android SDK, Java 17, Gradle 8.9)

Install Android platform 35, build-tools 35.0.0, NDK 28.2.13676358 and CMake
3.22.1 with sdkmanager. Install ninja, pkg-config, bison, flex and libpng-dev.
Install RGBDS v1.0.1 on PATH, then run from the repository root:

```bash
bash scripts/prepare-sameboy.sh
bash scripts/prepare-mgba.sh
bash scripts/prepare-skyemu.sh
bash scripts/prepare-binjnes.sh
bash scripts/prepare-lakesnes.sh
bash scripts/prepare-embedded-psp.sh
gradle --no-daemon :app:assembleDebug
```

Install app/build/outputs/apk/debug/app-debug.apk on an ARM64 Android device
using the same signing key as the existing app if updating. Back up your
library before replacing an existing installation. No separate PSP app or
proprietary firmware is required. The core is built from upstream v1.19.3
and pinned submodules. The package includes upstream assets and notices.

## Scope and limitations

A private emulation worker invokes the libretro bridge at a 480×272 software
framebuffer, interpreter CPU, 44.1 kHz stereo. ISO/CSO/PBP files are linked
via Android SAF and staged to temporary storage (4 GiB cap). The native
memory stick persists under files/psp-native/memstick. The player has editable
touch layout, analog stick, digital buttons, default physical gamepad mapping,
pause/mute and return to library. Native PSP saves and layout are excluded
from library backups for now. No integrated save-state UI, hardware GPU,
JIT, arbitrary controller remapping, or performance guarantees yet.

The workflow checks the bridge with a synthetic fixture, builds the real
ARM64 core, cross-compiles JNI, and verifies the APK contains the expected
libraries/assets. Cross compilation and packaging are not runtime validation.
Test a legal homebrew on a real device before claiming playable games.

## Distribution and download

The **Android APK** workflow (.github/workflows/android.yml) builds, tests
and publishes the combined ARM64 APK automatically on every push to main
and on manual dispatch. The standard artifact is `open-emu-android` and
contains a single installable APK. The same run provides
`open-emu-corresponding-source` and `open-emu-checksums`.

The combined distribution uses GPL-2.0-or-later for original Open Emu code
included in that distribution, with separate upstream notices. See
[DISTRIBUTION.md](../../DISTRIBUTION.md) and PPSSPP LICENSE.TXT.

For building from the corresponding source archive, extract it, build RGBDS
from the included RGBDS directory and put its tools on PATH. From OpenEmu,
run the preparation commands above with
`PPSSPP_SOURCE="$(cd ../PPSSPP && pwd)" bash scripts/prepare-embedded-psp.sh`
in place of the ordinary PSP preparation command. The source archive includes
the pinned revision marker and submodule contents, so no fresh clone of PPSSPP
is required. Standard Android SDK/NDK and Gradle dependencies are needed.

Use the same signing key as the previously installed APK. Back up your game
data before uninstalling any differently signed version. This default build
supports ARM64 devices only; the explicit local option -PembeddedPsp=false
is available for development but is not published by CI.

Upstream: https://github.com/hrydgard/ppsspp/tree/v1.19.3

## Startup diagnostics (v0.11.5)
The software libretro boot path is patched before compilation by scripts/patch-ppsspp.py. The app records the last startup phase and a bounded native trace locally. After a crash, use the PSP game's overflow menu > PSP diagnostics > Copy report. For a full native crash trace, capture adb logcat -b crash -d. Do not clear application data to troubleshoot.

## Performance profiles (v0.11.6)
Default OpenGL ES 3 + JIT renders into an EGL offscreen framebuffer at 480x272; the existing Android player presents CPU readback. Software + JIT and compatibility software/interpreter are available per game in the library overflow. Frame skip is optional; disabled by default. The private process marks active native sessions and lowers the mode after an interrupted session. Use the player menu to show output FPS and emulation speed. Direct texture presentation and Vulkan remain future work; verify on actual devices.

## Audio continuity (v0.11.7)
PPSSPP libretro audio buffer access is synchronized between the OpenGL emulation thread and the frontend. A dedicated Android PCM consumer prebuffers 80 ms and uses bounded queues and fades for discontinuities. The performance overlay shows queue milliseconds, gap/device underrun counts and dropped frames. No changes to the graphics renderer or memory stick.

## Real-time pacing (v0.11.8)
The patched core paces each CPU emulation slice using CoreTiming guest microseconds and a monotonic wall clock, irrespective of how often the video output changes. Java no longer schedules a second video-based speed limiter. The performance overlay reports measured guest-time speed and output FPS separately. Target is 100% in all modes; slow devices may fall below it, and real-device validation is still needed.

## Analog controls (v0.11.9)
The circular touchscreen stick retains its owning pointer until release, even outside the base. The knob visualizes the same radial mapped vector delivered to PSP. Player menu > Analog settings sets independent touch/controller dead zones and optional precision response. Native extra analog remapping is disabled; controller axis ranges and disconnects are handled on Android. Existing layout coordinates remain editable and compatible.

## Direct GPU presentation (v0.12.0)
The GLES FBO is blitted into a TextureView window surface, with pbuffer context restored after presentation. No CPU readback for direct frames. The overlay and editor remain Android views. Use compatibility video in the menu to switch to the prior Bitmap path if needed. The native window is owned by the emulation thread; Java surface changes are synchronized. Requires actual device validation; no Vulkan or resolution changes yet.

## Internal resolution (v0.12.1)
Library > game overflow > Performance settings > Internal resolution. Choose 1x–4x; reopen the game to apply. OpenGL uses the selected FBO size, with a fixed 480x272 GPU downscale for compatibility Bitmap output. The software core runs at 1x. EGL resource failure and interrupted high-resolution sessions can fall back to 1x without deleting saves. Actual scale is displayed in performance stats and diagnostics. Higher resolution increases GPU and memory demands; start at 1x.

## Vulkan feasibility (v0.12.2)
The Vulkan diagnostic runs independently in :vulkan_probe, using libvulkan.so only at runtime. It checks a shared graphics/compute/present queue, swapchain transfer support, creates and presents a cleared image. A passed probe is necessary evidence for this proposed frontend path, not proof PPSSPP Vulkan compatibility. PPSSPP v1.19.3 needs retro_hw_render_context_negotiation_interface_vulkan v1 and retro_hw_render_interface_vulkan v5; its create_device callback expects a real surface, and its wrapped swapchain passes image ownership/synchronization via frontend callbacks. Implement and validate these before enabling the Vulkan gameplay option. The app continues to use GLES/JIT or software. On failure copy the report; no data is modified.

## Experimental Vulkan rendering bridge (v0.12.3)
Opt-in per-game Experimental (Vulkan + JIT, 1x). The frontend loads Vulkan, creates a real Android surface and calls the pinned negotiation interface's create_device. The v5 interface provides virtual sync indices, image exchange, queue locking and synchronous GPU blit into a real swapchain. Only the pinned core's same-family shader-read images are supported; no deferred command buffers. One in-flight transfer prioritizes correctness over performance. The source ABI is generated from the pinned upstream licensed header. Surface recreation or runtime error requires restarting the game; recovery tries GLES. Native resolution only. Device testing is required before promotion. OpenGL remains default.

## Unified performance report (v0.12.5)
PSP player menu > Show performance stats / Performance report. Uses actual guest microseconds for speed, counts fresh output submissions, measures native call wall time including pacing, and reports input publication-to-sample delay, heap allocation, Android thermal status and audio queue diagnostics. Last 60 windows in memory, copied manually. No actual display latency or GPU temperature measurement; no automatic upload. The old PSP-only FPS overlay is replaced by the shared monitor.

## Universal player (v0.13.0)
PSP uses the shared menu and lifecycle policy with retro cores, retaining its dedicated process and worker. Resume, pause, edit, touch controls, audio and performance have consistent placement. PSP-specific analog settings and GLES compatibility video remain accessible. Save-state and speed controls are omitted where not supported. Closing dialogs or cancelling edits restores the prior pause state. Back opens the menu (or cancels layout editing).

## Advanced layout editor (v0.13.1)
The shared editor toolbar replaces PSP's old on-screen size buttons. Select or tap an element, drag or pinch; optionally snap to the 5% grid, align to screen edges/center, undo/redo, reset defaults or Cancel/Done. Swipe the toolbar for extra tools. PSP screen changes update its TextureView bounds; existing layout serialization and analog gameplay input remain unchanged. Device validation required.

## Per-game layout profiles (v0.13.2)
Done in the editor opens a save-scope chooser. PSP games use the stable SAF URI hash; relinking the same content under a different URI may create a different profile. Existing PSP global layout is the inherited default. Choose This game only for a custom geometry/grid or Use console default to remove it. Saving a console default changes inherited layouts only and clears the current game's override. PSP preferences are not included in library backups yet.
