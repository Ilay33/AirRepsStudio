package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.sound.AirohaPEQ
import io.github.ilay33.airrepsstudio.race.sound.PEQBand

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Experimental Bluetrum (BT892x/BT893x) controls, ported from AirReps Studio v1.19.0
 * `src/lib/bluetrum.ts` (hardware-verified there on a Pro 3 SE, not hardware-verified in this app).
 * All three writes are RAM-only upstream: ANC with `save_flag` forced 0 (factory flash
 * calibration untouched), live EQ, and AEC mic params. They only run behind
 * [ExperimentalGate] + [WriteGuard], with ACK/read-back verification in [BudsSession].
 * The FOT/OTA auth magic is never built or allowed here.
 */
object BluetrumControls {
    /** Append CRC-16/CCITT-FALSE little-endian (Studio `appendBluetrumCrc16`). */
    fun appendCrc16(body: ByteArray): ByteArray {
        val crc = Bluetrum.crc16(body)
        return body + byteArrayOf((crc and 0xFF).toByte(), ((crc shr 8) and 0xFF).toByte())
    }

    /**
     * 16-byte ANC frame (Studio `buildBluetrumAncFrame`): channel 3 = both buds,
     * bit_ctl 0x00 off / 0x01 ANC / 0x21 transparency, `save_flag` bit 1 ALWAYS 0,
     * FF/FB trim in 0.2 dB steps clamped -30..+30.
     */
    fun ancFrame(mode: CloneNoiseMode, ffTrimSteps: Int = 0, fbTrimSteps: Int = 0): ByteArray {
        var bitCtl = when (mode) {
            CloneNoiseMode.ANC -> 0x01
            CloneNoiseMode.TRANSPARENCY -> 0x21
            else -> 0x00
        }
        bitCtl = bitCtl and 0x02.inv() // never save to factory flash
        val body = byteArrayOf(
            0x41, 0x4E, 0x43, 0x00, 11, 3, bitCtl.toByte(), 0x00,
            ffTrimSteps.coerceIn(-30, 30).toByte(), fbTrimSteps.coerceIn(-30, 30).toByte(),
            0x00, 0x00, 0x00, 0x00,
        )
        return appendCrc16(body)
    }

    /** 10-byte RAM-only AEC write (Studio `buildBluetrumAecFrame`); replies `aec ok`. */
    fun aecFrame(a: Bluetrum.Aec): ByteArray = byteArrayOf(
        0x61, 0x65, 0x63,
        a.micAnalogGain.coerceIn(0, 31).toByte(),
        a.micDigitalGain.coerceIn(0, 63).toByte(),
        a.micPostGain.coerceIn(0, 15).toByte(),
        (a.noiseThreshold.coerceIn(0, 0xFFFF) and 0xFF).toByte(),
        ((a.noiseThreshold.coerceIn(0, 0xFFFF) shr 8) and 0xFF).toByte(),
        a.echoLevel.coerceIn(0, 31).toByte(),
        a.farOffset.coerceIn(0, 255).toByte(),
    )

    /**
     * Live parametric EQ frame `EQ0#` (Studio `buildBluetrumEqFrame`): Q27 biquad words
     * [+b0, +b2, -a1, +b1, -a2] for protocol 1 (BT892x/893x), Q23 for legacy protocol 0,
     * master pre-gain in Q23. Bands are clamped to the probed maximum by the caller/guard.
     */
    fun eqFrame(bands: List<PEQBand>, protocolVersion: Int, maxBands: Int, preGainDb: Double? = null): ByteArray {
        val used = bands.take(maxBands.coerceIn(1, 12))
        require(used.isNotEmpty()) { "Bluetrum EQ requires at least 1 band" }
        val maxBoost = used.filter { it.enabled }.maxOfOrNull { it.gain } ?: 0.0
        val gainDb = preGainDb ?: if (maxBoost > 0) -minOf(12.0, maxBoost) else 0.0
        val totalGainQ23 = (10.0.pow(gainDb / 20.0) * (1 shl 23)).roundToInt().coerceIn(1, 0x07FFFFFF)
        val size = 14 + used.size * 20
        val body = ByteArray(4 + size)
        body[0] = 0x45; body[1] = 0x51; body[2] = 0x30; body[3] = 0x23
        body[4] = (size and 0xFF).toByte(); body[5] = ((size shr 8) and 0xFF).toByte()
        body[6] = 0; body[7] = used.size.toByte()
        putLe32(body, 14, totalGainQ23)
        val shift = if (protocolVersion == 1) 27 else 23
        val scale = 2.0.pow(shift)
        used.forEachIndexed { i, band ->
            val words = if (!band.enabled || kotlin.math.abs(band.gain) < 0.01) {
                intArrayOf(scale.toInt(), 0, 0, 0, 0)
            } else {
                // AirohaPEQ.biquad: unnormalised (b0,b1,b2,a0,a1,a2); normalise by a0.
                val c = AirohaPEQ.biquad(band.clamped, 44100.0)
                fun q(v: Double) = (v / c[3] * scale).roundToInt().coerceIn(-0x7FFFFFFF, 0x7FFFFFFF)
                intArrayOf(q(c[0]), q(c[2]), q(-c[4]), q(c[1]), q(-c[5]))
            }
            words.forEachIndexed { w, v -> putLe32(body, 18 + i * 20 + w * 4, v) }
        }
        return appendCrc16(body)
    }

    private fun putLe32(b: ByteArray, o: Int, v: Int) {
        for (i in 0..3) b[o + i] = (v shr (8 * i)).toByte()
    }

    /** ANC ACK: `['Y', 0, err, checksum]`; null when not an ACK. */
    fun parseAncAck(frame: ByteArray): Boolean? {
        if (frame.size < 4 || frame[0] != 0x59.toByte() || frame[1].toInt() != 0) return null
        val err = frame[2].toInt() and 0xFF
        val chk = frame[3].toInt() and 0xFF
        if (chk != (-(0x59 + err)) and 0xFF) return null
        return err == 0
    }

    /** EQ ACK: `['A', bandNum, err, checksum]`; null when not an ACK. */
    fun parseEqAck(frame: ByteArray): Boolean? {
        if (frame.size < 4 || frame[0] != 0x41.toByte()) return null
        val bandNum = frame[1].toInt() and 0xFF
        val err = frame[2].toInt() and 0xFF
        val chk = frame[3].toInt() and 0xFF
        if (chk != (-(0x41 + bandNum + err)) and 0xFF) return null
        return err == 0
    }

    fun isAecOk(frame: ByteArray): Boolean =
        frame.size >= 6 && frame.copyOf(6).toString(Charsets.US_ASCII) == "aec ok"

    /**
     * Exact-shape allowlist for experimental writes. ANC: 16 B, save_flag bit clear, CRC
     * valid, trims in range. EQ: `EQ0#`, size/band-count consistent, CRC valid.
     * AEC: 10 B, fields in range. FOT magic and everything else: blocked.
     */
    object WriteGuard {
        fun check(frame: ByteArray): Boolean {
            fun u(i: Int) = frame[i].toInt() and 0xFF
            return when {
                frame.size == 16 && frame[0] == 0x41.toByte() && frame[1] == 0x4E.toByte() &&
                    frame[2] == 0x43.toByte() ->
                    u(3) == 0 && u(4) == 11 && u(5) == 3 &&
                        u(6) in setOf(0x00, 0x01, 0x21) && u(6) and 0x02 == 0 && u(7) == 0 &&
                        frame[8].toInt() in -30..30 && frame[9].toInt() in -30..30 &&
                        (10..13).all { u(it) == 0 } && Bluetrum.verifyCrc16(frame)
                frame.size >= 26 && frame[0] == 0x45.toByte() && frame[1] == 0x51.toByte() &&
                    frame[2] == 0x30.toByte() && frame[3] == 0x23.toByte() -> {
                    val size = u(4) or (u(5) shl 8)
                    val bands = u(7)
                    bands in 1..12 && size == 14 + bands * 20 && frame.size == size + 6 &&
                        u(6) == 0 && (8..13).all { u(it) == 0 } && Bluetrum.verifyCrc16(frame)
                }
                frame.size == 10 && frame[0] == 0x61.toByte() && frame[1] == 0x65.toByte() &&
                    frame[2] == 0x63.toByte() ->
                    u(3) in 0..31 && u(4) in 0..63 && u(5) in 0..15 && u(8) in 0..31
                else -> false
            }
        }
    }

    /**
     * Known Bluetrum family from the read-only probe: valid `EQ?#` caps (protocol 0/1,
     * 1..12 bands) and `ANC*` present. Null = unknown hardware: writes stay off.
     */
    fun knownFamily(eqCaps: Bluetrum.EqCaps?, ancPresent: Boolean): String? {
        if (eqCaps == null || !ancPresent) return null
        if (eqCaps.protocolVersion !in 0..1 || eqCaps.maxBands !in 1..12) return null
        return "bluetrum-eq${eqCaps.protocolVersion}-${eqCaps.maxBands}bands"
    }

    /** Settings parsed from the probe answers by label. */
    data class Settings(
        val identity: String? = null, val eqCaps: Bluetrum.EqCaps? = null,
        val ancPresent: Boolean = false, val drcCaps: Bluetrum.DrcCaps? = null,
        val aec: Bluetrum.Aec? = null,
    )

    fun parseSettings(eqRaw: ByteArray?, ancRaw: ByteArray?, drcRaw: ByteArray?, aecRaw: ByteArray?): Settings {
        val caps = eqRaw?.let { Bluetrum.parseEqCaps(it) }
        val anc = ancRaw?.let { Bluetrum.ancPresent(it) } ?: false
        return Settings(
            identity = knownFamily(caps, anc), eqCaps = caps, ancPresent = anc,
            drcCaps = drcRaw?.let { Bluetrum.parseDrcCaps(it) },
            aec = aecRaw?.let { Bluetrum.parseAec(it) },
        )
    }
}
