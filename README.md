# Open Emu • v0.4.1

Native Android Game Boy (DMG) emulator. It uses Peanut-GB and MiniGB APU, vendored at upstream commit d0bcca771c83a2638c93a9ae61f3d51f226dc905 under MIT terms.

## Install

1. Open Actions → Android APK in this repository.
2. Select a successful main run and download the open-emu-android artifact.
3. Extract app-debug.apk, transfer it to Android 6.0+ and allow installation from the chosen file manager if prompted.
4. Import a legally obtained, uncompressed Game Boy ROM using the system file picker. No game ROM or proprietary BIOS is included.

## Features
- Offline ROM import and persistent local library, deduplicated by SHA-256.
- DMG rendering, touch controls, D-pad/button key events, sound and mute.
- Battery/cartridge RAM snapshots on pause, exit and periodically while running. Use the game's own save menu first. The Saves menu flushes cartridge RAM, manages three instant save slots and imports/exports raw .sav files.
- Pauses when backgrounded; launches into the system catalog with a last-played shortcut.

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
- Game Boy Color, Advance, DS, NES and SNES have separate static skin previews with distinct shapes, palettes and control layouts. Their cores are not enabled.
- Portrait only; physical controller input remains available. Custom touch controls need physical-device and accessibility testing.

## v0.3 library-first frontend

- Home shows systems and the last played game. Game Boy is the only enabled core; other systems are clearly labeled unavailable.
- Each system has its own library namespace. Existing Game Boy ROMs, cartridge saves, state slots and preferences are preserved at their existing paths.
- Import adds a game to its library without launching it. Search, favorites and alphabetical ordering are local. Long press a game to rename it.
- Player is a separate screen; Back/Library pauses the live session. Reopening the same game resumes that session; switching games requires confirmation and ends it.
- The EmulationCore interface abstracts the current DMG native bridge, but multi-core dispatch and system-specific controls, save formats and import validation still require implementation.
- No cover downloads, no game ROMs bundled.

## v0.2 controls and save safety

- 1×/2×/3× toggles emulation speed; audio is muted automatically above 1×.
- Saves pauses gameplay until Resume. Save state captures CPU, memory, graphics, audio and cartridge RAM; three slots per ROM SHA-256. Slots are local-only and tied to the native core version/ABI. Loading a state restores older cartridge RAM; the previous RAM is backed up.
- Export .sav uses Android's document picker. Import requires the same RAM size; choose the correct ROM/version yourself. Import restarts the game and backs up prior RAM. Restore previous cartridge backup swaps the current RAM with the last backup.
- If updating from an older debug APK fails with a signature mismatch, do not uninstall before extracting your saves. See docs/signing.md.

## Build locally
JDK 17, Gradle 8.9, Android SDK 35, NDK 28.2.13676358 and CMake 3.22.1.
Run gradle :app:assembleDebug from the root (no Gradle wrapper is included yet).
APK: app/build/outputs/apk/debug/app-debug.apk.

## Scope / limitations
Initial DMG-only implementation. Color-only games, GBA, ZIP archives, RTC cartridges, link cable and analog controllers are not supported. Dual-mode cartridges run in monochrome when compatible. Pokémon Red was reported working on v0.1; other games and v0.2 require device testing. Audio is best-effort at the moment. No commercial games are distributed. Debug APK signing is for development; builds across runners may use different keys, requiring uninstall (which deletes local saves). No cloud sync. Export your cartridge RAM before reinstalling.

## Source notices
See app/src/main/cpp/vendor/peanut_gb.h and vendor/LICENSE (MiniGB APU). Upstream: https://github.com/deltabeard/Peanut-GB/tree/d0bcca771c83a2638c93a9ae61f3d51f226dc905.
