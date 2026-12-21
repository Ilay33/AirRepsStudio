# AirReps Studio product parity

The AirReps Studio website and repository remain the source of truth for
product capabilities, flows, support claims, and terminology. The native
visual blueprint changed to AirReps-iOS v0.1.0 (`ac937d0...`); it does not
replace the site's product direction. FlyEQ remains the Android technical
foundation. The source priority is recorded in the user's product brief.

Local product reference: `references/airreps-studio` at
`872b953fbfc76db5c73b30b204224bdcc3b018c2`.

Live-site verification status: **unverified**. The IntelliJ agent browser was
denied access to `studio.airpodsreplicas.com`; current live flows and visuals
still need direct comparison. Repository-derived product notes must not be
reported as live-site verification.

| Product area | Android status | Notes |
| --- | --- | --- |
| Disconnected home | Implemented, initial visual pass | Connect uses the existing app start/permission flow. Show all devices opens Android Bluetooth settings. Copy and safety notes are adapted from the iOS visual reference; confirm exact site terminology/flow after live access. |
| Connected Controls | Implemented, initial visual pass | Uses the same Pro-style bud/case assets as the approved iOS reference and shows separate L/R/case battery rings with per-part charging where known. Unknown or out-of-range values are dimmed with a dash. Airoha/RACE provides all three session values; Huilian/HR are not yet integrated into the active dashboard state and therefore remain unknown. |
| Native visual system | Implemented, initial visual pass | Compose colors, aura, rounded mark, rings, capsules, and floating navigation follow iOS v0.1.0. Details are in `DESIGN_TOKENS.md`. |
| EQ | Existing engine wired and restyled | Presets, custom filters, slots, edit/share/import/gallery, and Find My Sound use the retained FlyEQ engine. The screen now has a teal active-EQ/response-curve summary. Studio `AIRREPS-EQ1:` import/export is supported; a local-output Sound Check Lab is available. |
| Find My Buds | Unavailable unless already supported | Current Android Airoha driver does not expose a verified find command; the screen reports unavailable and sends no command. |
| Identity | Read-only first pass | Device/model/chip/firmware/build and access tier when reported, read-only diagnostic export, and packet log. Serial is explicitly unavailable because this driver has no verified serial read. Identity writes remain absent. |
| Advanced | Existing guarded settings in the iOS palette, plus diagnostics export and packet-log entry | Diagnostics calls the existing read-only exporter; packet log opens the existing event view. Settings remain on existing `BudsSession` allowlists. No new commands or firmware flashing. |
| Widget and Quick Settings | Implemented with Android system-surface limits | Glance widget and tile now present independent L/R/case battery values (unknown remains a dash), last-known offline readings, and AirReps Studio styling. The widget keeps EQ curve/preset actions; the tile keeps guarded noise-mode cycling. Launcher/SystemUI host rendering prevents in-app live backdrop blur. Emulator capture: `artifacts/screenshots/widget-quick-settings.png`. |
| Connection/chipset detection | Partial, read-only probes | TigerBuilder/Airoha production flow uses `EarbudTransport` through `SppLink`; `BudsSession` remains the sole protocol/request owner. Huilian's read-only probe is gated by positive SPP and AAP identifiers; HR requires a guarded status response containing `CB=`. Neither family has normal controls enabled, and both remain hardware-unverified. BES GATT stays read-only and separate. |
| Firmware | Missing / disabled | No flashing enabled. Add only after model/chip/checksum/battery/recovery safeguards and physical interruption testing. |
| Reconnect/background | Partial, app-resume and system action coverage | `SppLink` listens for adapter and audio-profile events and retries with bounded backoff; activity resume restarts it after process recreation. Widget/tile actions use the existing short connected-device foreground service. No persistent always-on service is promised. Emulator-only verification; Xiaomi and physical-earbud behavior remain unverified. |

## Remaining parity work

1. Verify site screen/flow terminology and product details when live site access
   or screenshots are available; this pass is a visual implementation based on
   the approved iOS direction, not proof of live-site parity.
2. Add explicit model selection/list flow only after verifying the site flow and
   connecting it safely to the Android device picker.
3. Validate TigerBuilder SPP reconnect and command/read-back behavior on
   physical hardware; BES GATT remains read-only pending evidence.
4. Validate Huilian and HR read-only probes and transport behavior on physical
   hardware before adding control operations. The probes are gated and
   serialized by `BudsSession`; they do not establish hardware support.
5. Calibrate Sound Check Lab with physical earbuds if it is meant to measure
   them; current output uses the phone speaker/headphones only. Confirm Studio
   share-code compatibility against live-site examples when available; the
   encoder is based on the pinned repository format.
6. Expand identity/diagnostics only with verified read paths and keep any
   persistent identity operation behind read-before-write verification and
   command allowlists.
7. Add firmware flashing last.

## Visual verification

Phone emulator screenshots are captured under `artifacts/screenshots/` for the
disconnected and debug-simulated connected states. These are Android layout
checks against the iOS visual reference; they do not represent hardware
verification. The connected screenshot uses the app's existing debug simulator
and does not send Bluetooth traffic.

## EQ tab increment

The first EQ pass keeps the proven engine and flows, adds the active-preset/curve summary, and applies the AirReps-iOS teal/black palette to the retained Compose screen. Custom response curves are calculated from local filter settings. A stock curve is shown only when the device supplies supported response data; placeholder/demo data does not claim a measured curve. `AIRREPS-EQ1:` share-code parsing and preview were already present and are covered by shared fixture tests. No protocol/session behavior changed. Screenshot: `artifacts/screenshots/eq-studio.png`. Build/test was emulator/simulator validation only; physical EQ writes are unverified. Live site access remains unverified.

## Identity tab increment

The Identity tab now presents device name/model/chip/firmware/build and command access as read-only metadata, and links to the existing diagnostic exporter and packet log. No serial query exists in the verified Android driver, so serial is labeled unavailable. There are no write controls. Screenshot: `artifacts/screenshots/identity-studio.png`, captured in debug simulation. Physical-device identity reads and site flow parity remain unverified.

## Advanced tab increment

The existing settings path is now presented within the approved iOS-derived palette. Its Diagnostics section links to the existing read-only diagnostic report and packet log. No protocol behavior or allowlists changed; firmware flashing remains absent. Screenshot: `artifacts/screenshots/advanced-studio.png`, captured in debug simulation. Live-site flow parity and physical-device behavior remain unverified.

## Read-only multi-protocol session increment

Huilian and HR read probes now run through the shared `BudsSession` request mutex and transport boundary. Huilian requires both positive SDP service identifiers before opening RFCOMM and uses only the existing four read allowlist entries. HR is considered identified only after the guarded status response includes `CB=`. This is repository-derived support, not physical-hardware validation; no normal Huilian/HR controls are enabled. BES GATT remains separate and read-only.

## Sound Check Lab and EQ share-code increment

The Sound Check Lab produces phone-local audio only: tone, left/right channel, log sweep, or noise; it does not measure earbud output or issue Bluetooth commands. Its safe-gain and logarithmic sweep math follows the pinned Studio browser implementation. EQ export supports the repository's `AIRREPS-EQ1:` JSON/Base64 form in addition to FlyEQ's format. An emulator capture is at `artifacts/screenshots/soundcheck-lab.png`. Physical calibration and live-site comparison remain open.

## Controls completeness increment

The connected Controls screen now presents the guarded Airoha settings for ANC filter, wind reduction/sensitivity, conversation awareness, wear detection, press sensitivity/timing, end-call action, and supported head tracking. Selection is capability-gated and requires a recognized current setting; unsupported sentinels remain dimmed. Each action still runs through `BudsSession` for its allowlist, chip verification, serialized transaction, and read-back checks. Screenshot: `artifacts/screenshots/controls-completeness.png`. Android emulator validation passed; physical-device behavior and live-site comparison remain unverified. Huilian/HR remain read-only.


## Advanced diagnostics increment

The Advanced packet log now has event-direction filters, case-insensitive search over redacted text, and a share/export action. Its session summary is read-only and hides the device name. Export omits packet bytes and masks labeled serial/address fields plus standalone Bluetooth addresses. The screen is based on the repository’s event-log/diagnostic purpose; exact live-site presentation could not be independently verified. Emulator screenshot: `artifacts/screenshots/advanced-diagnostics-log.png`.

## Settings and language increment

Implemented the globe entry from disconnected and connected Controls as a Settings destination. The screen reuses the current Liquid Glass palette and offers app-language selection, appearance selection, and upstream credits/license links. Language choice persists locally and is applied through Android's app-locale API on Android 13+, with a context configuration fallback on Android 12. Complete translated string resources and verified live-site parity remain open. Screenshot: `artifacts/screenshots/studio-settings.png`.

## App icon and splash increment

The launcher identity now uses a native waveform mark and teal/coral gradient aligned with the approved AirReps iOS visual direction. Android 12+ system splash uses the waveform on a dark background. This is newly drawn vector artwork; no AirReps or Apple artwork was copied. Screenshot: `artifacts/screenshots/app-splash.png`.

## Accessibility and polish increment

The AirReps iOS Liquid Glass tab and Controls presentation remains in place, with Compose accessibility semantics for selected tabs, listening modes, presets, and switches. Touch targets remain at least 48dp for navigation and major actions; fixed row heights were loosened where larger system fonts could clip. Explicit Bluetooth unavailable/permission and unsupported-mode states were added. Screenshots: `artifacts/screenshots/accessibility-controls.png` and `artifacts/screenshots/accessibility-disconnected.png`. The site’s exact accessibility annotations are not observable, so this records Android behavior rather than claiming parity.

## Release readiness audit

This increment documents local build/test commands, debug and release APK paths, upstream credits, GPL-3.0 distribution, and release-signing expectations. No product screen or site flow changed. R8 optimization is enabled for release and the existing Room/WorkManager keep rule is retained. `:race:test :app:assembleDebug` and `:app:assembleRelease` succeeded, with R8 minification executed successfully. This documentation does not claim additional site parity.

## Hardware test readiness

Added a tester-facing checklist and documented current debug simulator launch paths. It covers the site's per-part battery/control expectations while explicitly separating emulator results from physical-device claims. Find My Buds is listed only as a blocked/no-packet verification, and Huilian/HR remain read-only. This is test documentation, not a new site feature or flow claim.
