package io.github.ilay33.airrepsstudio.race.firmware

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FotaResumeTest {
    @Before fun setUp() = ResumeRecords.clearForTest()

    private fun data(pages: Int): ByteArray =
        ByteArray(pages * 256) { (it / 256 + 1).toByte() }

    @Test fun buildsNonBlankPagesOnly() {
        val d = data(3)
        d.fill(0xFF.toByte(), 256, 512)
        val pages = FotaResume.buildStagedPages(d, 0x1000)
        assertEquals(listOf(0x1000L, 0x1200L), pages.map { it.addr })
        // Short tail is padded with 0xFF.
        val tail = FotaResume.buildStagedPages(byteArrayOf(1, 2, 3), 0)
        assertEquals(256, tail[0].data.size)
        assertEquals(0xFF.toByte(), tail[0].data[3])
    }

    @Test fun countsStagedRunFromStart() = runBlocking {
        val pages = FotaResume.buildStagedPages(data(40), 0)
        val staged = pages.take(25).associate { it.addr to it.data }
        assertEquals(25, FotaResume.countStagedPages(pages) { staged[it] ?: ByteArray(256) { 0xFF.toByte() } })
        assertEquals(40, FotaResume.countStagedPages(pages) { a -> pages.first { it.addr == a }.data })
    }

    @Test fun firstPageMismatchMeansStartOver() = runBlocking {
        val pages = FotaResume.buildStagedPages(data(10), 0)
        assertEquals(0, FotaResume.countStagedPages(pages) { ByteArray(256) })
        assertEquals(0, FotaResume.countStagedPages(pages) { null })
        assertEquals(0, FotaResume.countStagedPages(emptyList()) { null })
    }

    @Test fun tailSectorFullyCompared() = runBlocking {
        // 40 pages staged by sampling, but one page inside the last sector differs.
        val pages = FotaResume.buildStagedPages(data(40), 0)
        val bad = pages[30].addr
        assertEquals(30, FotaResume.countStagedPages(pages) { a ->
            if (a == bad) ByteArray(256) else pages.first { it.addr == a }.data
        })
    }

    @Test fun unreadableTailPageShortensRun() = runBlocking {
        val pages = FotaResume.buildStagedPages(data(40), 0)
        val unreadable = pages[38].addr
        val n = FotaResume.countStagedPages(pages) { a ->
            if (a == unreadable) null else pages.first { it.addr == a }.data
        }
        assertTrue(n in 1..38)
    }

    @Test fun planRewritesBreakSectorAndLastSector() {
        val pages = FotaResume.buildStagedPages(data(64), 0) // 4 sectors
        val plan = FotaResume.planResume(pages, 0, sectors = 4, staged = 20)
        assertEquals(1, plan.firstSector) // page 20 is in sector 1
        assertEquals(16, plan.firstPage)
        assertEquals(25, plan.keptPercent)
        val all = FotaResume.planResume(pages, 0, sectors = 4, staged = 64)
        assertEquals(3, all.firstSector) // last sector always rewritten
        assertEquals(48, all.firstPage)
        assertEquals(0, FotaResume.planResume(pages, 0, 4, 0).firstPage)
    }

    @Test fun recordsRejectAcceptAndStall() {
        val d = data(4)
        assertTrue(ResumeRecords.mayResume(d, "pair"))
        assertFalse(ResumeRecords.mayContinueFrom(d, "pair", 0))
        assertTrue(ResumeRecords.mayContinueFrom(d, "pair", 10))
        assertTrue(ResumeRecords.mayContinueFrom(d, "pair", 10))
        assertFalse(ResumeRecords.mayContinueFrom(d, "pair", 10)) // stalled twice: full write
        assertTrue(ResumeRecords.mayContinueFrom(d, "pair", 10))
        ResumeRecords.rejectStagedCopy(d, "pair")
        assertFalse(ResumeRecords.mayResume(d, "pair"))
        assertFalse(ResumeRecords.mayContinueFrom(d, "pair", 10))
        ResumeRecords.acceptStagedCopy(d, "pair")
        assertTrue(ResumeRecords.mayResume(d, "pair"))
        // Different file (first 32 bytes differ) is a different record.
        val other = data(4); other[0] = 99
        ResumeRecords.rejectStagedCopy(d, "pair")
        assertTrue(ResumeRecords.mayResume(other, "pair"))
    }
}
