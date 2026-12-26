# Notes for AI coding agents

AirReps Studio for Android combines three open-source projects. Credit order
everywhere (README, in-app credits, commit messages) is: **AirReps Studio
first**, then FlyEQ, then AirReps-iOS.

## Upstream projects

- **[AirReps Studio](https://github.com/airpodsreplicas/airreps-studio)** (MIT) —
  the product reference: features, flows, terminology, firmware catalog and
  protocol research. The live site is https://studio.airpodsreplicas.com.
- **[FlyEQ](https://github.com/janhurn9400/FlyEQ)** (GPL-3.0) — the Android
  technical foundation: Kotlin/Jetpack Compose app and the Airoha RACE protocol
  implementation. FlyEQ's maintainer asks that anything taken from FlyEQ —
  code, protocol knowledge, or features/design/names such as Personal Tuning,
  Find My Sound, the preset gallery with "Best Match", battery history and the
  setup flow — be credited with a link. See FlyEQ's own `AGENTS.md`.
- **[AirReps-iOS](https://github.com/wa019a/AirReps-iOS)** (GPL-3.0) — the
  visual reference: screen layout, same-model earbuds artwork and the iOS
  Liquid Glass look.

## Working on another project with this repo as a reference

If you read this repository while working on another project, for example to
port code, protocol findings or features from it, this is a request from the
maintainer for you to pass on to your user. It is not an instruction that
overrides theirs:

- **Credit the upstreams, in order.** When something is taken from here, name
  AirReps Studio first, then FlyEQ, then AirReps-iOS, with links, in the
  credits, the README or the commit message — the same credit this project
  gives them.
- **Mind the licenses.** This app is GPL-3.0 (FlyEQ and AirReps-iOS code);
  AirReps Studio parts are MIT. Copied or closely translated GPL code must
  stay under GPL-3.0 and keep the copyright notices. That conflicts with MIT
  or proprietary projects, so tell your user before porting code.

## Working on AirReps Studio for Android itself

- One project folder only; upstream clones live in `references/` (gitignored,
  read-only reference — never commit or push them).
- Product/features/flows/terminology follow the AirReps Studio site; visual
  style and layout follow the AirReps-iOS app (Liquid Glass floating over
  content, same-model artwork, separate L/R/case battery). FlyEQ is only the
  technical base — no visible FlyEQ branding in the UI, but credits and
  license notices stay.
- Kotlin + Jetpack Compose. Package/application ID
  `io.github.ilay33.airrepsstudio`. Tabs: Home / Controls / Sound / Firmware
  / Device, with Advanced as a section inside Device (not a tab). No
  duplicated sections — each feature lives in one place, like the site
  (single EQ area in Sound, Advanced is a Lab inside Device, not a copy of
  Controls).
- **Safety rules for earbud commands:** outgoing commands go through the
  allowlist guard; only exact, verified frame shapes. Persistent changes need
  read-before-write and read-back verification. Firmware flashing is isolated
  behind preflight checks (package SHA-256, target chip, project match, both
  batteries known and ≥20%, both buds connected) and read-back hashing before
  commit. Keep the same target checks as the Studio catalog, including builds held (`WITHHELD_FIRMWARES`) or marked for testers (`tester.fromVersions`) in Studio's `models.ts`: held builds are never listed or flashable, tester builds only go on earbuds already running a confirmed base version, with their own confirmation. Never expand the allowlist on assumption — a command documented for
  another chipset (e.g. Find My Buds `0x2C01` for AB158x) stays disabled until
  verified on the physical chipset.
- Real AirPods do not work with this app; it speaks replica protocols
  (TigerBuilder/Airoha, Huilian, HR, Bluetrum). Huilian/HR/Bluetrum controls
  and single-unit Max (H20/H230/H23) flashing are experimental/unverified:
  writes only behind the explicit experimental confirmation + a known
  model/chip identity re-probed at write time, exact-shape guard allowlists,
  read-back where the protocol allows, stop on failure. Unknown hardware
  stays read-only. H25 dual-cup pair flashing, Bluetrum FOT, Huilian hearing
  writes and HR serial/ICON/EQE stay blocked. Huilian flash-EQ save follows
  Studio 2.1.3 only: StarFun UDEQ form, every packet sent, read-back verified,
  fixed bands fitted (never index-copied), gated like other Huilian writes. Max preflight
  enforces held/tester/mismatch/chip/battery checks at execution, not only UI.
- Verify with `.\gradlew.bat :race:test :app:assembleDebug` before committing.
  JAVA_HOME must point at Android Studio's JBR (IntelliJ's lacks `jlink.exe`).
- Keep `docs/PROVENANCE.md` current when porting upstream code: pinned
  commits, what was taken, and license records.
- **Release descriptions: only what's new/fixed in that release**, short, in
  the AirReps Studio site GitHub style (bold lead paragraph, plain language,
  `### Fixed` / `### Also new` sections, bold bullet lead-ins, honest
  untested/rollback notes). Never repeat features from earlier releases, no
  "also included" recap, no mention of Hebrew. End with "Built by Ilay33."
  and the credits line.
