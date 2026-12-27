<p align="center">
  <img src="app/src/main/res/drawable-nodpi/studio_icon.png" alt="AirReps Studio" width="128" height="128">
</p>

<h1 align="center">AirReps Studio for Android</h1>

<p align="center">
  <b>Firmware, sound and controls for AirReps — natively on Android.</b><br>
  Configure replica earbuds directly over Bluetooth: firmware updates, EQ, listening mode, gestures and diagnostics, in an iOS-style Liquid Glass interface.
</p>

<p align="center">
  <a href="https://github.com/Ilay33/AirRepsStudio">AirReps Studio for Android on GitHub →</a> ·
  <a href="https://studio.airpodsreplicas.com">AirReps Studio website</a> ·
  <a href="https://airpodsreplicas.com">AirReps Ultimate Guide</a>
</p>

## Download

[![Latest release](https://img.shields.io/github/v/release/Ilay33/AirRepsStudio?include_prereleases&label=download&color=14B8A6)](https://github.com/Ilay33/AirRepsStudio/releases/latest)

Get the latest APK from the [latest release](https://github.com/Ilay33/AirRepsStudio/releases/latest). Requires **Android 12 (API 31)** or later.

AirReps Studio for Android configures replica earbuds directly over Bluetooth — firmware, EQ, listening mode, gestures and diagnostics — with an iOS-style Liquid Glass interface. No account, no uploads; everything runs on-device. Real AirPods are **not** supported: they speak Apple's protocol, not the replica protocols below.

## What's inside

Five tabs, like the [AirReps Studio website](https://studio.airpodsreplicas.com): **Home / Controls / Sound / Firmware / Device**, with Advanced inside Device.

- **Home** — earbud and case artwork with separate left / right / case battery rings under it, connection status and listening mode at a glance.
- **Controls** — plain L/R/Case battery card first, then Listening Mode (Off / Transparency / Adaptive / Noise Cancellation), gestures, head tracking, multipoint, Find My Buds, rename and the other guarded Studio settings, each write verified by read-back.
- **Sound** — one EQ area: curated presets and gallery, live 10-band editor with exact-gain entry, Studio share codes and share-poster/QR import, hardware slots, Setups and Sound tones, Sound Check, Find my sound, and the hearing test straight under it. **Describe your sound** turns plain words ("too much bass", "vocals shrill") into an EQ on-device, with preview before saving. Huilian EQ save follows the StarFun way with read-back verify (untried on real Huilian earbuds).
- **Firmware** — the Studio package catalog with a model picker; packages download on demand, are cached on-device and verified (SHA-256, package version, project match) before install. The flow matches the site: **1 · Get the update → 2 · Ready to install** (checks + risk checkbox) **→ Install now**, with progress and Stop. **Use your own .bin file** goes through the same checks. Held builds are never listed and are refused by header SHA-256; tester builds stay gated to confirmed base versions; sound-wiping and guide-only packages (such as the S52 iOS 27 fix) cannot be installed from here.
- **Device** — model, chipset, full firmware string, project code and verified-driver status, QC card, setup guide, and Advanced (Diagnostics / Lab / Report / App): live packet log with redacted export, Lab packet console, earbud-settings backup/restore, and report submission with preview.
- **Widgets** — EQ and battery home-screen widgets with buds/case artwork, L/R/Case rings and charging bolt, following the app's chosen language direction.
- **Languages** — English, Simplified Chinese, Spanish, Italian, Russian, Vietnamese, German and Hebrew, with RTL support.

**Flashing tested and worked:** ULTRA v1.8.0 was installed through the app on AirPods Pro 2 V5.3 TB (S705). ULTRA v1.8.0 is the recommended firmware for that model; v1.9.0 Test 1 (nod-gesture save) is tester-gated; it now works on its first real pair — nods and shakes count and the earbuds keep the correction in the case — and it takes the place of Test 8, which is no longer listed. It is still a test build, only for people whose iPhone misses their nods.

## Supported chipsets & protocols

| Family | Companion app replaced | Protocol | Status in this app |
|---|---|---|---|
| **TigerBuilder (Airoha AB157x)** | FlyCC | Airoha RACE + YFY over SPP | **Supported & hardware-verified** (Pro 2 V5.3 TB, AB1571AM): controls, ANC, EQ, identity, battery, firmware verify and flashing |
| **Huilian** | StarFun | StarFun `0xC0` LFSR | Probe, EQ save and experimental gated writes; untried on real earbuds |
| **HR** | BullSuper | AT commands over SPP `0x1101` | Probe and experimental gated writes; untried on real earbuds |
| **Bluetrum / BES** | — | Read tests | Read-only, unverified on real hardware |
| **Max (TB)** | FlyCC | Airoha RACE | Experimental: EQ slots, Bass Fix / Clean Bass with backup and restore; untried on real hardware |

## Quick start

1. Pair your earbuds with your phone in Bluetooth settings.
2. Take both earbuds out of the charging case so left and right stay linked.
3. Close any companion app (`FlyCC`, `StarFun`, or `BullSuper`).
4. Open **AirReps Studio**, tap **Connect earbuds**, and add your earbuds when prompted — until they are added as a device profile the app stays read-only.

> **Firmware safety:** only install a package the app verifies as matching your earbuds' project. Keep both buds out of the case, charged above 20%, and near the phone for the whole update. Tester and experimental builds can brick earbuds; the app warns and gates them, but the risk is yours.

## Local development

Use Android Studio's installed JDK and Android SDK (or a compatible JDK 17 toolchain). From the repository root on Windows:

```powershell
.\gradlew.bat :race:test :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. No signing key or credentials are included in this repository. Release signing reads a gitignored `keystore.properties` in the repo root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), or the `KEYSTORE_FILE` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` environment variables in CI (the release workflow decodes the `KEYSTORE_BASE64` GitHub secret). Without either, the release build falls back to the debug key.

### Project layout

- `app/` — Android app: Compose screens (Home / Controls / Sound / Firmware / Device, Advanced inside Device), Bluetooth RFCOMM transport, widgets, Quick Settings tile.
- `race/` — Kotlin/JVM protocol code: `BudsSession`, outgoing-command guard, EQ, firmware package verification and FOTA flashing, protocol tests.
- `shared/fixtures/`, `gallery/` — protocol test fixtures and the EQ preset gallery used by the tests.
- `docs/PROVENANCE.md` — pinned upstream commits, port ledger, and asset/license records.

### Demo mode

For UI work without hardware, launch the debug build with demo extras:

```powershell
adb shell am start -n io.github.ilay33.airrepsstudio.debug/io.github.ilay33.airrepsstudio.MainActivity --ez demo true
```

Application ID: `io.github.ilay33.airrepsstudio`.

## Safety & verification status

- `BudsSession` is the single owner of protocol transactions, serialization, chip verification, matched responses and read-back checks. Every outgoing command passes an allowlist guard; firmware commands are only permitted in their exact expected shapes.
- Listening Mode / EQ switching, separate battery, identity, firmware package verification and flashing are verified on real hardware (Xiaomi 17 Ultra + AirPods Pro 2 V5.3 TB, AB1571AM, now on FW `V310.1.705.59.ULTRA.v1.8.0`).
- Find My Buds Ring is silent on that hardware so far; the frame matches the site, so it is likely firmware-side.
- Huilian/HR/Bluetrum/BES and Max writes are experimental and gated, pending hardware evidence. Identity writes (serial/QC/NVKEY) stay in Lab behind explicit confirmation.
- Emulator and simulator checks do not establish physical-earbud compatibility.

## Contributing & community

- Found a bug, a new firmware build, or a model profile? Open an issue with the target chip, firmware version, and what the packet log shows (exports are redacted).
- Visit the **[AirReps Ultimate Guide](https://airpodsreplicas.com)** and join the AirReps community on Reddit and Discord.

## Credits & license

The application is distributed under **GNU GPL version 3.0** — see [LICENSE](LICENSE). AirReps Studio's MIT license is kept as `LICENSE.AirReps-Studio`; FlyEQ and AirReps-iOS are GPL-3.0, covered by [LICENSE](LICENSE). Preserve applicable upstream copyright notices when redistributing derived source; details are in `docs/PROVENANCE.md`.

From **AirReps Studio** (MIT): the product design, firmware catalog and flashing flow, the battery and status decoding for Huilian and HR earbuds, the ids of the read-only "More from the Earbuds" settings and the AirReps EQ code format for import. From **FlyEQ** (GPL-3.0): the Android app foundation and Airoha RACE protocol implementation; EQ coefficients ported from PairFree (GPL-3.0); the glass lens on Android follows Kyant's AndroidLiquidGlass (Apache-2.0); protocol notes from sonabud, the ERNW race-toolkit and BudsBar. From **AirReps-iOS** (GPL-3.0): the visual design and Liquid Glass look.

Built by Ilay33, on top of open-source work from the AirReps community (see Credits). Not affiliated with or endorsed by Apple, Airoha, FlyCC, StarFun, or BullSuper.
