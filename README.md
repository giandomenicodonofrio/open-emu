# Open Emu • v0.13.23

Native Android multi-console emulator for Game Boy, Game Boy Color, Game Boy Advance, Nintendo DS, NES and SNES. PSP games run internally in the default ARM64 APK via PPSSPP. No external emulator application is required. It uses Peanut-GB and MiniGB APU, vendored at upstream commit d0bcca771c83a2638c93a9ae61f3d51f226dc905 under MIT terms.

## Install

1. Open Actions → Android APK in this repository.
2. Select a successful main run and download the open-emu-android artifact.
3. Inspect SIGNING.json in the artifact before installing the APK. Files ending in -DEV.apk use a temporary debug certificate and may not update an existing installation. Never uninstall before verifying backups, including PSP saves (see docs/signing.md). Transfer the APK to an ARM64 Android 6.0+ device and allow installation from the chosen file manager if prompted.
4. Import a legally obtained game file (.gb, .gbc, .gba, .nds, .nes, .sfc, .smc, .iso, .cso, .pbp or a supported single-game .zip) using the system file picker. No game ROM or proprietary BIOS is included.

## Features
- Offline ROM import and persistent local library, deduplicated by SHA-256.
- DMG rendering, touch controls, D-pad/button key events, sound and mute.
- Battery/cartridge RAM snapshots on pause, exit and periodically while running. Use the game's own save menu first. The Saves menu flushes cartridge RAM, manages three instant save slots and imports/exports raw .sav files.
- Pauses when backgrounded; launches into the system catalog with a last-played shortcut.

## v0.5.1 ZIP imports
- Import raw .gb/.gbc files or ZIP archives containing one valid ROM. The ROM header determines the system; the internal filename supplies the library title.
- SHA-256 deduplication uses the uncompressed ROM. Archives are read in memory, never extracted to arbitrary filesystem paths.
- Limits: 32 MiB per ROM, 48 MiB compressed archive and total expanded bytes, 128 entries. Multiple valid games require separate imports.
- Other archive formats (RAR, 7z) are not supported.

## v0.5 Game Boy Color
- SameBoy 1.0.5, pinned to ea667ad79aa28409f034b1fd6da7304e1844750d (Expat/MIT). The open-source CGB bootstrap is built from source; no proprietary BIOS required.
- ROM headers route CGB-compatible and CGB-only games to the GBC library, including supported MBC3 RTC carts.
- Existing DMG imports retain their original location and core. GBC battery saves, previous backups and state slots have separate directories. SameBoy battery files can contain RTC metadata; import requires matching save length.
- CGB uses native color, its dedicated console skin and variable audio sample counts.
- Pokémon Gold, Silver and Crystal are compatibility targets; on-device testing is pending.
- SameBoy license: app/src/main/assets/SAMEBOY_LICENSE.txt.

## v0.4.1 mobile-first player
- Game Boy LCD grows from 202/320 to up to 292/320 normalized width; native 160:144 ratio is preserved.
- Shell geometry adapts to actual available width and height, with larger A/B and Start/Select hit targets.
- Fullscreen by default; swipe to reveal Android bars, or disable fullscreen in the overflow menu.
- Compact toolbar: Pause, Saves, Speed. Display, sound and control help are in the overflow menu.
- New original vector launcher icon, adaptive on Android 8+.
- No changes to emulation core, ROMs, or save formats.

## v0.4 console skins

- Game Boy has a custom scalable retro shell with LCD bezel, power indicator, integrated D-pad, A/B and Start/Select controls.
- D-pad dragging, diagonal directions and simultaneous button presses are handled by pointer tracking. Opposing directions cancel out. Rendering keeps the native aspect ratio and nearest-neighbor sampling.
- Display menu provides classic green, grayscale and amber color treatments; the framebuffer and save formats are unchanged.
- Game Boy Color, Advance, DS, NES and SNES have separate static skin previews with distinct shapes, palettes and control layouts. GBC now has an enabled core; other previews remain unavailable.
- Portrait only; physical controller input remains available. Custom touch controls need physical-device and accessibility testing.

## v0.3 library-first frontend

- Home shows systems and the last played game. Game Boy, Game Boy Color and Game Boy Advance are enabled; other systems are labeled unavailable.
- Each system has its own library namespace. Existing Game Boy ROMs, cartridge saves, state slots and preferences are preserved at their existing paths.
- Import adds a game to its library without launching it. Search, favorites and alphabetical ordering are local. Long press a game to rename it.
- Player is a separate screen; Back/Library pauses the live session. Reopening the same game resumes that session; switching games requires confirmation and ends it.
- CoreManager selects DMG, CGB or GBA.
- No cover downloads, no game ROMs bundled.

## v0.2 controls and save safety

- 1×/2×/3× toggles emulation speed; audio is muted automatically above 1×.
- Saves pauses gameplay until Resume. Save state captures CPU, memory, graphics, audio and cartridge RAM; three slots per ROM SHA-256. Slots are local-only and tied to the native core version/ABI. Loading a state restores older cartridge RAM; the previous RAM is backed up.
- Export .sav uses Android's document picker. Import requires the same RAM size; choose the correct ROM/version yourself. Import restarts the game and backs up prior RAM. Restore previous cartridge backup swaps the current RAM with the last backup.
- If updating from an older debug APK fails with a signature mismatch, do not uninstall before extracting your saves. See docs/signing.md.

## Build locally
JDK 17, Gradle 8.9, Android SDK 35, NDK 28.2.13676358 and CMake 3.22.1.
Install RGBDS 1.0.x, Bash, curl, Python and make. Run `bash scripts/prepare-sameboy.sh` before `gradle :app:assembleDebug` (no Gradle wrapper yet).
APK: app/build/outputs/apk/debug/app-debug.apk.

## Scope / limitations
Game Boy and Game Boy Color implementation; link cable and analog controllers are not supported. Existing dual-mode cartridges previously imported in the DMG library remain there; new imports are detected by header. Pokémon Red was reported working on v0.1; other games and v0.2 require device testing. Audio is best-effort at the moment. No commercial games are distributed. Debug APK signing is for development; builds across runners may use different keys, requiring uninstall (which deletes local saves). No cloud sync. Export your cartridge RAM before reinstalling.

## Source notices
See app/src/main/cpp/vendor/peanut_gb.h and vendor/LICENSE (MiniGB APU). Upstream: https://github.com/deltabeard/Peanut-GB/tree/d0bcca771c83a2638c93a9ae61f3d51f226dc905.

## v0.7 Game library
- Game detail page with local custom cover, ROM size, console, savedata and state-slot status, play duration and session count.
- Sort games by title, recent play or duration. Home shows aggregate activity and recent games.
- Choose an image using Android's document picker. Input limited to 12 MiB, decoded with sampling and stored as a small JPEG. No network service or account required.
- Remove a ROM without deleting its metadata or saves. Reimport the same ROM to regain access.
- Timing measures approximate foreground running time, not emulated time; speed changes do not multiply duration. Statistics begin with this version, no historical reconstruction.

## v0.8 Nintendo DS (experimental)
- SkyEmu v5 (MIT), built in a separate native library; source https://github.com/skylersaleh/SkyEmu/tree/v5. Bundled replacement BIOS is used by default. Run bash scripts/prepare-skyemu.sh before Android builds.
- Two independent 256x192 viewports from a stacked framebuffer, lower-screen stylus, 12 buttons, stereo 48 kHz audio, portrait layout.
- Disk-backed ROM/ZIP imports (128 MiB ROM, 160 MiB archive/expanded bytes, 128 entries). DS header CRC and executable bounds validated. DS ROM opening uses a native file mapping instead of a Java byte array. DSi-only ROMs are not supported.
- Separate DS battery saves up to 8 MiB. DS save states, firmware import, microphone, multiplayer and landscape remain unavailable; other cores retain existing features. Real game compatibility and device performance require validation.

## v0.8.1 Nintendo DS stabilization
- Fix Gradle wrapper validation by removing unused wrapper JARs from the downloaded SkyEmu archive; validation remains enabled.
- DS portrait and side-by-side landscape layouts, switchable from player options; orientation is remembered independently of GBA.
- Lower-screen touch mapping uses shared geometry in either orientation, prevents button overlap, and clears pending stylus presses on cancellation/focus loss.
- Geometry tests cover portrait and landscape, LCD boundaries, stylus coordinates and all button centers. DS states, microphone and multiplayer remain unavailable.

## v0.9.0 NES (experimental)
- Binjnes core, MIT, pinned to e2f5871a28ff189daa82b70be9324a42e2aaf9fd. Run bash scripts/prepare-binjnes.sh before building.
- iNES 1.0 cartridges (mappers 0,1,2,3,4,7; no trainer, no NES 2.0), raw or single-game ZIP. Separate NES library, battery RAM and save states.
- Native 256x240 output, mono audio duplicated into stereo PCM, eight-button controller, adaptive landscape/portrait layouts. Timing follows the core region detection.
- Synthetic NROM test covers actual controller port, battery RAM, frame/audio and snapshot round-trip. Real-game compatibility and Android performance require validation. SNES is deferred to a separate update.

## v0.9.1 Super Nintendo (experimental)
- LakeSnes MIT core pinned to 9db90b86e46a377609305e298dd92d71cd1d4c8a, with its license in APK assets. Run bash scripts/prepare-lakesnes.sh before building. Upstream is archived and not cycle accurate; compatibility and performance remain experimental.
- Standard LoROM/HiROM/ExHiROM cartridges only, 32 KiB–8 MiB, valid checksum complement/reset vector, .sfc/.smc or single-game ZIP, including 512-byte copier header. No enhancement chips, Super FX, SA-1 or DSP games. Separate SNES saves and states.
- 512x480 rendered buffer retains high-resolution and interlace samples; stereo 48 kHz audio, all twelve buttons, portrait and landscape.
- Fix Binjnes ARMv7 build by guarding unused __int128 member on targets without it; retain all three Android ABIs.

## v0.10 Player customization
- Player menu > Customize player: independent persistent settings for each console, original/Graphite/Ocean/Pearl skins, pixel/gray/amber/smooth/scanline filters, 80–125% control sizing, 45–100% control opacity, mirrored left-handed controls and optional Android haptic feedback.
- Enlargements are constrained by display and adjacent controls. DS touchscreen coordinates stay unchanged. Opacity blends control colors with the shell, not the game display. Scanlines are shown only when the screen has sufficient physical resolution.
- Swap A/B and (DS/SNES) X/Y for physical controllers; touch labels retain their native meaning. Arbitrary button dragging and per-key remapping are deferred.
- Settings pause the game while open, apply or reset explicitly, and preserve the previous running/paused state. Existing GB palette choice is migrated as the initial filter. No changes to native cores or save formats.
- Host regression tests exercise all six consoles across portrait/landscape dimensions, scaling and handedness, controller mapping, DS stylus and color blending.

## v0.10.1 Gameplay-first player
- Full-viewport black game surface, no decorative console bodies, bezels, title bar or permanent action bar. One floating player menu provides pause, saves, speed, settings, orientation, touch-control visibility and return to library.
- Visual layout editor: select any display or control, drag to position, pinch or +/- to resize, reset/cancel/done. Display aspect ratios preserved, positions normalized, separate saved layouts per console and portrait/landscape. Nintendo DS displays are independently editable; buttons over the lower screen take priority. Touch controls can be hidden for external controllers.
- Modern compact home with quick import and two-column system catalog. Game cards launch directly; overflow opens details. Prior saves and ROMs remain unchanged. Old console-shell themes are no longer shown; filters, opacity, haptics and controller swaps remain.
- New host tests cover geometry, layout persistence and input routing. Free-form controls may overlap; move or resize them in the editor. The floating menu stays fixed at the top right. No new native cores or save formats.

## v0.10.2 Library UX
- Persistent Home / Library / Favorites navigation outside the fullscreen player, global title and console search (accent-insensitive), system filter and deterministic sorting. Game taps launch directly, with details via overflow or long press. Back from player/details returns to the originating browse view, preserving filters and scroll position.
- Batch document picker (up to 100 files), auto-detect systems using existing staged importer, skip existing ROM hashes without rewriting them, show counts and bounded per-file errors. Archives still accept a single supported ROM. No changes to native cores, saves or layout formats.
- Host regression tests cover global search and sorting. Android interaction and large libraries still require device testing.

## v0.10.3 Physical controllers
- Home > Controller settings (choose console) or player menu > Physical controller settings. Lists Android-connected Bluetooth/USB gamepads and joysticks. Pair devices through Android, not the app.
- Per-device descriptor and per-console persistent digital key bindings, direct press/release capture, clear/reset, explicit Apply/Cancel. One physical button per action; assigning an already-used key clears its old assignment. Existing A/B and X/Y preferences seed default mappings; saved explicit mappings take precedence.
- Left/right analog stick selection or disabled, 10–70% dead zone with hysteresis, D-pad hat support, diagonal movement. Analog sticks and hat map to digital directions; arbitrary analog axis-to-button bindings and analog trigger mapping are not included. Keyboard shortcuts remain supported.
- Separate held state for each device, physical keys, stick and hat; reset on disconnect, pause and focus loss. Multiple connected controllers contribute to one player (not multiplayer). Touch layouts, native cores and save formats are unchanged.
- Host regression tests cover mapping, conflicts, persistence, dead zones, hysteresis and independent held inputs. Real hardware and Android interaction still need validation.

## v0.11 Backup & restore
- Home > Settings > Backup & restore. Export a full ZIP (including imported ROMs) or a data-only ZIP (cartridge saves, previous saves, state slots, covers, allowlisted metadata and settings). The archive is unencrypted; live unsaved game position is not captured.
- Restore stages and validates all entries before installing any. Versioned manifest with SHA-256 per entry, ROM hash/system checks, state envelope verification, image bounds, strict path/type/size validation. No extraction to arbitrary paths. Limits: 10,000 entries, 8 GiB expanded data, individual files bounded by type.
- Conservative merge: existing files/preferences are kept, missing files/preferences restored, with counts. Restore ends any paused native session after flushing cartridge RAM. File installation rolls back newly installed files on ordinary IO failures; this is not a crash-atomic transaction. Interrupted restores can leave some new files installed. Save states are core/version/ABI dependent. Controller profiles may need remapping if Android descriptors change.
- Uses Android document picker for local files or supported storage providers, no cloud synchronization, no new permissions. Backups must be trusted; checksums detect damage but are not authentication. Export only ROMs you may lawfully transfer. Host tests cover round trip, selective export, conflicts, corruption and traversal rejection.

## v0.11.1 PSP companion integration
- PlayStation Portable appears in the unified library, console filter and favorites. Import raw ISO, CSO or PBP through the Android picker; initial format-header screening only (PPSSPP determines actual game compatibility). ZIP files containing PSP games are not supported.
- Stores persistent Android document URI references instead of copying multi-gigabyte game images. Deduplicates by URI, not file contents. Removing a link does not remove the original game or PPSSPP saves. File access may need to be granted again after relocation or reinstall.
- Launches a separate installation of PPSSPP, Gold or Legacy using the official Android frontend protocol, a read-only content URI grant and --pause-menu-exit where supported. No emulator code or firmware is bundled, and no new storage or network permissions are requested. See https://www.ppsspp.org/docs/reference/front-end-integration/.
- PSP graphics, audio, controls, state management and saves remain in PPSSPP; Open Emu tracks launch dates but not PSP play duration. Device-specific PSP URI links and PPSSPP data are excluded from Open Emu backup. Native PSP embedding, GPU renderer and GPL distribution review are future work.
- Existing six internal cores, ROMs and saved data remain unchanged. Host test screens format signatures; actual PPSSPP handoff requires Android device testing.

## Internal PSP research (development only)
See [native PSP experiment](experiments/psp/README.md). A separate ARM64 PPSSPP/libretro build and software framebuffer/audio/input bridge probe are under validation. The regular APK still uses external PPSSPP. No experimental core binary is distributed.

## v0.11.2 Internal PSP developer build
- Experimental, single-APK ARM64 player using the compiled PPSSPP v1.19.3 libretro core and packaged assets, with JNI, fullscreen video, PCM stereo, analog and digital touch inputs, physical controller defaults, editable controls/display, pause and separate native memory stick. No external app is launched. Software rendering and interpreter only; device playability is unverified.
- Standard APK does not contain PPSSPP and therefore cannot run PSP games. Build the developer variant locally on Linux with the instructions in [native PSP experiment](experiments/psp/README.md). The public CI checks packaging but does not publish the GPL-containing APK. Licensing and corresponding source obligations must be resolved before public distribution.
- Game images are temporarily staged (up to 4 GiB) for native full-path access. PSP native save data is not yet included in library backup; no save-state UI or hardware renderer yet. Existing six core layouts and formats are unchanged.

## v0.11.3 — PSP APK distribution fix
The integrated ARM64 APK is built successfully by the previous workflow, but was not uploaded. The standard artifact is now clearly named `open-emu-android-no-psp`. The integrated workflow provides an explicit rights-holder authorization input for publishing the combined GPL-compatible distribution with corresponding source, checksum and signed APK. See [PSP build instructions](experiments/psp/README.md). No repository-wide relicensing is performed automatically.

## v0.11.4 — One default APK with integrated PSP
- Supersedes the previous separate PSP experiment and no-PSP artifacts. The Android APK workflow publishes the combined ARM64 APK automatically after bridge tests, existing console regression tests, package checks and corresponding source upload.
- Download `open-emu-android` from the successful main run. All seven cores are packaged; no separate PSP app or manual distribution switch. The corresponding source and checksum artifacts are available from the same run. See [distribution terms](DISTRIBUTION.md).
- PSP still uses experimental software rendering and interpreter; game compatibility and performance need device validation. The default APK is ARM64 only.

## v0.11.5 PSP startup crash hardening
- Patch pinned PPSSPP libretro software backend: skip framebuffer/controller access during asynchronous boot, handle missing/invalid GPU output, and convert PCM directly into the sized output buffer instead of copying beyond a fixed stack array for large batches. Patch is idempotent and applied before local and CI compilation; corresponding source includes patched code.
- PSP game overflow > PSP diagnostics > Copy report exposes last startup phase, bounded native callback logs and the last PSP process exit reason on Android 11+. Logs remain local. No save or ROM deletion. Runtime verification still required; screenshot alone cannot establish the exact crash stack.

## v0.11.6 PSP performance
- Default hardware profile: ARM64 JIT and offscreen OpenGL ES 3 via EGL, fixed 1x render target, then RGBA readback to the existing editable fullscreen player. Direct GPU texture presentation and Vulkan are not implemented. Hardware runtime is experimental; failure to create EGL falls back to software + JIT.
- Per-game overflow > Performance settings: hardware/JIT, software/JIT or software/interpreter compatibility, optional 0/1/2 frame skip. Interrupted sessions select a lower mode on next launch. Normal close clears the recovery marker. Existing ROM links and memory stick are unchanged.
- Only copy new video frames through JNI, respect core timing, bound pending audio and retain partial nonblocking writes, suppress routine native logs after first video. Player menu > Show performance stats displays output callback FPS and estimated emulation speed (not the game's internal render FPS). Real device benchmarking is required.
- Host fake-core tests cover profile negotiation, duplicate frames, stereo sample counts and timing updates. NDK compile checks GLES linkage; APK packaging does not prove runtime performance.

## v0.11.7 PSP audio continuity
- Synchronize PPSSPP's libretro audio producer and consumer, preserving the old allocation on realloc failure. The GLES core runs emulation on a separate thread; unprotected writes and reads could corrupt PCM or lose samples.
- Dedicated Android audio thread, stereo PCM FIFO with 80 ms prefill and 250 ms capacity, nonblocking partial writes, 5 ms fades at startup, underrun and overflow, pause/mute flush. Audio is not amplified; renderer and JIT settings unchanged. Extra buffering trades latency for continuity.
- Performance overlay reports buffered audio milliseconds, software gaps, Android device underruns and dropped stereo frames. Host test covers prefill, stereo ordering, fades and overflow. Actual audio quality requires device testing; sustained slow emulation can still starve the queue.

## v0.11.8 PSP real-time speed fix
- Pace PPSSPP CPU slices on the native emulation thread using actual guest microseconds from CoreTiming and a monotonic wall clock. A rendered frame may cover multiple vblanks; one fixed Java timer per retro_run call is not a correct speed limiter. The same pacing applies to software and threaded OpenGL modes; the Java loop no longer has a competing frame timer. Small jitter is absorbed, long stalls are not repaid with fast-forward.
- Performance overlay now reports guest-time / wall-time speed instead of estimating it from retro_run calls. FPS remains output frames per second, independent of emulation speed. Default PSP CPU clock selection, JIT, renderer and buffered audio retained. Tests simulate 60/30/20 FPS, unequal guest durations, slow frames and pause gaps. Device validation remains required.

## v0.11.9 PSP analog controls
- Circular stick base and moving knob reflect the actual normalized analog vector (touch or physical controller). Neutral snaps to center; travel stays within the circle. Existing editable screen/control positions and sizes are preserved.
- Pointer ID capture on touch down, continuous control beyond the stick edge, saturation without losing direction, independent multitouch buttons and neutral touch precedence over physical input. Release/cancel/pause/focus loss and resize clear touch state; disconnect removes the affected controller's inputs.
- Radial dead zone and linear or precision response. Player menu > Analog settings: touch dead zone 0–35% (8% default), controller 0–40% (15% default, also respects Android axis flat), optional fine response. Settings persist globally for PSP. Native libretro dead zone/circle compensation disabled so input is mapped once. Physical devices normalized to their axis ranges; most recently active non-neutral controller stick wins. No changes to emulation timing, video or audio pipeline.
- Host regression tests cover radial response, diagonals, saturation, pointer ownership, neutral override and release; Android gesture feel still needs device validation.

## v0.12.0 PSP direct GPU presentation
- OpenGL ES renders into the existing libretro FBO, then blits directly into an Android TextureView EGL window surface on the native owner thread. No glReadPixels, CPU pixel conversion, JNI pixel transfer or Bitmap update for successful direct frames. The compositor scales the texture to the editable screen rectangle; touch overlay stays separate. This is GPU-to-GPU presentation, not a claim of literal zero-copy.
- Rebind surfaces on recreation; keep pbuffer and CPU readback for unsupported EGL configurations or window errors. Player menu > Use compatibility video / Use direct GPU video toggles the path without changing cores. Stats show GPU direct when active. Software rendering, audio, guest pacing, analog, existing layouts and saves unchanged.
- Host regression checks source orientation and target geometry, Android build cross-compiles EGL/JNI. Surface lifecycle, rendering correctness, latency and performance need device validation. Vulkan and configurable internal resolution are subsequent work.

## v0.12.1 PSP internal resolution scaling
Per-game Performance settings select 1x–4x internal resolution, applied on next launch. Hardware mode uses matching core and EGL framebuffer dimensions; direct presentation keeps the selected resolution. Software modes force 1x. EGL allocation failure retries 1x; interrupted high-resolution sessions retry 1x before lowering backend. Bitmap compatibility output is GPU-downscaled to 480x272 before readback; the CPU buffer size stays fixed. Stats and diagnostics show effective resolution. Host tests check geometry and software fallback; real device tests at each resolution remain required.

## v0.12.2 — Vulkan feasibility and device diagnostic
PSP game overflow > Vulkan diagnostic performs an opt-in native Android test in a separate private process. It dynamically loads Vulkan, creates an instance and Android surface, selects a graphics/compute/present queue, creates a logical device and swapchain, clears an image, waits on a fence and presents it. Reports GPU/API/driver, queue family, surface size and result; copy report for debugging. Android 23 and missing Vulkan remain supported through OpenGL. This is NOT a PPSSPP Vulkan backend or game performance measurement. The next backend step requires libretro v5 image exchange, v1 device negotiation, synchronization and device validation; OpenGL/JIT remains unchanged. No ROM/save access. Host tests check swapchain geometry and capability selection; hardware test must run on the phone.

## v0.12.3 — Experimental Vulkan gameplay bridge
Adds an opt-in Vulkan + JIT profile at 1x, using pinned PPSSPP v1 negotiation/v5 image exchange and an Android swapchain. The frontend blits GPU images with explicit image barriers, queue locking, fences and synchronous presentation. OpenGL remains default and supports 1x–4x. Vulkan preflight failures fall back to OpenGL; failed sessions retry a safer backend on reopening. Surface loss requires reopening; direct-video toggle is GLES only. This is experimental code, not certified on a real device. Diagnostic pass is recommended but does not guarantee game compatibility. No ROM/save migration. The host policy and fallback tests do not exercise real Vulkan rendering.

## v0.12.4 Nintendo DS performance
The pinned SkyEmu v5 DS callback now exposes private RGBA data directly to Open Emu; no intermediate XRGB conversion. Core stepping and presentation are separate, so catch-up frames still emulate video/audio and input, but only the last frame is copied into the Android Bitmap (with stride-aware native write and Java ARGB fallback). Both screens are transferred together. DS uses a dedicated 48 kHz PCM consumer with 80 ms prefill, bounded buffering and fades. Normal-speed catch-up is limited to two steps per display callback; core timing remains unchanged. Existing layouts, touch, saves and other cores remain compatible. The DS core still steps on the UI thread; dedicated emulation worker and device benchmarks are future work. Host tests verify RGBA/ARGB parity, row padding, both screens, and synthetic core load/frame/touch. No measured performance gain is asserted.

## v0.12.5 — Unified performance monitor
All seven players expose Show performance stats and Performance report (copy to clipboard). Measures output submissions/s, frontend calls/s, guest-time speed, mean and approximate p95 call duration, latest input publication-to-frontend-sample delay, Java/native heap allocation and Android thermal severity (API 29+). Audio diagnostics include buffered PCM gaps/drops for DS and PSP and short writes for other cores. Last 60 completed measurement windows retained in RAM per game session; no automatic upload or ROM names/paths. Pause resets the current window without clearing history. Output FPS is not actual display refresh; input sampling is not end-to-end input latency; call duration includes native pacing/waits on PSP. Heap numbers exclude mapped ROM/GPU memory. Thermal status is not a degree measurement. No changes to emulation timing or renderers. Tests cover counters, percent speed, p95, pause, input timestamp rollover. Actual on-device telemetry and performance validation pending.

## v0.12.6 — Stability and compatibility
Extended synthetic tests exercise all six native cores (600 extra frames each except DS 180) and a 3600-call three-session PSP fake-core bridge test. CI produces per-fixture JSON benchmark artifacts, with bounded timeouts, revision, completed frame count, CPU/wall time and peak host RSS. These are not game benchmarks. In-app performance reports now include weighted whole-session aggregates for completed measurement windows alongside the last 60 windows. The [compatibility matrix](COMPATIBILITY.md) and device protocol separate CI evidence from physical-device results. No emulator behavior or save format changed. Device validation remains an explicit release gate.

## v0.13.0 — Universal Player Foundation
Shared player menu model, Android menu button and modal menu for PSP and all six retro cores. Common actions have the same ordering and labels; unsupported features are omitted (PSP save states/speed, Vulkan video toggle). Opening the menu pauses gameplay and clears input; closing restores prior pause state unless explicitly changed. Settings, reports and layout editor preserve previous pause state; Back cancels editing or opens the player menu. Both players use the same readiness/foreground/focus/pause lifecycle policy. Retro core remains UI-thread-owned; PSP remains in its private process and native worker. No changes to native renderers, saves, speed or input mapping. UI/device lifecycle validation remains required; host tests cover capability filtering and all lifecycle flag combinations.

## v0.13.1 — Advanced universal layout editor
PSP and all six retro players share a toolbar and pointer-ID gesture engine: select, drag, pinch, +/- resize, optional 5% normalized snap grid, center guides, left/right/top/bottom/center alignment, bounded 24-action undo/redo, reset, cancel and done. One drag/pinch is one history transaction; switching from pinch to remaining finger continues the gesture. Scroll the tool strip to reveal extra tools; Cancel and Done stay visible. PSP video surface follows display moves/resizes, and DS screens remain independently editable. Existing persisted layouts and their formats remain compatible. Grid preference saves only on Done; Cancel restores previous layout. The Android touch paths and direct video resizing still require device tests; host tests validate geometry and history.

## v0.13.2 — Per-game touchscreen layout profiles
The universal editor now shows the active layout source. Done offers This game only, Console default (also clears this game's override), or Use console default (discard edits and remove only this game's override). All seven consoles inherit legacy console layouts until customized. Retro identity is the ROM hash, PSP identity is the persistent URI hash; PSP layouts remain landscape. Retro game overrides are orientation-specific, including snap preference. Existing console layouts and geometry encodings are preserved. Retro layout overrides and snap settings are included in library backups; PSP preferences remain private to its existing process/store and are not exported yet. This feature covers geometry and grid settings, not analog calibration, physical bindings, opacity or turbo; those are separate roadmap items. Host tests verify scope policy, namespacing and backup allowlist. Device verification remains required.

## v0.13.3 — Product design early track
Dark semantic design tokens, native reusable UI components and an application theme. Home prioritizes the latest opened game across retro and PSP, then recent games and a consistent seven-system grid. Four navigation destinations: Home, Library, Favorites, Settings. Settings groups controllers, backup, diagnostics and app information. Library/detail styling and player chrome use shared primitives. No core, ROM, save or layout format changes. PSP launch history is not a measured play-time counter or a live resume. Light/system theme, full library/detail/player redesign and device accessibility checks remain future work. See DESIGN_SYSTEM.md. The remaining Universal Player features are deferred, not removed; release numbering remains monotonic.

## v0.13.4 — Library Redesign
Persistent grid/list switch, responsive 1–5 columns, 3:4 cover frames, unified retro/PSP game tiles, console filter chips, search and compact sort. Favorites and query remain active when switching console filters. Initial result rendering is bounded to 48 entries with explicit Show more; searching and sorting reset this limit. Existing local retro artwork is retained, PSP and missing artwork use system labels. No automatic artwork download or PSP cover import yet. No core/save changes. Host tests check layout policy and unified query; actual Android layout and input still need device tests.

## v0.13.5 — Universal game details
Shared detail page for PSP and all retro consoles, accessible via library options/long press. Hero shows cover, title, console, primary Play/Resume and favorite. Activity shows measured retro time/counts or PSP last-opened only. Saved progress shows retro save presence/state slots where supported; PSP uses in-game saves, no save states. Gameplay groups supported controller or PSP performance settings and diagnostics, including requested (not guaranteed actual) renderer. Manual PSP cover import reuses bounded local image processing and displays in home/library/details; stored under psp-covers by URI hash, excluded from current backup. Removing PSP link keeps cover and game saves. No ROM/save/core format changes. No PSP rename yet. Host tests validate capability policy; device UI and image picker need validation.

## v0.13.6 — Player & Settings Redesign
Grouped scrollable pause panel, primary Resume action, consistent settings rows, shared control palette and pressed feedback, PSP opacity setting (45–100%, console-wide), scrollable PSP performance/analog forms. Existing touch geometry, input mapping, analog response and core ownership retained. Fixes v0.13.3 theme lint failure by placing windowLightNavigationBar in API 27 resources; minSdk23 and lint remain unchanged. Device validation pending.

## v0.13.7 — Motion Design
Short UI-only page entrances (180 ms), pause/editor panel entrances (160 ms), grid/list and explicit console-filter result transitions (120 ms). No per-keystroke search animation, same-route replay, or player-frame animation. Reduce motion setting persists and is passed explicitly to the isolated PSP activity at launch. System animator and transition scales of zero disable custom motion. Native ripple feedback remains available. Navigation, input, lifecycle and emulation do not depend on animation completion. Host policy tests added; device smoothness and APK verification pending.

## v0.13.8 — Engineering Foundation: signing guard
CI distinguishes temporary DEV APKs from persistently signed development APKs. Signing secrets must be complete and the public certificate SHA-256 must be pinned in the OPENEMU_CERT_SHA256 repository variable. Missing configured secrets or certificate mismatch blocks publication. Manual workflow dispatch can require persistent signing. SIGNING.json records the verified signer and APK SHA-256; checksums include it. The default artifact still contains all seven cores. No private key is generated by CI or stored in Git. Persistent signing remains dependent on owner configuration; existing APKs with different certificates cannot be migrated in place through this change. See docs/signing.md. Full PSP backup is the next P0 milestone.

## v0.13.9 — Player Focus
Compact shared pause dashboard with fixed Resume and Library actions, Quick/Controls/Audio-video/Advanced tabs and scrollable options. PSP defaults to adaptive separated controls, preserving 480:272 aspect ratio and reserving side rails for touch controls; video and hit testing use the same geometry. Hide touch controls expands the separated screen without covering the pause button. Existing custom layouts are retained, available through Use custom / overlay layout; Use separate controls switches back without deleting them. Editing starts from the active separated geometry; saving a custom layout can intentionally overlap video. The mode preference is console-wide. Host tests check layout bounds, control separation and aspect ratio. Device validation and PSP data backup remain open.

## v0.13.10 — PSP touch precision
Separated PSP controls are approximately 7–12% larger in their limiting dimensions, with no change to the screen geometry. An invisible touch margin of up to 6dp (capped to 25% of the smaller button dimension) accepts near misses for digital buttons and initial analog capture. Exact hits take priority, then nearest visible shape and center; each pointer selects at most one control, preserving multitouch and D-pad diagonals. The separated video and pause area reject hits. Saved custom geometry is unchanged but gains touch tolerance; editor selection remains exact. Hardware ergonomics remain to be tested.

## v0.13.11 — Universal separated player
All seven consoles enforce left/right touch control zones and a central aspect-correct display. DS chooses stacked or side-by-side central screens according to available area; stylus input remains independent of buttons. Retro controls gain up to 6dp hit tolerance and default to landscape for new orientation preferences. Hidden controls expand the central display. PSP overlay switching is removed. New separated layout preference namespace preserves old layout records without applying their unsafe geometry. Editor permits size and position within assigned control lanes; video is centered in its allocated zone. Custom layouts cannot cover video. Prior layout geometry is not automatically migrated. Device verification remains required.

## v0.13.12 — Precision editing and touch feedback (develop)
Grid precision is selectable in the shared editor: Free, 5%, 2%, 1% (default), 0.5%. Grid selection is stored with the saved game/console profile; cancel and inherit retain their semantics. Existing disabled snap stays free, enabled snap defaults to 1%. Movement is projected into the assigned side lanes without video overlap. Digital buttons retain visible press feedback for at least 75ms on short taps, without extending emulation input. Haptic feedback defaults on for new preferences, honors Android settings and can be disabled per retro console or PSP. PSP analog capture also triggers haptics. No repeated vibration on held buttons. Development pushes go to develop; automatic Android APK builds are triggered only by main pushes. Manual dispatch remains available. No APK published from this development change.

## v0.13.13 — Advanced Control Customization (develop)
Shared editor adds Precision (1dp nudges, 2% resizing, fit selected item), Tuning (side width 80–125%, hit margin 0–12dp capped at 25% of smaller target dimension, short-tap visual persistence 0–150ms), and touch-target preview. Defaults remain 100%, 6dp and 75ms. Saved game/console profile owns tuning; undo/redo tracks tuning and geometry, Cancel/Inheritance reload persisted values. Video remains centered with original aspect and controls confined to side zones. PSP screen-only resize explicitly updates GPU surface bounds. Existing geometry remains unchanged on load. Full Android CI deliberately deferred; no APK on develop.

## v0.13.14 — Adaptive video enlargement (develop)
The editor no longer stops enlargement at the initial central zone. Growing a display can progressively narrow the side rails (50–125% range) and reflow controls proportionally; Max video maximizes the central screen(s) while keeping original aspect and side-only controls. Existing layouts retain their sizes until edited. Undo restores previous geometry and tuning; save scope is unchanged. Wider video can require smaller controls. Device ergonomics and complete Android CI remain pending; v0.13.13 main CI passed.

## v0.13.15 — Gameplay responsiveness (develop)
PSP digital input now shares the synchronized short-tap latch with retro players, retaining quick taps for two native frame calls and clearing pending input on focus loss, pause, touch cancellation or controller disconnect. Physical PSP input redraws immediately even with direct GPU video. No core timing changes; Android and hardware validation pending. Turbo deferred in favor of gameplay and progress management.

Quick pause actions add Quick save / Quick load for supported state-capable cores using existing slot 1; overwrite/load confirmation, checksum validation, cartridge RAM backup on load and existing state format are preserved. Quick load is shown only when slot 1 exists. Successful operations and cancellation restore the previous pause state; errors keep the player paused. PSP and DS state support is not added here.

## v0.13.16 — Shared audio pipeline (develop)
All seven cores now use an independent AudioTrack consumer supporting 32768, 44100 and 48000 Hz stereo PCM. FIFO capacity 250ms; initial prefill 50ms for GB/GBC/GBA/NES/SNES, 80ms for DS/PSP, with bounded 10ms increments on starvation (max 120/150ms), decay after 500 uninterrupted blocks and sample-rate-scaled 5ms fades. Device buffer request 40/60ms, subject to Android minimums. Queue telemetry reports target, occupancy, underruns and dropped frames, not end-to-end latency. Retro pause/resume reuses the worker and flushes generations; game exit, background and destruction request asynchronous shutdown without blocking UI. PSP immediately requests mute on pause/focus loss. Fast-forward remains silent. Core scheduling is unchanged. Android/device audio quality and actual latency need validation.

## v0.13.17 — Frame Pacing Engine (develop)
Six retro cores retain their guest frame periods and round deadlines toward the nearest display callback (bounded half-period lead). Catch-up uses a bounded per-callback frame count and elapsed UI time budget; long stalls rebase wall-clock deadlines without skipping guest simulation steps. Only the latest frame is submitted within a catch-up batch, and invalidation is requested in the current Choreographer callback. Advisory same-resolution display mode selection prefers integer multiples of the guest refresh, retains compatible current modes, and restores prior window preference on leaving/background. PSP requests a compatible 60Hz cadence but retains native guest-time pacing and GPU presentation. New pacing counters distinguish rebases, coalesced frames and deferred catch-up. Device refresh choices, smoothness and actual speed require Android validation. No APK generated on develop.

## v0.13.18 — Smart Touch Engine (develop)
Shared per-pointer digital target ownership for all seven consoles. Bounded nearest-target acquisition, larger retention region, immediate intentional slide transitions and directional hysteresis for D-pad diagonals. Existing touch margin becomes Touch forgiveness (0 = exact acquisition and retention); saved tuning format unchanged. Analog capture remains down-only and DS stylus stays independent. Pointer IDs are cleared on cancel/reset; digital touches cannot start on video or cross into another control lane. Hit guides show the acquisition region, not the larger retention region. Android and hardware validation pending; no automatic build on develop.

## v0.13.19 — Floating directional controls (develop)
Optional floating D-pad for all seven consoles and floating PSP analog stick use the initial touch as a neutral origin. Directional input stays relative to that origin; D-pad dead zone configurable 5–20% of target dimension with hysteresis. Analog uses existing radial dead zone and response. Visual bases may shift inside their side lane, falling back to original geometry if they would overlap a neighbor. Fixed modes remain defaults, legacy tuning strings are supported; extended tuning persists per game/console and participates in undo. D-pad releases directions outside its lane; analog retains existing pointer ownership until release. No video overlay. Host regression cases added; Android/device validation pending.

## v0.13.20 — Touch haptics (develop)
Standard, Subtle and Off haptic modes in the editor Tuning panel, plus optional release feedback and a test button. Native click for new presses/analog capture, lighter ticks for sliding and direction changes, no held-button or continuous analog vibration. A shared 24ms minimum interval suppresses vibration bursts without delaying input. Existing console vibration switch and Android settings remain respected. Profiles retain old three/six-field tuning strings, with eight-field format only for non-default haptic preferences. Layout scope, undo and backup validation remain shared. Host regression added; Android/device validation pending.

## v0.13.21 — Thumb contact assistance (develop)
Optional per-layout Thumb contact assistance uses Android finger contact major/minor diameters at pointer-down. A conservative radius (quarter minor diameter, capped at 6dp and 20% of target size) supplements the existing hit tolerance only when normal selection fails. Face buttons only; ambiguous assisted hits within 2dp are rejected, exact normal hits and intentional slides retain priority. Contact radius remains stable for each pointer; unsupported data, non-finger input and strict zero-margin mode fall back to normal behavior. No chords, video activation or changes to DS stylus/PSP analog capture. Saved tuning remains backward-readable; new nine-field settings only when enabled. Host regression cases added; Android and hardware validation pending.

## v0.13.22 — Input latency optimization (develop)
Request unbuffered Android touch dispatch during gameplay (not editing); reuse hit-test geometry across touch events, invalidate on layout/profile/size/visibility resets, and avoid redundant PSP redraws when static controls have not changed. Retro digital latch preserves an unsampled tap for one frontend frame rather than two, releases immediately after a sampled press, and retains opposite-direction suppression. PSP keeps two calls for short-tap protection until device polling is validated. Diagnostics preserve the oldest pending publication and report mean/p95 delay to the frontend sampling boundary, not touch-to-photon. No timing benchmarks or Android build yet. Calibration and control laboratory deferred at user request.

## v0.13.23 — Retro emulation worker (develop)
Six retro cores now step on a dedicated worker with monotonic guest deadlines, independent of display callbacks. Latest-frame mailbox coalesces stale frames and never blocks UI presentation; worker-owned staging bitmap is copied into the UI-owned bitmap only after completion. DS retains direct native bitmap output into staging, with an additional frontend copy. Core RAM snapshots are serialized with frame calls; state restore, close and lifecycle transitions stop/join the worker first. DS stylus state uses a separate synchronization gate, with native touch applied at the next worker step. UI autosave file I/O and lifecycle join remain synchronous. PSP unchanged. No measured latency/FPS gains yet; Android and hardware tests pending.

## v0.13.24 — Preserve controls during video resize (develop)
Video enlargement and Max video now reclaim unused side-rail space only if the existing projected button sizes and positions remain unchanged. Otherwise the display stops at its safe maximum; controls never auto-shrink. Original aspect ratios and DS screen separation remain intact. Manual side-zone width adjustments are an explicit layout change and may still resize controls. No migration of existing layouts; previously saved compacted layouts are retained. The v0.13.23 hotfix passed Android CI. New changes remain on develop; full Android and device validation pending.

Automatic video enlargement also protects the existing available touch tolerance (including optional thumb assistance). Floating directional modes retain their current rails, since their movement region is part of the control behavior.

## v0.14.0 — PS2 feasibility / build experiment (develop)
A separate, opt-in ARMSX2 Android ARM64 build recipe, ELF ABI verifier and loader probe are available in [experiments/ps2](experiments/ps2/README.md). Target API 28+, with a separately pinned toolchain and upstream revision. The Android APK remains at the existing seven-core version until this experiment passes the native build and runtime gates. PS2 is not playable yet.
