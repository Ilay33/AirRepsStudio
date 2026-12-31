package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.sound.AirohaPEQ
import io.github.ilay33.airrepsstudio.race.sound.GraphicEQ
import io.github.ilay33.airrepsstudio.race.sound.PEQBand
import io.github.ilay33.airrepsstudio.race.sound.from
import io.github.ilay33.airrepsstudio.race.sound.whole

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.round

/**
 * Owner's own sound on Huilian earbuds, Studio 2.1.3 (`huilianEq.ts`): the
 * StarFun `.eq2` file form, and fitting a curve to fixed bands.
 *
 * StarFun writes magic `UDEQ` ("user defined"); earbuds may report `SLEQ` /
 * `CLEQ`. Values are 8-byte records [page=0 music][kind][band][00][float32 LE]
 * in StarFun order freq, gain, Q, filter type, enable, writing back only the
 * kinds the earbuds' own file holds (or their capability kinds when there is
 * no file). Pro 3 V7 Huilian has 14 fixed bands (gain only): a 10-band curve
 * must be fitted to those frequencies, never copied index-for-index.
 */
object HuilianEq {
    const val KIND_FREQ = 0
    const val KIND_Q = 1
    const val KIND_GAIN = 2
    const val KIND_FILTER_TYPE = 3
    const val KIND_ENABLE = 252
    const val KIND_INPUT_VOLUME = 221
    val ORDER = listOf(KIND_FREQ, KIND_GAIN, KIND_Q, KIND_FILTER_TYPE, KIND_ENABLE)
    val FOURTEEN = listOf(25.0, 50.0, 75.0, 150.0, 300.0, 600.0, 1000.0, 2000.0,
        3000.0, 6000.0, 8000.0, 10000.0, 12000.0, 16000.0)
    const val WIDE_Q = 0.75
    const val CUSTOM_PRESET_ID = 170

    data class Caps(val freqCount: Int, val paramTypes: List<Int>) {
        val hasFixedBands: Boolean get() =
            !(KIND_FREQ in paramTypes && KIND_Q in paramTypes)
        val supportsPreGain: Boolean get() = KIND_INPUT_VOLUME in paramTypes
        val supportsFilterType: Boolean get() = KIND_FILTER_TYPE in paramTypes
    }

    data class Band(val freq: Double, val gain: Double, val q: Double,
                    val type: Int = 1, val enabled: Boolean = true)
    data class LayoutBand(val freq: Double, val q: Double, val type: Int)
    data class Layout(val bands: List<LayoutBand>, val kinds: List<Int>)
    /** config null = damaged/absent file; layout may still be recoverable. */
    data class EqFile(val preGain: Double?, val bands: List<Band>?, val layout: Layout?)

    /** `C0 92` capability payload: [freqCount, paramCount, paramType...]. */
    fun parseCaps(payload: ByteArray?): Caps? {
        if (payload == null || payload.isEmpty()) return null
        val count = payload[0].toInt() and 0xFF
        if (count !in 1..32) return null
        val rest = payload.drop(1).map { it.toInt() and 0xFF }
        val types = if (rest.isNotEmpty() && rest[0] == rest.size - 1) rest.drop(1) else rest
        return Caps(count, types)
    }

    fun crc16Ccitt(seed: Int, bytes: ByteArray, from: Int = 0, to: Int = bytes.size): Int {
        var crc = seed and 0xFFFF
        for (i in from until to) {
            crc = crc xor ((bytes[i].toInt() and 0xFF) shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) ((crc shl 1) xor 0x1021) and 0xFFFF else (crc shl 1) and 0xFFFF }
        }
        return crc
    }

    private data class Value(val kind: Int, val band: Int, val value: Float)
    private fun valuesIn(bytes: ByteArray, start: Int, end: Int): List<Value> {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = mutableListOf<Value>()
        var at = start
        while (at + 8 <= end) {
            val v = buf.getFloat(at + 4)
            if (bytes[at].toInt() == 0 && v.isFinite())
                out += Value(bytes[at + 1].toInt() and 0xFF, bytes[at + 2].toInt() and 0xFF, v)
            at += 8
        }
        return out
    }

    fun parse(bytes: ByteArray, caps: Caps): EqFile {
        val nothing = EqFile(null, null, null)
        if (bytes.size < 16) return nothing
        val magic = String(bytes.copyOfRange(0, 4), Charsets.US_ASCII)
        if (magic !in setOf("UDEQ", "SLEQ", "CLEQ")) return nothing
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val lists = bytes[5].toInt() and 0xFF
        val sumsAt = 10 + 2 * lists
        val start = buf.getShort(8).toInt() and 0xFFFF
        if (lists < 1 || start < sumsAt + 4 || start > bytes.size) return nothing
        var count = 0
        for (i in 0 until lists) count += buf.getShort(10 + 2 * i).toInt() and 0xFFFF
        val end = start + count * 8
        fun holds(at: Int, from: Int, to: Int): Boolean {
            val sum = buf.getShort(at).toInt() and 0xFFFF
            return sum == 0 || sum == crc16Ccitt(0xFFFF, bytes, from, to)
        }
        val whole = end <= bytes.size && holds(sumsAt, 0, sumsAt) && holds(sumsAt + 2, start, end)
        val layout = layoutOf(valuesIn(bytes, start, bytes.size), caps)
        if (!whole) return EqFile(null, null, layout)
        val values = valuesIn(bytes, start, end)
        var preGain = 0.0
        val bands = sortedMapOf<Int, Band>()
        val fixedType = KIND_FILTER_TYPE !in caps.paramTypes
        for ((kind, band, value) in values) {
            if (kind == KIND_INPUT_VOLUME) preGain = value.toDouble()
            if (kind !in ORDER) continue
            val b = bands.getOrPut(band) {
                Band(GraphicEQ.frequencies.getOrElse(band) { 1000.0 }, 0.0, 1.4, 1, true)
            }
            bands[band] = when (kind) {
                KIND_FREQ -> b.copy(freq = round(value.toDouble()))
                KIND_GAIN -> b.copy(gain = value.toDouble())
                KIND_Q -> b.copy(q = value.toDouble())
                KIND_FILTER_TYPE -> if (fixedType) b else b.copy(type = round(value.toDouble()).toInt())
                KIND_ENABLE -> b.copy(enabled = value != 0f)
                else -> b
            }
        }
        return EqFile(preGain, bands.values.toList(), layout)
    }

    private fun layoutOf(values: List<Value>, caps: Caps): Layout? {
        fun find(kind: Int, band: Int, low: Float, high: Float) =
            values.firstOrNull { it.kind == kind && it.band == band && it.value in low..high }?.value?.toDouble()
        val spare = if (caps.freqCount == FOURTEEN.size) FOURTEEN else emptyList()
        val bands = (0 until caps.freqCount).map { i ->
            LayoutBand(find(KIND_FREQ, i, 10f, 24000f) ?: spare.getOrNull(i) ?: return null,
                find(KIND_Q, i, 0.05f, 50f) ?: WIDE_Q,
                (find(KIND_FILTER_TYPE, i, 0f, 5f) ?: 0.0).toInt())
        }
        val known = ORDER + KIND_INPUT_VOLUME
        return Layout(bands, known.filter { k -> values.any { it.kind == k } })
    }

    /** Whole file the way StarFun writes it. [bands] from [bandsFor]. */
    fun build(preGain: Double, bands: List<Band>, caps: Caps, layout: Layout?): ByteArray {
        val kinds = layout?.kinds?.takeIf { it.isNotEmpty() } ?: caps.paramTypes
        val values = mutableListOf<Value>()
        // The level counts for the whole curve, so it is stored
        // wherever it can be set (Studio 2.7.0).
        if (KIND_INPUT_VOLUME in kinds || caps.supportsPreGain)
            values += Value(KIND_INPUT_VOLUME, 0, preGain.toFloat())
        bands.forEachIndexed { band, b ->
            val type = if (KIND_FILTER_TYPE in caps.paramTypes) b.type
                else layout?.bands?.getOrNull(band)?.type
            val each = mapOf(
                KIND_FREQ to b.freq.toFloat(),
                KIND_GAIN to (if (b.enabled || KIND_ENABLE in kinds)
                    b.gain.coerceIn(-12.0, 12.0) else 0.0).toFloat(),
                KIND_Q to b.q.toFloat(),
                KIND_FILTER_TYPE to (type ?: 1).toFloat(),
                KIND_ENABLE to if (b.enabled) 1f else 0f,
            )
            for (kind in ORDER) if (kind in kinds) values += Value(kind, band, each.getValue(kind))
        }
        val file = ByteArray(16 + values.size * 8)
        val buf = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
        "UDEQ".toByteArray(Charsets.US_ASCII).copyInto(file)
        file[4] = 2; file[5] = 1
        buf.putShort(8, 16); buf.putShort(10, values.size.toShort())
        values.forEachIndexed { i, v ->
            file[16 + i * 8 + 1] = v.kind.toByte()
            file[16 + i * 8 + 2] = v.band.toByte()
            buf.putFloat(20 + i * 8, v.value)
        }
        buf.putShort(12, crc16Ccitt(0xFFFF, file, 0, 12).toShort())
        buf.putShort(14, crc16Ccitt(0xFFFF, file, 16, file.size).toShort())
        return file
    }

    /**
     * Curve fitted to the bands these earbuds have. Fixed bands: gains solved
     * (iterative response correction, calm neighbours) so the summed response
     * at the fixed frequencies matches the curve — 1 kHz stays at 1 kHz.
     * Returns bands + worst error dB at the fixed frequencies.
     */
    /** Bands placed on these earbuds, plus the level they leave out. */
    data class Placed(val bands: List<Band>, val offsetDb: Double, val errorDb: Double)

    fun bandsFor(curve: List<PEQBand>, caps: Caps, layout: Layout?): Pair<List<Band>, Double> =
        placedFor(curve, caps, layout).let { it.bands to it.errorDb }

    /**
     * [bandsFor] with the overall level the placed bands leave out
     * (Studio 2.7.0 `PlacedBands`): curve = bands + offset. Exact
     * placement leaves out nothing; a fitted curve leaves out the
     * mean of what the fit could not reach, so the level can carry it.
     */
    fun placedFor(curve: List<PEQBand>, caps: Caps, layout: Layout?): Placed {
        val curveBands = curve.map { Band(it.frequency, it.gain, it.q,
            when (it.kind) { PEQBand.Kind.LOW_SHELF -> 0; PEQBand.Kind.HIGH_SHELF -> 2
                PEQBand.Kind.PEAKING -> 1 }, it.enabled) }
        // Shelves need the filter-type parameter; without it they are
        // fitted as peaks instead of sent as the wrong shape.
        val shapes = caps.supportsFilterType || curve.all { it.kind == PEQBand.Kind.PEAKING }
        if (layout == null || (!caps.hasFixedBands && shapes && curve.size == caps.freqCount))
            return Placed(curveBands, 0.0, 0.0)
        val own = layout.bands.map { Band(it.freq, 0.0, it.q, it.type, true) }
        if (!caps.hasFixedBands && shapes && curve.size < own.size)
            return Placed(curveBands + own.drop(curve.size), 0.0, 0.0)
        if (curve.none { it.enabled && it.gain != 0.0 }) return Placed(own, 0.0, 0.0)
        val freqs = own.map { it.freq }.toDoubleArray()
        val target = AirohaPEQ.responseDB(curve, freqs)
        var gains = target.toList()
        fun peq(gs: List<Double>) = own.mapIndexed { i, b -> PEQBand(b.freq, gs[i], b.q) }
        repeat(24) {
            val now = AirohaPEQ.responseDB(peq(gains), freqs)
            gains = gains.indices.map { i ->
                val calm = 0.06 * gains[i] // penalise loud neighbours, upstream CALM
                (gains[i] + 0.55 * (target[i] - now[i]) - calm * 0.1).coerceIn(-12.0, 12.0)
            }
        }
        gains = gains.map { round(it * 10) / 10 }
        val now = AirohaPEQ.responseDB(peq(gains), freqs)
        val error = target.indices.maxOfOrNull { abs(target[it] - now[it]) } ?: 0.0
        // Only where the bands can move (free freq/Q) may the level
        // carry what the fit left out; fixed bands keep offset 0.
        val offset = if (caps.hasFixedBands) 0.0
            else target.indices.map { target[it] - now[it] }.average()
        return Placed(own.mapIndexed { i, b -> b.copy(gain = gains[i]) }, offset, error)
    }

    /** `C0 A4` save packets: 64-byte chunks, `len+1`, packet index. Send all. */
    fun saveFrames(file: ByteArray): List<ByteArray> =
        file.toList().chunked(64).mapIndexed { i, chunk ->
            byteArrayOf(0xC0.toByte(), 0xA4.toByte(), (chunk.size + 1).toByte(), i.toByte()) +
                chunk.toByteArray()
        }

    fun readLengthFrame() = byteArrayOf(0xC0.toByte(), 0x93.toByte())
    fun readChunkFrame(wanted: Int, packet: Int) =
        byteArrayOf(0xC0.toByte(), 0x94.toByte(), wanted.toByte(), packet.toByte())

    /** Exact-shape guard for EQ file frames only. */
    fun guardCheck(frame: ByteArray): Boolean {
        if (HuilianMaker.readFlashGuardCheck(frame)) return true
        if (frame.size < 2 || frame[0] != 0xC0.toByte()) return false
        val cmd = frame[1].toInt() and 0xFF
        return when (cmd) {
            0x93 -> frame.size == 2
            0x94 -> frame.size == 4 && (frame[2].toInt() and 0xFF) in 1..200 &&
                (frame[3].toInt() and 0xFF) <= 128
            0xA4 -> frame.size in 5..68 &&
                (frame[2].toInt() and 0xFF) == frame.size - 3 &&
                (frame[3].toInt() and 0xFF) <= 128
            else -> false
        }
    }

    /** Verify read-back kept the saved gains (0.15 dB tolerance). */
    fun verify(saved: List<Band>?, wanted: List<Band>): Boolean {
        if (saved == null || saved.size < wanted.size) return false
        return wanted.indices.all { abs(saved[it].gain - wanted[it].gain) <= 0.15 }
    }
}
