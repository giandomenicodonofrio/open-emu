# Open Emu compatibility and stability — v0.12.6
This matrix tracks **evidence**, not theoretical core compatibility. A successful build or synthetic fixture does not establish commercial game compatibility. No ROMs are distributed. Use legally obtained test software.

| System | Automated host fixture | Extended guest steps per CI run | Device status |
|---|---|---:|---|
| GB | Peanut-GB synthetic loop, state and RAM | 600 | Earlier basic play reported; v0.12.6 pending |
| GBC | SameBoy synthetic input, RTC, state, battery | 600 | Earlier basic play reported; v0.12.6 pending |
| GBA | mGBA synthetic input, audio, state, battery | 600 | Pending |
| NDS | SkyEmu synthetic ROM, dual RGBA/ARGB, touch, close/reopen | 180 | Pending |
| NES | Binjnes synthetic input, battery, state | 600 | Pending |
| SNES | LakeSnes synthetic input, battery, state | 600 | Pending |
| PSP | Synthetic libretro bridge only, 3 open/close cycles, wrong-thread rejection, guest time, audio and video | 3600 | Dante's Inferno (Italy) ran on earlier v0.11.x; timing/audio/controls and new renderers need retest |
| PSP Vulkan | Negotiation policy and package compilation; opt-in driver diagnostic | — | No verified gameplay; experimental |

## CI artifacts
- `open-emu-psp-bridge-benchmark`: JSON report for fake-core bridge only.
- `open-emu-native-benchmarks`: one JSON per six native fixtures. Includes exact source SHA, completed steps, CPU time for the extended loop, full process wall time, peak child RSS and status. Timeout or missing result marker fails the job. Host timing is not Android FPS; compare on similar runner hardware and never compare fake PSP with real cores.
- `open-emu-android`: single ARM64 APK only after the required tests and build pass.

## Device release gate
Record app version, device model, Android API, renderer, internal resolution, game/version and result. Run each core for at least 15 minutes and PSP/DS for 30 minutes at normal speed (1x). For each run:
1. Cold launch and resume; check colors and orientation, controls, rapid taps and controller disconnect/reconnect.
2. Pause/resume, background/foreground, edit layout and rotate where supported. PSP Vulkan may require a restart on surface recreation; record as limitation, not pass.
3. Save in-game, close and reopen; test save states only on systems that support them. Never overwrite the sole valuable save for a test.
4. Enable Performance stats. At end copy Performance report; record actual speed, output FPS, audio gaps/drops, thermal state, session summary and any crash. Confirm game speed subjectively too; no fixed FPS requirement for games designed for 30 fps.
5. For PSP test OpenGL 1x first, then 2x/3x/4x separately; run Vulkan diagnostic before experimental Vulkan 1x. Record each renderer separately. For DS verify top/bottom colors, touch edges and continuous audio.
6. Mark pass/fail/blocked with reproducible steps. A synthetic pass cannot replace this gate.

Suggested criteria at 1x: no crash, no lost save, correct input and video, no sustained audible glitches, no sustained speed deviation outside 95–105% (exclude boot/menus/pause and intentional speed changes). Record any thermal throttling; these are investigation thresholds, not universal hardware guarantees.

## Result template
```text
Version / commit:
Device / Android:
Console / game (optional in shared report):
Renderer / resolution:
Duration at 1x:
Launch / video / controls / audio:
Pause / background / resume:
Save / reopen:
Performance summary:
Outcome (pass/fail/blocked):
Reproduction steps:
```
