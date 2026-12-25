package io.github.ilay33.airrepsstudio.race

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
        SettingID.CONVERSATION_AWARENESS to setOf(1, 2),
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

    data class Verdict(val allowed: Boolean, val reason: String)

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
            0x1C00 -> if (d.size == 3 && d.u8(0) == 1 && d.u8(1) == 0xFF && d.u8(2) == 0)
                ok("Max FOTA query partition") else bad("Max partition shape")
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
            0x0431, 0x0433 -> if (d.size == 10 && d.u8(1) <= 1) ok("FOTA partition hash/status read") else bad("hash shape")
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
                if (inner != null && inner.id == 0x0402 && inner.type == RaceType.COMMAND) {
                    checkPageProgram(inner.payload)?.let { bad("relay $it") } ?: ok("FOTA partner page program relay")
                } else null // other relays fall through to the EQ slot rules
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
