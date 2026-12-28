<p align="center">
  <img src="app/src/main/res/drawable-nodpi/studio_icon.png" alt="AirReps Studio" width="128" height="128">
</p>

<h1 align="center">AirReps Studio for Android</h1>

<p align="center">
  <b>Firmware, sound and controls for AirReps - natively on Android.</b><br>
  Configure replica earbuds directly over Bluetooth: firmware updates, EQ, listening mode, gestures and diagnostics, in an iOS-style Liquid Glass interface.
</p>

<p align="center">
  <a href="https://github.com/Ilay33/AirRepsStudio">AirReps Studio for Android on GitHub →</a> ·
  <a href="https://studio.airpodsreplicas.com">AirReps Studio website</a> ·
  <a href="https://airpodsreplicas.com">AirReps Ultimate Guide</a>
</p>

## Download

[![Latest release](https://img.shields.io/github/v/release/Ilay33/AirRepsStudio?include_prereleases&label=download&color=14B8A6)](https://github.com/Ilay33/AirRepsStudio/releases/latest)

Get the latest APK from the [latest release](https://github.com/Ilay33/AirRepsStudio/releases/latest). It needs **Android 12** or later. The current release is v2.3.0, synced with AirReps Studio 2.4.5.

This is the Android app for [AirReps Studio](https://studio.airpodsreplicas.com). Same earbuds, same checks, same plain words. It runs on the phone, not in a browser.

## What it does

Replica earbuds come with phone apps from their makers: FlyCC, StarFun, BullSuper. This app does the same work for all of them in one place, and it is open source. No account.

- **Home**: battery for the left bud, the right bud and the case, noise control and sound at a glance, and what needs your attention. Tap a bud or the case for its details.
- **Controls**: noise cancelling, transparency, what taps and holds do, head tracking, multipoint, Find My Buds, the name of the earbuds. Only what your earbuds can do. Each change is read back to check it took.
- **Sound**: an equalizer you hear while you move it, ready-made sounds, Setups, Sound Check and a hearing test. Describe your sound in plain words and hear it before you keep it. Share codes and share pictures from Studio open here too.
- **Firmware**: the maker's updates and community builds such as ULTRA, checked against your earbuds before anything is written. The recommended update comes first. Your own .bin file goes through the same checks.
- **Device**: which earbuds you really have, their names and serial numbers, a check of both sides, and Advanced for diagnostics, the Lab and reports.
- **Help**: answers to common problems, in the order people ask them. The setup guide remembers where you were.

There are also home-screen widgets for battery and EQ, and the app speaks English, Simplified Chinese, Spanish, Italian, Russian, Vietnamese, German and Hebrew.

Real AirPods do not work here. They speak Apple's protocol, not the replica protocols below.

## Which earbuds

| Family | Maker's app | What works |
|---|---|---|
| **TigerBuilder** (Airoha) | FlyCC | Everything, including AirPods Max replicas. Verified on real earbuds |
| **Huilian** | StarFun | Settings and sound. Updates are experimental and say so |
| **HR** | BullSuper | Settings, ready-made sounds and updates |
| **Bluetrum** (such as Pro 3 SE) | None | Sound, noise control and updates, in beta |

The app shows the exact models in the Firmware tab. Don't know what you have? Connect them: the app finds out.

Honest status: TigerBuilder is verified on a real pair, AirPods Pro 2 V5.3 TB. Huilian, HR, Bluetrum and Max writes are experimental, gated, and not yet tried on real earbuds by the maker of this app. They say so in the app before anything is written.

## Where it works

| On | Use | Good to know |
|---|---|---|
| Android 12 or later | This app | Pair the earbuds in the phone's Bluetooth settings first |
| Windows, Mac, Linux | [AirReps Studio](https://studio.airpodsreplicas.com) in Chrome or Edge | The website, not this app |
| iPhone, iPad | The website in the free Bluefy browser | Experimental. No firmware updates |

Close the maker's app before you connect, and take both earbuds out of the case. Add the earbuds as a device profile when the app asks: until then it stays read-only.

The app works without internet. Firmware downloads and update checks still need it.

## Firmware updates

An update is checked before it is offered, and again before it is written: the file, its SHA-256, the project it was made for, and the earbuds it is about to go to.

- **Recommended** builds come first, under their own heading.
- **Tester** builds are offered only to earbuds that already run the version they were made from, under their own heading, with a warning. Nobody should flash one by accident.
- **Held** builds are never listed. If you pick one as your own file, it is refused by its header SHA-256.
- Packages that wipe sounds, or that only have a guide, cannot be installed from here. The app says why.

Keep both buds out of the case, charged above 20%, and near the phone for the whole update. A tester or experimental build can brick earbuds. The app warns and gates them, but the risk is yours.

**Flashing tested and worked:** ULTRA v1.8.0 was installed through this app on AirPods Pro 2 V5.3 TB. It is the recommended firmware for that model. Newer test builds, such as ULTRA v1.9.0 and Test 12, stay tester-gated until owners report back.

## Privacy

- The app talks to your earbuds directly from your phone. There is no account, no tracking and no analytics.
- Sounds and settings are kept on the phone.
- When you look for a firmware update, the app downloads the package and checks it on the phone. Serial numbers and Bluetooth addresses are not sent.
- **Report a problem** shows you everything before it is sent, with addresses, serial numbers and custom names masked. Packet log exports are redacted the same way.

## Testers wanted

One pair of earbuds is not enough. Before the Studio website links here, two or three other owners need to try the app and report back.

You do not need to flash anything. The small ask comes first:

1. Install the app and connect your earbuds.
2. Check the battery, and change one setting.
3. Open an issue here and say your earbuds, your phone, your Android version, and what worked or did not.

Only if you know the risk, and only on a model with a recommended update, do an update as well. Say the version before and the version after. That report is the one that helps most.

## Run it yourself

You need Android Studio, with its JDK and Android SDK.

```powershell
git clone https://github.com/Ilay33/AirRepsStudio.git
cd AirRepsStudio
.\gradlew.bat :race:test :app:assembleDebug
```

| Command | What it does |
|---|---|
| `.\gradlew.bat :race:test` | Protocol tests, with simulated earbuds for every family |
| `.\gradlew.bat :app:assembleDebug` | Builds the debug APK into `app/build/outputs/apk/debug/` |
| `.\gradlew.bat :app:assembleRelease` | Builds the release APK |

No earbuds at hand? Launch the debug build with demo earbuds:

```powershell
adb shell am start -n io.github.ilay33.airrepsstudio.debug/io.github.ilay33.airrepsstudio.MainActivity --ez demo true
```

- `app/` is the Android app: the five tabs, Bluetooth, widgets.
- `race/` talks to the earbuds: the session, the command guard, EQ, firmware checks and flashing, and their tests.
- `shared/fixtures/` and `gallery/` hold the test fixtures and the EQ preset gallery.
- `docs/PROVENANCE.md` records where the upstream code and assets came from.

No signing key is in this repository. Release signing reads a gitignored `keystore.properties`, or the CI secrets in the release workflow. Without either, a release build falls back to the debug key, and Android will not install it over a signed release.

## Contributing

Issues and pull requests are welcome. For a bug, a report from inside the app is best: it adds the facts that help. Say the earbuds, the chip, the firmware version, and what the packet log shows.

**A language.** Copy a `values-*/strings.xml` folder, translate it, and keep the placeholders the same. Short, plain sentences are better than exact ones.

**A firmware build.** It goes in the catalog with the chip, the project and the SHA-256 of the file. Say which earbuds you tried it on. A build that nobody has run on real earbuds goes in as a tester build, or not at all. Held builds stay held.

**Code.** One session owns the earbuds: every command passes an allowlist guard, and firmware commands are only allowed in their exact expected shapes. Code that erases, writes or checks firmware needs a test with the simulated earbuds, and a note about the real ones you used.

## License

GPL-3.0, see [LICENSE](LICENSE). AirReps Studio is MIT, kept as [LICENSE.AirReps-Studio](LICENSE.AirReps-Studio). FlyEQ and AirReps-iOS are GPL-3.0, covered by [LICENSE](LICENSE). Details and upstream commits are in `docs/PROVENANCE.md`.

From **AirReps Studio** (MIT): the product design, the firmware catalog and flashing flow, and the battery and status decoding for Huilian and HR earbuds. From **FlyEQ** (GPL-3.0): the Android app foundation and the Airoha RACE protocol. From **AirReps-iOS** (GPL-3.0): the visual design and the Liquid Glass look.

Built by Ilay33, on top of open-source work from the AirReps community. Not affiliated with Apple, Airoha, FlyCC, StarFun, BullSuper or Bluetrum.
