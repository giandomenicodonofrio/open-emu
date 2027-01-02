# Open Emu roadmap

Updated for v0.13.24 and experimental PS2 integration (develop). Code implementation is not device validation.

| Milestone | Scope | Status |
|---|---|---|
| v0.11.9 | Seven integrated cores, PSP analog, unified APK | CI verified |
| v0.12 | Performance & stability | Implementation complete; CI/device gate open |
| v0.13 | Universal player and advanced controls | In progress |
| v0.14 | PlayStation 2 integration | Experimental; build and device validation pending |
| Unscheduled track | Save states, quick saves, resume, rewind | Planned; retained |
| v0.15 | Library 2.0 | Planned |
| v0.16 | Data portability and PSP backups | Planned |
| v0.17 | Product design, localization, accessibility | In progress early (v0.13.3–0.13.7) |
| v0.18 | Distribution, signing, updates | In progress early (signing safeguards) |
| v0.19 | Public beta and compatibility testing | Planned |
| v1.0 | Stable public release | Planned |

## v0.12 checklist
- [x] v0.12.0: direct GLES presentation, editable overlay, readback fallback (CI verified; device test required)
- [x] v0.12.1: per-game 1x–4x internal rendering resolution, GPU downscale fallback (CI verified; device tests required)
- [ ] Vulkan feasibility and implementation if stable — v0.12.2 diagnostic + v0.12.3 opt-in PPSSPP Vulkan v1/v5 bridge implemented; CI verified; device validation pending, not marked stable
- [x] v0.12.4: Nintendo DS raw framebuffer, latest-frame presentation and asynchronous 48 kHz audio (CI verified; device tests required)
- [x] v0.12.5: unified seven-core performance monitor, input-to-sample proxy, thermal state, bounded local report (CI verified; device tests required)
- [ ] v0.12.6: extended host fixtures, JSON benchmark artifacts, session aggregates and compatibility protocol (CI verified); physical-device tests pending

Implementation: all six workstreams have code or test infrastructure. Vulkan and real-device stability are not certified. See [COMPATIBILITY.md](COMPATIBILITY.md).

Release gate: build succeeds, existing console regression tests pass, actual device validates video orientation, surface recreation, controls, speed and audio. No performance gain is asserted without measurements.

## v0.13 checklist
- [x] v0.13.0: shared player chrome, menu/action model, capability filtering and lifecycle policy (CI verified; device tests required)
- [x] v0.13.1: shared advanced layout toolbar, gestures, grid, alignment, undo/redo and reset (CI verified; device tests required)
- [x] v0.13.2: per-game touchscreen geometry and grid overrides, inherited console defaults, scope selection and retro backup (CI verified; device tests required)
- [ ] Configurable turbo and combinations
- [ ] PSP physical controller profiles and mapping
- [ ] Touch opacity and size controls

Separate native player ownership and PSP process isolation are intentional; full editor/settings parity is subsequent work. The v0.12 physical-device validation gate remains open.

## Product Design early track (v0.17 milestone)
- [x] Semantic dark design system foundation (v0.13.3 code; CI verified in v0.13.7; device verification pending)
- [x] Home redesign and four-destination navigation (v0.13.3 code; CI verified in v0.13.7; device verification pending)
- [x] Library redesign: persistent grid/list, cover tiles, console chips, search/sort and bounded initial results (v0.13.4 code; CI verified in v0.13.7; device verification pending)
- [x] Universal game detail redesign including PSP, capability-aware activity and saved progress, local PSP cover import (v0.13.5 code; CI verified in v0.13.7; device verification pending)
- [x] Player and settings redesign: grouped pause panel, settings rows, shared control appearance and PSP opacity (v0.13.6 code; CI verified in v0.13.7; device verification pending)
- [x] Motion and transitions: bounded UI entrances, explicit filter/mode feedback, reduced motion and system-scale guards (v0.13.7 code; CI verified in v0.13.7; device verification pending)
- [ ] Light/dark/system themes
- [ ] Italian/English localization
- [ ] Accessibility and controller navigation
- [ ] Tablet/foldable layouts

Product Design is intentionally pulled forward at the user's request. Universal Player remains 3/6 implemented; turbo, physical controller profiles and touch appearance are deferred, not abandoned. The previously proposed v0.13.3 turbo number is superseded by this monotonic product-design release. Future numbers follow actual release order. See [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md).

Build correction: v0.13.3 lint rejected the API 27 navigation-bar theme attribute in base resources. v0.13.6 uses version-qualified resources, without disabling lint or raising minSdk. Earlier design APKs require build verification.

## Engineering Foundation (priority track after v0.13.7 review)
- [x] v0.13.8: signing preflight, certificate pinning, DEV labelling, signature metadata and regression tests (code; CI pending)
- [ ] Owner configures persistent key/secrets and public certificate pin; verify two successive APKs and safe migration from prior debug installs
- [x] v0.13.9: user-prioritized pause dashboard and non-overlapping PSP default layout (CI verified; device pending)
- [ ] Next: complete PSP backup and migration
- [ ] Subsequent: fast CI and Android instrumented tests
- [ ] Subsequent: incremental MainActivity refactor
- [ ] Subsequent: typed shared game model
- [ ] Subsequent: dedicated retro emulation worker
- [ ] Resume product design and remaining player work after consolidation

The persistent signing gate remains open until the owner configures the key and upgrade compatibility is tested. Never uninstall an existing app before backing up and verifying PSP and retro data. Earlier debug APKs have different signing certificates.

- [x] v0.13.10: larger PSP separated controls and forgiving touch targets with nearest-control resolution (CI verified; device pending)

- [x] v0.13.11: mandatory separated control zones for all seven systems, DS touch isolation, safe custom layout projection and retro hit tolerance (CI verified; device pending)

- [x] v0.13.12: configurable editor precision, finer default, free movement within control lanes and universal touch feedback (CI verified v0.13.13; device pending)

Development policy: direct pushes to develop; main reserved for explicit release integration. Existing workflow push filter is main only. Manual dispatch is supported.

- [x] v0.13.13: shared precision nudge/resize, configurable side zones, touch margin and short-tap feedback duration, hit-target preview, scoped tuning and undo/redo (CI verified v0.13.13; device pending)

- [x] v0.13.14: adaptive central video enlargement, proportional side-control reflow, Max video and narrower rail range (develop; full CI/device pending). Turbo remains planned for a subsequent version.

- [x] v0.13.15: synchronized PSP short-tap input, immediate controller feedback and capability-aware quick save/load using slot 1 (develop; full CI/device pending).
- [ ] Next: PSP data protection, PSP/DS save states, retro worker and audio/frame pacing. Turbo deferred.

- [x] v0.13.16: shared asynchronous audio for all seven cores, bounded adaptive prebuffer, sample-rate-aware fades and pause generation isolation (develop; Android/device validation pending).
- [ ] Next: frame pacing and UI responsiveness, PSP data protection, PSP/DS save states. Turbo deferred.

- [x] v0.13.17: retro frame pacing policy, bounded catch-up, same-resolution refresh preference for all seven players, pacing diagnostics (develop; Android/device validation pending).
- [ ] Next: PSP data protection, PSP/DS save states, dedicated retro worker. Turbo deferred.

- [x] v0.13.18: Smart Touch Engine — bounded hit regions, per-pointer sticky buttons, slide transitions and directional hysteresis (CI verified v0.13.18; device pending).
- [ ] Next: adaptive theme and remaining Product Design, PSP data protection and save states. Turbo and skins deferred.

- [x] v0.13.19: optional floating D-pad/PSP analog, relative origin, configurable D-pad dead zone and safe visual placement (develop; full CI/device pending).
- [ ] Touch Experience next: haptic refinement, contact area, calibration, control laboratory, latency and ergonomic validation.

- [x] v0.13.20: differentiated native haptic events, Standard/Subtle/Off, optional release, 24ms rate limiting, per-layout persistence (develop; CI/device pending).
- [ ] Touch Experience next: bounded contact-area assistance, calibration, control laboratory, latency and ergonomic validation.

- [x] v0.13.21: optional bounded thumb contact assistance, exact-hit precedence, ambiguity rejection and per-layout persistence (develop; full CI/device pending).
- [ ] Touch Experience next: calibration, control laboratory, input latency and ergonomic validation.

- [x] v0.13.22: input latency optimization — unbuffered touch dispatch, cached hit geometry, reduced redundant PSP redraws, one-frame retro latch and publication-to-sample p95 diagnostics (develop; full CI/device pending).
- [ ] Touch Experience remaining: calibration, control laboratory and ergonomic validation. Calibration/lab deferred at user request.

- [x] v0.13.23: dedicated retro emulation worker, independent guest clock, latest-frame mailbox, serialized RAM access and DS stylus handoff (develop; full CI/device pending).
- [ ] Validate gameplay responsiveness, pause/save/restore and DS video on hardware before expanding scope. Calibration/lab remain deferred.

- [x] v0.13.24: preserve control geometry during video enlargement and Max video; reclaim unused space only, otherwise cap at available central area (develop; full CI/device pending).

## v0.14 — PlayStation 2 integration (develop)
- [ ] v0.14.0: isolated ARMSX2 ARM64 build and device loader probe. Recipe, static checks and test fixtures implemented; actual build/loading pending.
- [ ] v0.14.1: dedicated JNI/Libretro bridge and isolated process. Shared ABI loader, init/deinit callback diagnostic, synthetic fixtures, private :ps2 activity and opt-in debug-only packaging implemented. Real core build/device validation and gameplay callbacks still pending.
- [ ] v0.14.2: retail ROM0 structural validation, private deduplicated BIOS inventory, manual/automatic selection, active firmware staging, pinned resource packaging and safe extraction implemented; host/device validation and real firmware boot pending.
- [ ] v0.14.3: ISO/CHD import and storage. Private streaming import, SHA-256 deduplication, header screening and local PS2 game chooser implemented; unified library and device checks pending.
- [ ] v0.14.4: GPU context and dynamic presentation. EGL/GLES 3.1+ offscreen boot probe, hardware frames and interactive SurfaceView with aspect-fit implemented; real build/device validation and Vulkan pending.
- [ ] v0.14.5: DualShock 2 virtual controller. Initial 16 buttons and two analog sticks implemented; calibration, multitouch and device validation pending.
- [ ] v0.14.6: Smart Touch and physical controller. Initial Android gamepad mapping, analog deadzones, trigger/hat support, independent touch/physical sources and disconnect reset implemented; remapping and Smart Touch integration pending.
- [ ] v0.14.7: audio and timing. Initial AAudio stereo 48 kHz nonblocking output implemented; pacing, underrun and device validation pending.
- [ ] v0.14.8: shared core-managed memory card directory, raw 8 MiB slot import/export and local backup on replacement implemented; persistence and hardware validation pending.
- [ ] v0.14.9: quick save/load on native owner thread, atomic CRC-protected state, per-disc/BIOS/core isolation and UI implemented; multi-slot/resume and real roundtrip pending.
- [ ] v0.14.10: graphics settings, v0.14.11: thermal/performance, v0.14.12: compatibility.
- [ ] v0.14.13: combined experimental eight-core APK pipeline, original app ID, version 0.14.0-experimental, PS2 Home tile and native ZIP gate implemented. Actual build, full license audit and device verification pending.

## ROM providers (parallel experimental track)
- [ ] Provider interface and offline CoolROM PS2 snapshot metadata adapter implemented; actual listing unavailable, live scraping not verified or enabled.
- [ ] Authorized HTTPS ISO/CHD acquisition, SHA-256, structural screening and export implemented; host fixtures and Android/device checks pending.
- [ ] Store: bottom navigation entry, persistent local or user-configured HTTPS publisher feed, searchable catalog, titled verified downloads, direct move into private PS2 library implemented. Host/Android validation pending; no bundled live catalog, background queue or other-console downloads yet.

- [ ] CoolROM foreground public catalog refresh and direct-disc link recognition implemented with policy gate and cached fallback. Live site compatibility and actual authorized file transfer remain unverified.

### Store roadmap (independent versions)
- [ ] Store 0.1.0: provider foundation; current single adapter and interface.
- [ ] Store 0.2.0: discovery/access. Italian homepage MHTML supplied by user (2027-01-01); discovery parser passed local Java test on that page. Distinguishes ROM vs emulator category links; among supported systems PSP and PS2 ROM categories listed. Live robots/catalog access still pending.
- [ ] Store 0.3.0: multi-system catalog. Eight platform IDs, console-specific parsing, separate caches, Store grid and selector implemented. Refresh now discovers categories from the public homepage before requesting a listed catalog. Snapshot coverage is not live availability; real catalog-page fixtures pending.
- [ ] Store 0.4.0: catalog scraping, observed pagination and metadata normalization.
- [ ] Store 0.5.0: local SQLite metadata index implemented; transactional incremental page merge, provider/platform identity, latest-page HTML cache seeding, bounded retention (10,000 entries per provider/console). Android validation pending.
- [ ] Store 0.6.0: offline global metadata search implemented with provider/console filters, normalized Unicode title search, debounced worker queries and paginated results. No live search, genre/region filters or full-catalog guarantee; Android validation pending.
- [ ] Store 0.7.0: details and artwork.
- [ ] Store 0.8.0: authorized download integration.
- [ ] Store 0.9.0: download engine 2.0.
- [ ] Store 0.10.0: safe archive processing.
- [ ] Store 0.11.0: universal ROM identification.
- [ ] Store 0.12.0: universal library routing.
- [ ] Store 0.13.0: persistent foreground-service queue for authorized transfers; Android notification, serial execution, cancellation, retry, interruption recovery and verified-file navigation implemented. Device/CI validation pending; byte-range resume not implemented.
- [ ] Store 0.14.0: product experience.
- [ ] Store 0.15.0: quality and compatibility.
- [ ] Store 1.0.0: verified release.

### PS2 release gate (required before next main merge for PS2)
- [ ] Manually run Android APK workflow on develop with ps2_core_only=true; pass host tests, ARM64 build and ELF checks.
- [ ] Real device: successful dlopen, init/deinit, BIOS preparation and ISO/CHD boot with hardware frames (not Null GS).
- [ ] Interactive Android player: visible output, lifecycle, audio, DS2 controls, game library and persistence.
- [ ] Audit licenses and exact corresponding source, include PS2 in standard ARM64 APK, verify ZIP contents and device regression tests. No stable release declared before these gates. Combined experimental build intended for device testing only.

## Store dual-provider increment
- [ ] ROMsGames adapter: homepage mapping for eight systems, GBA-derived card parser, artwork reference, next-page link recognition, detail title parser, provider switcher, isolated cache per provider/system and foreground policy-gated requests implemented. Actual Android/live validation, other catalog structures and universal authorized download/import pending.

- [ ] Store 0.8–0.12 increment: eight-platform authorized direct HTTPS and publisher feeds, per-console download namespaces, header checks, cartridge ZIP screening through existing staged importer, canonical cartridge library install, private PSP content URI and existing PS2 adoption. Provider-specific commercial download resolution is not enabled. Host/Android verification pending; PSP/PS2 archives and background queue not implemented.

- [ ] Universal Store hardening: PSP size ceiling, ZIP space reserve, cancellation during staging, private PSP canonical path and deletion checks, variant-safe cartridge title metadata. Added synthetic regression assertions; CI and device tests pending.

- [ ] Store queue increment: private bounded persistent queue, service independent of catalog screen, notification and queue UI, explicit retry from start and manual library import. No automatic provider download resolution or unattended restart. Synthetic queue state test added; Android and host tests pending.

- [ ] Store catalog index increment: existing HTML snapshots migrate lazily on search; previously observed pages remain searchable after visiting other pages. Stale metadata is explicitly labeled, not treated as verified availability. No new provider download integration. Host normalization fixture and Android checks pending.

- [ ] Store 0.7 detail increment: dedicated metadata screen, GBA-observed region/language, size, rating and count parsing, explicit public refresh and exact indexed detail link; additive SQLite v1→v2 migration. Older entries require refresh. No automatic artwork retrieval or verified provider downloads. Host/Android validation pending.

- [ ] Store 0.7 artwork increment: observed ROMsGames cover CDN allowlist, explicit policy-gated JPEG fetch, private bounded cache, sampled decoding, placeholders and offline thumbnails in global search. All 36 GBA cover references match observed CDN path; live image access, rights and Android validation pending. CoolROM artwork layout not yet observed.

- [ ] Artwork hardening: add PNG path observed in supplied ROMsGames detail snapshot, MIME-specific validation, preserve existing JPEG cache filenames, cancel pending artwork tasks on activity destruction. Device tests pending.


## PS2 dual-core experiment (v0.15)
- [ ] v0.15.0: pin Play! upstream, build ARM64 Libretro core with its upstream toolchain, static 16 KiB ELF and export gates, manual PS2-only CI job, explicit dual-core loader identity and synthetic regression tests. Source implemented; actual build pending.
- [ ] v0.15.1: core selection and packaging, license inventory and independent data paths. Do not select an unvalidated core for gameplay.
- [ ] v0.15.2: no-BIOS initialization and first-frame boot on actual Android device. Play! uses HLE; no external BIOS is supported.
- [ ] v0.15.3: GLES depth attachment / context negotiation, 44.1 kHz audio, frame pacing, DS2 input and teardown.
- [ ] v0.15.4: automatic HLE selection when no BIOS is available and per-game core override.
- [ ] v0.15.5: independent memory cards and save states, migration policy.
- [ ] v0.15.6: compatibility and performance device matrix; package both cores after all gates pass.

- [ ] Play! build hardening: clean recursive gitlink checkout, disable optional S3 disc backend, hash license and recursive revision manifest in verification report. No change to ARMSX2 or normal APK build.

- [ ] v0.15.1 core manager increment: debug-only Play! bundle opt-in and SHA-256 gates, separate private paths, explicit native identity diagnostic, BIOS readiness display and ARMSX2 launch gating. Play! init/boot and automatic runtime selection not enabled. Host/Android checks pending.

- [ ] v0.15.2 HLE offscreen boot gate: explicit Play! core, scoped private Android storage, GLES 3.2 depth target, imported ISO/CHD, neutral input and discarded audio, 180 retro_run calls / 3 hardware-frame callbacks, separate JNI and hub diagnostic. Native calls may block; no on-device result yet. Existing ARMSX2 gameplay path unchanged.

- [ ] v0.15.3 experimental Play! on-screen player: explicit engine launch, shared fixed-size DS2 controls, GLES 3.2 depth surface, 44.1 kHz stereo AAudio, nominal monotonic pacing, session tokens and teardown. Quick states disabled for Play!. Local diagnostic build only; native/Android and device verification pending.

- [ ] v0.15.4 core selection: automatic BIOS-aware resolver, per-disc persisted override with atomic storage, explicit one-session launch, no fallback on unavailable explicit choice, fresh inventory check and selection status in hub. Play! remains restricted to opt-in experimental APK; runtime and Android validation pending.

- [ ] v0.15.5 Play! directory-card management: isolated mc0/mc1, slot-specific ZIP export and staged restore, bounded paths/entries/bytes, retained previous snapshot and interrupted-restore recovery. Quick states remain disabled pending synchronized VM/GS serialization (upstream Libretro implementation directly accesses VM state). Device validation pending.

- [ ] v0.15.6 dual-core APK packaging: manual dual_ps2 CI option, Play! stripped ELF and SHA-256 APK gate, source/notice archives, versionCode 62 dual experimental distribution, existing eight-core default retained. Compile/device testing and full linked-license audit pending; quick states remain disabled.

- [ ] v0.15.6 delivery increment: nine-core APK default on main (after explicit merge), manual eight-core diagnostic fallback, fail-fast Play! build before ARMSX2, strict packaged ABI/inventory/pin checks and synthetic regression coverage. Actual compilation, install, boot, license and device validation pending. Quick states remain disabled.

- [ ] PS2 usability hotfix: library-first screen, visible working/status and import bytes, explicit empty-library import prompt, collapsible BIOS/diagnostics, direct game launch and copyable errors, automatic first player start. No claim of device boot success.

- [ ] Correct global optical-disc import: bounded ISO9660 root inspection distinguishes PSP_GAME/UMD_DATA.BIN, PS2 SYSTEM.CNF BOOT2 and PS1 BOOT; unknown images are refused rather than mislabeled. PS2 ISO/CHD imports route to PS2 library; reimport of the same external URI repairs a mistaken PSP link after successful copy. Direct PS2 and Store ISO checks share policy. CHD remains explicitly PS2 by supported platform, not content identity. Synthetic tests added; device validation pending.
