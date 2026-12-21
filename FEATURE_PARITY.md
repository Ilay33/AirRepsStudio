# Phase 0 feature and source inventory

| Area | FlyEQ Android baseline | AirReps Studio | AirReps-iOS reference | AirReps Studio Android status |
| --- | --- | --- | --- | --- |
| Native shell and navigation | Kotlin, Compose, overview/EQ/settings, setup | Browser tabs and responsive dashboard | iOS wrapper around Studio web UI | FlyEQ shell retained; app label is AirReps Studio |
| TigerBuilder/Airoha | RACE over Classic RFCOMM, AB157x EQ/settings, demo model | RACE/YFY, advanced ANC, identity, diagnostics, firmware | Mirrors Studio plus iOS shell changes | Existing FlyEQ driver intact; no Studio port yet |
| Huilian | Protocol/session support in shared JVM race module and simulator coverage | StarFun framing/LFSR, controls/EQ/OTA | Same web protocol with iOS wrapper | Existing code inventory; Android hardware validation remains open |
| HR/BullSuper | Shared HR codecs/probes in race module; app support varies by flow | AT over SPP and broad controls | Same Studio UI in iOS wrapper | Protocol source exists in FlyEQ baseline; integration/hardware validation open |
| BLE | BES GATT read-only probe, explicitly hardware-unverified | Experimental BLE paths; some untested on hardware | Browser BLE pathways | Kept read-only; common transport adapter not yet wired to it |
| EQ and sound | EQ, profiles, Personal Tuning, Find My Sound, share/import, widget | 10-band EQ, presets/share codes, Sound Check Lab | Same Studio features | EQ tab retained and restyled with an active-preset/curve hero; `AIRREPS-EQ1:` import/export is compatible; local Sound Check Lab is available |
| Identity/diagnostics | Device info, guarded logs and diagnostics | Identity, serial, QC, NVKEY lab | Same Studio components and some iOS-specific presentation | New read-only Identity summary shows reported device/model/chip/firmware/build and access level, plus existing diagnostics export and packet log. Serial/QC/NVKEY writes remain unavailable. |
| Firmware | Out of scope; no flash or erase | TigerBuilder and experimental Huilian flashing | Firmware UI present | Not enabled |
| Design | FlyEQ Material 3 Expressive / Aura | Dark neutral studio, coral primary, teal accent, chipset color coding | Studio interface inside native shell | Actual CSS tokens documented in `DESIGN_TOKENS.md`; full Compose restyle pending |

## Phase 0 and 1 status

- Source/license/design audit is documented. The Android app label and setup greeting now read **AirReps Studio**; package and upstream code identifiers remain FlyEQ for this foundation phase.
- `:race:test :app:assembleDebug` succeeds (174 JVM tests). The app was installed and opened on the Pixel 8 emulator during the baseline audit; screenshot: `artifacts/screenshots/phase1-baseline.png`.
- Phase 1's transport-neutral callback contract is `EarbudTransport` in `race/`. Production `SppLink`, `DemoBuds`, and fake transports implement that same byte boundary. `BudsSession` remains the one production protocol/session owner and now serializes each request together with its matched response; it retains chip verification, the outgoing guard, matched replies, persistent-setting read-back, and reconnect refresh behavior.
- The unused parallel `EarbudSessionManager` queue was removed. No second queue was placed in front of `BudsSession`; `SppLink` retains its existing guarded socket write queue and reconnect logic. The BES GATT path remains read-only and separate.
- Fake-transport tests cover request serialization and response matching, chip verification before an approved write, persistent-setting read-back, write failure and timeout handling, and reconnect re-identification. These are JVM/simulator checks, not physical-device evidence.
- Phase 0's source/design audit and emulator validation are complete. Physical TigerBuilder connection/reconnect testing remains open. Huilian/HR Android hardware behavior and BES integration remain unverified; no UI or site-driven product flow was changed in this increment.

## Android structure audit

- `app`: Compose UI, Android Bluetooth lifecycle/permissions, `SppLink`, read-only `BesGatt`, widgets and Quick Settings.
- `race`: plain JVM protocol/session layer, outgoing guard, parsing, simulator and fixture-driven tests.
- `BudsSession` serializes protocol requests, pairs replies, refreshes state, and blocks writes before chip verification. `EarbudTransport` is the byte callback boundary around that existing session, rather than a second command manager.
- Current normal FlyEQ control uses Classic RFCOMM/SPP. The one BLE GATT path is a guarded, read-only BES probe and is not yet unified with the RACE session.
- Profile and preset data is local. The existing diagnostics/log model is unchanged in this phase.

## iOS comparison

AirReps-iOS is a fork of AirReps Studio on `ios-shell-prototype`; its README calls it WIP and explicitly says it borrowed FlyEQ code. The web `src/` protocol/UI closely tracks Studio. The native `ios/` shell and its platform presentation are unique reference material. No Swift or iOS shell code was copied into Android.

## EQ tab increment

- Reused FlyEQ's production EQ selection, editor, preset slots, import/share, gallery, and Find My Sound flows. Added an active preset/curve summary and applied the approved AirReps-iOS teal/black palette around the retained screen.
- The existing `race/EQTextImport.kt` supports Studio's `AIRREPS-EQ1:` Base64 JSON share-code format; it is previewed before any save or device operation. Existing `EQTextImportTest` fixtures cover that format. No Studio EQ encoder or protocol writes were added in this increment.
- For custom EQ, the curve is calculated from the existing local filters. For stock EQ, the app only draws a curve if the connected device reports supported response data; it does not fabricate one in demo/disconnected states.
- Verified by `:race:test` and `:app:assembleDebug`; screenshot: `artifacts/screenshots/eq-studio.png` (debug simulator, no Bluetooth traffic). Physical EQ writes remain unverified.

## Identity tab increment

- Replaced the About/settings landing page with a compact read-only device identity view in the AirReps-iOS palette. It displays the active connection name, community model selection/detection, RACE chip and firmware reads, build data when present, and current command access tier.
- Kept diagnostics export on the existing read-only `makeDiagnostics()` path and exposed the current packet log. The driver does not provide a verified serial-number read, so the screen says unavailable; no guessed identity query or write was added.
- The screen contains no identity mutation controls. Existing allowlists and session behavior are unchanged.
- Verified with `:race:test :app:assembleDebug`; screenshot: `artifacts/screenshots/identity-studio.png` (debug simulator). Physical identity/serial availability remains unverified.

## Advanced tab increment

- Routed the retained settings screen and its settings subpages through the AirReps-iOS Compose palette without changing their existing control flows.
- Added a Diagnostics section with the existing read-only diagnostic exporter and a packet-log link. The exporter remains available only when the session is ready; disconnected state explains the requirement.
- No protocol commands, allowlists, reconnect logic, or read-back behavior changed. Firmware flashing remains disabled, and BES GATT remains separate/read-only.
- Verified with `:race:test :app:assembleDebug`; screenshot: `artifacts/screenshots/advanced-studio.png` (debug simulator). The emulator did not use physical earbuds, so diagnostics and settings behavior are not hardware-verified.

## Multi-protocol read-only session increment

- Added read-only Huilian and HR probes behind `BudsSession`'s existing request mutex. The session validates protocol allowlists, owns the exchange, and matches replies; `SppLink` exposes only raw RFCOMM channel I/O. RACE requests and these probes cannot interleave.
- Huilian probing requires both positive SDP identifiers (SPP and AAP) before opening a channel. It sends only the four allowlisted `C0` read requests and associates each reply with its requested command. HR selection remains contingent on a guarded `AT+CB` response containing `CB=`; the probe is not an automatic control path.
- No Huilian/HR writes, guessed frames, firmware operations, chip-family write verification, or BES GATT changes were added. Existing TigerBuilder guards, chip checks, persistent read-back, and reconnect flow remain owned by `BudsSession`.
- Fake-transport tests cover positive-identifier gating, matched Huilian replies, HR `CB=` identification, chip/SPP eligibility, and shared serialization with RACE. Verified by `:race:test :app:assembleDebug`; Huilian and HR remain hardware-unverified.

## Sound Check Lab and Studio EQ code increment

- Added a local Android audio-output Sound Check Lab with tone, channel, log-sweep, and noise options. It uses Studio's maximum gain and logarithmic sweep mapping; playback uses the phone's audio output and sends no earbud protocol command.
- Added `AIRREPS-EQ1:` export compatibility alongside FlyEQ's existing EQ sharing. The Studio-compatible codec uses the repository-defined Base64 JSON wire shape and is covered by round-trip tests including shelves and JavaScript-compatible rounding.
- Verified by `:race:test :app:assembleDebug`. The audio bench has not been calibrated against physical earbuds, and share-code compatibility is repository-derived rather than live-site verified.
- Captured the emulator Sound Check screen at `artifacts/screenshots/soundcheck-lab.png`.

## Separate Controls battery indicators

- Connected Controls now shows independent left bud, right bud, and case rings, percentages, and labels. Charging is shown per part from the corresponding session battery reading; absent or out-of-range readings render dimmed with a dash and no charging claim.
- The Airoha/RACE battery model supplies all three values. Demo telemetry uses distinct L 95% (charging), R 81%, and case 63% so the separate mapping is visible in captures. Huilian/HR read-only probe results are not part of the active Controls state, so their values remain unknown there until a safe connected-state integration exists.
- No protocol commands, writes, guards, or session behavior changed. Verified with `:race:test :app:assembleDebug`; emulator screenshot: `artifacts/screenshots/controls-battery.png`. Physical-device battery presentation remains unverified.

## Controls completeness increment

- Added capability-gated ANC filter, wind-noise reduction, wind sensitivity, conversation awareness, in-ear detection, left/right press sensitivity, press timing, end-call gesture, and head-tracking controls to the connected Controls screen.
- All writes continue through `AppModel.setOption` and the existing `BudsSession` write path. The session retains command allowlisting, chip verification, serialized request ownership, read-before-write where required, and read-back verification. The UI disables options when the reported value is absent, a sentinel, or outside the supported range.
- Head tracking is only exposed where the model capability map includes it. Hearing assistance remains the existing local Personal Tuning feature in Sound; no unverified earbud command was invented. Huilian/HR remain read-only and BES GATT remains separate/read-only.
- Verified by `:race:test :app:assembleDebug`; emulator screenshot: `artifacts/screenshots/controls-completeness.png` (debug simulator). Physical feature behavior remains unverified.

## Widget and Quick Settings increment

- Restyled the Glance home widget with a dark teal-to-coral gradient, light edge, AirReps Studio header, and the session's separate left, right, and case battery values. Charging marks appear on only the charging part; unknown/out-of-range values remain independent dashes. The widget retains its EQ curve and preset actions.
- The Quick Settings tile shows compact `L… R… C…` values and keeps the noise-mode action. Its accessibility state description spells out the mode and each part's battery state. The saved snapshot retains the last per-part values while disconnected.
- Android launcher widgets and SystemUI tiles are hosted/rendered by the system and cannot apply app-side live Compose backdrop blur. The native surfaces use the app palette, gradient, and edge treatment; floating in-app glass controls are unaffected.
- Verified by `:app:testDebugUnitTest :race:test :app:assembleDebug`; emulator screenshot: `artifacts/screenshots/widget-quick-settings.png`. No physical battery telemetry was available; displayed simulator or unknown data is not claimed as hardware verified.

## Reconnect and state restoration increment

- Tightened the existing `SppLink` reconnect loop: adapter-on events clear stale ACL-down markers, then the existing audio-profile candidate filter decides which already-connected device may be tried. No paired-but-disconnected device is paged and no scan was added.
- Extracted the bounded retry delay into the race module and tested exponential growth, the 15-second cap, and reset after a successful link. `BudsSession` still owns protocol reconnect reset/refresh and re-verification.
- Reconnect is started idempotently when the app activity resumes, including after Android recreates the app process. The widget/tile snapshot keeps last-known independent battery/noise values with `connected=false`; tests verify that saved data restores without presenting it as live. Widget/tile actions retain the existing short connected-device foreground service. A persistent background service was not added because the app does not promise an always-on connection.
- Verified with `:race:test :app:testDebugUnitTest :app:assembleDebug`; emulator captures after simulator relaunch: `artifacts/screenshots/reconnect-state-restored.png` and `artifacts/screenshots/reconnect-after-app-restart.png`. Real Bluetooth toggle, Xiaomi process policy, and physical-earbud reconnect remain hardware-unverified.


## Advanced diagnostics increment

Advanced packet diagnostics now support live text search, All/TX/RX/INFO filtering, and system share export. Export redacts labeled serial/MAC values and standalone Bluetooth addresses and omits raw packet bytes. The read-only session summary reports connection phase, chip identity, write-access state, and retained event count without exposing the paired device name. Empty and no-match states are explicit. `PacketLogExportTest` verifies redaction and raw-byte omission. Emulator screenshot: `artifacts/screenshots/advanced-diagnostics-log.png`; no physical-device logs were used.

## Settings and language increment

The globe action on disconnected and connected Controls now opens a native Liquid Glass settings screen. It exposes System default, English, and German app-language choices, the existing System/Dark/Light appearance preference, and an About & licenses section linking FlyEQ, AirReps Studio, and AirReps-iOS upstreams. Language selection persists locally; Android 13+ uses the platform per-app locale setting, while Android 12 applies a recreated activity configuration. App strings remain largely English, so German translation coverage is still open. No Bluetooth command or session behavior changed. Emulator screenshot: `artifacts/screenshots/studio-settings.png`.

## App icon and splash increment

Replaced the placeholder adaptive icon layers with the AirReps Studio waveform mark on a teal-to-coral gradient, including a monochrome themed-icon glyph. Android 12+ now uses a dark studio splash background with the waveform mark and teal icon field; pre-12 launch windows use the matching dark base. Package and application IDs are unchanged. Emulator splash capture: `artifacts/screenshots/app-splash.png`.

## Accessibility and polish increment

Compose tab destinations now expose tab roles and selected state to accessibility services. Mode and preset choices announce their selection, toggles expose switch role and state, and decorative icons no longer duplicate parent labels. The connected Controls identity/settings buttons and packet-log action meet 48dp minimum targets; other compact action rows use minimum heights so larger font settings can expand them. Tab labels increased to 12sp and the bar grows at larger system font scales; Listening Mode segments also gain height to avoid clipping. Disconnected Bluetooth states explain when permission or Bluetooth is needed, and an unsupported listening-mode empty state is explicit. Contrasts continue to use the existing white/secondary text on dark glass palette. Verified by `:race:test :app:assembleDebug`; emulator captures: `artifacts/screenshots/accessibility-controls.png` and `artifacts/screenshots/accessibility-disconnected.png`. No physical hardware was involved.

## Release readiness audit

Added repository-root build, test, output-path, license, credit, and safety-status instructions. The release build type enables optimized R8 processing and retains the Room database constructor rule required by the Glance/WorkManager dependency. The package/application ID is unchanged. No signing keys or credentials were created or added; release assembly is unsigned unless a maintainer supplies an existing private signing-properties file. Verified with `:race:test :app:assembleDebug` and `:app:assembleRelease`; release assembly executed `:app:minifyReleaseWithR8` successfully. No UI changed in this phase, so no new screenshot was needed.

## Hardware test readiness

Added `HARDWARE_TESTING.md` with an Ilay Xiaomi/physical-earbud checklist for chipset evidence, connection, separate L/R/case battery, supported controls, EQ read-back, reconnect, diagnostics, and explicit Find My Buds/firmware blocks. It documents the existing debug launch scenarios for Airoha, Huilian read-only, HR status-probe, and no-response paths, and clearly distinguishes those simulations from hardware evidence. Existing protocol tests cover additional unknown/malformed/guard cases; interactive fault injection for all transport failures is not present. No UI or protocol behavior changed.

## Hebrew localization and CI increment

Added Hebrew (`he`) as a settings language choice alongside System/English/German, registered in `locales_config.xml` and the app locale filters. `values-he/strings.xml` now translates the full string set (core UI, EQ editor/slots, share/import/QR/transfer, setup, unknown-earbud reports, updates, hearing test, Find My Sound, battery history, preset gallery, function test, extra settings, and profiles), including Hebrew plural forms. The disconnected screen and tab bar strings were extracted to resources, and the Liquid Glass tab pill offset mirrors in RTL. Added `.github/workflows/android.yml` running `:race:test :app:assembleDebug` on push/PR with the debug APK uploaded as an artifact. Verified locally with `:race:test :app:assembleDebug` (BUILD SUCCESSFUL) after pointing `JAVA_HOME` at Android Studio's JBR; the expanded Hebrew strings still need one rebuild to confirm. Screenshot parity against the iOS reference and test-coverage hardening remain open. No protocol commands, allowlists, or session behavior changed; Huilian/HR and Find My Buds stay read-only/blocked pending hardware evidence, and firmware flashing remains disabled.

## Firmware verify-only increment

A dedicated Firmware tab (Controls / EQ / Identity / Firmware / Advanced, like the site's Firmware & iOS Popup section) inspects a local firmware package without sending anything: file picker, size, SHA-256, package version/project extraction (mirroring AirReps Studio `extractProjectCode`), and a match/mismatch verdict against the connected earbuds' firmware project. `FirmwareFileVerify` in the race module is pure logic with unit tests (S705/S865/H25/F01 extraction, match, mismatch, unknown device/package, empty file, SHA-256 vector). Four packages are bundled in `app/src/main/assets/firmware/` (three S705 `V310.1.705.59` variants and one S865 `V310.1.865.10_ultra` for mismatch testing, copied from the AirReps Studio reference) and listed in an Included packages panel for one-tap verification. Flashing, flash reads, and allowlist changes remain disabled; installed-firmware partition hashing (RACE `0x0431`) is a later read-only step.
