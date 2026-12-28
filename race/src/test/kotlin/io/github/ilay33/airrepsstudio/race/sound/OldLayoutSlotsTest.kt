package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.hexBytes
import io.github.ilay33.airrepsstudio.race.protocol.le16

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Old layout (Max V3 TB, approved 2026-12-15): only slot coefficients, the empty marker and a clean group list. */
class OldLayoutSlotsTest {
    private fun frame(id: Int, payload: ByteArray) = RaceFrame.encode(RaceType.COMMAND, id, payload)
    private val list = hexBytes("0400" + "0100000060f2" + "0100000061f2" + "0100000062f2" + "0100000063f2")!!

    @Test fun guard() {
        val coef = OldLayoutSlots.coefficientData(listOf(PEQBand(80.0, 9.0, 0.8)), -6.0)
        val longer = OldLayoutSlots.groupList(list, 0)!!
        assertEquals(5, longer.second)
        assertNull(OldLayoutSlots.groupList(longer.first, 0))
        val allowed = listOf(
            frame(RaceID.NVKEY_WRITE, le16(0xF27C) + coef),
            frame(RaceID.NVKEY_WRITE, le16(0xF27C) + bytesOf(0)),
            frame(RaceID.NVKEY_WRITE, le16(0xF234) + longer.first),
            frame(RaceID.NVKEY_WRITE, le16(0xF234) + list),
            frame(RaceID.PEQ_GROUP_APPLY, bytesOf(0, 0x7C, 0xF2)),
        )
        for (f in allowed) assertTrue(OutgoingGuard.check(f).reason, OutgoingGuard.check(f).allowed)
        val foreign = list.copyOf().also { it[it.size - 1] = 0xE4.toByte() }
        val refused = listOf(
            frame(RaceID.NVKEY_WRITE, le16(0xF27C) + bytesOf(1, 2, 3)),
            frame(RaceID.NVKEY_WRITE, le16(0xF280) + coef),
            frame(RaceID.NVKEY_WRITE, le16(0xF260) + coef),
            frame(RaceID.NVKEY_WRITE, le16(0xF234) + foreign),
            frame(RaceID.NVKEY_WRITE, le16(0xF233) + hexBytes("0100000034f2")!!),
            frame(RaceID.PEQ_GROUP_APPLY, bytesOf(0, 0x60, 0xF2)),
        )
        for (f in refused) assertFalse(OutgoingGuard.check(f).allowed)
    }

    /** Max save group lists: slot 2 appends, an already-listed slot keeps its group, malformed lists refuse. */
    @Test fun maxSaveGroupList() {
        // Slot 2 (index 1) appended after the four factory groups.
        val slot2 = OldLayoutSlots.groupListForSave(list, 1)!!
        assertEquals(5, slot2.second)
        assertEquals(5, OldLayoutSlots.slotGroupIndex(slot2.first, 1))
        assertNull(OldLayoutSlots.slotGroupIndex(slot2.first, 0))
        assertTrue(OldLayoutSlots.isWellFormedGroupList(slot2.first))
        // Saving slot 2 again overwrites in place: list and group unchanged.
        val again = OldLayoutSlots.groupListForSave(slot2.first, 1)!!
        assertTrue(again.first.contentEquals(slot2.first))
        assertEquals(5, again.second)
        // Slot 1 then slot 2: groups 5 and 6.
        val slot1 = OldLayoutSlots.groupListForSave(list, 0)!!
        val both = OldLayoutSlots.groupListForSave(slot1.first, 1)!!
        assertEquals(5, OldLayoutSlots.slotGroupIndex(both.first, 0))
        assertEquals(6, OldLayoutSlots.slotGroupIndex(both.first, 1))
        // Malformed: foreign key, duplicate key, wrong path, truncated.
        val foreign = list.copyOf().also { it[it.size - 1] = 0xE4.toByte() }
        assertFalse(OldLayoutSlots.isWellFormedGroupList(foreign))
        assertNull(OldLayoutSlots.groupListForSave(foreign, 0))
        val duplicate = hexBytes("0200" + "0100000060f2" + "0100000060f2")!!
        assertNull(OldLayoutSlots.groupListForSave(duplicate, 0))
        val wrongPath = hexBytes("0100" + "0100010060f2")!!
        assertNull(OldLayoutSlots.groupListForSave(wrongPath, 0))
        assertNull(OldLayoutSlots.groupListForSave(list.copyOf(list.size - 1), 0))
        assertNull(OldLayoutSlots.groupListForSave(ByteArray(0), 0))
    }

    /** Backup validation and the restore decision: exact bytes only, anything else refuses. */
    @Test fun maxBackupRestoreDecision() {
        val coef = OldLayoutSlots.coefficientData(listOf(PEQBand(80.0, 3.0, 0.8)), -3.0)
        val written = OldLayoutSlots.coefficientData(OldLayoutSlots.CLEAN_BASS_BANDS, -3.0)
        val after = OldLayoutSlots.groupListForSave(list, 1)!!
        val backup = OldLayoutSlots.Backup(
            slot = 1, identity = "tb-max-v3:AB1562AE_Earbuds", groupList = list,
            coef = OldLayoutSlots.EMPTY, previousGroup = 2, group = after.second,
            groupListAfter = after.first, writtenCoef = written,
        )
        assertNull(backup.refusal())
        // After the save: restore. Before it / already restored: already there. Changed by someone else: refuse.
        assertEquals(
            OldLayoutSlots.RestoreDecision.Restore,
            OldLayoutSlots.restoreDecision(after.first, written, backup))
        assertEquals(
            OldLayoutSlots.RestoreDecision.AlreadyRestored,
            OldLayoutSlots.restoreDecision(list, OldLayoutSlots.EMPTY, backup))
        assertTrue(OldLayoutSlots.restoreDecision(after.first, coef, backup)
            is OldLayoutSlots.RestoreDecision.Refuse)
        assertTrue(OldLayoutSlots.restoreDecision(list, written, backup)
            is OldLayoutSlots.RestoreDecision.Restore)
        val otherList = OldLayoutSlots.groupListForSave(list, 0)!!.first
        assertTrue(OldLayoutSlots.restoreDecision(otherList, written, backup)
            is OldLayoutSlots.RestoreDecision.Refuse)
        // Occupied slot: its exact coefficients are the backup and restore back.
        val occupiedAfter = OldLayoutSlots.groupListForSave(after.first, 1)!!
        val occupied = OldLayoutSlots.Backup(
            slot = 1, identity = backup.identity, groupList = after.first, coef = coef,
            previousGroup = 5, group = occupiedAfter.second, groupListAfter = occupiedAfter.first,
            writtenCoef = written,
        )
        assertNull(occupied.refusal())
        assertEquals(
            OldLayoutSlots.RestoreDecision.Restore,
            OldLayoutSlots.restoreDecision(after.first, written, occupied))
        // Refusals: slot 3, malformed backed-up coefficients, selection outside the list, mismatched after-list.
        assertTrue(OldLayoutSlots.Backup(2, backup.identity, list, OldLayoutSlots.EMPTY, 1,
            after.second, after.first).refusal() != null)
        assertTrue(OldLayoutSlots.Backup(1, backup.identity, list, bytesOf(1, 2, 3), 1,
            after.second, after.first).refusal() != null)
        assertTrue(OldLayoutSlots.Backup(1, backup.identity, list, OldLayoutSlots.EMPTY, 9,
            after.second, after.first).refusal() != null)
        assertTrue(OldLayoutSlots.Backup(1, backup.identity, list, OldLayoutSlots.EMPTY, 1,
            after.second, list).refusal() != null)
        assertTrue(OldLayoutSlots.isRestorableCoef(OldLayoutSlots.EMPTY))
        assertTrue(OldLayoutSlots.isRestorableCoef(coef))
        assertFalse(OldLayoutSlots.isRestorableCoef(bytesOf(1, 2, 3)))
        assertFalse(OldLayoutSlots.isRestorableCoef(ByteArray(0)))
    }

    @Test fun cleanBassNeedsNoReductionWithoutBassBoost() {
        assertFalse(OldLayoutSlots.cleanBassNeedsReduction(listOf(PEQBand(100.0, 0.0, 1.0))))
        assertFalse(OldLayoutSlots.cleanBassNeedsReduction(listOf(PEQBand(1000.0, 6.0, 1.0))))
        assertTrue(OldLayoutSlots.cleanBassNeedsReduction(listOf(PEQBand(100.0, 4.0, 1.0))))
    }
}
