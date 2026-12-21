# Hardware test checklist

Use this checklist with the debug build and physical earbuds. It records
observations; it does not authorize adding protocol commands. Do not paste
Bluetooth addresses, serial numbers, or full device names into an issue or
public report. Use a short local test ID instead.

## Test setup

- [ ] Record test ID, date, Android version, phone model, app commit, and app
  version. Keep personal identifiers out of shared logs.
- [ ] Phone: Xiaomi 17 Ultra (Ilay) / other: ____________________
- [ ] Android version/build: ____________________
- [ ] App commit/version: ____________________
- [ ] Earbud family/model/firmware as shown by the app: ____________________
- [ ] Physical chipset evidence (read-only report, vendor utility, or verified
  board/firmware record): ____________________
- [ ] Do not infer a chipset from marketing name alone. If evidence conflicts
  or is ambiguous, stop and record “unknown”; do not force a driver.

## Per-device sequence

Record **Pass**, **Fail**, or **Not supported** with a short observation for
each item. Do not record a percentage when the app reports an unknown value.

| Step | Expected behavior | Result / note |
| --- | --- | --- |
| Pair and connect | App selects only a positively identified/eligible transport; no arbitrary packet is sent during identification. | |
| Identity read | Model/chip/firmware are populated only from successful reads; serial remains unavailable if the driver has no verified serial read. | |
| Battery mapping | L, R, and case values match the device/vendor UI independently. A missing bud or unknown value shows a dash; charging marks match the corresponding part. | |
| Listening modes | Only reported capabilities appear. Each accepted selection is read back and the displayed mode follows the returned state. | |
| EQ | Read current EQ, apply a reversible preview or approved preset, then read back the exact acknowledged values. Stop if the read-back differs. | |
| Gestures | Only supported gestures appear; change one setting at a time and verify its read-back before continuing. | |
| Diagnostics | Read-only report and packet log work; exported text redacts address/serial fields and excludes raw frame bytes. | |
| App resume | Background/foreground and screen off/on restore state without displaying stale data as live. | |
| Bluetooth restart | Toggle Bluetooth off/on, then check that recovery follows the existing connected-audio candidate policy and re-identifies before writes. | |
| App restart | Force-stop/reopen, reconnect through the normal UI, and verify chip identity before any write. | |
| Find My Buds | **Blocked pending verified chipset-specific protocol evidence.** Confirm the UI/guard blocks the operation and the packet log has no locate command TX. Do not work around the block. | |
| Firmware / NVKEY writes | **Not enabled.** Confirm no flashing/reset/write option is exposed. Do not attempt a raw command. | |

## Family-specific gate

### TigerBuilder / Airoha RACE

- [ ] Record positive chip identity and firmware from the session read.
- [ ] Confirm left/right/case mapping against the earbud vendor UI.
- [ ] For each displayed ANC/EQ/gesture control, record starting state, make
  one supported change, and verify read-back. Restore the starting state.
- [ ] Confirm disconnect/reconnect does not reuse stale chip verification.
- [ ] Any failed or mismatched read-back: stop further writes and save a
  redacted diagnostics export.

### Huilian / StarFun

- [ ] Verify the positive Huilian SPP/AAP service identifiers before the
  read-only probe is offered.
- [ ] Run only the existing read-only probe. Record response/timeout behavior.
- [ ] Controls and writes remain unavailable until this family has physical
  validation and an explicit safe driver implementation.
- [ ] BLE behavior is unverified; do not infer it from the SPP probe.

### HR / BullSuper

- [ ] Verify the guarded `AT+CB` status probe is the only HR identification
  request. Confirm identification requires a valid `CB=` response.
- [ ] Record timeout, malformed response, or non-HR response as not identified.
- [ ] Normal HR control writes remain unavailable pending physical validation.

## Debug simulator scenarios

Launch these on an emulator or debug phone. They require no physical buds and
must not be reported as hardware results. Replace `<activity>` with
`io.github.ilay33.airrepsstudio.MainActivity` and use package
`io.github.ilay33.airrepsstudio.debug`:

```powershell
# Airoha/RACE connected simulator and normal demo state
adb shell am start -n io.github.ilay33.airrepsstudio.debug/io.github.ilay33.airrepsstudio.MainActivity --ez demo true

# Airoha/RACE simulator with no replies: verify timeout/no-answer UI
adb shell am start -n io.github.ilay33.airrepsstudio.debug/io.github.ilay33.airrepsstudio.MainActivity --ez demo true --ez demoSilent true

# HR-shaped Airoha identity; the simulator supplies the guarded status-probe answer
adb shell am start -n io.github.ilay33.airrepsstudio.debug/io.github.ilay33.airrepsstudio.MainActivity --ez demoHR true

# Add Huilian read-only answers to the unknown-device report/probe flow
adb shell am start -n io.github.ilay33.airrepsstudio.debug/io.github.ilay33.airrepsstudio.MainActivity --ez demo true --ez demoHuilian true
```

Expected coverage:

- Airoha demo: app state, independent simulator battery values, supported
  controls, and EQ UI. This does not exercise real Bluetooth framing.
- Airoha silent demo: no-answer/timeout presentation and recovery after
  returning to the normal demo. It does not currently inject every protocol
  failure (fragmented frames, corrupt checksum, or disconnect mid-write).
- HR demo: parse the simulated `AT+CB` status as HR. It does not test a real
  SPP socket or enable HR writes.
- Huilian demo: show the Huilian probe/report with fixture-like answers. It
  does not validate real service discovery, device firmware, BLE, or controls.
- Unknown/negative identification: use existing protocol unit tests for
  unknown IDs, missing Huilian service identifiers, malformed HR replies,
  blocked frames, timeouts, and reconnect paths. There is no in-app
  interactive fault-injection panel for these cases yet.

## Result record

| Field | Value |
| --- | --- |
| Test ID / date | |
| Phone / Android | |
| Earbud evidence and family | |
| App commit | |
| Passed steps | |
| Failed / stopped steps | |
| Redacted diagnostics filename (local only) | |
| Hardware-unverified items | |

