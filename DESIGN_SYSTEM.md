# Open Emu — Product Design v1
Initial dark foundation, implemented in v0.13.3.

## Principles
- Play first. Latest game before systems or settings. Never claim a resumable state that is unavailable.
- Local-first. No storefront, ads, account requirement or ROM downloads.
- Consistency. Seven systems, one navigation model. Technical details remain discoverable rather than dominating the home.
- Calm contrast. Dark graphite surfaces, restrained per-system accents, one primary action.

## Tokens
| Role | Value |
|---|---|
| Background | #101217 |
| Surface | #191D25 |
| Elevated | #242A35 |
| Border | #303845 |
| Primary text | #F3F5FA |
| Secondary text | #AEB8C9 |
| Accent | #B5CAFF |
| On accent | #101A30 |
| Danger | #FFB4AD |

Spacing: 4 / 8 / 12 / 16 / 20 / 24 dp. Card radius 16 dp, control radius 12 dp. Primary typography: native sans-serif, page title 30 sp, section 20 sp, body 15 sp, secondary 13 sp. Minimum target baseline 48 dp, responsive wrapping and system font scaling. Host test checks token contrast >= 4.5:1 for normal text on intended surfaces; it is not a full accessibility audit.

## Navigation
Home: last opened title (real live resume only when retro core still loaded), recent titles, game count, systems. Library: search, filter, sort, open. Favorites: filtered library. Settings: gameplay, storage, diagnostics, about. Back from player opens player menu; returning from details preserves existing navigation. PSP recent uses last opened timestamp, not tracked duration.

## Implementation
- DesignTokens.java: semantic tokens and contrast checks.
- ProductUi.java: rounded native buttons, ripple states, typography and vector navigation icons.
- OpenEmuTheme: dark system theme with unified accent.
- Shared player menu and editor primitives reuse the foundation.
- Existing native Views and core boundaries remain unchanged; no new dependencies.
- Existing cover images only; missing artwork uses console labels, not invented covers.

## Validation checklist
Test empty and populated home, PSP and retro recent entries, favorite filters, settings/backup navigation, Back, return from PSP, rotated player, 320dp width, large font scaling and screen reader. Check focus and controller navigation manually. Full adaptive layout, light mode, localization and motion are subsequent milestones.

## Library components (v0.13.4)
Grid: 3:4 cover, two-line title, system label, independent 48dp favorite/options actions. List: 56×72dp artwork, title and metadata, identical actions. Cards share the same implementation for retro and PSP. Responsive 1–5 columns, minimum 132dp card width where possible, 8dp gaps. A horizontal chip strip preserves search and favorites scope. Sort dialog uses existing library ordering; PSP has no measured play time yet. Grid/list preference persists locally. Results render in increments of 48. Missing art uses console labels; no network or new cover source. Validate narrow widths, fonts, touch actions, rotation/split screen, filtering and return navigation on device.

## Game details (v0.13.5)
A shared detail page replaces the PSP-only options dialog. Hero: 3:4 cover, console, game title, storage status, one Play/Resume action and favorite. Sections: Activity, Saved progress, Gameplay, Appearance and Library. Only real live retro sessions say Resume; PSP shows last-opened and requested renderer with fallback note, no fabricated play time or state slots. PSP file permission and embedded-core availability gate the primary action. PSP artwork is locally imported using the same bounded decode/resize process, kept by URI hash, not yet in backup. Destructive removal remains confirmed, preserves saved progress. Device checks: back navigation to filtered library, PSP return, favorite toggle, picker cancellation/import, permission revoked, no unsupported state claims.

## Player and settings (v0.13.6)
Pause panel groups existing capabilities into Session, Controls, Audio & video, Diagnostics and Library. Resume is the primary action, exit is separated. All sections scroll in landscape. Shared ControlAppearance defines fill, outline and pressed labels; PSP d-pad direction feedback and opacity are added without changing hitboxes. SettingsUi standardizes descriptive rows and forms. PSP opacity is console-wide, not a per-game style profile. Theme navigation bar attribute is API-qualified (27+), preserving API 23 support. Actual device usability and contrast over game imagery need manual checks.

## Motion tokens (v0.13.7)
Page 180ms / 8dp; panel 160ms / 6dp; explicit result switch 120ms / fade only. Decelerating entrance, no staggered grids or blocking exits. Navigation remains immediate and native ripple feedback stays intact. No animation on initial or same-route rendering, on individual search characters, or on entering/leaving active gameplay. Settings > Appearance > Reduce motion disables custom transitions and passes the preference to PSP via launch intent. Android animation scales and animator enablement are checked before custom motion. Device checks: rapid tab changes, repeated back, switch list/grid/filter, open/dismiss pause and editor, system animation off, app reduction toggle, low-end hardware. Platform-native dialog/window effects outside the custom pause panel are still governed by Android.

## Player Focus (v0.13.9)
Pause dashboard uses compact Quick, Controls, Audio/video and Advanced tabs; Resume and Library remain pinned outside the scrollable options. PSP separated mode keeps a centered 480:272 video between dedicated control rails and leaves clearance for the pause button. Hide controls increases display area. Custom/overlay mode is explicit; prior geometry is retained on upgrade. Editor starts from the separated geometry and allows intentional overrides. Default geometry, software drawing, GPU surface bounds and hit testing share one policy. Validate touch ergonomics, different landscape ratios, SurfaceTexture resize (especially experimental Vulkan), hidden controls and custom-layout migration on hardware.

## PSP touch precision (v0.13.10)
Separated controls use larger visual geometry while keeping the same video region. Touch slop is independent of drawing: up to 6dp, capped at 25% of the smaller control dimension. Exact hits win, then shortest distance to the visible target, then center distance. One control per pointer; intentional multitouch and directional diagonals remain supported. No input starts on the separated video or reserved pause area. Existing custom layouts retain their sizes; the editor remains exact. Test on hardware with small screens, rapid button changes and analog-plus-face combinations.

## Universal separated player (v0.13.11)
Non-overlap is a mandatory invariant, not an optional PSP mode. Video is centered; game controls stay within dedicated side lanes and use the same projected geometry for drawing and hit detection. DS adapts its two central screen cells to available aspect ratio. Retro control margin up to 6dp is clipped to assigned side lanes. New separated_ preference namespace leaves legacy geometry intact but inactive, including old overlay layouts. Editor can resize displays about their slot centers and move/resize buttons within their designated side. New games default to landscape; existing orientation preferences remain, including narrow portrait. Actual ergonomic and device checks pending.

## Precision editing and touch feedback (v0.13.12)
Grid options: 20 / 50 / 100 / 200 subdivisions per axis (5 / 2 / 1 / 0.5%); 0 disables snap. Default 100; old snap=false remains free. Fine guides are visually subdued. Saved profile scope includes resolution; previous layout format and hard video/side boundaries stay intact. Touch feedback acknowledges new digital presses with a minimum 75ms visual flash and optional native Android haptics, not a held-frame repetition. PSP stick capture has native haptics; the visible stick still tracks its actual input. Visual feedback is independent of the game input mask and reset on lifecycle/input clear. Device tests needed for vibration availability, fast taps, precision drag, orientation and persistence.

## Advanced control customization (v0.13.13)
Precision dialog: one dp movement in any direction (controls only), size +/-2%, fit selected item to its zone. Tuning dialog: side zone width 80–125% of adaptive default, 0–12dp hit margin with existing proportional cap, visual flash 0–150ms (held highlight remains). Green guides show approximate expanded target boundaries clipped to side zones, not a simultaneous multi-hit area. Tuning persists in the selected game or console layout scope, participates in undo/redo and is discarded on Cancel. Existing geometry is preserved; use Fit to exploit a larger video zone. PSP and retro both use the same rail width policy. Device verification and complete Android build remain pending.

## Adaptive video enlargement (v0.13.14)
Enlarging a selected display past its current slot grows the video by reducing rail width as needed, down to 50% of the adaptive baseline. The planner searches for the widest rails that fit the requested video; for an impossible request it chooses the greatest achievable video capacity, accounting for pause clearance and DS dual-screen arrangement. Max video is the first toolbar action and fits both DS displays. Side controls retain their relative horizontal positions and scale down proportionally on compression, with existing size limits. No video overlap; tradeoff is smaller controls. Changes are undoable and scoped to the saved layout. Validate usability on device.

## Smart Touch Engine (v0.13.18)
Touch acquisition uses nearest visible shape within a bounded tolerance (configured margin plus up to 8dp, capped at 60% of the smaller target dimension). Retention adds up to 8dp, capped at 30% of the smaller dimension. Exact intentional hits switch immediately; ambiguous gaps favor the current target. D-pad uses separate enter/exit thresholds. Every finger owns its own state; no extra button from a single digital pointer except intentional D-pad diagonals. No digital activation from central video, reserved pause area or across lanes. Analog capture stays independent; DS lower display retains stylus ownership. Existing 0–12dp setting and persisted layout format are retained. Verify thumb ergonomics and fast taps on devices.

## Floating directional controls (v0.13.19)
In Tuning, enable Floating D-pad or PSP Floating analog independently. Initial acquisition still uses Smart Touch; contact sets a neutral origin. D-pad capture is exclusive, remains directional until up/cancel, and neutralizes outside its original lane. The analog uses existing radial response and retains ownership outside the visual circle. Visual translation is clipped to the lane and falls back to the original base if another control would be covered. D-pad dead zone 5–20%, exit threshold 65% of enter. Existing fixed settings are unchanged. Extended tuning strings remain backward-readable by the new app; older APKs may fall back to defaults for these profiles.

## Touch haptics (v0.13.20)
New press or analog capture: native virtual-key click; slide/direction transition: lighter native clock tick. Subtle uses ticks only; Off suppresses gameplay haptics. Optional release applies only to actual pointer-up with removed input or analog release. No continuous vibration, 24ms minimum inter-event interval, no input delay. Console haptic toggle remains the master switch; native Android settings respected. Test feedback button previews the selected press effect using Android settings. Persist per layout scope, including undo; old tuning formats continue to load. Device vibration intensity and effect support depend on hardware.

## Thumb contact assistance (v0.13.21)
Optional Tuning switch, default off. Sample finger minor/major contact diameter in pixels on down; invalid reports fall back to point-only selection. Use a conservative circular proxy rather than a full ellipse, adding at most 6dp and 20% of the smaller target dimension, only for face buttons and nonzero forgiveness. Existing selection and hysteresis take priority; assisted candidates must be separated by at least 2dp in distance. Contact allowance is fixed per pointer until release/reset. No chords or expanded directional capture. Editor outlines show baseline geometry, not device-dependent contact assistance. Verify Android driver reporting and user ergonomics before changing defaults.

## Input latency (v0.13.22)
Gameplay requests unbuffered touch events on initial down; editor retains normal dispatch. Cached static hit geometry is discarded at layout/size/profile/reset boundaries; floating visuals do not change target acquisition geometry. PSP avoids invalidating the pad when static input is unchanged. Retro latch guarantees one sample for a missed short tap and no extra held samples once observed; PSP retains its two-call safety policy. Existing haptic/visual flash independent of actual emulation input. The performance report measures oldest pending publication to frontend sample with mean and bucketed p95, not actual input-to-photon or Android delivery latency. Device measurements needed.

## Video resize invariant (v0.13.24)
Supersedes automatic control compaction in v0.13.14. A video resize gesture or Max video may narrow the reserved rails only if every control projects to the same size and center. No button geometry is rewritten. Explicit manual Tuning side-zone width changes remain a separate operation and can reflow controls. Preserve original video aspect, game/console profile and undo. Previously saved layouts are not automatically expanded. Device tests needed.

Video enlargement additionally preserves existing inward hit/retention clearance. When a floating directional control is enabled, rails remain fixed during video resizing to preserve its available movement region.
