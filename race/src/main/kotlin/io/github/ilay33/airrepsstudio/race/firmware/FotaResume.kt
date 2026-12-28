package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.sound.from

/**
 * Continue an interrupted firmware transfer instead of starting over.
 * Ported from AirReps Studio `fotaResume.ts`.
 *
 * Nothing about the earlier attempt is stored. What is already in the staging
 * flash is read back from the unit itself (dual-bud: 0x0431 sector SHA-256 in
 * [FotaFlash]; single-unit page logic below), so this also works after an app
 * restart and when the other earbud answers after a reconnect.
 *
 * Why staging can be trusted: the first page/sector of a package holds the
 * SHA-256 of everything after it, so a match means "this exact file". Every
 * flasher erases upwards from its first sector and only then writes upwards,
 * so matching content forms one run from the start.
 *
 * A wrong guess costs time, not earbuds: the unit checks the SHA-256 of the
 * whole staged file before commit. If that fails after a resume, the caller
 * writes the file again from the start ([ResumeRecords.rejectStagedCopy]).
 * If attempts keep stopping at the same place, the file is also written in
 * full ([ResumeRecords.mayContinueFrom]), so a resume can't get stuck.
 */
object FotaResume {
    const val PAGE = 256
    const val SECTOR = 4096

    /** Pages just before the break that are all compared, not only sampled. */
    const val TAIL_PAGES = SECTOR / PAGE

    data class StagedPage(val addr: Long, val data: ByteArray) {
        override fun equals(other: Any?): Boolean =
            other is StagedPage && addr == other.addr && data.contentEquals(other.data)
        override fun hashCode(): Int = 31 * addr.hashCode() + data.contentHashCode()
    }

    /** The non-blank 256-byte pages of a package, in flash order. */
    fun buildStagedPages(data: ByteArray, startAddr: Long): List<StagedPage> {
        val pages = mutableListOf<StagedPage>()
        var off = 0
        while (off < data.size) {
            val page = ByteArray(PAGE) { 0xFF.toByte() }
            data.copyInto(page, 0, off, minOf(off + PAGE, data.size))
            if (page.any { it.toInt() != -1 }) pages += StagedPage(startAddr + off, page)
            off += PAGE
        }
        return pages
    }

    /**
     * How many pages, counted from the start, are already in flash. `0` means
     * start over: the first page is not from this file or can't be read, or
     * the pages before the break did not all match. A page that can't be read
     * further on counts as missing.
     */
    suspend fun countStagedPages(
        pages: List<StagedPage>,
        readPage: suspend (Long) -> ByteArray?,
    ): Int {
        // 0 = match, 1 = differs, 2 = unreadable
        suspend fun check(index: Int): Int {
            val got = readPage(pages[index].addr) ?: return 2
            return if (got.contentEquals(pages[index].data)) 0 else 1
        }
        if (pages.isEmpty() || check(0) != 0) return 0
        var staged = 1
        var end = pages.size
        while (staged < end) {
            val mid = (staged + end + 1) / 2
            if (check(mid - 1) == 0) staged = mid else end = mid - 1
        }
        // Every page just before the break has to match, not only sampled ones.
        repeat(3) {
            var unreadableAt = -1
            for (i in maxOf(1, staged - TAIL_PAGES) until staged) {
                when (check(i)) {
                    1 -> return 0
                    2 -> { unreadableAt = i; break }
                }
            }
            if (unreadableAt < 0) return staged
            staged = unreadableAt
        }
        return 0
    }

    data class ResumePlan(val firstSector: Int, val firstPage: Int, val keptPercent: Int)

    /**
     * Where to continue. The sector holding the first missing page may be
     * half written, and NOR flash can only clear bits, so that sector is
     * erased again and written from its start. The last sector is always
     * written again, even when the whole file is there.
     */
    fun planResume(pages: List<StagedPage>, startAddr: Long, sectors: Int, staged: Int): ResumePlan {
        val full = ResumePlan(0, 0, 0)
        if (staged <= 0 || pages.isEmpty()) return full
        val next = pages[minOf(staged, pages.size - 1)]
        val firstSector = minOf(sectors - 1, ((next.addr - startAddr) / SECTOR).toInt())
        val sectorAddr = startAddr + firstSector.toLong() * SECTOR
        val firstPage = pages.indexOfFirst { it.addr >= sectorAddr }
        if (firstPage <= 0) return full
        return ResumePlan(firstSector, firstPage,
            maxOf(1, firstPage * 100 / pages.size))
    }
}

/**
 * What this process knows about continuing a file on one unit. `unit` tells
 * buds apart; the dual-bud flasher uses "pair" (both written together).
 */
object ResumeRecords {
    private data class Record(val rejected: Boolean, val from: Int, val stalled: Int)
    private val records = mutableMapOf<String, Record>()
    private const val MAX_STALLED = 2

    private fun key(data: ByteArray, unit: String): String =
        unit + ":" + data.copyOfRange(0, minOf(32, data.size))
            .joinToString("") { "%02x".format(it) }

    /** The continued copy failed the unit's own check, or could not be finished. */
    @Synchronized fun rejectStagedCopy(data: ByteArray, unit: String) {
        records[key(data, unit)] = Record(rejected = true, from = 0, stalled = 0)
    }

    /** The copy on this unit passed its check. */
    @Synchronized fun acceptStagedCopy(data: ByteArray, unit: String) {
        records.remove(key(data, unit))
    }

    @Synchronized fun mayResume(data: ByteArray, unit: String): Boolean =
        records[key(data, unit)]?.rejected != true

    /**
     * Call once per attempt with how much is already there (`0` = full).
     * `false` when attempts keep starting from the same place: this one
     * writes the whole file, as an update without resume would.
     */
    @Synchronized fun mayContinueFrom(data: ByteArray, unit: String, from: Int): Boolean {
        val k = key(data, unit)
        val last = records[k]
        if (last?.rejected == true) return false
        if (from <= 0) { records.remove(k); return false }
        val stalled = if (last != null && from <= last.from) last.stalled + 1 else 0
        if (stalled >= MAX_STALLED) { records.remove(k); return false }
        records[k] = Record(rejected = false, from = from, stalled = stalled)
        return true
    }

    @Synchronized fun clearForTest() = records.clear()
}
