package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.sound.AirohaPEQ
import io.github.ilay33.airrepsstudio.race.sound.PEQBand
import io.github.ilay33.airrepsstudio.race.sound.PEQFit
import io.github.ilay33.airrepsstudio.race.sound.PreferenceSearch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

/**
 * The maker's own sound on Huilian earbuds (Studio 2.7.0,
 * `huilianMaker.ts` + `sound/onTop.ts`, MIT): "Build on the original
 * sound" adds the owner's curve to the factory sound instead of
 * replacing it, on by default. The factory sound lies in the EQ2P
 * partition, in the same kind of file as the owner's curve but with
 * one list of values per built-in sound; only the first list (the
 * standard sound) is read, with the read-only flash read (`C0 83`)
 * that also makes firmware copies. New upstream and not tested on a
 * real pair yet; here it stays behind the same experimental
 * confirmation as every Huilian write, and a maker sound that cannot
 * be read whole is never built on.
 */
object HuilianMaker {
    /** The page for music; the others are microphones and noise cancelling. */
    private const val MUSIC = 0
    /** Enough for the head of a file with every built-in sound StarFun knows. */
    const val HEAD_BYTES = 100
    private const val MAX_VALUES = 400
    /** Partition index table in flash, and how much of it is read first. */
    const val INDEX_ADDRESS = 0x3000
    const val INDEX_BYTES = 200
    /** The lowest level Huilian earbuds take for a curve. */
    const val LOWEST_LEVEL_DB = -12.0

    data class MakerSound(val bands: List<PEQBand>, val gainDb: Double) {
        fun responseDb(freqs: DoubleArray): DoubleArray = AirohaPEQ.responseDB(bands, freqs)
        /** Highest point of the maker's sound, level included. */
        val peakDb: Double get() = gainDb + (responseDb(PEQFit.grid).maxOrNull() ?: 0.0)
    }

    data class Partition(val tag: String, val offset: Int, val length: Int)

    /** Where the first list lies, or null when this is not such a file. */
    fun firstList(head: ByteArray): IntRange? {
        if (head.size < 16) return null
        if (String(head.copyOfRange(0, 4), Charsets.US_ASCII) != "SLEQ") return null
        val buf = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val lists = head[5].toInt() and 0xFF
        val sumsAt = 10 + 2 * lists
        val start = buf.getShort(8).toInt() and 0xFFFF
        if (lists < 1 || sumsAt + 4 > head.size || start < sumsAt + 4) return null
        if ((buf.getShort(sumsAt).toInt() and 0xFFFF) !=
            HuilianEq.crc16Ccitt(0xFFFF, head, 0, sumsAt)) return null
        val count = buf.getShort(10).toInt() and 0xFFFF
        return if (count in 1..MAX_VALUES) start until start + count * 8 else null
    }

    /**
     * The standard sound of such a file, or null when anything in it
     * is not what Studio knows: half understood, it would be worse
     * than no sound to build on.
     */
    fun parse(file: ByteArray): MakerSound? {
        val list = firstList(file) ?: return null
        if (list.last + 1 > file.size) return null
        val buf = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
        val found = sortedMapOf<Int, MutableMap<Int, Double>>()
        var gainDb = 0.0
        var at = list.first
        while (at + 8 <= list.last + 1) {
            val page = file[at].toInt() and 0xFF
            val kind = file[at + 1].toInt() and 0xFF
            val band = file[at + 2].toInt() and 0xFF
            val value = buf.getFloat(at + 4).toDouble()
            if (page == MUSIC && value.isFinite()) {
                if (kind == HuilianEq.KIND_INPUT_VOLUME) gainDb = value
                if (kind <= HuilianEq.KIND_FILTER_TYPE || kind == HuilianEq.KIND_ENABLE)
                    found.getOrPut(band) { mutableMapOf() }[kind] = value
            }
            at += 8
        }
        if (gainDb !in -30.0..12.0) return null
        val all = found.values.toList()
        // Earbuds whose filters are all plain peaks say 0 for every one,
        // which would be a low shelf.
        val onlyPeaks = all.all { (it[HuilianEq.KIND_FILTER_TYPE] ?: 0.0) == 0.0 }
        val bands = mutableListOf<PEQBand>()
        for (values in all) {
            if (values[HuilianEq.KIND_ENABLE] == 0.0) continue
            val code = values[HuilianEq.KIND_FILTER_TYPE]
            val kind = when {
                onlyPeaks || code == null -> PEQBand.Kind.PEAKING
                code == 0.0 -> PEQBand.Kind.LOW_SHELF
                code == 1.0 -> PEQBand.Kind.PEAKING
                code == 2.0 -> PEQBand.Kind.HIGH_SHELF
                // A low-pass or high-pass works without a gain; cannot draw one.
                else -> return null
            }
            val freq = values[HuilianEq.KIND_FREQ]
            val q = values[HuilianEq.KIND_Q]
            val gain = values[HuilianEq.KIND_GAIN] ?: 0.0
            if (gain == 0.0) continue
            if (freq == null || freq !in 10.0..24000.0) return null
            if (q == null || q !in 0.05..50.0) return null
            if (gain !in -24.0..24.0) return null
            bands += PEQBand(freq, gain, q, kind, enabled = true)
        }
        return if (bands.isEmpty()) null else MakerSound(bands, gainDb)
    }

    /** Partition index table read from flash [INDEX_ADDRESS]; null when unreadable. */
    fun parsePartitionTable(bytes: ByteArray): List<Partition>? {
        if (bytes.size < 32) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val count = buf.getInt(0)
        if (count !in 2..32 || bytes.size < (count + 1) * 16) return null
        val out = mutableListOf<Partition>()
        for (i in 1..count) {
            val off = i * 16
            val tag = String(bytes.copyOfRange(off, off + 4), Charsets.US_ASCII)
                .trimEnd('\u0000', ' ')
            if (tag.isEmpty() || tag.any { it.code !in 0x20..0x7E }) return null
            out += Partition(tag, buf.getInt(off + 4), buf.getInt(off + 8))
        }
        return out
    }

    fun eq2pPartition(bytes: ByteArray): Partition? =
        parsePartitionTable(bytes)?.firstOrNull { it.tag.equals("EQ2P", ignoreCase = true) }
            ?.takeIf { it.offset >= 0 && it.length > 0 }

    /** StarFun's exact 20-byte `C0 83` read-only flash read frame. */
    fun readFlashFrame(addr: Int, length: Int): ByteArray {
        val frame = ByteArray(20)
        val buf = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        frame[0] = 0xC0.toByte(); frame[1] = 0x83.toByte()
        buf.putInt(2, addr); buf.putInt(6, length)
        return frame
    }

    /**
     * Exact-shape guard for the flash read only: 20 bytes, `C0 83`,
     * address and a short length, ten zero bytes. Nothing else about
     * `C0 83` is allowed; it reads, it never writes.
     */
    fun readFlashGuardCheck(frame: ByteArray): Boolean {
        if (frame.size != 20 || frame[0] != 0xC0.toByte() ||
            (frame[1].toInt() and 0xFF) != 0x83) return false
        val buf = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        val addr = buf.getInt(2); val length = buf.getInt(6)
        return addr >= 0 && length in 1..200 &&
            frame.copyOfRange(10, 20).all { it.toInt() == 0 }
    }

    data class Combined(
        val bands: List<HuilianEq.Band>,
        /** The level these bands belong to; the maker's own when nothing changed. */
        val gainDb: Double,
        /** How much quieter it plays than the maker's sound (0 or less). */
        val levelDb: Double,
        val errorDb: Double,
    )

    private fun active(change: List<PEQBand>): List<PEQBand> =
        change.filter { it.enabled && abs(it.gain) >= 0.05 }

    /** How far [bands] would go over the maker's own peak, or over 0 dB. */
    private fun overshootDb(own: MakerSound, bands: List<PEQBand>): Double {
        val peak = AirohaPEQ.responseDB(bands, PEQFit.grid).maxOrNull() ?: 0.0
        return own.gainDb + peak - max(0.0, own.peakDb)
    }

    /**
     * The maker's sound with [change] on top, in the bands these
     * earbuds have. The level stays the maker's as long as there is
     * room; a boost lowers it so the result never peaks higher than
     * the maker lets it, or than 0 dB.
     */
    fun bandsOnTop(
        own: MakerSound, change: List<PEQBand>,
        caps: HuilianEq.Caps, layout: HuilianEq.Layout?,
    ): Combined {
        val added = active(change)
        val placed = HuilianEq.placedFor(own.bands + added, caps, layout)
        val placedPeq = placed.bands.map {
            PEQBand(it.freq, it.gain, it.q,
                when (it.type) { 0 -> PEQBand.Kind.LOW_SHELF; 2 -> PEQBand.Kind.HIGH_SHELF
                    else -> PEQBand.Kind.PEAKING }, it.enabled)
        }
        val levelDb = if (added.isEmpty()) 0.0
            else minOf(0.0, -overshootDb(own, placedPeq) - placed.offsetDb)
        return Combined(placed.bands, own.gainDb + placed.offsetDb + levelDb,
            levelDb, placed.errorDb)
    }

    private fun loudnessDb(bands: List<PEQBand>, gainDb: Double): Double =
        PreferenceSearch.loudness(AirohaPEQ.responseDB(bands, PEQFit.grid)) + gainDb

    /**
     * The level at which the maker's own sound ("Hold for original")
     * is as loud as [playingBands] at [playingGainDb], as far as
     * there is room under its own peak.
     */
    fun originalLevelDb(own: MakerSound, playingBands: List<PEQBand>, playingGainDb: Double): Double {
        val room = max(0.0, own.peakDb) - own.peakDb
        val change = loudnessDb(playingBands, playingGainDb) - loudnessDb(own.bands, own.gainDb)
        return own.gainDb + minOf(room, change)
    }
}
