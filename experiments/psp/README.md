# Experimental internal PSP bridge

This is a development-only first stage, **not an integrated Android PSP player**.
The production APK still opens PSP titles through the external PPSSPP application.

The bridge uses the official libretro ABI from PPSSPP v1.19.3. It negotiates
software rendering at 480x272, the interpreter, native full-path loading,
digital buttons and signed analog input, stereo PCM callbacks, and separate
system/save directories. The bridge deliberately does not advertise GPU/VFS
interfaces it has not implemented. Run all calls on a single emulation thread.

The separate PSP native workflow builds PPSSPP from upstream source and its
pinned submodules for Android arm64-v8a, compiles the bridge probe with the NDK,
and exercises the ABI on Linux against a small synthetic fixture. The fixture
does not emulate any game and is not evidence of PSP compatibility. Cross
compilation is not an Android runtime test. No binaries from this experiment
are uploaded or included in the normal APK.

Before enabling a native player:
1. Validate build and real-core initialization/run on Android with a legally
   distributable PSP homebrew test. The probe accepts an optional full-path ELF.
   Provide the upstream assets in SYSTEM_DIR/PPSSPP and writable SAVE_DIR.
2. Implement EGL/OpenGL ES hardware context and lifecycle on an emulation
   thread, then direct texture presentation instead of CPU framebuffer copies.
3. Add a PSP-specific player with analog overlay, hardware mapping, audio
   buffering, pause/background handling, full-path SAF staging and save data.
4. Resolve GPL-2.0-or-later distribution obligations for the combined app,
   third-party notices, exact corresponding source and build scripts before
   shipping. No license change or GPL binary distribution is performed here.

Upstream: https://github.com/hrydgard/ppsspp/tree/v1.19.3
License: see upstream COPYING and LICENSE.TXT. No proprietary BIOS or games.
