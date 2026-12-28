package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.protocol.ChimeVolume
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.le16
import io.github.ilay33.airrepsstudio.race.protocol.le32
import io.github.ilay33.airrepsstudio.race.protocol.u16
import io.github.ilay33.airrepsstudio.race.protocol.u8

// Custom EQ slots stored on the buds ("Customize 1–4"), the way Flycc Android 2.0.29 saves them.
// HCI capture 2026-12-05, verified with tools/race_cli.py peq-save on both buds (docs/protocol.md).
// Mirror of RaceKit/PEQSlots.swift and tools/peq_slots.py.
//
// Per slot n (0…3), each NVKEY first to the partner bud (relay 0x0D01), then to the agent, every write preceded
// by 0x0A03 <data length>:
//   0xEF00+n  UI data (the bands as the editor shows them)
//   0xEF10+n  extra: 0x65+n, group 6+n, 44100, band count
//   0xE42C+n  coefficients: the 0x0E03 payload without its leading 00, 48 kHz block first
// A slot not yet in the PEQ group list 0xE402 is appended there. Then 0x09FD 00 <key> and 0x0900 00 00 <index>.
// 0xE430 ("slot 5") holds a flat system curve and is never written.

/** Swift's `rounded()`: half away from zero. */
internal fun roundHalfAway(v: Double): Double = if (v < 0) -Math.floor(-v + 0.5) else Math.floor(v + 0.5)

data class SlotKeys(val ui: Int, val extra: Int, val coef: Int)

data class GroupEntry(val path: Int, val key: Int)

object PEQSlots {
    const val COUNT = 4
    const val UI_BASE = 0xEF00
    const val EXTRA_BASE = 0xEF10
    const val COEF_BASE = 0xE42C
    const val GROUP_LIST = 0xE402

    /** Rate order Flycc uses for saved slots. */
    val rates: List<Double> = listOf(48000.0, 44100.0)

    /** Flycc's starting point for a custom EQ, also what "reset slot" writes: ten bands at 0 dB, Q 2. */
    val flatBands: List<PEQBand> =
        listOf(32, 64, 125, 250, 500, 1000, 2000, 4000, 8000, 16000).map { PEQBand(it.toDouble(), 0.0, 2.0) }

    /** Keys a group list may contain: the five factory presets, their path-1 variants and the custom slots. */
    internal val groupKeys: Set<Int> =
        ((0 until 5).map { 0xE410 + it } + listOf(0xE42A, 0xE42B) + (0 until COUNT).map { COEF_BASE + it }).toSet()

    fun keys(slot: Int): SlotKeys {
        require(slot in 0 until COUNT)
        return SlotKeys(UI_BASE + slot, EXTRA_BASE + slot, COEF_BASE + slot)
    }

    /** `0xEF00+n`: `01 00 00 00`, ten 18-byte records, one trailing `00`. Unused records: type `00 00 02`, rest 0. */
    fun uiData(bands: List<PEQBand>): ByteArray {
        var out = bytesOf(1, 0, 0, 0)
        for (i in 0 until AirohaPEQ.MAX_BANDS) {
            out += if (i < bands.size) {
                val b = bands[i]
                bytesOf(0, 1, 2) +
                    le32(roundHalfAway(b.frequency * 100).toLong()) +
                    le32(roundHalfAway(b.gain * 100).toLong()) +
                    le32((b.frequency / b.q * 100).toLong()) +
                    le16(roundHalfAway(b.q * 100).toInt()) +
                    bytesOf(0)
            } else {
                bytesOf(0, 0, 2) + ByteArray(15)
            }
        }
        return out + bytesOf(0)
    }

    /** Bands from `0xEF00+n`; null when the slot is empty or the layout is unknown. */
    fun decodeUI(d: ByteArray): List<PEQBand>? {
        if (d.size != 185 || !(d.u8(0) == 1 && d.u8(1) == 0 && d.u8(2) == 0 && d.u8(3) == 0)) return null
        val bands = mutableListOf<PEQBand>()
        for (i in 0 until AirohaPEQ.MAX_BANDS) {
            val r = 4 + 18 * i
            if (!(d.u8(r) == 0 && d.u8(r + 1) == 1 && d.u8(r + 2) == 2)) continue
            val hz = u32(d, r + 3).toDouble() / 100
            val gain = u32(d, r + 7).toInt().toDouble() / 100
            val q = d.u16(r + 15).toDouble() / 100
            bands += PEQBand(hz, gain, q)
        }
        return bands
    }

    /** `0xEF10+n`. */
    fun extraData(slot: Int, bandCount: Int): ByteArray =
        le32(0x65L + slot) + le32(6L + slot) + le32(44100) + le32(bandCount.toLong()) + bytesOf(0, 0)

    /**
     * `0xE42C+n`: the realtime payload without the leading 00, 48 kHz first. Flycc always stores master gain 0;
     * FlyEQ stores the level-matching gain it also sends live.
     */
    fun coefficientData(bands: List<PEQBand>, masterGain: Double = 0.0): ByteArray =
        AirohaPEQ.realtimePayload(bands, masterGain, rates).let { it.copyOfRange(1, it.size) }

    /** Group list: count u16, per group: entry count u16, per entry path u16 + key u16. Null when malformed. */
    fun parseGroupList(d: ByteArray): List<List<GroupEntry>>? {
        if (d.size < 2) return null
        var off = 2
        val groups = mutableListOf<List<GroupEntry>>()
        repeat(d.u16(0)) {
            if (off + 2 > d.size) return null
            val n = d.u16(off)
            off += 2
            if (off + 4 * n > d.size) return null
            groups += (0 until n).map { GroupEntry(d.u16(off + 4 * it), d.u16(off + 4 * it + 2)) }
            off += 4 * n
        }
        return if (off == d.size) groups else null
    }

    /** The group list with the slot's coefficient key appended (unchanged when it is already there). */
    fun groupList(current: ByteArray, addingSlot: Int): ByteArray? {
        val groups = parseGroupList(current)?.toMutableList() ?: return null
        val key = keys(addingSlot).coef
        if (groups.any { g -> g.any { it.key == key } }) return current
        groups += listOf(GroupEntry(0, key))
        var out = le16(groups.size)
        for (g in groups) {
            out += le16(g.size)
            for (e in g) out += le16(e.path) + le16(e.key)
        }
        return out
    }

    /** `0x0900` index (1-based) of the group holding the slot's coefficients, null when it is not in the list. */
    fun selectionIndex(groupList: ByteArray, slot: Int): Int? {
        val key = keys(slot).coef
        val i = parseGroupList(groupList)?.indexOfFirst { g -> g.any { it.key == key } } ?: return null
        return if (i < 0) null else i + 1
    }

    // ---- Outgoing guard

    /** Structure check for the slot frames, mirror of check_slot_frame() in tools/race_cli.py. Null = allowed. */
    internal fun check(id: Int, d: ByteArray, relayed: Boolean = false): String? {
        when (id) {
            RaceID.NVKEY_PREPARE ->
                return if (d.size == 2 && d.u16(0) in 1..1024) null else "invalid length"
            RaceID.EQ_CURRENT ->
                return if (d.size == 2 && d.u8(0) == 0 && d.u8(1) == 0) null else "invalid"
            RaceID.EQ_SELECT ->
                return if (!relayed && d.size == 3 && d.u8(0) == 0 && d.u8(1) == 0 && d.u8(2) in 1..9) null else "invalid"
            RaceID.PEQ_GROUP_APPLY ->
                return if (d.size == 3 && d.u8(0) == 0 &&
                    ((d.u16(1) - COEF_BASE) in 0 until COUNT || OldLayoutSlots.isCoefKey(d.u16(1)))) null else "invalid"
            RaceID.RELAY -> {
                if (relayed || d.size < 8) return "invalid relay"
                val innerBytes = d.copyOfRange(2, d.size)
                val inner = RaceFrame.decodeOrNull(innerBytes) ?: return "invalid relay"
                if (inner.type != RaceType.COMMAND || !inner.bytes.contentEquals(innerBytes)) return "invalid relay"
                if (inner.id == RaceID.NVKEY_READ && inner.payload.size == 4) return null
                if (inner.id !in setOf(RaceID.NVKEY_WRITE, RaceID.NVKEY_PREPARE, RaceID.PEQ_GROUP_APPLY)) {
                    return "relay: command not allowed"
                }
                return check(inner.id, inner.payload, relayed = true)
            }
            RaceID.NVKEY_WRITE -> {
                if (d.size < 3) return "too short"
                val key = d.u16(0)
                val data = d.copyOfRange(2, d.size)
                if (slotIndex(key, UI_BASE) != null) {
                    val bands = decodeUI(data)
                    val ok = bands != null && bands.isNotEmpty() && uiData(bands).contentEquals(data) &&
                        runCatching { AirohaPEQ.validate(bands) }.isSuccess
                    return if (ok) null else "invalid UI data"
                }
                slotIndex(key, EXTRA_BASE)?.let { slot ->
                    return if ((1..AirohaPEQ.MAX_BANDS).any { data.contentEquals(extraData(slot, it)) }) null
                    else "invalid extra data"
                }
                if (slotIndex(key, COEF_BASE) != null) {
                    return OutgoingGuard.checkRealtimePEQ(bytesOf(0) + data)?.let { "invalid coefficients: $it" }
                }
                // Apple-mode repair (Studio iphoneIdentity.ts): exactly [0x01] to 0xFB00, nothing else.
                if (key == 0xFB00) {
                    return if (data.contentEquals(byteArrayOf(1))) null else "invalid apple mode"
                }
                // Lab identity write (experimental, Advanced Lab only): exact shapes only.
                // Factory calibration / private / pairing / unknown keys stay refused below.
                if (key in IDENTITY_WRITE_KEYS) return checkIdentityWrite(key, data)
                if (key == 0xFC06 || key == 0x1002) return "identity/chip key not writable"
                // Chime/prompt volume (Studio dspControls.ts): NVKEY 0xE084, only byte[1] level
                // changes; record must keep the AB157x layout (levels, level<levels, percent curve).
                // Factory ANC acoustic calibration: never written.
                if (key == 0xE1E5 || key == 0xE1C0) return "factory calibration not allowed"
                // ANC/transparency gain trim (Studio dspControls.ts): 12-byte 0xE1E0, gains in bounds.
                if (key == DspControls.ANC_STATUS_KEY) {
                    val g = DspControls.parseAncGain(data)
                    val ok = g != null && g.ancCentiDb in DspControls.ANC_GAIN_RANGE &&
                        g.passthruCentiDb in DspControls.PASSTHRU_GAIN_RANGE
                    return if (ok) null else "invalid ANC gain"
                }
                // A2DP latency (Studio dspControls.ts): 21-byte 0xE440 layout, fields in bounds.
                if (key == DspControls.A2DP_LATENCY_KEY) {
                    val l = DspControls.parseA2dp(data)
                    val ok = l != null && l.normalMs in 80..200 && l.gameMs in 60..140 &&
                        data.u16(3) in 80..200 && data.u16(7) in 60..200
                    return if (ok) null else "invalid A2DP latency"
                }
                if (key == 0xE084) {
                    return if (ChimeVolume.isLayout(data)) null else "invalid chime volume"
                }
                if (key in setOf(0xF203, 0xF202, 0x3901)) {
                    return if (data.size in 1..32 && data.none { it == 0.toByte() }) null else "invalid bluetooth name"
                }
                if (key == GROUP_LIST) {
                    val groups = parseGroupList(data)
                    val ok = groups != null && groups.size in 5..9 && groups.all { g -> g.all { it.key in groupKeys } }
                    return if (ok) null else "invalid group list"
                }
                // Old layout (Max V3 TB): approved 2026-12-15 for the function test's save trial.
                val old = OldLayoutSlots.checkWrite(key, data)
                if (old is OldLayoutSlots.Verdict.Checked) return old.refusal
                return "NVKEY 0x%04X not allowed".format(key)
            }
            else -> return "unknown"
        }
    }

    /** Identity records the Lab may write (FB00 Apple mode is handled separately, [0x01] only). */
    val IDENTITY_WRITE_KEYS: Set<Int> = setOf(0xFB01, 0xFB17, 0xFB18, 0xFB02, 0xFB07, 0xFB19, 0xFB24)

    /**
     * Exact-shape check for a Lab identity write. Null = allowed at guard level;
     * [BudsSession.labWriteIdentity] additionally enforces the per-project length
     * (S705 L/R serial <= 12, S865 <= 18, unknown project refuses L/R serials).
     * Printable ASCII means 0x21..0x7E: no spaces, no NUL, no controls.
     */
    internal fun checkIdentityWrite(key: Int, data: ByteArray): String? {
        fun printable(range: IntRange): Boolean =
            data.size in range && data.all { (it.toInt() and 0xFF) in 0x21..0x7E }
        // Studio v2.3.1: a serial/maker record has an exact length; a
        // shorter value is filled up with trailing spaces (see
        // IdentityCheck.padToExpected). The core stays printable with no
        // spaces; only trailing pad spaces are allowed. Maker text may
        // contain a space inside ("Apple Inc." is exactly 10).
        fun padded(range: IntRange, minCore: Int, allowInnerSpace: Boolean = false): Boolean {
            if (data.size !in range) return false
            val core = data.dropLastWhile { it == ' '.code.toByte() }
            if (core.size < minCore) return false
            val lo = if (allowInnerSpace) 0x20 else 0x21
            return core.first() != ' '.code.toByte() &&
                core.all { (it.toInt() and 0xFF) in lo..0x7E }
        }
        return when (key) {
            0xFB01 -> if (padded(10..12, 10)) null else "invalid serial"
            0xFB17, 0xFB18 -> if (padded(10..18, 10)) null else "invalid serial"
            0xFB02 -> {
                val text = String(data, Charsets.US_ASCII)
                if (data.size == 5 && text.matches(Regex("A[0-9]{4}"))) null else "invalid model number"
            }
            0xFB07 -> if (padded(1..10, 1, allowInnerSpace = true)) null else "invalid maker"
            0xFB19 -> if (printable(1..8)) null else "invalid build"
            0xFB24 -> if (data.size in 1..2) null else "invalid extra"
            else -> "NVKEY 0x%04X not allowed".format(key)
        }
    }

    private fun slotIndex(key: Int, base: Int): Int? = if (key >= base && key - base < COUNT) key - base else null

    internal fun u32(d: ByteArray, i: Int): Long =
        (0 until 4).fold(0L) { acc, k -> acc or (d.u8(i + k).toLong() shl (8 * k)) }
}

/** What a custom slot on the buds holds. */
sealed class CustomSlotContent {
    /** Not in the group list: nothing was ever saved there. */
    object Empty : CustomSlotContent()

    /** Saved, all bands at 0 dB (also what "reset" writes): shown as free. */
    object Flat : CustomSlotContent()
    data class Bands(val bands: List<PEQBand>) : CustomSlotContent()

    /** Saved, but the UI data could not be read (another app's layout); still selectable. */
    object Unknown : CustomSlotContent()

    val isFree: Boolean get() = this == Empty || this == Flat
}

data class CustomSlot(
    /** 0…3 ("Customize 1–4"). */
    val index: Int,
    val content: CustomSlotContent,
    /** `0x0900` index, null when the slot is not in the group list. */
    val selection: Int?,
)
