package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.le16
import io.github.ilay33.airrepsstudio.race.protocol.u16
import io.github.ilay33.airrepsstudio.race.protocol.u8

/**
 * Pro DSP controls (Studio dspControls.ts, verified vs FlyCC Airoha SDK + stock 865.10 NVDM).
 * Safety: never writes factory ANC calibration NVKEYs 0xE1E5 / 0xE1C0 (guard refuses explicitly).
 * Every write rewrites only changed bytes of the record read from the buds, both buds, read-back.
 */
object DspControls {
    const val ANC_STATUS_KEY = 0xE1E0
    const val A2DP_LATENCY_KEY = 0xE440
    const val ANC_ID = 0x0E06
    const val LEAKAGE_ID = 0x0E13
    const val LEAKAGE_STATUS_ID = 0x0E14
    const val ENV_ID = 0x0E15

    // ANC gain -6..+3 dB, transparency -6..+6 dB, in 0.01 dB.
    val ANC_GAIN_RANGE = -600..300
    val PASSTHRU_GAIN_RANGE = -600..600

    val ancStatusStock: ByteArray = bytesOf(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    val a2dpStock: ByteArray = bytesOf(0x00, 0x8c, 0, 0x8c, 0, 0x64, 0, 0x8c, 0,
        0xf0, 0, 0xf0, 0, 0xf0, 0, 0xf0, 0, 0xbe, 0, 0x90, 0x01)

    private fun i16(d: ByteArray, o: Int): Int {
        val u = d.u16(o); return if (u >= 0x8000) u - 0x10000 else u
    }
    private fun putI16(d: ByteArray, o: Int, v: Int) {
        val u = v and 0xFFFF; d[o] = (u and 0xFF).toByte(); d[o + 1] = (u shr 8).toByte()
    }
    private fun putU16(d: ByteArray, o: Int, v: Int) = putI16(d, o, v)

    // ---- ANC / transparency runtime gain (0xE1E0 bytes 4..7, live 0x0E06 subcmd 0x0F)
    data class AncGain(val ancCentiDb: Int, val passthruCentiDb: Int)
    fun isAncStatusLayout(raw: ByteArray): Boolean = raw.size == 12
    fun parseAncGain(raw: ByteArray): AncGain? =
        if (isAncStatusLayout(raw)) AncGain(i16(raw, 4), i16(raw, 6)) else null
    /** Copy of [raw] with only bytes 4..7 set (clamped); null when layout invalid. */
    fun encodeAncGain(raw: ByteArray, ancCentiDb: Int, passthruCentiDb: Int): ByteArray? {
        if (!isAncStatusLayout(raw)) return null
        return raw.copyOf().also {
            putI16(it, 4, ancCentiDb.coerceIn(ANC_GAIN_RANGE))
            putI16(it, 6, passthruCentiDb.coerceIn(PASSTHRU_GAIN_RANGE))
        }
    }
    fun ancGainFrame(centiDb: Int): ByteArray =
        // Same verified shape as TransparencyGain.setFrame: target byte 2 required,
        // without it the firmware only answers and applies nothing.
        RaceFrame.encode(RaceType.COMMAND, ANC_ID,
            bytesOf(0, 0x0F) + le16(centiDb.coerceIn(-600, 600) and 0xFFFF) + bytesOf(2))
    fun parseAncGainAnswer(p: ByteArray): Boolean =
        p.size >= 4 && p.u8(0) == 0 && p.u8(1) == 0x0F

    // ---- A2DP latency (0xE440, 21 bytes; bytes 0 and 9..20 preserved)
    data class A2dpLatency(val normalMs: Int, val gameMs: Int)
    /** Site preset chips (ProDspControls): Low 120/80, Ultra Gaming 100/70; stock stays 140/100. */
    val LATENCY_PRESETS = listOf(A2dpLatency(120, 80), A2dpLatency(100, 70))
    fun isA2dpLayout(raw: ByteArray): Boolean {
        if (raw.size != 21) return false
        for (off in 1 until raw.size step 2) {
            val ms = raw.u16(off)
            if (ms == 0 || ms > 2000 || ms % 5 != 0) return false
        }
        return true
    }
    fun parseA2dp(raw: ByteArray): A2dpLatency? =
        if (isA2dpLayout(raw)) A2dpLatency(raw.u16(1), raw.u16(5)) else null
    /** Normal 80..200, game 60..140, 5 ms steps; ext fields follow (site encodeA2dpLatency). */
    fun encodeA2dp(raw: ByteArray, normalMs: Int, gameMs: Int): ByteArray? {
        if (!isA2dpLayout(raw)) return null
        val n = (normalMs.coerceIn(80, 200) / 5) * 5
        val g = (gameMs.coerceIn(60, 140) / 5) * 5
        return raw.copyOf().also {
            putU16(it, 1, n); putU16(it, 3, n)
            putU16(it, 5, g); putU16(it, 7, maxOf(g, raw.u16(7)))
        }
    }

    // ---- Ear tip fit / leakage (0x0E13 start/stop, indication; 0x0E14 status)
    enum class Fit { GOOD, ADJUST, UNKNOWN }
    data class EarFit(val left: Fit, val right: Fit)
    fun leakageFrame(enable: Boolean): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, LEAKAGE_ID, bytesOf(0, if (enable) 1 else 0))
    fun classifyFit(code: Int): Fit = when (code) {
        0 -> Fit.GOOD; 1, 2, 3 -> Fit.ADJUST; else -> Fit.UNKNOWN
    }
    /** Agent/partner codes -> left/right; [agentIsRight] from audio channel, default agent=left. */
    fun parseEarFit(id: Int, type: Int, p: ByteArray, agentIsRight: Boolean): EarFit? {
        val (agent, partner) = when {
            id == LEAKAGE_ID && type == RaceType.INDICATION.raw && p.size >= 15 && p.u8(1) == 0 ->
                if (p.u8(0) != 0) return EarFit(Fit.UNKNOWN, Fit.UNKNOWN) else p.u8(13) to p.u8(14)
            id == LEAKAGE_STATUS_ID && p.size >= 3 ->
                if (p.u8(0) != 0) return EarFit(Fit.UNKNOWN, Fit.UNKNOWN) else p.u8(1) to p.u8(2)
            else -> return null
        }
        val left = if (agentIsRight) partner else agent
        val right = if (agentIsRight) agent else partner
        return EarFit(classifyFit(left), classifyFit(right))
    }

    // ---- Ambient / wind telemetry (0x0E15 type 3 ambient, type 2 wind; read-only)
    data class Env(val level: Int, val ffCentiDb: Int?, val windDetected: Boolean?, val windCentiDb: Int?)
    fun envFrame(type: Int): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, ENV_ID, bytesOf(type))
    fun parseAmbient(p: ByteArray): Pair<Int, Int>? { // level to ff centi-dB
        if (p.size < 11 || p.u8(0) != 0 || p.u8(1) != 3) return null
        return p.u8(6) to i16(p, 2)
    }
    fun parseWind(p: ByteArray): Int? = // wind gain centi-dB
        if (p.size >= 4 && p.u8(0) == 0 && p.u8(1) == 2) i16(p, 2) else null
}
