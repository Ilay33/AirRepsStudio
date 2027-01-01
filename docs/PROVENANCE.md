# AirReps Studio provenance

## Baseline and references (2026-12-20)

| Source | Commit | License | Use |
| --- | --- | --- | --- |
| [FlyEQ](https://github.com/janhurn9400/FlyEQ) | `d00fd0277a78daca752c66247de2fcddeda5d75f` | GPL-3.0 | Android application foundation copied into this repository, including app UI, Bluetooth, EQ, Personal Tuning, Find My Sound, widget and Quick Settings. Preserve upstream copyright and license notices. |
| [AirReps Studio](https://github.com/airpodsreplicas/airreps-studio) | `872b953fbfc76db5c73b30b204224bdcc3b018c2` | MIT | Read-only product/feature/flow reference. Existing repository CSS was inspected; website remains the product source of truth. No website implementation code or assets copied. |
| [AirReps-iOS v0.1.0](https://github.com/wa019a/AirReps-iOS/releases/tag/v0.1.0) | `ac937d0cd7076ea47bfc0a361315ad4cc45d8fea` | GPL-3.0 | Native visual reference. `NativeUI.swift` / `Aura.swift` inform the Compose presentation. The exact Pro-style bud and case artwork listed below is reused under this repository's GPL-3.0 license; no Swift, product logic, or protocol code is copied. |

Local reference clones live under `references/FlyEQ`, `references/airreps-studio`, and `references/AirReps-iOS`. They are excluded from the app Git history; the commits above are the recorded upstream baselines.

The combined application is distributed under GPL-3.0 due to the FlyEQ Android foundation. Existing FlyEQ notices and license files must remain with derived code.

## Port ledger

The Phase 1 increment adapts FlyEQ's existing transport seam in `race/src/main/kotlin/io/github/janhurn9400/flyeq/race/Session.kt` to the neutral `EarbudTransport` name, wires the existing production `SppLink` and simulator to it, and adds request/response transaction serialization inside `BudsSession`. It removes the unused duplicate `EarbudSessionManager` path; no protocol frames or write allowlists were ported or broadened. These changes derive from the FlyEQ Android foundation (GPL-3.0).

The visual increment adds `ui/StudioDesign.kt` and `ui/StudioScreens.kt` and adapts `ui/HomeScreen.kt`. It independently recreates the palette, aura-like disconnected background, rounded waveform mark, battery rings, capsule controls, and floating tab navigation described by AirReps-iOS v0.1.0's `NativeUI.swift` / `Aura.swift`. The Controls screen uses the exact source artwork below. No Swift, product logic, or protocol code is copied. Product terminology and feature availability continue to follow the AirReps Studio repository; live website access remains unverified. `DESIGN_TOKENS.md` and `SITE_PARITY.md` document the split.

The EQ tab increment adds the `StudioPalette` bridge in `ui/StudioDesign.kt` and an active preset/curve summary in `ui/EqualizerScreen.kt`, preserving the existing FlyEQ EQ engine and callbacks. The `AIRREPS-EQ1:` import format was already implemented by FlyEQ's `race/.../sound/EQTextImport.kt`; the format definition is corroborated by AirReps Studio's `src/lib/peq.ts` at the pinned Studio commit above. No Studio source was copied, and no protocol behavior or write permissions changed. The active custom curve uses the existing local filters; a stock curve is displayed only when device-reported data exists. `FEATURE_PARITY.md` and `SITE_PARITY.md` record this increment and its hardware-unverified status.

The Identity increment adds a Compose read-only metadata/diagnostics screen in `ui/StudioScreens.kt` and routes the Identity tab to it in `ui/HomeScreen.kt`. Device, chipset, firmware, build and access data come from existing FlyEQ `AppModel`/`BudsState` reads; the export button calls the existing read-only `makeDiagnostics()` implementation and packet log route. The UI explicitly reports serial as unavailable because no verified serial read is exposed by the Android driver. It adds no protocol commands and no identity writes. The layout uses the established iOS visual reference while identity/diagnostic feature terminology remains tied to the pinned Studio product reference. Emulator screenshot: `artifacts/screenshots/identity-studio.png`; physical reads remain unverified.

The Advanced increment routes the retained `SettingsScreen` and settings subpages through the existing `StudioPalette`, and adds a Diagnostics section to the settings screen. It calls the existing read-only `makeDiagnostics()` exporter when connected and opens the existing packet log route. These are FlyEQ foundation paths styled with the approved AirReps-iOS visual reference; no protocol source or commands were added, and the AirReps Studio repository remains the feature/flow reference. Existing write allowlists and `BudsSession` ownership are unchanged. Screenshot: `artifacts/screenshots/advanced-studio.png`; emulator-only, with physical behavior unverified.

The multi-protocol session increment adds read-only Huilian and HR probe entry points to FlyEQ-derived `race/.../protocol/Session.kt`. It reuses pinned AirReps Studio protocol definitions from `race/.../protocol/Huilian.kt` and `race/.../protocol/HR.kt`; those files were already in the Android foundation and no TypeScript protocol code was copied. The session's existing request mutex now encloses each RFCOMM read probe, validates the existing command guards, and matches Huilian response command IDs. Huilian selection requires both positive SPP and AAP identifiers. HR requires a guarded `AT+CB` reply parsed with `CB=` before identification. `app/.../SppLink.kt` supplies raw channel I/O only. The same-mutex fake-transport test is new. This port adds no control writes and remains hardware-unverified.

The Sound Check Lab increment adds `ui/SoundCheckLab.kt`, local Android AudioTrack playback that follows the pinned AirReps Studio `src/lib/audioBench.ts` gain ceiling and logarithmic sweep math. It does not capture audio or measure earbud output. The EQ compatibility increment adds `encodeAirReps` to FlyEQ-derived `race/.../sound/EQTextImport.kt`, based on the `AIRREPS-EQ1:` format in pinned Studio `src/lib/peq.ts`; the Android code is an independent Kotlin implementation. Protocol/session permissions are unchanged. The audio path is phone-local and uncalibrated; format compatibility is repository-derived and not live-site verified.


### Reused Controls artwork

The connected Controls screen uses the exact assets selected by `DeviceArtwork.forModel` for Pro-named devices in AirReps-iOS v0.1.0:

| Android resource | Original source at `ac937d0cd7076ea47bfc0a361315ad4cc45d8fea` | License |
| --- | --- | --- |
| `app/src/main/assets/provenance-artwork/airpro-buds.svg` → `app/src/main/res/drawable-nodpi/airpro_buds.png` | `ios/AirRepsStudio/Assets.xcassets/airpro-buds.imageset/airpro-buds.svg` | GPL-3.0, covered by the AirReps-iOS repository `LICENSE` |
| `app/src/main/assets/provenance-artwork/airpro-case.svg` → `app/src/main/res/drawable-nodpi/airpro_case.png` | `ios/AirRepsStudio/Assets.xcassets/airpro-case.imageset/airpro-case.svg` | GPL-3.0, covered by the AirReps-iOS repository `LICENSE` |

The SVGs are retained as the source copies; PNGs are rasterized versions for Android resources. Compose uses the iOS Controls proportions and placement: buds at 104×82 dp and case at 180.7×125 dp, centered near 25% and 70% of content width, with the buds/case battery rings beneath. Do not substitute unrelated model art for these assets.

The separate left, right, and case battery indicators use the existing FlyEQ-derived `race/.../protocol/Flycc.kt` `Battery`/`Level` readings and the session's published state; no AirReps Studio or iOS protocol implementation was copied. The UI mapping in `race/.../device/BatteryIndicators.kt` preserves each percentage and charging bit independently and treats missing/out-of-range values as unknown. `DemoBuds` uses distinct values only for debug simulation. Huilian and HR battery fixtures exist in the reference protocol tests, but those read-only probes do not feed the active Android Controls state, so this change does not present those protocol fixtures as live device data. Emulator capture: `artifacts/screenshots/controls-battery.png`; no physical hardware was connected.

The Controls completeness increment adds Compose rows in `app/.../StudioScreens.kt` and reported-value validation in FlyEQ-derived `race/.../protocol/Flycc.kt`. The product controls map to AirReps Studio's pinned YFY settings definitions (`src/lib/yfy.ts`, including settings 17–20, 22, 26, and 33) and capability declarations (`src/components/YfyExtras.tsx`) at commit `872b953fbfc76db5c73b30b204224bdcc3b018c2`. No Studio TypeScript is copied. Writes continue through FlyEQ's existing `AppModel.setOption` and sole `BudsSession` transaction/guard path; no allowlist or protocol operation was broadened. Hearing assistance continues to use local Personal Tuning rather than an unverified headset command. Screenshot: `artifacts/screenshots/controls-completeness.png`; emulator-only, physical behavior unverified.

## Phase 0/1 verification

- `.\gradlew.bat :race:test :app:assembleDebug` succeeds; the race suite passes 174 tests and the Android debug APK assembles.
- Installed and launched on the Pixel 8 Android emulator; screenshot: `artifacts/screenshots/phase1-baseline.png`.
- Fake-transport coverage verifies request serialization and matched replies, chip verification before approved writes, persistent-setting read-back, transport write failure/timeout handling, and reconnect refresh/re-verification.
- No physical earbuds were attached, so production SPP command behavior and reconnect remain hardware-unverified. Huilian/HR Android behavior also remains unverified.
- Production TigerBuilder/Airoha now uses `SppLink` through `EarbudTransport`, with `BudsSession` as the sole protocol, serialization, matched-response, chip-verification, and read-back owner. BES GATT remains a separate read-only path; BLE control integration remains open pending hardware evidence.
- Visual screen behavior is emulator-only and not physical-hardware verified. Find My Buds remains unavailable unless a verified driver capability is present; no speculative command was added. The live AirReps Studio site remains inaccessible from the agent browser and therefore unverified.

## Widget and Quick Settings increment

The AirReps Studio widget remains the existing FlyEQ-derived Glance widget and reads the `WidgetSnapshot` saved by `WidgetState` from the application session. The new `WidgetBatterySummary.kt` formatting maps each independently reported FlyEQ `Level` to its own L/R/case value and charging mark, preserving unknown values as dashes. The tile reads the same snapshot and retains the existing guarded noise-mode action. No protocol source, Bluetooth permissions, command, or allowlist was added or changed. `bg_widget_glass.xml` is new Android drawable styling derived from the approved AirReps-iOS color direction; no third-party artwork was copied. Android system-hosted widgets/tiles cannot use the app's live Compose blur. Unit coverage is in `WidgetBatterySummaryTest.kt`; screenshot: `artifacts/screenshots/widget-quick-settings.png`.

## Reconnect and state restoration increment

The reconnect hardening stays in the existing FlyEQ-derived `SppLink` and `BudsSession` path. `ReconnectBackoff.kt` is a small race-module policy extracted from SppLink's prior 2–15 second retry sequence; it does not send commands or own protocol state. On Bluetooth adapter-on, SppLink clears stale ACL-down markers and wakes its existing loop, whose candidate filter still requires a currently connected A2DP/headset profile and favors known Airoha SDP identity. The activity's existing resume/start path restarts the loop after process recreation; `BudsSession` remains responsible for clearing, refreshing, and re-verifying its state. `WidgetSnapshot.withLastKnownBattery` names and tests the existing offline-retention behavior for three values and the noise mode. The existing `BudsActionService` remains short-lived and is the only foreground service used for widget/tile actions. No always-running service, Bluetooth permission, chipset probe, command, or allowlist entry was added. Tests: `race/.../protocol/ReconnectBackoffTest.kt` and the offline snapshot cases in `WidgetBatterySummaryTest.kt`. Emulator screenshots: `artifacts/screenshots/reconnect-state-restored.png` and `artifacts/screenshots/reconnect-after-app-restart.png`. Actual adapter toggles, Xiaomi background policy, and earbuds reconnect remain hardware-unverified.


## Advanced diagnostics increment

`PacketLogExport.kt` and its tests are new AirReps Studio Android code; no upstream protocol or UI source was copied. The helper masks labeled serial/MAC values and standalone Bluetooth addresses and exports text only, never raw frame bytes. `LogScreen.kt` adds local filtering/search, a redacted share export, and a read-only session summary; the summary intentionally excludes the paired device name. No command, permission, allowlist, or `BudsSession` behavior changed. `artifacts/screenshots/advanced-diagnostics-log.png` is an emulator capture using simulator events; hardware diagnostics remain unverified.

## Settings and language increment

`StudioSettingsScreen.kt` and the globe navigation wiring are new Android implementation code. The screen follows the established AirReps-iOS Liquid Glass design direction while feature content and terminology follow the AirReps Studio product reference. It links to the upstream FlyEQ (GPL-3.0), AirReps Studio (MIT), and AirReps-iOS (GPL-3.0) repositories; no upstream code or artwork was copied for this screen. Preference storage is local. The language selector uses Android app locales and only English/German selection metadata is provided; full German localization is not claimed.

## App icon and splash increment

`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `ic_launcher_background.xml`, and the Android 12+ splash theme are new original Android vector/theme resources. The waveform mark is drawn from native vector paths following the approved AirReps Studio app mark direction. No third-party image asset was reused. The debug emulator capture is `artifacts/screenshots/app-splash.png`.

## Accessibility and polish increment

Accessibility semantics and adaptive touch/text sizing in `StudioDesign.kt` and `StudioScreens.kt` are new native Compose implementation changes. They preserve the previously approved AirReps-iOS-inspired visual direction while following Android accessibility behavior. No upstream code, assets, protocol changes, or device assumptions were introduced. Emulator captures are `artifacts/screenshots/accessibility-controls.png` and `artifacts/screenshots/accessibility-disconnected.png`.

## Release readiness audit

Replaced the inherited FlyEQ-focused README with repository-root AirReps Studio build, test, output, safety, and attribution instructions. This is new project documentation. The existing `app/build.gradle.kts` release configuration already enables optimized R8 processing and accepts optional signing properties outside version control; the existing `app/proguard-rules.pro` Room constructor keep rule is retained for Glance/WorkManager. `:race:test :app:assembleDebug` and `:app:assembleRelease` both succeeded; release assembly ran `:app:minifyReleaseWithR8` and produced `app-release-unsigned.apk`. This increment does not change the application ID, signing configuration, protocol code, allowlists, or UI. No signing key or credential was created. The preserved license files and source attribution point to the pinned commits in the baseline table above.

## Hardware test readiness

`HARDWARE_TESTING.md` is new documentation authored for this repository. It names the already-available debug simulator flags in `MainActivity.kt`, `AppModel.kt`, and `DemoHuilian.kt`, and records which scenarios are simulated versus hardware-unverified. It adds no upstream code, protocol frames, permissions, allowlist entries, or device assumptions. The Find My Buds test explicitly verifies the current block rather than authorizing a locate command.

## Studio 2.6.0-2.7.1 sync

Ported from AirReps Studio v2.6.0, v2.7.0 and v2.7.1 (MIT, product
reference; Kotlin implementation written for Android): Pro 2 V5.2 TB
iCloud Connect finished with an only-from-505.190 start gate (name and
header SHA), the S505 iPhone identity check / Apple-mode switch with
the 0xFB15 known-identity guard, iCloud chosen state, Huilian
build-on-the-original-sound (EQ2P maker sound read with the exact
read-only C0 83 frame, combined level, save re-read and unchecked
result; not tested on a real pair), test-version setup lead, report
said-model/shop-name, S52 .27 tester eligibility (guide-only, generic
install still blocked) and one-at-a-time maker-update detection.
Withheld builds and the pulled Test 2 stay hidden and gated. No
FlyEQ changes in this increment.

## FlyEQ 3D models (v0.9.25)

Ported from [FlyEQ](https://github.com/janhurn9400/FlyEQ) v0.9.25
(commit `9ee672389b5440b6bf61f253462fc8f9ea37ad28`, GPL-3.0, covered
by `LICENSE`): the five meshes `earbud_tips`, `earbud_open`,
`case_tips`, `case_open` and `headphones` (2,280,076 bytes total) and
the `model.vert` / `model.frag` shaders, now in
`app/src/main/assets/models/`, plus `BudsModel.kt` and
`ModelRenderer.kt` in `app/.../ui/model/` (package renamed, and the
`HeadsetColor` enum moved in with them; no other changes).
`ui/Buds3D.kt` is the local wrapper keeping the existing
`Buds3DView(headphones, color, modifier, onFailure)` signature: pair
and case side by side, or the headphones in the nearest FlyEQ colour
tones for the Max colour passed in, with the PNG artwork still the
fallback when drawing fails. The case meshes carry FlyEQ's baked-in
back lettering ("FlyEQ designed by janhurn9400 / Assembled in
Austria") exactly as shipped upstream; it is kept, not re-baked.
The open-shape meshes ship with the set but are not selected yet,
because the wrapper signature carries no shape input.

## FlyEQ welcome scene (main, 2026-12-31)

Ported from [FlyEQ](https://github.com/janhurn9400/FlyEQ) main commit
`8d279522fc3ef6d769b729191ebe5e2afa297ef5` (GPL-3.0, covered by
`LICENSE`): `BudsCaseScene.kt` and `CaseScene.kt` (with `ScenePicture`)
new in `app/.../ui/model/`, and `BudsModel.kt` / `ModelRenderer.kt`
updated to that commit, with the `model.vert` / `model.frag` shaders
and all seventeen meshes in `app/src/main/assets/models/` - the whole
and split base/lid cases for tips, Pro 3 and open, the three earbuds,
the headphones with their left/right details, and the smart case with
its flap. Only the package and the local type homes changed
(`HeadsetColor` and `EarbudShape` live in `ui/model`, and `BudsModel`
keeps its local shape/open/colour arguments so Home is unchanged);
`ScenePicture` also gained the local PNG fallback when GL cannot draw.
`ui/WelcomeSheet.kt` keeps the local sheet, strings, once-per-install
flag and PNG fallback, and plays FlyEQ's timing in it: the earbuds out
of their case over 7.6 s with the name at 3.8 s, the headphones out of
the soft case over 6.5 s with the name at 3.0 s.
