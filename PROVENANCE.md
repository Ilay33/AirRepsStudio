# AirReps Studio provenance

## Baseline and references (2026-12-20)

| Source | Commit | License | Use |
| --- | --- | --- | --- |
| [FlyEQ](https://github.com/janhurn9400/FlyEQ) | `d00fd0277a78daca752c66247de2fcddeda5d75f` | GPL-3.0 | Android application foundation copied into this repository, including app UI, Bluetooth, EQ, Personal Tuning, Find My Sound, widget and Quick Settings. Preserve upstream copyright and license notices. |
| [AirReps Studio](https://github.com/airpodsreplicas/airreps-studio) | `872b953fbfc76db5c73b30b204224bdcc3b018c2` | MIT | Read-only reference clone for protocol/features and visual tokens. No code ported yet. |
| [AirReps-iOS](https://github.com/wa019a/AirReps-iOS) | `ac937d0cd7076ea47bfc0a361315ad4cc45d8fea` | GPL-3.0 | Read-only reference clone only. No code ported. |

Local reference clones live under `references/FlyEQ`, `references/airreps-studio`, and `references/AirReps-iOS`. They are excluded from the app Git history; the commits above are the recorded upstream baselines.

The combined application is distributed under GPL-3.0 due to the FlyEQ Android foundation. Existing FlyEQ notices and license files must remain with derived code.

## Port ledger

No AirReps Studio or AirReps-iOS implementation code has been ported yet. This Phase 1 increment adapts FlyEQ's existing transport seam in `race/src/main/kotlin/io/github/janhurn9400/flyeq/race/Session.kt` to the neutral `EarbudTransport` name, wires the existing production `SppLink` and simulator to it, and adds request/response transaction serialization inside `BudsSession`. It removes the unused duplicate `EarbudSessionManager` path; no protocol frames or write allowlists were ported or broadened. These changes derive from the FlyEQ Android foundation (GPL-3.0), not from the AirReps Studio or AirReps-iOS references. `references/airreps-studio` remains the product source of truth; no UI/product flow was changed in this increment.

## Phase 0/1 verification

- `.\gradlew.bat :race:test :app:assembleDebug` succeeds; the race suite passes 174 tests and the Android debug APK assembles.
- Installed and launched on the Pixel 8 Android emulator; screenshot: `artifacts/screenshots/phase1-baseline.png`.
- Fake-transport coverage verifies request serialization and matched replies, chip verification before approved writes, persistent-setting read-back, transport write failure/timeout handling, and reconnect refresh/re-verification.
- No physical earbuds were attached, so production SPP command behavior and reconnect remain hardware-unverified. Huilian/HR Android behavior also remains unverified.
- Production TigerBuilder/Airoha now uses `SppLink` through `EarbudTransport`, with `BudsSession` as the sole protocol, serialization, matched-response, chip-verification, and read-back owner. BES GATT remains a separate read-only path; BLE control integration remains open pending hardware evidence.

