package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.device.ExtraSetting
import io.github.ilay33.airrepsstudio.race.firmware.FotaFlash
import io.github.ilay33.airrepsstudio.race.firmware.FotaPackage
import io.github.ilay33.airrepsstudio.race.firmware.NodCorrection
import io.github.ilay33.airrepsstudio.race.firmware.S52Sounds
import io.github.ilay33.airrepsstudio.race.firmware.TestBuilds
import io.github.ilay33.airrepsstudio.race.firmware.TwoDevices
import io.github.ilay33.airrepsstudio.race.sound.AirohaPEQ
import io.github.ilay33.airrepsstudio.race.sound.DspControls
import io.github.ilay33.airrepsstudio.race.sound.PEQSlots
import io.github.ilay33.airrepsstudio.race.sound.TransparencyGain

// Safety gate for everything FlyEQ sends (CLAUDE.md "Harte Regeln").
// Mirror of RaceKit/OutgoingGuard.swift and check_outgoing() in tools/race_cli.py. A write gets in here only after
// it was tested with the CLI and approved by the user, and it is listed in docs/protocol.md under
// "Approved write commands". Nothing reaches the socket without passing [check].

object OutgoingGuard {
    /** Writes: setting id → allowed values. */
    val approvedSettings: Map<Int, Set<Int>> = mapOf(
        SettingID.NOISE_CONTROL to setOf(1, 2, 3, 4), // approved + verified 2026-12-03
        SettingID.EQ_PRESET to setOf(0, 1, 2, 3, 4), // approved + verified 2026-12-03
        // Approved by the user 2026-12-04 without a prior CLI test (commands from Flycc capture / sonabud).
        // The session reads the settings back after every write.
        SettingID.WEAR_DETECTION to setOf(0, 1),
        SettingID.ANC_FILTER to setOf(1, 2, 3),
        SettingID.GAME_MODE to setOf(0, 1),
        SettingID.WIND_NOISE to setOf(0, 1),
        SettingID.HEAD_TRACKING to setOf(1, 2, 3),
        // Setting 33 is Conversation Awareness (1/2) on normal firmware. The
        // test-build values ride on the same id and are allowlisted exactly;
        // the firmware-context check below refuses them on every build but
        // the one that knows them (nod v1.8T8/v1.9 family, two-devices
        // v1.8T12 only), and
        // BudsSession gates on the exact firmware before building them.
        SettingID.CONVERSATION_AWARENESS to
            (setOf(1, 2) + NodCorrection.ALL_VALUES + TwoDevices.VALUES),
        // Flycc Android capture, approved + verified with the CLI 2026-12-05 (tools/test_new_settings.sh).
        BudsOption.PRESS_SENSITIVITY_LEFT.raw to BudsOption.PRESS_SENSITIVITY_RANGE.toSet(),
        BudsOption.PRESS_SENSITIVITY_RIGHT.raw to BudsOption.PRESS_SENSITIVITY_RANGE.toSet(),
        BudsOption.PRESS_TIMING.raw to BudsOption.PRESS_TIMING.values.toSet(),
        BudsOption.WIND_SENSITIVITY.raw to setOf(0, 1, 2),
        BudsOption.END_CALL.raw to setOf(0, 1),
        BudsOption.CONNECTION_POPUP.raw to setOf(0, 1), // site/Flycc setting 3, inverted
        BudsOption.HEY_SIRI.raw to setOf(0, 1),
        BudsOption.CASE_CHIME.raw to setOf(0, 1),
        BudsOption.DOUBLE_TAP_LEFT.raw to (0..4).toSet(), BudsOption.DOUBLE_TAP_RIGHT.raw to (0..4).toSet(),
        BudsOption.PRESS_AND_HOLD_LEFT.raw to (0..11).toSet(), BudsOption.PRESS_AND_HOLD_RIGHT.raw to (0..11).toSet(),
        BudsOption.TRIPLE_TAP_LEFT.raw to (0..2).toSet(), BudsOption.TRIPLE_TAP_RIGHT.raw to (0..2).toSet(),
        BudsOption.FIVE_TAPS_LEFT.raw to setOf(0, 1), BudsOption.FIVE_TAPS_RIGHT.raw to setOf(0, 1),
        BudsOption.TOUCH_WHILE_WORN.raw to setOf(0, 1),
        BudsOption.IN_EAR_SENSITIVITY_LEFT.raw to (0..100).toSet(),
        BudsOption.IN_EAR_SENSITIVITY_RIGHT.raw to (0..100).toSet(),
        BudsOption.HEAD_GESTURES.raw to setOf(0, 0x10, 0x11),
        BudsOption.MULTIPOINT.raw to setOf(1, 2), BudsOption.MULTIPOINT_SWITCHING.raw to setOf(0, 1),
        BudsOption.ADAPTIVE_ANC.raw to setOf(0, 1), BudsOption.VIVID_TRANSPARENCY.raw to setOf(0, 1),
        // Studio yfy.ts / FlyCC SettingFragment setting ids 35, 24, 25, 27; exact value sets only.
        BudsOption.LEFT_RIGHT_ADAPT.raw to setOf(0, 1, 2, 3),
        BudsOption.DIGITAL_CROWN.raw to setOf(0, 1), BudsOption.ANC_BUTTON.raw to setOf(0, 1, 2, 3),
        BudsOption.MAX_COLOR.raw to (0..9).toSet(),
    )

    /** Whether every value of a further setting may be written (the UI enables its control only then). */
    fun isApproved(option: BudsOption): Boolean =
        approvedSettings[option.raw]?.containsAll(option.values) == true

    /** Read only: `0x2C83` modules from the Airoha SDK (touch, auto power off, in-ear, share mode). */
    private val mmiReadModules = setOf(0, 1, 2, 12)

    /** FOTA write states (`0x1C06`/`0x1C13`); hoisted: checkFota runs on every send. */
    private val fotaStates = setOf(0x0300, 0x0301, 0x0310, 0x0311)

    /** S52 check reads that may be relayed to the partner bud, exact shapes in [checkFota]. */
    private val S52_RELAY_READ_IDS = setOf(
        S52Sounds.CMD_PAGE_READ, S52Sounds.CMD_HASH, S52Sounds.CMD_PARTITION_INFO,
        S52Sounds.CMD_QUERY_STATE, S52Sounds.CMD_FOTA_START, S52Sounds.CMD_AE_INFO,
    )

    data class Verdict(val allowed: Boolean, val reason: String)

    /**
     * Firmware/chip-aware check, used by [BudsSession] on every send. The
     * stateless [check] cannot tell a test-build command from a
     * Conversation Awareness write (same setting 33) or an S52 sound-area
     * write from a generic flash write, so it only allowlists exact
     * shapes/values; this overload adds the context:
     * - setting-33 test values only on their exact test firmware;
     * - on an S52, erase/write (direct or relayed) only as exact
     *   sound-area shapes ([S52Sounds.checkChangeFrame]) - generic S52
     *   flashing stays blocked at the guard, not just in preflight;
     * - Max colour (setting 27) never crosses the 0..4 / 5..9 tables:
     *   5..9 needs a current 5..9 on project 0x81 with info flags2 bit 6
     *   ([ExtraSetting.maxColorWriteAllowed]), and a current 5..9 refuses
     *   0..4. [deviceInfo]/[currentMaxColor] are that context; without it
     *   a 5..9 write is refused here (the stateless [check] has no context
     *   and keeps the plain 0..9 allowlist for shape-only callers).
     * Everything else is exactly the stateless verdict.
     */
    fun check(
        frame: ByteArray, firmware: String?, chip: String? = null,
        deviceInfo: ByteArray? = null, currentMaxColor: Int? = null,
    ): Verdict {
        val p = RaceFrame.decodeOrNull(frame) ?: return check(frame)
        if (p.type == RaceType.COMMAND && p.id == RaceID.VENDOR && p.payload.size == 5 &&
            p.payload.u8(0) == VendorSub.SET && p.payload.u8(1) == BudsOption.MAX_COLOR.raw &&
            p.payload.u8(2) == 0 && p.payload.u8(3) == 0
        ) {
            val value = p.payload.u8(4)
            val crossesDown = currentMaxColor != null && currentMaxColor in 5..9 && value in 0..4
            if (crossesDown || (value in 5..9 &&
                    !ExtraSetting.maxColorWriteAllowed(currentMaxColor, value, deviceInfo)))
                return Verdict(false, "Max colour $value refused from current $currentMaxColor: " +
                    "0..4 and 5..9 never cross, 5..9 needs current 5..9 on project 0x81 with flags2 bit 6")
        }
        if (p.type == RaceType.COMMAND && p.id == RaceID.VENDOR && p.payload.size == 5 &&
            p.payload.u8(0) == VendorSub.SET && p.payload.u8(1) == TestBuilds.SETTING_ID &&
            p.payload.u8(2) == 0 && p.payload.u8(3) == 0
        ) {
            val value = p.payload.u8(4)
            when {
                value in NodCorrection.SAVE_VALUES && !TestBuilds.savesNods(firmware) ->
                    return Verdict(false, "nod save only on ${TestBuilds.NOD_TEST1_FIRMWARE} / ${TestBuilds.NOD_SAVE_FIRMWARE}")
                value in NodCorrection.VALUES && !TestBuilds.isNodFirmware(firmware) ->
                    return Verdict(false, "nod command only on ${TestBuilds.NOD_FIRMWARE} / ${TestBuilds.NOD_TEST1_FIRMWARE} / ${TestBuilds.NOD_SAVE_FIRMWARE}")
                value in TwoDevices.VALUES && !TestBuilds.isTwoDevicesFirmware(firmware) ->
                    return Verdict(false, "two-devices command only on ${TestBuilds.TWO_DEVICES_FIRMWARE}")
            }
        }
        if (S52Sounds.isS52Context(chip, firmware)) {
            val innerId = if (p.id == RaceID.RELAY && p.payload.size > 2) {
                RaceFrame.decodeOrNullAt(p.payload, 2)?.id
            } else p.id
            if (innerId == S52Sounds.CMD_ERASE || innerId == S52Sounds.CMD_PAGE_PROGRAM) {
                S52Sounds.checkChangeFrame(frame)?.let {
                    return Verdict(false, "S52 flash change refused: $it")
                }
            }
        }
        return check(frame)
    }

    fun check(frame: ByteArray): Verdict {
        val p = RaceFrame.decodeOrNull(frame) ?: return Verdict(false, "not a valid RACE frame: ${frame.hex()}")
        if (p.type != RaceType.COMMAND) return Verdict(false, "only CMD (0x5A) allowed")
        val d = p.payload

        if (p.id == RaceID.PEQ_REALTIME) {
            // approved + verified 2026-12-03 (audible, both buds, frequency/sign checked with test tones)
            checkRealtimePEQ(d)?.let { return Verdict(false, "custom EQ invalid: $it") }
            return Verdict(true, "Custom EQ live (approved)")
        }
        // Transparency level: approved + verified with the CLI 2026-12-16 (TransparencyGain.kt). The read
        // (0x0901 module 7) is checked before the slot rules, which allow 0x0901 only with module 0.
        if (p.id == TransparencyGain.ANC_ID) {
            // Same 0x0E06/0x0F runtime-gain command: transparency slider (1 dB steps)
            // and Pro DSP gain trim (0.5 dB steps), both -6..+6 dB, target 2 only.
            if (TransparencyGain.check(d) == null) return Verdict(true, "Transparency level (approved)")
            val ok = d.size == 5 && d.u8(0) == 0 && d.u8(1) == 0x0F && d.u8(4) == 2 &&
                d.u16(2).toShort().toInt().let { it in -600..600 && it % 50 == 0 }
            return if (ok) Verdict(true, "ANC runtime gain (approved)")
                else Verdict(false, "transparency level: ${TransparencyGain.check(d)}")
        }
        if (p.id == RaceID.EQ_CURRENT && TransparencyGain.isReadPayload(d)) return Verdict(true, "Read transparency level")
        if (p.id == 0x2C01) {
            // Find My Buds (Studio yfy.ts RACE_FIND_ME): [blink, ring, target], exact shape only.
            val ok = d.size == 3 && d.u8(0) <= 1 && d.u8(1) <= 1 && d.u8(2) <= 2
            return if (ok) Verdict(true, "Find My Buds (approved)") else Verdict(false, "Find My Buds shape")
        }
        if (p.id == DspControls.LEAKAGE_ID) {
            val ok = d.size == 2 && d.u8(0) == 0 && d.u8(1) <= 1
            return if (ok) Verdict(true, "Ear tip fit (approved)") else Verdict(false, "Ear fit shape")
        }
        if (p.id == DspControls.ENV_ID) {
            val ok = d.size == 1 && (d.u8(0) == 2 || d.u8(0) == 3)
            return if (ok) Verdict(true, "Ambient/wind read (approved)") else Verdict(false, "Env shape")
        }
        checkFota(p.id, d)?.let { return it }
        if (p.id == RaceID.NVKEY_WRITE || p.id == RaceID.NVKEY_PREPARE || p.id == RaceID.RELAY ||
            p.id == RaceID.PEQ_GROUP_APPLY || p.id == RaceID.EQ_SELECT || p.id == RaceID.EQ_CURRENT
        ) {
            // custom EQ slots: approved + verified with the CLI 2026-12-05 (overwrite slot 1, create free slot 3)
            PEQSlots.check(p.id, d)?.let { return Verdict(false, "EQ slot: $it") }
            return Verdict(true, "EQ slot (approved)")
        }
        if (p.id == RaceID.TARGETS && d.isEmpty()) return Verdict(true, "Read targets")
        if (p.id == RaceID.NVKEY_READ && d.size == 4) return Verdict(true, "Read NVKEY")
        if (p.id == RaceID.MMI_CONFIG_GET && d.size == 2 && d.u16(0) in mmiReadModules) {
            return Verdict(true, "Read MMI config")
        }
        // Read only, verified with the CLI on AB1571AM 2026-12-08 (protocol.md, "Read-only SDK commands").
        if (p.id == RaceID.AUDIO_LINK && d.isEmpty()) return Verdict(true, "Read audio link")
        if (p.id == RaceID.BUILD_INFO && d.isEmpty()) return Verdict(true, "Read build info")
        if (p.id == RaceID.VENDOR && d.isNotEmpty()) {
            val sub = d.u8(0)
            if (sub == VendorSub.SETTINGS && d.size == 1) return Verdict(true, "Read settings")
            if (sub == VendorSub.INFO && d.size == 7) return Verdict(true, "Read device info")
            if (sub == VendorSub.SET && d.size == 5 && d.u8(2) == 0 && d.u8(3) == 0 &&
                approvedSettings[d.u8(1)]?.contains(d.u8(4)) == true
            ) {
                return Verdict(true, "Setting ${hexPrefixed(d.u8(1), 2)} set (approved)")
            }
        }
        return Verdict(false, "not approved: ${frame.hex()}")
    }

    /**
     * FOTA frames (AB157x TWS, ported from AirReps Studio/FlyCC): only the exact
     * command shapes [FotaFlash] sends. Session preflight (project/chip/battery/
     * package SHA) gates whether a flash may start at all.
     */
    private fun checkFota(id: Int, d: ByteArray): Verdict? {
        fun ok(label: String) = Verdict(true, label)
        fun bad(why: String) = Verdict(false, "FOTA: $why")
        fun u32(o: Int): Long = d.u8(o).toLong() or (d.u8(o + 1).toLong() shl 8) or
            (d.u8(o + 2).toLong() shl 16) or (d.u8(o + 3).toLong() shl 24)
        return when (id) {
            0x1C14 -> if (d.size == 1 && d.u8(0) == 0) ok("FOTA query partition") else bad("query partition shape")
            // Single-unit Max (AB1562, MaxFlash): exact shapes only, recipient byte as reported.
            // kind 0 = update area (Max), kind 1 = sound area (S52 check).
            0x1C00 -> if (d.size == 3 && d.u8(0) == 1 && d.u8(1) == 0xFF && d.u8(2) <= 1)
                ok("FOTA query partition") else bad("partition shape")
            // S52 sound check reads: AE info / update state, exact shape only.
            0x1C09 -> if (d.size == 2 && d.u8(0) == 1 && d.u8(1) == 0xFF)
                ok("S52 AE info read") else bad("AE info shape")
            0x1C04 -> if (d.size == 2 && d.u8(0) == 1 && d.u8(1) == 0xFF)
                ok("S52 update state read") else bad("update state shape")
            0x1C08 -> if (d.size == 2 && ((d.u8(0) == 3 && d.u8(1) == 1) ||
                (d.u8(0) == 1 && (d.u8(1) == 0xFF || d.u8(1) == 1)))) ok("FOTA start") else bad("start shape")
            0x1C1C -> if (d.size == 2 && d.u8(0) == 1 && d.u8(1) == 0) ok("FOTA transmit interval") else bad("interval shape")
            0x1C0A -> if (d.isEmpty() || (d.size == 2 && d.u8(0) == 1)) ok("FOTA transaction") else bad("transaction shape")
            0x1C10, 0x1C12, 0x1C11 -> if (d.isEmpty()) ok("FOTA transaction/commit") else bad("empty payload expected")
            0x1C02 -> if (d.size == 2 && d.u8(0) == 1) ok("Max FOTA commit") else bad("Max commit shape")
            0x0430 -> if (d.size == 4 && d.u8(0) == 1 && d.u8(3) == 0) ok("Max FOTA unlock") else bad("Max unlock shape")
            0x0404 -> if (d.size == 11 && d.u8(0) == 1 && u32(7) == 4096L) ok("Max FOTA erase sector") else bad("Max erase shape")
            0x1C06 -> if ((d.size == 2 && d.u16(0) in fotaStates) ||
                (d.size == 4 && d.u8(0) == 1 && d.u8(2) == 0x11 && d.u8(3) == 0x02))
                ok("FOTA write state") else bad("state not allowed")
            0x1C13 -> if (d.size == 4 && d.u16(0) in fotaStates && d.u16(0) == d.u16(2)) ok("FOTA TWS write state") else bad("TWS state shape")
            0x1C01 -> if (d.size == 3 && d.u8(0) == 1) ok("FOTA integrity check") else bad("integrity shape")
            // 10-byte AB157x hash/status, or S52 hash [01 FF 00 addr32 len32].
            0x0431, 0x0433 -> if ((d.size == 10 && d.u8(1) <= 1) ||
                (id == 0x0431 && d.size == 11 && d.u8(0) == 1 && d.u8(1) == 0xFF && d.u8(2) == 0))
                ok("FOTA partition hash/status read") else bad("hash shape")
            // Lab Firmware Dumper: read one 256-byte flash page, storage 0 only. Read-only.
            0x0403 -> if (d.size == 6 && d.u8(0) == 0 && d.u8(1) == 1) ok("Lab flash page read") else bad("page read shape")
            0x0432 -> {
                if (d.size != 18) bad("dual erase size")
                else if ((u32(1) != 0L && u32(1) != 4096L) || (u32(10) != 0L && u32(10) != 4096L) ||
                    (u32(1) == 0L && u32(10) == 0L)) bad("dual erase lengths")
                else ok("FOTA dual erase sector")
            }
            0x0402 -> checkPageProgram(d)?.let { bad(it) } ?: ok("FOTA page program")
            RaceID.RELAY -> {
                val inner = if (d.size > 2) RaceFrame.decodeOrNullAt(d, 2) else null
                when {
                    inner == null || inner.type != RaceType.COMMAND -> null
                    inner.id == 0x0402 -> {
                        // An exact S52 sound-area write, or the FOTA page program.
                        if (S52Sounds.checkChangePacketOrNull(inner) == null) {
                            ok("S52 partner sound write relay")
                        } else {
                            checkPageProgram(inner.payload)?.let { bad("relay $it") }
                                ?: ok("FOTA partner page program relay")
                        }
                    }
                    // S52 partner sound-area erase + check reads, exact shapes
                    // only (bounded to the sound area for the erase).
                    inner.id == S52Sounds.CMD_ERASE ->
                        S52Sounds.checkChangePacketOrNull(inner)?.let { bad("relay $it") }
                            ?: ok("S52 partner sound erase relay")
                    inner.id in S52_RELAY_READ_IDS ->
                        checkFota(inner.id, inner.payload)?.let {
                            if (it.allowed) ok("S52 partner read relay") else it
                        }
                    else -> null // other relays fall through to the EQ slot rules
                }
            }
            else -> null
        }
    }

    /** `0x0402`: [storage][count] then count × [crc8][addr LE32][256 bytes]. Null = valid. */
    private fun checkPageProgram(d: ByteArray): String? {
        if (d.size < 2) return "page program size"
        val count = d.u8(1)
        if (count !in 1..2 || d.size != 2 + count * 261) return "page count/size"
        for (i in 0 until count) {
            val o = 2 + i * 261
            if (d.u8(o) != FotaPackage.crc8Airoha(d, o + 5, o + 261)) return "page CRC"
        }
        return null
    }

    /** Structure check for `0x0E03` payloads, mirror of check_peq_realtime() in tools/race_cli.py. Null = allowed. */
    /** Rate ids a realtime PEQ payload may carry; computed once, not per send. */
    private val realtimeRateIDs: Set<Int> =
        AirohaPEQ.realtimeRates.mapNotNull { AirohaPEQ.rateIDs[it] }.toSet()

    internal fun checkRealtimePEQ(payload: ByteArray): String? {
        val blocks = AirohaPEQ.parseRealtimePayload(payload) ?: return "layout"
        if (blocks.size !in 1..realtimeRateIDs.size) return "${blocks.size} blocks"
        // Duplicate/unknown rate check without building the list/set; the
        // list is only built for the error message, exactly as before.
        var ratesOk = true
        for (i in blocks.indices) {
            if (blocks[i].rateID !in realtimeRateIDs) ratesOk = false
            for (j in 0 until i) if (blocks[j].rateID == blocks[i].rateID) ratesOk = false
        }
        if (!ratesOk) return "rates ${blocks.map { it.rateID }}"
        for (b in blocks) {
            val n = if (b.shorts.isEmpty()) 0 else b.shorts[0].toInt()
            if (n !in 1..AirohaPEQ.MAX_BANDS || b.shorts.size != 3 + 10 * n) return "band count $n"
        }
        return null
    }
}
