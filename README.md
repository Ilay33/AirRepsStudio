# AirReps Studio for Android

AirReps Studio is a native Kotlin and Jetpack Compose app for inspecting and
controlling supported replica earbuds. It includes an Android implementation
based on FlyEQ, AirReps Studio feature references, and a visual design adapted
from AirReps-iOS. The app is an independent community project and is not an
official Apple or upstream AirReps Studio product.

The app requires Android 12 (API 31) or later. Its application ID remains
`io.github.janhurn9400.flyeq` for compatibility with the existing Android
foundation.

## Build and test

Use Android Studio's installed JDK and Android SDK, or a compatible JDK 17
toolchain and the SDK required by the Gradle build. From the repository root
on Windows:

```powershell
.\gradlew.bat :race:test :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

The debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk`. Without signing properties, the
release APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk`;
with private signing configured, Gradle writes `app-release.apk`. The release build enables
Android's optimized R8 processing and uses `app/proguard-rules.pro` for the
Room/WorkManager constructor rule required by the Glance widget dependency.

Release assembly does not create or require a signing key. If a maintainer
already has release signing material, the Gradle build can read a private
`keystore.properties` at the project root or
`~/.android/flyeq-release.properties`; keep both that file and its keystore
outside version control. With no signing properties configured, Gradle
assembles an unsigned release APK. No signing key or credentials are included
in this repository.

## Project layout

- `app/` — Android app, Compose screens, Bluetooth RFCOMM transport, widget,
  and Quick Settings tile.
- `race/` — Kotlin/JVM RACE protocol, `BudsSession`, command guard, EQ and
  protocol tests.
- `references/` — local upstream checkouts for consultation only; excluded
  from the app's Git history and Gradle build.
- `PROVENANCE.md` — pinned upstream commits, port ledger, and asset/license
  records.

## Safety and support status

`BudsSession` remains the protocol transaction and outgoing-command guard
owner. Huilian/HR and Find My Buds protocol controls remain read-only or
blocked pending physical-hardware verification. Firmware flashing is not
enabled. See `FEATURE_PARITY.md`, `SITE_PARITY.md`, and `PROVENANCE.md` for
implemented scope and verification limits. Emulator and simulator checks do
not establish physical-earbud compatibility.

## Credits and licenses

The combined application is distributed under **GNU GPL version 3.0**. See
`LICENSE.FlyEQ` for the GPL-3.0 license text and `LICENSE.AirReps-iOS` for the
corresponding upstream license record. The AirReps Studio upstream reference
is MIT-licensed; see `LICENSE.AirReps-Studio`. Preserve applicable upstream
copyright notices when redistributing derived source.

- [FlyEQ](https://github.com/janhurn9400/FlyEQ) — Android technical
  foundation and existing Airoha/RACE implementation (GPL-3.0).
- [AirReps Studio](https://github.com/airpodsreplicas/airreps-studio) —
  product feature/flow reference (MIT).
- [AirReps-iOS](https://github.com/wa019a/AirReps-iOS) — native visual
  reference and credited artwork source as recorded in `PROVENANCE.md`
  (GPL-3.0).

This project is not endorsed by those upstream maintainers. The detailed
source commits, derived files, and license notes are listed in
`PROVENANCE.md`.
