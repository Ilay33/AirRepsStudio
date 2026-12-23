<p align="center">
  <img src="app/src/main/res/drawable-nodpi/studio_icon.png" alt="AirReps Studio logo" width="96" height="96" />
</p>

<h1 align="center">AirReps Studio for Android</h1>

<p align="center">
  <strong>One native Android studio for your AirReps.</strong><br />
  Configure firmware, 10-band parametric EQ, ANC, gestures and diagnostics for
  TigerBuilder (Airoha) earbuds — with an iOS-style Liquid Glass interface,
  separate left / right / case battery, and no closed-source companion app.
</p>

<p align="center">
  <a href="https://github.com/Ilay33/AirRepsStudio"><strong>AirReps Studio for Android on GitHub &rarr;</strong></a>
  &nbsp;&middot;&nbsp;
  <a href="https://airpodsreplicas.com">AirReps Ultimate Guide</a>
  &nbsp;&middot;&nbsp;
  <a href="https://github.com/Ilay33/AirRepsStudio/releases/latest"><img src="https://img.shields.io/github/v/release/Ilay33/AirRepsStudio?include_prereleases&label=download&color=14B8A6" alt="Latest release"></a>
</p>

---

## Download

Get the latest APK from the [latest release](https://github.com/Ilay33/AirRepsStudio/releases/latest) — one universal APK for everyone.

## Why AirReps Studio for Android?

The [AirReps Studio website](https://studio.airpodsreplicas.com) already replaces
the closed-source companion apps (**FlyCC**, **StarFun**, **BullSuper**) in the
browser. This project brings the same idea to a native Android app: it speaks
directly to your paired earbuds over Bluetooth, keeps your audio connection
untouched, and works fully on-device — no account, no uploads.

It combines three open-source projects:

- **[AirReps Studio](https://github.com/airpodsreplicas/airreps-studio)** — the
  product reference: features, flows, terminology, firmware catalog and
  protocol research.
- **[FlyEQ](https://github.com/janhurn9400/FlyEQ)** — the Android technical
  foundation: Kotlin/Jetpack Compose app and the proven Airoha RACE protocol
  implementation.
- **[AirReps-iOS](https://github.com/wa019a/AirReps-iOS)** — the visual
  reference: screen layout, same-model earbuds artwork and the iOS Liquid
  Glass look.

### Highlights

- **Firmware catalog, verify & install** — A dedicated Firmware tab with a
  model picker (Pro 3, Pro 2, AirPods 4/3/2, Max, HR, Huilian). All 51 Studio
  packages are listed; each downloads on demand from the Studio site, is
  cached on-device, and is verified (SHA-256, package version, project match
  against your earbuds) before anything can be installed. Dual-bud Airoha
  FOTA flashing is implemented with strict safeguards: package SHA-256,
  target-chip and project match, both batteries known and ≥ 20%, both buds
  connected, exact-shape command guard, read-back hash verification with
  repair passes, and commit only after both buds verify.
- **10-Band Parametric EQ** — One EQ area like the site: curated presets,
  live editor, Studio share codes, hardware slots, and the Sound Check Lab
  inside the EQ tab. No duplicate preset lists elsewhere.
- **Controls that match the site** — Listening Mode (Off / Transparency /
  Adaptive / Noise Cancellation), ANC filter and wind-noise options, gestures
  and guarded Studio settings, each write verified by read-back.
- **Identity & Live Battery** — Chipset, model, full firmware string and
  project code, verified-driver status, and separate battery rings for the
  left bud, right bud and case, each under its own artwork.
- **Diagnostics** — Live packet log with redacted export, reconnect hardening,
  a home-screen widget and Quick Settings tile with per-part battery, and
  English / German / Hebrew localization with RTL support.

---

## Supported Chipsets & Protocols

| Family | Companion App Replaced | Protocol | Status in this app |
|---|---|---|---|
| **TigerBuilder (Airoha AB157x)** | FlyCC | Airoha RACE + YFY over SPP | **Supported & hardware-verified** (Pro 2 V5.3 TB, AB1571AM): controls, ANC, EQ, identity, battery, firmware verify; FOTA flashing implemented, pending first hardware test |
| **Huilian (377H3 / 247 / 277)** | StarFun | StarFun `0xC0` LFSR | Read-only probe; controls not yet enabled (no test hardware) |
| **HR (BullSuper)** | BullSuper | AT commands over SPP `0x1101` | Read-only probe; controls not yet enabled (no test hardware) |

Real AirPods are **not** supported — they speak Apple's protocol, not the
replica protocols above.

---

## Quick Start (Users)

1. Pair your earbuds with your phone in Bluetooth settings.
2. Take both earbuds out of the charging case so left and right stay linked.
3. Close any companion app (`FlyCC`, `StarFun`, or `BullSuper`).
4. Open **AirReps Studio**, tap **Connect earbuds**, and add your earbuds when
   prompted — until they are added as a device profile the app stays
   read-only.

Requires **Android 12 (API 31)** or later. Application ID:
`io.github.ilay33.airrepsstudio`.

> **Firmware safety:** only install a package the app verifies as matching
> your earbuds' project. Keep both buds out of the case, charged above 20%,
> and near the phone for the whole update. A failed staging step leaves the
> previous firmware intact; case the buds for a few seconds, reconnect, and
> retry.

---

## Local Development

Use Android Studio's installed JDK and Android SDK (or a compatible JDK 17
toolchain). From the repository root on Windows:

```powershell
.\gradlew.bat :race:test :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
Without signing properties, the release build produces an unsigned APK; no
signing key or credentials are included in this repository. GitHub Actions CI
runs the unit tests and builds a debug APK on every push to `main`.

### Project layout

- `app/` — Android app: Compose screens (Controls / EQ / Identity / Firmware /
  Advanced), Bluetooth RFCOMM transport, widget, Quick Settings tile.
- `race/` — Kotlin/JVM RACE protocol: `BudsSession`, outgoing-command guard,
  EQ, firmware package verification and FOTA flashing, protocol tests.
- `shared/fixtures/`, `gallery/` — protocol test fixtures and the EQ preset
  gallery used by the tests.
- `docs/PROVENANCE.md` — pinned upstream commits, port ledger, and asset/license
  records.

### Demo mode

For UI work without hardware, launch the debug build with demo extras:

```powershell
adb shell am start -n io.github.ilay33.airrepsstudio.debug/io.github.ilay33.airrepsstudio.MainActivity --ez demo true
```

---

## Safety & Verification Status

- `BudsSession` is the single owner of protocol transactions, serialization,
  chip verification, matched responses and read-back checks. Every outgoing
  command passes an allowlist guard; firmware commands are only permitted in
  their exact expected shapes.
- Listening Mode / EQ switching, separate battery, identity and firmware
  package verification are verified on real hardware (Xiaomi 17 Ultra +
  AirPods Pro 2 V5.3 TB, AB1571AM, FW `V310.1.705.59.ULTRA.v1.7.0`).
- Firmware **flashing** is implemented but not yet hardware-verified; the
  first planned test is re-installing the already-installed v1.7.0 package.
- **Find My Buds** stays blocked until its command is verified on the
  physical chipset. Huilian/HR controls and identity writes (serial/QC/NVKEY)
  remain read-only or disabled pending hardware evidence.
- Emulator and simulator checks do not establish physical-earbud
  compatibility.

---

## Contributing & Community

- Found a bug, a new firmware build, or a model profile? Open an issue with
  the target chip, firmware version, and what the packet log shows (exports
  are redacted).
- Visit the **[AirReps Ultimate Guide](https://airpodsreplicas.com)** and join
  the AirReps community on Reddit and Discord.

## Credits & License

The combined application is distributed under **GNU GPL version 3.0** — see
[LICENSE](LICENSE). AirReps Studio's MIT license is kept as `LICENSE.AirReps-Studio`; FlyEQ and AirReps-iOS are GPL-3.0, covered by [LICENSE](LICENSE).
Preserve applicable upstream copyright notices when redistributing derived
source; details are in `docs/PROVENANCE.md`.

From **AirReps Studio** (MIT): the product design, firmware catalog and
flashing flow, the battery and status decoding for Huilian and HR earbuds, the
ids of the read-only "More from the Earbuds" settings and the AirReps EQ code
format for import. From **FlyEQ** (GPL-3.0): the Android app foundation and
Airoha RACE protocol implementation; EQ coefficients ported from PairFree
(GPL-3.0); the glass lens on Android follows Kyant's AndroidLiquidGlass
(Apache-2.0); protocol notes from sonabud, the ERNW race-toolkit and BudsBar.
From **AirReps-iOS** (GPL-3.0): the visual design and Liquid Glass look.
AirReps Studio for Android is independent and not affiliated with Apple,
Airoha, Flycc or any earbud maker. Licensed under GPL-3.0.

Built by Ilay33, on top of open-source work from the AirReps community (see Credits). Not affiliated with or endorsed by Apple,
Airoha, FlyCC, StarFun, or BullSuper.
