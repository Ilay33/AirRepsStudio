package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RacePacket
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.hexCompact
import io.github.ilay33.airrepsstudio.race.protocol.hexUpper
import io.github.ilay33.airrepsstudio.race.protocol.le32
import io.github.ilay33.airrepsstudio.race.protocol.u16
import io.github.ilay33.airrepsstudio.race.protocol.u8
import io.github.ilay33.airrepsstudio.race.sound.from
import io.github.ilay33.airrepsstudio.race.sound.whole

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.security.MessageDigest

/**
 * Puts the sounds (chimes) back on S52 earbuds (AirPods Pro 2 V5.2 TB,
 * AB1562F) that lost them to an update. Mirror of AirReps Studio
 * `soundRestore.ts` safety; the sound image bytes are supplied by the
 * caller (download lives outside race logic) and verified here against
 * the pinned SHA-256 before anything is read or written.
 *
 * These earbuds have only 2 MB of flash, so an update is parked on top of
 * the area their sounds are read from. Erase (0x0404) and write (0x0402)
 * take any address and need no lock: nothing in the earbuds protects the
 * firmware next to the sounds, so the protection is here — every erase
 * and write is built by [buildSoundAreaFrame], which refuses every
 * address outside the sound area, and [OutgoingGuard] re-checks the exact
 * shapes when the session knows it is talking to an S52.
 *
 * The first four bytes of the area say whether there is anything to find;
 * without them the buds stay silent and carry on. So the first sector is
 * erased before anything else changes and written last, its first page
 * at the very end. A stopped repair is always "no sounds", never half a
 * sound. A complete set of sounds Studio does not know ("other") is
 * never touched. Generic S52 firmware flashing stays blocked elsewhere
 * ([MaxPreflight] refuses S52; this engine can only write the sound area).
 *
 * Read is 0x0403 (storage page read, as in [BudsSession.dumpFlash]) —
 * there is no 0x0401 in the existing RACE commands.
 */
object S52Sounds {
    const val PAGE = 0x100
    const val SECTOR = 0x1000

    /** The sound area, and the only part of flash this engine can change. */
    const val SOUND_START = 0x138000
    const val SOUND_END = 0x199000
    const val SOUND_LENGTH = SOUND_END - SOUND_START

    /** The maker's sound file, byte-identical in all five S52 versions known. */
    const val IMAGE_FILE = "S52_V130.6.52.128_sounds_fs.bin"
    const val IMAGE_SHA256 =
        "6fd07497d98eddeb085d1003996727090f2505183bd3ce4c6ed3f9acb65b1026"

    private const val FLASH_SIZE = 0x200000
    private const val HEADER_START = 0x00E000
    private const val SETTINGS_START = 0x12E000
    private const val FIRMWARE_START = 0x00F000
    private const val SOUND_PARTITION_LENGTH = 0xB9000

    // RACE commands (upstream race.ts RACE_CMD).
    const val CMD_PAGE_PROGRAM = 0x0402
    const val CMD_PAGE_READ = 0x0403
    const val CMD_ERASE = 0x0404
    const val CMD_HASH = 0x0431
    const val CMD_PARTITION_INFO = 0x1C00
    const val CMD_QUERY_STATE = 0x1C04
    const val CMD_FOTA_START = 0x1C08
    const val CMD_AE_INFO = 0x1C09

    /** A refusal with a plain reason; nothing was written when this is thrown pre-write. */
    class Refused(message: String) : Exception(message)

    fun sha256Hex(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): String =
        MessageDigest.getInstance("SHA-256").apply { update(bytes, offset, length) }
            .digest().hexCompact()

    /** Throws unless [image] is exactly the maker's sound file. */
    fun requireSoundImage(image: ByteArray) {
        val got = if (image.size == SOUND_LENGTH) sha256Hex(image) else null
        if (got != IMAGE_SHA256) {
            throw Refused(
                "Sound image is not the pinned S52 file " +
                    "(${got ?: "${image.size} bytes"}). Nothing was written."
            )
        }
    }

    fun isInSoundArea(addr: Int, size: Int): Boolean =
        addr >= SOUND_START && size > 0 && addr + size <= SOUND_END && addr % size == 0

    /**
     * The one place a flash-changing frame is built. Refuses every
     * address outside the sound area, also the same area under one of
     * its other addresses (0x08138000): a wrong erase can't be undone,
     * and the earbuds themselves would accept it.
     */
    fun buildEraseFrame(addr: Int): ByteArray {
        if (!isInSoundArea(addr, SECTOR)) {
            throw IllegalArgumentException("Refused to erase flash outside the sound area: 0x${addr.toString(16)}")
        }
        // One range, on the earbud that gets this command, in its own flash.
        // The firmware always erases at least one sector, so exactly one.
        return RaceFrame.encode(
            RaceType.COMMAND, CMD_ERASE,
            bytesOf(0x01, 0xFF, 0x00) + le32(addr.toLong()) + le32(SECTOR.toLong()),
        )
    }

    fun buildWriteFrame(addr: Int, page: ByteArray): ByteArray {
        if (!isInSoundArea(addr, PAGE)) {
            throw IllegalArgumentException("Refused to write flash outside the sound area: 0x${addr.toString(16)}")
        }
        require(page.size == PAGE) { "Refused to write anything but one full page." }
        return RaceFrame.encode(
            RaceType.COMMAND, CMD_PAGE_PROGRAM,
            bytesOf(0x00, 0x01, FotaPackage.crc8Airoha(page)) + le32(addr.toLong()) + page,
        )
    }

    /**
     * Guard-level exact-shape check for a flash-changing frame (direct or
     * relayed to the partner). Null = an exact S52 sound-area erase/write;
     * anything else returns the reason. [OutgoingGuard] applies this when
     * the session context is an S52, so a generic flash write to an S52
     * is refused even if some other path builds it.
     */
    fun checkChangeFrame(frame: ByteArray): String? {
        val p = RaceFrame.decodeOrNull(frame) ?: return "not a valid RACE frame"
        if (p.type != RaceType.COMMAND) return "only CMD allowed"
        if (p.id == RaceID.RELAY) {
            val inner = (if (p.payload.size > 2) RaceFrame.decodeOrNullAt(p.payload, 2) else null)
                ?: return "relay without inner frame"
            return checkChangePacketOrNull(inner)
        }
        return checkChangePacketOrNull(p)
    }

    /** [checkChangeFrame] for an already-decoded packet (guard relay path). */
    internal fun checkChangePacketOrNull(p: RacePacket): String? {
        val d = p.payload
        fun u32(o: Int): Long = d.u8(o).toLong() or (d.u8(o + 1).toLong() shl 8) or
            (d.u8(o + 2).toLong() shl 16) or (d.u8(o + 3).toLong() shl 24)
        return when (p.id) {
            CMD_ERASE -> when {
                d.size != 11 || d.u8(0) != 0x01 || d.u8(1) != 0xFF || d.u8(2) != 0x00 ->
                    "S52 erase shape"
                u32(7) != SECTOR.toLong() -> "S52 erase length"
                u32(3) > Int.MAX_VALUE || !isInSoundArea(u32(3).toInt(), SECTOR) ->
                    "S52 erase outside sound area"
                else -> null
            }
            CMD_PAGE_PROGRAM -> when {
                d.size != 7 + PAGE || d.u8(0) != 0x00 || d.u8(1) != 0x01 ->
                    "S52 write shape (one page, storage 0)"
                u32(3) > Int.MAX_VALUE || !isInSoundArea(u32(3).toInt(), PAGE) ->
                    "S52 write outside sound area"
                d.u8(2) != FotaPackage.crc8Airoha(d, 7, 7 + PAGE) -> "S52 write CRC"
                else -> null
            }
            else -> "not an S52 sound-area change (0x${p.id.toString(16)})"
        }
    }

    /** True when a chip/firmware string identifies an S52 (guard context). */
    fun isS52Context(chip: String?, firmware: String?): Boolean =
        listOfNotNull(chip, firmware).any {
            it.contains("S52", ignoreCase = true) || it.contains("AB1562F", ignoreCase = true)
        }

    // ---- Firmware header (memory map in front of the firmware) ----

    data class FirmwareHeader(
        val mapFits: Boolean,
        val version: String,
        val company: String,
        val module: String,
    ) {
        val sideLeft: Boolean get() = module.endsWith("_L")
    }

    /**
     * The memory map, 0x3F bytes and the same in every S52 version:
     * firmware, sounds and settings, each [number, 0x08, address, length].
     * Only the firmware length differs (null here).
     */
    private val HEADER_MAP: List<Int?> = listOf(
        0x01, 0x3F, 0x00,
        0x01, 0x08, 0, 0, 0, 0, 0, 0, 0,
        0x02, 0x08, 0x00, 0xF0, 0x00, 0x08, null, null, null, null,
        0x04, 0x08, 0x00, 0x80, 0x13, 0x08, 0x00, 0x90, 0x0B, 0x00,
        0x05, 0x08, 0x00, 0x90, 0x00, 0x28, 0x00, 0x50, 0x00, 0x00,
        0x07, 0x08, 0x00, 0xE0, 0x12, 0x28, 0x00, 0xA0, 0x00, 0x00,
        0x08, 0x08, 0x00, 0xE0, 0x12, 0x28, 0x00, 0xA0, 0x00, 0x00,
    )
    private const val FIRMWARE_LENGTH_AT = 0x12

    fun parseFirmwareHeader(sector: ByteArray): FirmwareHeader {
        require(sector.size >= SECTOR) { "header sector too short" }
        fun u32(o: Int): Long = sector.u8(o).toLong() or (sector.u8(o + 1).toLong() shl 8) or
            (sector.u8(o + 2).toLong() shl 16) or (sector.u8(o + 3).toLong() shl 24)
        fun text(at: Int): String {
            val raw = sector.copyOfRange(at, at + 20)
            val end = raw.indexOf(0)
            return String(raw, 0, if (end < 0) raw.size else end, Charsets.US_ASCII)
        }
        val firmwareLength = u32(FIRMWARE_LENGTH_AT)
        return FirmwareHeader(
            mapFits = HEADER_MAP.withIndex().all { (i, b) -> b == null || b == sector.u8(i) } &&
                firmwareLength > 0 && FIRMWARE_START + firmwareLength <= SETTINGS_START,
            version = "${sector.u8(0x800)}.${sector.u8(0x801)}.${sector.u16(0x802)}.${sector.u16(0x804)}",
            company = text(0x809),
            module = text(0x81D),
        )
    }

    /** The names and version stored in front of the firmware of every S52. */
    fun isS52(header: FirmwareHeader): Boolean =
        header.version.startsWith("130.6.52.") &&
            header.company.startsWith("S52_") &&
            Regex("""^AB1562F_[LR]$""").matches(header.module)

    /** Company/module from a 0x1C09 AE-info indication, or nulls. */
    fun parseAeInfo(payload: ByteArray): Pair<String?, String?> {
        if (payload.size < 5 || payload.u8(0) != 0) return null to null
        val len = payload.u8(3)
        if (len == 0 || 4 + len > payload.size) return null to null
        val info = payload.copyOfRange(4, 4 + len)
        fun ascii(from: Int, to: Int): String? {
            if (from >= info.size) return null
            val raw = info.copyOfRange(from, minOf(to, info.size))
            val end = raw.indexOf(0)
            val s = String(raw, 0, if (end < 0) raw.size else end, Charsets.US_ASCII).trim()
            return s.takeIf { it.isNotEmpty() && it.all { c -> c.code in 0x20..0x7E } }
        }
        return if (info.size > 20) ascii(9, 29) to ascii(29, 49)
        else null to ascii(0, info.size)
    }

    data class Partition(val storage: Int, val start: Int, val length: Int)

    /** Partition-info reply (0x1C00), or null when unanswered/refused/short. */
    fun parsePartition(payload: ByteArray): Partition? {
        if (payload.size < 13 || payload.u8(0) != 0) return null
        fun u32(o: Int): Int = payload.u8(o) or (payload.u8(o + 1) shl 8) or
            (payload.u8(o + 2) shl 16) or (payload.u8(o + 3) shl 24)
        return Partition(payload.u8(4), u32(5), u32(9))
    }

    // ---- Sound lists inside the image / on the buds ----

    private val SOUND_BLOCK = byteArrayOf(0x52, 0x4F, 0x46, 0x53) // "ROFS"
    private const val MAX_BLOCKS = 16

    /**
     * Follow the chain of sound lists like the firmware does, reading
     * pages by offset within the sound area. Null when broken anywhere:
     * the earbuds find nothing, or not everything, then.
     */
    suspend fun soundLists(readPage: suspend (Int) -> ByteArray): List<IntRange>? {
        val lists = mutableListOf<IntRange>()
        var at = 0
        while (lists.size < MAX_BLOCKS) {
            val page = readPage(at)
            if (page.size < 16 || !SOUND_BLOCK.indices.all { page[it] == SOUND_BLOCK[it] }) return null
            fun u32(o: Int): Long = page.u8(o).toLong() or (page.u8(o + 1).toLong() shl 8) or
                (page.u8(o + 2).toLong() shl 16) or (page.u8(o + 3).toLong() shl 24)
            val next = u32(4)
            val count = u32(12)
            if (count == 0L || count > 1000) return null
            lists += at until (at + 16 + count.toInt() * 72)
            if (next == 0xFFFFFFFFL) return lists
            if (next <= at || next % PAGE != 0L || next >= SOUND_PARTITION_LENGTH) return null
            at = next.toInt()
        }
        return null
    }

    /** The maker's sounds, cut into the pieces compared and written. */
    class SoundImage private constructor(
        val bytes: ByteArray,
        val sectorSha256: List<String>,
        /** Everything but the first sector. */
        val restSha256: String,
        /** Sectors holding the lists of sounds; these differ between sets. */
        val listSectors: List<Int>,
    ) {
        val sectors: Int get() = sectorSha256.size
        fun sectorBytes(index: Int): ByteArray =
            bytes.copyOfRange(index * SECTOR, (index + 1) * SECTOR)

        companion object {
            suspend fun open(image: ByteArray): SoundImage {
                requireSoundImage(image)
                // A copy: nothing that happens to the caller's array later
                // can reach the earbuds.
                val own = image.copyOf()
                val hashes = (0 until own.size / SECTOR).map { i ->
                    sha256Hex(own, i * SECTOR, SECTOR)
                }
                val found = soundLists { at -> own.copyOfRange(at, at + PAGE) }
                val lists = hashes.indices.filter { i ->
                    found?.any { l -> l.first < (i + 1) * SECTOR && l.last >= i * SECTOR } == true
                }
                return SoundImage(own, hashes, sha256Hex(own, SECTOR, own.size - SECTOR), lists)
            }
        }
    }

    enum class Found {
        /** Exactly the maker's sounds. */
        PRESENT,
        /** No sounds found, or a repair stopped halfway. */
        MISSING,
        /** Maker's lists are there, but not every sound is right. */
        DAMAGED,
        /** A complete set Studio does not know. Never touched. */
        OTHER,
    }

    /** What one earbud answered. Everything here was read, nothing assumed. */
    data class EarbudSounds(
        val connectedBud: Boolean,
        val sideLeft: Boolean,
        val header: FirmwareHeader,
        val reportedCompany: String?,
        val reportedModule: String?,
        val updateArea: Partition?,
        val soundPartition: Partition?,
        /** Last update note: 0xFFFF none, 0x0101 done, 0x0322/0x0222 done with sounds. */
        val updateState: Int?,
        /** The bud's own checksum of a sector agrees with reading it. */
        val hashFits: Boolean,
        val found: Found,
        /** Sound-area sectors differing from the maker's file. */
        val wrong: List<Int>,
    )

    data class Check(
        val earbuds: List<EarbudSounds>,
        /** Why these buds must not be written to, or null. */
        val refusal: String?,
        /** Both earbuds have all their sounds. */
        val complete: Boolean,
    ) {
        /** Report lines; holds no serial, name, or address. */
        fun lines(): List<String> = earbuds.map { e ->
            "${if (e.sideLeft) "left" else "right"} (${if (e.connectedBud) "connected" else "other"}): " +
                "${e.header.company} ${e.header.module} ${e.header.version}, " +
                "update state ${e.updateState?.let { "0x${hexUpper(it, 4)}" } ?: "not answered"}, " +
                "sounds ${e.found.name.lowercase()}, " +
                "${e.wrong.size} of ${SOUND_LENGTH / SECTOR} sectors differ"
        } + listOfNotNull(refusal?.let { "refused: $it" })
    }

    private val NO_UPDATE_WAITING = setOf(0xFFFF, 0x0101)
    /**
     * The maker's app writes this at the very end, once it has put the
     * sounds back (Studio 2.7.1): 0x0322 for both earbuds together,
     * 0x0222 for one updated on its own - the second is on a real pair
     * that came with all its sounds, and is not an unfinished update.
     */
    val SOUNDS_PUT_BACK: Set<Int> = setOf(0x0322, 0x0222)

    /**
     * Nothing about an update is left to do. SOUNDS_PUT_BACK counts only
     * when the sounds really are there.
     */
    fun isAtRest(updateState: Int?, found: Found): Boolean =
        updateState != null &&
            (updateState in NO_UPDATE_WAITING ||
                (updateState in SOUNDS_PUT_BACK && found == Found.PRESENT))

    /** Why this earbud must not be written to, or null. */
    fun whyNot(e: EarbudSounds): String? {
        val which = if (e.connectedBud) "connected" else "other"
        fun no(why: String) = "$which earbud: $why"
        if (e.header.company != e.reportedCompany || e.header.module != e.reportedModule) {
            return no("reports ${e.reportedCompany} ${e.reportedModule}, header says " +
                "${e.header.company} ${e.header.module}")
        }
        if (!e.header.mapFits) return no("memory map does not fit an S52")
        val sp = e.soundPartition
        if (sp == null || sp.storage != 0 || sp.start != SOUND_START ||
            sp.length != SOUND_PARTITION_LENGTH
        ) return no("sound area ${partitionText(sp)}")
        // The firmware keeps the last sector of flash for its update notes.
        val ua = e.updateArea
        if (ua == null || ua.storage != 0 || ua.start + ua.length + SECTOR != FLASH_SIZE) {
            return no("update area ${partitionText(ua)}")
        }
        if (!e.hashFits) return no("checksum of the memory map does not fit")
        if (!isAtRest(e.updateState, e.found)) {
            return no("an update may still be waiting (state " +
                "${e.updateState?.let { "0x${hexUpper(it, 4)}" } ?: "not answered"})")
        }
        if (e.found == Found.OTHER) {
            return no("a complete set of sounds Studio does not know " +
                "(${e.wrong.size} sectors differ); never touched")
        }
        return null
    }

    private fun partitionText(p: Partition?): String =
        if (p == null) "not answered"
        else "0x${p.start.toString(16)}+0x${p.length.toString(16)} storage ${p.storage}"

    /** What to write, in order. The first sector comes last, also when it was right. */
    fun sectorsToWrite(wrong: List<Int>): List<Int> = wrong.filter { it != 0 } + 0

    data class Result(
        /** Nothing was written: both earbuds already had all their sounds. */
        val alreadyThere: Boolean,
        val before: Check,
    )
}

/** Channel [BudsSession] provides: serialized requests plus partner relay. */
interface S52Channel {
    val connected: Boolean
    suspend fun request(
        frame: ByteArray, timeoutMillis: Long, match: (RacePacket) -> Boolean,
    ): RacePacket

    /** Relay [frame] to the partner; returns the partner's inner packet. */
    suspend fun relay(
        frame: ByteArray, partner: ByteArray, timeoutMillis: Long,
        match: (RacePacket) -> Boolean,
    ): RacePacket

    /** Partner address (2 bytes from 0x0D00), re-looked-up on every call. */
    suspend fun partner(): ByteArray?
}

/**
 * S52 sound check/restore engine. One instance per operation; holds no
 * state between operations. Every flash-changing frame comes from
 * [S52Sounds.buildEraseFrame]/[S52Sounds.buildWriteFrame].
 */
class S52SoundRestore(
    private val channel: S52Channel,
    private val onProgress: (FotaProgress) -> Unit = {},
) {
    private var partner: ByteArray? = null

    private fun checkGoingOn() {
        if (!channel.connected) throw S52Sounds.Refused("Bluetooth link dropped. Nothing more was written.")
    }

    private suspend fun findPartner(): Boolean {
        repeat(3) { attempt ->
            checkGoingOn()
            val found = runCatching { channel.partner() }.getOrNull()
            if (found != null) {
                partner = found
                return true
            }
            if (attempt < 2) delay(500)
        }
        return false
    }

    /**
     * Send one command to one earbud, with upstream retries. The partner
     * address is re-looked-up before every retry: the buds can trade
     * places, or the other one was away for a moment.
     */
    private suspend fun ask(
        connectedBud: Boolean, frame: ByteArray, type: RaceType, timeoutMs: Long,
        match: (ByteArray) -> Boolean = { true },
    ): ByteArray {
        val cmd = frame.u16(4)
        val fits: (RacePacket) -> Boolean = { it.id == cmd && it.type == type && match(it.payload) }
        var why = ""
        for (attempt in 0..RETRY_WAITS.size) {
            if (attempt > 0) {
                delay(RETRY_WAITS[attempt - 1])
                checkGoingOn()
                if (!connectedBud) findPartner()
            }
            checkGoingOn()
            try {
                val reply = if (connectedBud) {
                    channel.request(frame, timeoutMs, fits)
                } else {
                    val p = partner ?: throw S52Sounds.Refused("Both earbuds must be connected.")
                    channel.relay(frame, p, timeoutMs + 2_000, fits)
                }
                return reply.payload
            } catch (e: CancellationException) {
                throw e
            } catch (e: S52Sounds.Refused) {
                throw e
            } catch (e: Exception) {
                why = e.message ?: "no answer"
            }
        }
        checkGoingOn()
        throw S52Sounds.Refused(
            "The ${if (connectedBud) "connected" else "other"} earbud did not answer " +
                "0x${hexUpper(cmd, 4)} ($why)."
        )
    }

    private fun frame(cmd: Int, payload: ByteArray): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, cmd, payload)

    private fun refused(step: String, addr: Int, status: Int) = S52Sounds.Refused(
        "$step at 0x${addr.toString(16)} refused (status 0x${hexUpper(status, 2)})."
    )

    private suspend fun readFlash(
        connectedBud: Boolean, addr: Int, length: Int,
    ): ByteArray {
        val out = ByteArray(length)
        var off = 0
        while (off < length) {
            val at = addr + off
            val reply = ask(
                connectedBud,
                frame(S52Sounds.CMD_PAGE_READ, bytesOf(0x00, 0x01) + le32(at.toLong())),
                RaceType.RESPONSE, 3_000,
            ) { p ->
                // Only a reply echoing this exact page counts; a late reply
                // to an earlier page must never be copied as this one.
                if (p.size < 8) p.isNotEmpty() && p.u8(0) != 0
                else p.u8(1) == 0 && (p.u8(0) != 0 || p.size == 8 + S52Sounds.PAGE) &&
                    u32(p, 4) == at.toLong()
            }
            if (reply.u8(0) != 0) throw refused("read", at, reply.u8(0))
            reply.copyInto(out, off, 8, 8 + S52Sounds.PAGE)
            off += S52Sounds.PAGE
        }
        return out
    }

    /** SHA-256 of a piece of flash, worked out by the earbud itself. */
    private suspend fun hashFlash(connectedBud: Boolean, addr: Int, length: Int): String {
        val reply = ask(
            connectedBud,
            frame(
                S52Sounds.CMD_HASH,
                bytesOf(0x01, 0xFF, 0x00) + le32(addr.toLong()) + le32(length.toLong()),
            ),
            RaceType.INDICATION, 8_000,
        ) { p -> p.size >= 44 && u32(p, 4) == addr.toLong() && u32(p, 8) == length.toLong() }
        if (reply.u8(0) != 0) throw refused("hash", addr, reply.u8(0))
        return reply.hexCompact(12, 44)
    }

    private suspend fun askPartition(connectedBud: Boolean, kind: Int): S52Sounds.Partition? {
        val p = ask(
            connectedBud,
            frame(S52Sounds.CMD_PARTITION_INFO, bytesOf(0x01, 0xFF, kind)),
            RaceType.INDICATION, 5_000,
        ) { r -> r.size < 13 || r.u8(3) == kind }
        return S52Sounds.parsePartition(p)
    }

    /** Stops at any other model: it may read the questions that follow differently. */
    private suspend fun readHeader(
        connectedBud: Boolean,
    ): Pair<ByteArray, S52Sounds.FirmwareHeader> {
        val sector = readFlash(connectedBud, HEADER_START, S52Sounds.SECTOR)
        val names = S52Sounds.parseFirmwareHeader(sector)
        if (!S52Sounds.isS52(names)) {
            throw S52Sounds.Refused(
                "Not an S52 (${names.version} ${names.company} ${names.module}). Nothing was written."
            )
        }
        return sector to names
    }

    private suspend fun wrongSectors(
        connectedBud: Boolean, image: S52Sounds.SoundImage,
        onPart: (Double) -> Unit = {},
    ): List<Int> {
        val wrong = mutableListOf<Int>()
        for (i in 0 until image.sectors) {
            val got = hashFlash(connectedBud, S52Sounds.SOUND_START + i * S52Sounds.SECTOR, S52Sounds.SECTOR)
            if (got != image.sectorSha256[i]) wrong += i
            onPart((i + 1).toDouble() / image.sectors)
        }
        return wrong
    }

    private suspend fun inspectEarbud(
        connectedBud: Boolean, image: S52Sounds.SoundImage,
        onPart: (Double) -> Unit = {},
    ): S52Sounds.EarbudSounds {
        val (sector, header) = readHeader(connectedBud)
        onPart(0.15)
        val info = ask(
            connectedBud, frame(S52Sounds.CMD_AE_INFO, bytesOf(0x01, 0xFF)),
            RaceType.INDICATION, 3_000,
        )
        val (reportedCompany, reportedModule) = S52Sounds.parseAeInfo(info)
        val state = ask(
            connectedBud, frame(S52Sounds.CMD_QUERY_STATE, bytesOf(0x01, 0xFF)),
            RaceType.INDICATION, 3_000,
        )
        val updateArea = askPartition(connectedBud, 0)
        val soundPartition = askPartition(connectedBud, 1)
        val updateState =
            if (state.size >= 5 && state.u8(0) == 0) state.u16(3) else null
        val hashFits = hashFlash(connectedBud, HEADER_START, S52Sounds.SECTOR) ==
            S52Sounds.sha256Hex(sector)
        onPart(0.25)
        fun result(found: S52Sounds.Found, wrong: List<Int>) = S52Sounds.EarbudSounds(
            connectedBud = connectedBud,
            sideLeft = header.sideLeft,
            header = header,
            reportedCompany = reportedCompany,
            reportedModule = reportedModule,
            updateArea = updateArea,
            soundPartition = soundPartition,
            updateState = updateState,
            hashFits = hashFits,
            found = found,
            wrong = wrong,
        )
        if (hashFlash(connectedBud, S52Sounds.SOUND_START, image.bytes.size) ==
            S52Sounds.IMAGE_SHA256
        ) return result(S52Sounds.Found.PRESENT, emptyList())
        val wrong = wrongSectors(connectedBud, image) { onPart(0.25 + 0.75 * it) }
        val lists = S52Sounds.soundLists { at ->
            readFlash(connectedBud, S52Sounds.SOUND_START + at, S52Sounds.PAGE)
        }
        val found = when {
            lists == null -> S52Sounds.Found.MISSING
            image.listSectors.any { it in wrong } -> S52Sounds.Found.OTHER
            else -> S52Sounds.Found.DAMAGED
        }
        return result(found, wrong)
    }

    private suspend fun inspectPair(image: S52Sounds.SoundImage): S52Sounds.Check {
        val earbuds = listOf(true, false).mapIndexed { index, connectedBud ->
            inspectEarbud(connectedBud, image) { part ->
                onProgress(FotaProgress(((index + part) * 50).toInt(), "Checking sounds…"))
            }
        }
        // The same side twice means one earbud answered for both. That
        // comes before every other reason: nothing is known about the
        // second one then, and nothing written to it could be checked.
        val oneForBoth = earbuds[0].sideLeft == earbuds[1].sideLeft
        val refusal = if (oneForBoth) {
            "Both earbuds report the ${if (earbuds[0].sideLeft) "left" else "right"} side; " +
                "the second earbud cannot be checked."
        } else {
            earbuds.firstNotNullOfOrNull { S52Sounds.whyNot(it) }
        }
        return S52Sounds.Check(
            earbuds = earbuds,
            refusal = refusal,
            complete = !oneForBoth && earbuds.all { it.found == S52Sounds.Found.PRESENT },
        )
    }

    private suspend fun openPair() {
        checkGoingOn()
        if (!findPartner()) {
            throw S52Sounds.Refused("Both earbuds must be connected. Nothing was written.")
        }
    }

    /** Read-only: which earbud lacks its sounds, and may they be put back? */
    suspend fun check(imageBytes: ByteArray): S52Sounds.Check {
        val image = S52Sounds.SoundImage.open(imageBytes)
        onProgress(FotaProgress(1, "Checking sounds…"))
        openPair()
        return inspectPair(image)
    }

    /**
     * Write the missing sounds, one earbud after the other, only the
     * sectors that are not right yet. That is also how a stopped repair
     * goes on: start it again. Resolves when both earbuds hold exactly
     * the maker's sounds, by their own checksum over all of it.
     *
     * Afterwards the owner should put the buds in the case and take them
     * out again: one helper file next to the sounds is only read at
     * start-up, and the restarts this firmware offers belong to an update.
     */
    suspend fun restore(
        imageBytes: ByteArray,
        batteryConnected: Int?, batteryPartner: Int?, charging: Boolean,
    ): S52Sounds.Result {
        val image = S52Sounds.SoundImage.open(imageBytes)
        if (charging) {
            throw S52Sounds.Refused("Take both earbuds out of the case first. Nothing was written.")
        }
        if (batteryConnected == null || batteryPartner == null) {
            throw S52Sounds.Refused("Battery level could not be read. Nothing was written.")
        }
        val lowest = minOf(batteryConnected, batteryPartner)
        if (lowest < MIN_BATTERY) {
            throw S52Sounds.Refused(
                "Battery too low ($lowest%). Charge both earbuds above $MIN_BATTERY%. Nothing was written."
            )
        }
        onProgress(FotaProgress(1, "Checking sounds…"))
        openPair()
        // Always checked here again: the answer that led to this repair
        // can be from another pair.
        val before = inspectPair(image)
        if (before.complete) return S52Sounds.Result(alreadyThere = true, before = before)
        before.refusal?.let { throw S52Sounds.Refused("$it Nothing was written.") }

        var todo = before.earbuds.map { it.connectedBud to it.wrong }
        repeat(ROUNDS) {
            val jobs = todo.filter { it.second.isNotEmpty() }
                .map { it.first to S52Sounds.sectorsToWrite(it.second) }
            val total = jobs.sumOf { it.second.size }
            var done = 0
            for ((connectedBud, sectors) in jobs) {
                val mayPlay = todo.first { it.first == connectedBud }.second.let { 0 !in it }
                writeSounds(connectedBud, image, sectors, mayPlay) {
                    done++
                    onProgress(
                        FotaProgress(
                            3 + done * 94 / maxOf(1, total),
                            "Writing sounds to the ${if (connectedBud) "connected" else "other"} earbud…",
                        )
                    )
                }
            }
            onProgress(FotaProgress(98, "Comparing sounds…"))
            todo = listOf(true, false).map { connectedBud ->
                val whole = hashFlash(connectedBud, S52Sounds.SOUND_START, image.bytes.size)
                connectedBud to
                    if (whole == S52Sounds.IMAGE_SHA256) emptyList()
                    else wrongSectors(connectedBud, image)
            }
            if (todo.all { it.second.isEmpty() }) {
                onProgress(FotaProgress(100, "Sounds restored. Put the earbuds in the case and take them out again."))
                return S52Sounds.Result(alreadyThere = false, before = before)
            }
        }
        throw S52Sounds.Refused(
            "Sounds still differ after $ROUNDS rounds: " + todo.joinToString("; ") { (bud, wrong) ->
                "${if (bud) "connected" else "other"}: " +
                    wrong.joinToString(" ") {
                        "0x${(S52Sounds.SOUND_START + it * S52Sounds.SECTOR).toString(16)}"
                    }
            }
        )
    }

    private suspend fun writeSounds(
        connectedBud: Boolean, image: S52Sounds.SoundImage,
        sectors: List<Int>, mayPlay: Boolean, onSector: () -> Unit,
    ) {
        // What the maker's app and every update send first.
        val start = ask(
            connectedBud, frame(S52Sounds.CMD_FOTA_START, bytesOf(0x01, 0xFF)),
            RaceType.INDICATION, 5_000,
        )
        if (!isDone(start.u8(0))) throw refused("start", 0, start.u8(0))
        // From here until the last write the earbud finds no sounds,
        // instead of half of them.
        eraseSector(connectedBud, 0)
        // One playing right now is read from flash as it plays: let it end.
        if (mayPlay) delay(SOUND_ENDS_MS)
        for (i in sectors) {
            // The first sector makes the sounds findable, so everything
            // behind it has to be right. It is not when the earbuds traded
            // places: leave this one silent, the next round fixes it.
            val ready = i != 0 ||
                hashFlash(
                    connectedBud,
                    S52Sounds.SOUND_START + S52Sounds.SECTOR,
                    image.bytes.size - S52Sounds.SECTOR,
                ) == image.restSha256
            if (ready) writeSector(connectedBud, image, i)
            onSector()
        }
    }

    /** 0 is "done"; 0xD0/0xD1 are "done, but go easy, sound is playing". */
    private fun isDone(status: Int) = status == 0 || status == 0xD0 || status == 0xD1

    private suspend fun eraseSector(connectedBud: Boolean, index: Int) {
        val addr = S52Sounds.SOUND_START + index * S52Sounds.SECTOR
        val reply = ask(
            connectedBud, S52Sounds.buildEraseFrame(addr),
            RaceType.INDICATION, 8_000,
        ) { p -> p.size >= 8 && u32(p, 4) == addr.toLong() }
        if (!isDone(reply.u8(0))) throw refused("erase", addr, reply.u8(0))
        if (reply.u8(0) != 0) delay(SLOW_DOWN_MS)
    }

    /** Whether the page is stored; false means erase and write the sector again. */
    private suspend fun writePage(connectedBud: Boolean, addr: Int, page: ByteArray): Boolean {
        var attempt = 0
        while (true) {
            val reply = ask(
                connectedBud, S52Sounds.buildWriteFrame(addr, page),
                RaceType.RESPONSE, 7_000,
            ) { p -> p.size >= 7 && u32(p, 3) == addr.toLong() }
            val status = reply.u8(0)
            when {
                isDone(status) -> {
                    if (status != 0) delay(SLOW_DOWN_MS)
                    return true
                }
                status == NOT_STORED -> return false
                // Nothing was written then: the same page can go again.
                status == ARRIVED_BROKEN && attempt < SECTOR_TRIES -> attempt++
                else -> throw refused("write", addr, status)
            }
        }
    }

    /** Erase, write from the last page to the first, and compare. */
    private suspend fun writeSector(
        connectedBud: Boolean, image: S52Sounds.SoundImage, index: Int,
    ) {
        val bytes = image.sectorBytes(index)
        val start = S52Sounds.SOUND_START + index * S52Sounds.SECTOR
        repeat(SECTOR_TRIES) {
            eraseSector(connectedBud, index)
            var stored = true
            var off = S52Sounds.SECTOR - S52Sounds.PAGE
            while (stored && off >= 0) {
                val page = bytes.copyOfRange(off, off + S52Sounds.PAGE)
                if (page.any { it.toInt() != -1 }) {
                    stored = writePage(connectedBud, start + off, page)
                }
                off -= S52Sounds.PAGE
            }
            if (stored &&
                hashFlash(connectedBud, start, S52Sounds.SECTOR) == image.sectorSha256[index]
            ) return
        }
        throw S52Sounds.Refused(
            "Sector at 0x${start.toString(16)} still differs after $SECTOR_TRIES tries."
        )
    }

    private fun u32(b: ByteArray, o: Int): Long =
        b.u8(o).toLong() or (b.u8(o + 1).toLong() shl 8) or
            (b.u8(o + 2).toLong() shl 16) or (b.u8(o + 3).toLong() shl 24)

    companion object {
        private const val HEADER_START = 0x00E000
        private const val MIN_BATTERY = 20
        private const val SLOW_DOWN_MS = 200L
        private const val SOUND_ENDS_MS = 3_000L
        private const val SECTOR_TRIES = 3
        private const val ROUNDS = 3
        private const val NOT_STORED = 3
        private const val ARRIVED_BROKEN = 4
        private val RETRY_WAITS = longArrayOf(500, 1_500, 3_500, 6_000)
    }
}
