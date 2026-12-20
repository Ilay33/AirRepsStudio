# Phase 0 feature and source inventory

| Area | FlyEQ Android baseline | AirReps Studio | AirReps-iOS reference | AirReps Studio Android status |
| --- | --- | --- | --- | --- |
| Native shell and navigation | Kotlin, Compose, overview/EQ/settings, setup | Browser tabs and responsive dashboard | iOS wrapper around Studio web UI | FlyEQ shell retained; app label is AirReps Studio |
| TigerBuilder/Airoha | RACE over Classic RFCOMM, AB157x EQ/settings, demo model | RACE/YFY, advanced ANC, identity, diagnostics, firmware | Mirrors Studio plus iOS shell changes | Existing FlyEQ driver intact; no Studio port yet |
| Huilian | Protocol/session support in shared JVM race module and simulator coverage | StarFun framing/LFSR, controls/EQ/OTA | Same web protocol with iOS wrapper | Existing code inventory; Android hardware validation remains open |
| HR/BullSuper | Shared HR codecs/probes in race module; app support varies by flow | AT over SPP and broad controls | Same Studio UI in iOS wrapper | Protocol source exists in FlyEQ baseline; integration/hardware validation open |
| BLE | BES GATT read-only probe, explicitly hardware-unverified | Experimental BLE paths; some untested on hardware | Browser BLE pathways | Kept read-only; common transport adapter not yet wired to it |
| EQ and sound | EQ, profiles, Personal Tuning, Find My Sound, share/import, widget | 10-band EQ, presets/share codes, Sound Check Lab | Same Studio features | FlyEQ features retained; Studio Sound Check Lab not ported |
| Identity/diagnostics | Device info, guarded logs and diagnostics | Identity, serial, QC, NVKEY lab | Same Studio components and some iOS-specific presentation | Not ported; dangerous/persistent writes remain disabled |
| Firmware | Out of scope; no flash or erase | TigerBuilder and experimental Huilian flashing | Firmware UI present | Not enabled |
| Design | FlyEQ Material 3 Expressive / Aura | Dark neutral studio, coral primary, teal accent, chipset color coding | Studio interface inside native shell | Actual CSS tokens documented in `DESIGN_TOKENS.md`; full Compose restyle pending |

## Phase 0 and 1 status

- Source/license/design audit is documented. The Android app label and setup greeting now read **AirReps Studio**; package and upstream code identifiers remain FlyEQ for this foundation phase.
- `:app:assembleDebug` succeeds. `:race:test` passes 172 tests. The app was installed and opened on the Pixel 8 emulator; a baseline screenshot is saved at `artifacts/screenshots/phase1-baseline.png`.
- Session types, capability records, serialized command dispatch, event redaction, and a simulated transport are added under `race/` with unit coverage.
- The generic manager is currently a tested foundation and is not yet wired into the production Airoha session. Existing FlyEQ `BudsSession` still owns production protocol serialization, SPP remains its live transport, and BES GATT remains a separate read-only probe. Huilian/HR protocols and real earbuds have not been hardware-tested.
- The source/design audit and emulator validation portion of Phase 0 is complete. The full Phase 0 exit criterion still needs a physical TigerBuilder connection test. Phase 1's production transport integration is also still open.

## Android structure audit

- `app`: Compose UI, Android Bluetooth lifecycle/permissions, `SppLink`, read-only `BesGatt`, widgets and Quick Settings.
- `race`: plain JVM protocol/session layer, outgoing guard, parsing, simulator and fixture-driven tests.
- `BudsSession` already serializes protocol requests, pairs replies, refreshes state, and blocks writes before chip verification. Phase 1 adds a transport-neutral boundary while preserving this mature Airoha session.
- Current normal FlyEQ control uses Classic RFCOMM/SPP. The one BLE GATT path is a guarded, read-only BES probe and is not yet unified with the RACE session.
- Profile and preset data is local. Existing diagnostics/log model includes raw frames in memory; the new shared event stream records direction, byte count and command tier only.

## iOS comparison

AirReps-iOS is a fork of AirReps Studio on `ios-shell-prototype`; its README calls it WIP and explicitly says it borrowed FlyEQ code. The web `src/` protocol/UI closely tracks Studio. The native `ios/` shell and its platform presentation are unique reference material. No Swift or iOS shell code was copied into Android.
