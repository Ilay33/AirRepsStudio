package io.github.ilay33.airrepsstudio.race.firmware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HuilianSafetyTest {
    private fun layout(
        indexPosition: Long = 0x3000,
        transferRegionStart: Long = 0x10000,
        transferRegionLength: Long = 0xD000,
        otapSize: Long = 0x10000 + 0xD000,
    ) = HuilianSafety.PackageLayout(
        indexPosition, transferRegionStart, transferRegionLength, otapSize)

    @Test fun knownSafeLayoutIsAllowed() {
        val verdict = HuilianSafety.checkLayout(layout())
        assertTrue(verdict.allowed)
        assertNull(verdict.refusalDetail)
        // Longer transfer region, still inside OTAP, is fine too.
        assertTrue(HuilianSafety.checkLayout(
            layout(transferRegionLength = 0x20000, otapSize = 0x40000)).allowed)
    }

    @Test fun wrongIndexPositionIsRefusedWithDetail() {
        val verdict = HuilianSafety.checkLayout(layout(indexPosition = 0x2000))
        assertFalse(verdict.allowed)
        assertTrue(verdict.refusalDetail!!.contains("0x2000"))
        assertTrue(verdict.refusalDetail!!.contains("0x3000"))
    }

    @Test fun shortTransferRegionIsRefusedWithDetail() {
        val verdict = HuilianSafety.checkLayout(layout(transferRegionLength = 0xCFFF))
        assertFalse(verdict.allowed)
        assertTrue(verdict.refusalDetail!!.contains("0xCFFF"))
        assertTrue(verdict.refusalDetail!!.contains("0xD000"))
    }

    @Test fun transferRegionPastOtapIsRefusedWithDetail() {
        val verdict = HuilianSafety.checkLayout(layout(otapSize = 0x10000 + 0xCFFF))
        assertFalse(verdict.allowed)
        assertTrue(verdict.refusalDetail!!.contains("OTAP"))
        // Negative and overflowing values refuse instead of wrapping past.
        assertFalse(HuilianSafety.checkLayout(layout(transferRegionStart = -1)).allowed)
        assertFalse(HuilianSafety.checkLayout(
            layout(transferRegionStart = Long.MAX_VALUE, otapSize = Long.MAX_VALUE)).allowed)
    }

    @Test fun tuningCopiesAreCappedAtForty() {
        val retention = HuilianSafety.TuningCopyRetention()
        repeat(45) { retention.add(HuilianSafety.TuningCopy("copy-$it")) }
        assertEquals(HuilianSafety.MAX_TUNING_COPIES, retention.copies.size)
        // No spares, so the oldest went first.
        assertEquals("copy-5", retention.copies.first().id)
        assertEquals("copy-44", retention.copies.last().id)
    }

    @Test fun oldestSpareIsEvictedBeforeOlderKeptCopies() {
        val retention = HuilianSafety.TuningCopyRetention()
        repeat(40) { retention.add(HuilianSafety.TuningCopy("copy-$it")) }
        retention.onLinkClosed("copy-10")
        retention.onRebootStage("copy-20")
        assertTrue(retention.copies.first { it.id == "copy-10" }.spare)
        assertTrue(retention.copies.first { it.id == "copy-20" }.spare)
        retention.add(HuilianSafety.TuningCopy("copy-40"))
        // Oldest spare (copy-10) went, not the oldest copy overall.
        assertEquals(40, retention.copies.size)
        assertEquals("copy-0", retention.copies.first().id)
        assertFalse(retention.copies.any { it.id == "copy-10" })
        retention.add(HuilianSafety.TuningCopy("copy-41"))
        assertFalse(retention.copies.any { it.id == "copy-20" })
        assertEquals("copy-0", retention.copies.first().id)
    }

    @Test fun copyIsForgottenOnlyOnAcknowledgedRestart() {
        val retention = HuilianSafety.TuningCopyRetention()
        retention.add(HuilianSafety.TuningCopy("copy-1"))
        retention.onLinkClosed("copy-1")
        assertFalse(retention.forget("copy-1", restartAcknowledged = false))
        assertEquals(listOf("copy-1"), retention.copies.map { it.id })
        assertTrue(retention.forget("copy-1", restartAcknowledged = true))
        assertTrue(retention.copies.isEmpty())
        assertFalse(retention.forget("copy-1", restartAcknowledged = true))
    }

    @Test fun dropBeforeMetadataInstallsNothing() {
        val state = HuilianSafety.DropBeforeEraseState()
        assertEquals(HuilianSafety.DropOutcome.NOTHING_INSTALLED, state.dropOutcome())
        // PREPARE 0x81 acknowledgement erases nothing.
        state.onCommandAcknowledged(HuilianSafety.COMMAND_PREPARE)
        assertEquals(HuilianSafety.UpdateStage.PREPARED, state.stage)
        assertFalse(state.eraseMayHaveBegun)
        assertEquals(HuilianSafety.DropOutcome.NOTHING_INSTALLED, state.dropOutcome())
        // Unknown commands do not move the stage.
        state.onCommandAcknowledged(0x99)
        assertEquals(HuilianSafety.UpdateStage.PREPARED, state.stage)
    }

    @Test fun dropAtMetadataNeedsRecovery() {
        val state = HuilianSafety.DropBeforeEraseState()
        state.onCommandAcknowledged(HuilianSafety.COMMAND_PREPARE)
        // METADATA 0x82 is the erasing step.
        state.onCommandAcknowledged(HuilianSafety.COMMAND_METADATA)
        assertEquals(HuilianSafety.UpdateStage.METADATA_SENT, state.stage)
        assertTrue(state.eraseMayHaveBegun)
        assertEquals(HuilianSafety.DropOutcome.RECOVERY_NEEDED, state.dropOutcome())
        // A late PREPARE ack never moves it back before the erase.
        state.onCommandAcknowledged(HuilianSafety.COMMAND_PREPARE)
        assertEquals(HuilianSafety.DropOutcome.RECOVERY_NEEDED, state.dropOutcome())
    }
}
