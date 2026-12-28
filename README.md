# Open Emu • v0.1.0

Native Android Game Boy (DMG) emulator. It uses Peanut-GB and MiniGB APU, vendored at upstream commit d0bcca771c83a2638c93a9ae61f3d51f226dc905 under MIT terms.

## Install

1. Open Actions → Android APK in this repository.
2. Select a successful main run and download the open-emu-android artifact.
3. Extract app-debug.apk, transfer it to Android 6.0+ and allow installation from the chosen file manager if prompted.
4. Import a legally obtained, uncompressed Game Boy ROM using the system file picker. No game ROM or proprietary BIOS is included.

## Features
- Offline ROM import and persistent local library, deduplicated by SHA-256.
- DMG rendering, touch controls, D-pad/button key events, sound and mute.
- Battery/cartridge RAM snapshots on pause, exit and periodically while running. Use the game's own save menu first. The Save button flushes cartridge RAM, not a save state.
- Pauses when backgrounded; reopens the last game on launch (from cartridge save, not exact game position).

## Build locally
JDK 17, Gradle 8.9, Android SDK 35, NDK 28.2.13676358 and CMake 3.22.1.
Run gradle :app:assembleDebug from the root (no Gradle wrapper is included yet).
APK: app/build/outputs/apk/debug/app-debug.apk.

## Scope / limitations
Initial DMG-only implementation. Color-only games, GBA, ZIP archives, RTC cartridges, link cable, save states and analog controllers are not supported. Dual-mode cartridges run in monochrome when compatible. Pokémon Red/Blue/Yellow are intended targets; actual game compatibility and device performance need testing. Audio is best-effort at the moment. No commercial games are distributed. Debug APK signing is for development; builds across runners may use different keys, requiring uninstall (which deletes local saves). No cloud backup/export yet. Avoid reinstalling over valuable saves.

## Source notices
See app/src/main/cpp/vendor/peanut_gb.h and vendor/LICENSE (MiniGB APU). Upstream: https://github.com/deltabeard/Peanut-GB/tree/d0bcca771c83a2638c93a9ae61f3d51f226dc905.
