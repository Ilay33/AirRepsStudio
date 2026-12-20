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

No AirReps Studio or AirReps-iOS implementation code has been ported yet. Phase 1 adds original AirReps Studio transport/session boundary code in `race/src/main/kotlin/io/github/janhurn9400/flyeq/race/SessionFoundation.kt`. It is not a port from either reference project. The FlyEQ baseline itself remains GPL-3.0.

## Phase 0/1 verification

- Android debug APK builds with `:app:assembleDebug`.
- Protocol/session test suite passes: 172 tests.
- Installed and launched on the Pixel 8 Android emulator; screenshot: `artifacts/screenshots/phase1-baseline.png`.
- No physical earbuds or Android phone were attached, so chipset behavior and reconnection are not hardware-verified.
- The added generic session queue and simulator are tested, while production Airoha still uses FlyEQ's existing `BudsSession` and `SppLink`. Unifying production BLE and SPP under the new boundary remains open for a follow-up increment; the existing BES GATT path is read-only and separate.

