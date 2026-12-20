# AirReps Studio site parity

The AirReps Studio website is the product source of truth. This file tracks how the Android app compares with the site and its reference repository.

Local reference: `references/airreps-studio` at commit `872b953fbfc76db5c73b30b204224bdcc3b018c2`.

Live-site verification status: **unverified**. The IntelliJ agent's browser was denied access to `studio.airpodsreplicas.com`, so current live flows and visuals still need comparison against the site or user-provided screenshots. Do not treat repository-derived notes as live-site verification.

| Site area | Android status | Notes |
| --- | --- | --- |
| Product identity and terminology | Partial | Display name is AirReps Studio; package/application ID and many code identifiers still use FlyEQ. |
| Visual design system | Partial | Tokens extracted in `DESIGN_TOKENS.md`; full Compose restyle pending. |
| Connection and chipset detection | Partial | FlyEQ TigerBuilder/Airoha flow works as baseline; Huilian/HR Android integration and hardware validation remain open. |
| Battery and device status | Partial | FlyEQ baseline retained; site-style dashboard and all-chipset parity pending. |
| Noise control, spatial, gestures | Partial | FlyEQ Airoha controls retained; Studio advanced controls not fully ported. |
| 10-band EQ and presets | Partial | FlyEQ EQ/Personal Tuning/Find My Sound retained; Studio share-code and Sound Check Lab parity pending. |
| Identity and diagnostics | Missing / guarded | Studio identity, serial, QC, and NVKEY tools are not ported; persistent/dangerous writes remain disabled. |
| Firmware | Missing / disabled | No flashing enabled. Add last with model/chip/checksum/battery/recovery safeguards and hardware testing. |
| Widgets and Quick Settings | Implemented baseline | FlyEQ widget and Quick Settings retained; restyle to site design pending. |

## Next parity priorities

1. Restyle the connected/disconnected home experience using `DESIGN_TOKENS.md`.
2. Map each site screen and flow to an Android screen, marking live-site-unverified items explicitly.
3. Integrate Huilian and HR through the shared session boundary, with hardware validation.
4. Port Sound Check Lab and Studio EQ share-code compatibility.
5. Add identity/diagnostics only behind read-before-write verification and command allowlists.
6. Add firmware flashing last.
