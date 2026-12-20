# AirReps Studio provenance

## Baseline and references (2026-12-20)

| Source | Commit | License | Use |
| --- | --- | --- | --- |
| [FlyEQ](https://github.com/janhurn9400/FlyEQ) | `d00fd0277a78daca752c66247de2fcddeda5d75f` | GPL-3.0 | Android application foundation copied into this repository, including app UI, Bluetooth, EQ, Personal Tuning, Find My Sound, widget and Quick Settings. Preserve upstream copyright and license notices. |
| [AirReps Studio](https://github.com/airpodsreplicas/airreps-studio) | `872b953fbfc76db5c73b30b204224bdcc3b018c2` | MIT | Read-only product/feature/flow reference. Existing repository CSS was inspected; website remains the product source of truth. No website implementation code or assets copied. |
| [AirReps-iOS v0.1.0](https://github.com/wa019a/AirReps-iOS/releases/tag/v0.1.0) | `ac937d0cd7076ea47bfc0a361315ad4cc45d8fea` | GPL-3.0 | Read-only native visual reference. `ios/AirRepsStudio/NativeUI.swift` and `Aura.swift` informed the independently written Compose presentation; no Swift/product/protocol code, artwork, or assets copied. |

Local reference clones live under `references/FlyEQ`, `references/airreps-studio`, and `references/AirReps-iOS`. They are excluded from the app Git history; the commits above are the recorded upstream baselines.

The combined application is distributed under GPL-3.0 due to the FlyEQ Android foundation. Existing FlyEQ notices and license files must remain with derived code.

## Port ledger

The Phase 1 increment adapts FlyEQ's existing transport seam in `race/src/main/kotlin/io/github/janhurn9400/flyeq/race/Session.kt` to the neutral `EarbudTransport` name, wires the existing production `SppLink` and simulator to it, and adds request/response transaction serialization inside `BudsSession`. It removes the unused duplicate `EarbudSessionManager` path; no protocol frames or write allowlists were ported or broadened. These changes derive from the FlyEQ Android foundation (GPL-3.0).

The visual increment adds `ui/StudioDesign.kt` and `ui/StudioScreens.kt` and adapts `ui/HomeScreen.kt`. It independently recreates the palette, aura-like disconnected background, rounded waveform mark, battery rings, capsule controls, and floating tab navigation described by AirReps-iOS v0.1.0's `NativeUI.swift` / `Aura.swift`. It does not copy Swift code, product/protocol logic, Apple imagery, or upstream assets. Product terminology and feature availability continue to follow the AirReps Studio repository; live website access remains unverified. `DESIGN_TOKENS.md` and `SITE_PARITY.md` document the split.

## Phase 0/1 verification

- `.\gradlew.bat :race:test :app:assembleDebug` succeeds; the race suite passes 174 tests and the Android debug APK assembles.
- Installed and launched on the Pixel 8 Android emulator; screenshot: `artifacts/screenshots/phase1-baseline.png`.
- Fake-transport coverage verifies request serialization and matched replies, chip verification before approved writes, persistent-setting read-back, transport write failure/timeout handling, and reconnect refresh/re-verification.
- No physical earbuds were attached, so production SPP command behavior and reconnect remain hardware-unverified. Huilian/HR Android behavior also remains unverified.
- Production TigerBuilder/Airoha now uses `SppLink` through `EarbudTransport`, with `BudsSession` as the sole protocol, serialization, matched-response, chip-verification, and read-back owner. BES GATT remains a separate read-only path; BLE control integration remains open pending hardware evidence.
- Visual screen behavior is emulator-only and not physical-hardware verified. Find My Buds remains unavailable unless a verified driver capability is present; no speculative command was added. The live AirReps Studio site remains inaccessible from the agent browser and therefore unverified.

