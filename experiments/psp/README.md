# Experimental internal PSP player

Open Emu has a development-only **single-APK ARM64** variant. The native
PPSSPP libretro core is packaged together with the JNI bridge and required
assets. It runs in a private app process, not another installed application.
The normal APK does not contain the core and never launches external PPSSPP.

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
gradle --no-daemon -PembeddedPsp=true :app:assembleDebug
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

## Distribution

PPSSPP is GPL-2.0-or-later; see its COPYING and LICENSE.TXT. The public
repository does not currently have an explicit license for all Open Emu
code. This workflow deliberately does not upload the experimental APK:
before distribution, the rights holder must determine the compatible
license and provide exact corresponding source and third-party notices.
No change to the project license is made by this experiment.

Upstream: https://github.com/hrydgard/ppsspp/tree/v1.19.3

## Download the integrated Android APK from GitHub Actions

The standard Android workflow publishes `open-emu-android-no-psp` and cannot play PSP games. For a downloadable integrated ARM64 APK, use Actions > Android APK with integrated PSP (ARM64) > Run workflow. Only the rights holder, after verifying the applicable third-party licenses, may enable `publish_gpl_apk`: this explicitly authorizes GPL-2.0-or-later distribution of the combined build. The workflow packages the license notice, corresponding source and APK together. Automatic push runs validate the combined package without distributing it. The APK uses the same optional signing secrets as the standard build. Without persistent signing, updating an existing APK may fail; back up before uninstalling. Install the `.apk` only; no external emulator app is needed. Native PSP runtime performance remains unverified.
