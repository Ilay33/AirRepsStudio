package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.device.SerialRestore
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.le32

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Test builds (nod v1.8T8/v1.9 family / two devices v1.8T12), S52 sound restore, serial restore guard. */
class TestBuildsTest {
    @Test fun firmwareGatesAreExact() {
        assertTrue(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.8T8"))
        assertTrue(TestBuilds.isNodFirmware("310.1.705.59.ULTRA.v1.8T8"))
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.8T10"))
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.8T8x"))
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.8.0"))
        assertFalse(TestBuilds.isNodFirmware(null))
        assertTrue(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T12"))
        assertFalse(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T10"))
        assertFalse(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T11"))
        assertFalse(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T8"))
        assertFalse(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T1"))
    }

    @Test fun nodCommands() {
        assertEquals(listOf(0x81), NodCorrection.commands(upright = true))
        assertEquals(listOf(0x80), NodCorrection.commands(upright = false))
        assertEquals(listOf(0x4C), NodCorrection.commands(right = 0))
        assertEquals(listOf(0x4F), NodCorrection.commands(right = 15))
        assertEquals(listOf(0x40), NodCorrection.commands(right = -60))
        assertEquals(listOf(0x78), NodCorrection.commands(left = 60))
        assertEquals(listOf(0x60), NodCorrection.commands(left = -60))
        // Upstream order: upright, right, left.
        assertEquals(
            listOf(0x81, 0x4C + 2, 0x6C - 2),
            NodCorrection.commands(upright = true, left = -10, right = 10),
        )
        assertEquals(emptyList<Int>(), NodCorrection.commands())
        for (bad in listOf(65, -65, 7, 1)) {
            try {
                NodCorrection.commands(right = bad)
                fail("angle $bad")
            } catch (_: IllegalArgumentException) {
            }
        }
        // Allowlist is exactly ask + upright + both angle ranges.
        assertEquals(3 + 25 + 25, NodCorrection.VALUES.size)
        assertTrue(0xC0 in NodCorrection.VALUES)
        assertFalse(0xC1 in NodCorrection.VALUES)
        assertFalse(0x59 in NodCorrection.VALUES)
        assertFalse(0x7F in NodCorrection.VALUES)
    }

    @Test fun nodReportParse() {
        val report = NodCorrection.parseReport(
            bytesOf(0x0D, 0x43, 0x01, 1, 1, 15, 0xF6, 8, 214, 0)
        )
        assertNotNull(report)
        assertEquals(false, report!!.sideLeft)
        assertEquals(true, report.upright)
        assertEquals(15, report.right)
        assertEquals(-10, report.left)
        assertEquals(true, report.settled)
        assertEquals(214, report.changed)
        // Not settled below the calm threshold; changed is u16 LE.
        val calm = NodCorrection.parseReport(
            bytesOf(0x0D, 0x43, 0x01, 0, 0, 0, 0, 7, 0x34, 0x12)
        )!!
        assertEquals(true, calm.sideLeft)
        assertEquals(false, calm.settled)
        assertEquals(0x1234, calm.changed)
        assertNull(NodCorrection.parseReport(bytesOf(0x0D, 0x43, 0x01, 0)))
        assertNull(NodCorrection.parseReport(bytesOf(0x0D, 0x44, 0x01, 0, 0, 0, 0, 0, 0, 0)))
        assertNull(NodCorrection.parseReport(ByteArray(0)))
    }

    @Test fun twoDevicesRoundsAndParse() {
        assertEquals(listOf(0xD0, 0xD2, 0xD5), TwoDevices.roundCommands(1))
        assertEquals(listOf(0xD0, 0xD3, 0xD5), TwoDevices.roundCommands(2))
        assertEquals(listOf(0xD0, 0xD3, 0xD6), TwoDevices.roundCommands(3))
        assertEquals(listOf(0xD1, 0xD3, 0xD6), TwoDevices.roundCommands(4))
        try {
            TwoDevices.roundCommands(5)
            fail("round 5")
        } catch (_: IllegalArgumentException) {
        }
        // 0D 44 03 | number ms24 step device detail productId16 states[3]
        // otherFollows|link<<4 hasSound switches
        val payload = bytesOf(
            0x0D, 0x44, 0x03,
            7, 0x40, 0xE2, 0x01, // number 7, ms 0x01E240
            8, 2, 0x10, 0x20, 0x4C, // answer, device 2, detail, product 0x4C20
            0x80 or 1 or 0x04, 0x80 or 2 or 0x08 or 0x20, 0,
            1 or (3 shl 4), 2, 0x07,
        )
        assertEquals(TwoDevices.LINE_BYTES, payload.size)
        val line = TwoDevices.parseLine(payload)!!
        assertEquals(7, line.number)
        assertEquals(0x01E240, line.ms)
        assertEquals(TwoDevices.STEP_ANSWER, line.step)
        assertEquals(2, line.device)
        assertEquals(0x10, line.detail)
        assertEquals(0x4C20, line.productId)
        assertEquals(3, line.devices.size)
        assertTrue(line.devices[0].connected)
        assertEquals(TwoDevices.Player.PLAYING, line.devices[0].player)
        assertTrue(line.devices[0].open)
        assertEquals(TwoDevices.Player.PAUSED, line.devices[1].player)
        assertTrue(line.devices[1].waits)
        assertTrue(line.devices[1].decoded)
        assertFalse(line.devices[2].connected)
        assertEquals(1, line.otherFollows)
        assertEquals(3, line.linkState)
        assertEquals(2, line.hasSound)
        assertEquals(TwoDevices.Switches(a = true, c = true, d = true), line.switches)
        assertTrue(line.earbudsApart)
        assertNotNull(TwoDevices.parseAnswer(payload))
        assertNull(TwoDevices.parseLine(payload.copyOf(17)))
        assertNull(TwoDevices.parseLine(bytesOf(0x0D, 0x43, 0x01) + ByteArray(15)))
        // ms wraps at 24 bits.
        val later = line.copy(ms = 5)
        assertEquals(5 + 0x1000000 - 0x01E240, TwoDevices.msBetween(line, later))
        assertTrue(TwoDevices.lineInWords(line).contains("answer"))
    }
}

class TestBuildGuardTest {
    private fun setting33(value: Int): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, RaceID.VENDOR, bytesOf(0x0F, 33, 0, 0, value))

    @Test fun statelessGuardAllowlistsExactValuesOnly() {
        for (v in listOf(1, 2, 0xC0, 0xC1, 0xC2, 0x80, 0x81, 0x40, 0x58, 0x60, 0x78, 0xD0, 0xD4, 0xD5, 0xD6)) {
            assertTrue("value $v", OutgoingGuard.check(setting33(v)).allowed)
        }
        for (v in listOf(0, 3, 0x59, 0x5F, 0x7F, 0x82, 0xBF, 0xC3, 0xCF, 0xD7, 0xFF)) {
            assertFalse("value $v", OutgoingGuard.check(setting33(v)).allowed)
        }
    }

    @Test fun firmwareContextRefusesTestValuesOnWrongBuild() {
        val nodFw = TestBuilds.NOD_FIRMWARE
        val twoFw = TestBuilds.TWO_DEVICES_FIRMWARE
        assertTrue(OutgoingGuard.check(setting33(0xC0), nodFw).allowed)
        // Save/clear only on the v1.9 family, not even on v1.8T8.
        assertTrue(OutgoingGuard.check(setting33(0xC1), TestBuilds.NOD_SAVE_FIRMWARE).allowed)
        assertTrue(OutgoingGuard.check(setting33(0xC2), TestBuilds.NOD_SAVE_FIRMWARE).allowed)
        assertFalse(OutgoingGuard.check(setting33(0xC1), nodFw).allowed)
        assertFalse(OutgoingGuard.check(setting33(0xC2), "V310.1.705.59.ULTRA.v1.8.0").allowed)
        assertTrue(OutgoingGuard.check(setting33(0xC0), TestBuilds.NOD_SAVE_FIRMWARE).allowed)
        assertFalse(OutgoingGuard.check(setting33(0xC0), twoFw).allowed)
        assertFalse(OutgoingGuard.check(setting33(0xC0), "V310.1.705.59.ULTRA.v1.8.0").allowed)
        assertFalse(OutgoingGuard.check(setting33(0x81), null).allowed)
        assertTrue(OutgoingGuard.check(setting33(0xD4), twoFw).allowed)
        assertFalse(OutgoingGuard.check(setting33(0xD1), nodFw).allowed)
        // Conversation Awareness itself stays allowed everywhere.
        assertTrue(OutgoingGuard.check(setting33(1), null).allowed)
        assertTrue(OutgoingGuard.check(setting33(2), nodFw).allowed)
    }
}

class S52SoundsTest {
    @Test fun eraseWriteFramesBoundedToSoundArea() {
        val erase = S52Sounds.buildEraseFrame(S52Sounds.SOUND_START)
        assertNull(S52Sounds.checkChangeFrame(erase))
        assertNull(S52Sounds.checkChangeFrame(
            S52Sounds.buildEraseFrame(S52Sounds.SOUND_END - S52Sounds.SECTOR)))
        val page = ByteArray(S52Sounds.PAGE) { it.toByte() }
        assertNull(S52Sounds.checkChangeFrame(
            S52Sounds.buildWriteFrame(S52Sounds.SOUND_END - S52Sounds.PAGE, page)))
        for (addr in listOf(
            S52Sounds.SOUND_START - S52Sounds.SECTOR,
            S52Sounds.SOUND_END,
            0x08138000, // same area under its other address
            0, 0x00F000,
        )) {
            try {
                S52Sounds.buildEraseFrame(addr)
                fail("erase 0x${addr.toString(16)}")
            } catch (_: IllegalArgumentException) {
            }
        }
        try {
            S52Sounds.buildEraseFrame(S52Sounds.SOUND_START + 0x100)
            fail("unaligned erase")
        } catch (_: IllegalArgumentException) {
        }
        try {
            S52Sounds.buildWriteFrame(S52Sounds.SOUND_START, ByteArray(255))
            fail("short page")
        } catch (_: IllegalArgumentException) {
        }
        // Guard shape check rejects out-of-area / wrong-shape frames even
        // when built by hand.
        val outside = RaceFrame.encode(
            RaceType.COMMAND, S52Sounds.CMD_ERASE,
            bytesOf(0x01, 0xFF, 0x00) + le32(0x00F000) + le32(S52Sounds.SECTOR.toLong()),
        )
        assertNotNull(S52Sounds.checkChangeFrame(outside))
        val wrongLen = RaceFrame.encode(
            RaceType.COMMAND, S52Sounds.CMD_ERASE,
            bytesOf(0x01, 0xFF, 0x00) + le32(S52Sounds.SOUND_START.toLong()) + le32(0x2000),
        )
        assertNotNull(S52Sounds.checkChangeFrame(wrongLen))
        val batchWrite = RaceFrame.encode(
            RaceType.COMMAND, S52Sounds.CMD_PAGE_PROGRAM,
            bytesOf(0x00, 0x02, 0) + le32(S52Sounds.SOUND_START.toLong()) + page,
        )
        assertNotNull(S52Sounds.checkChangeFrame(batchWrite))
        // Relayed exact shapes pass; relayed outside shapes do not.
        val relayErase = RaceFrame.encode(
            RaceType.COMMAND, RaceID.RELAY, bytesOf(5, 1) + erase)
        assertNull(S52Sounds.checkChangeFrame(relayErase))
        val relayOutside = RaceFrame.encode(
            RaceType.COMMAND, RaceID.RELAY, bytesOf(5, 1) + outside)
        assertNotNull(S52Sounds.checkChangeFrame(relayOutside))
    }

    @Test fun guardContextBlocksGenericFlashOnS52Only() {
        val page = ByteArray(S52Sounds.PAGE) { 0x5A }
        val genericWrite = RaceFrame.encode(
            RaceType.COMMAND, S52Sounds.CMD_PAGE_PROGRAM,
            bytesOf(0x01, 0x01, FotaPackage.crc8Airoha(page)) + le32(0x00F000) + page,
        )
        // Stateless / non-S52 context: the existing FOTA shape verdict stands.
        assertTrue(OutgoingGuard.check(genericWrite).allowed)
        assertTrue(OutgoingGuard.check(genericWrite, "V310.1.705.59.ULTRA.v1.7.0", "AB1571AM_Earbuds").allowed)
        // S52 context: only exact sound-area shapes.
        assertFalse(OutgoingGuard.check(genericWrite, null, "AB1562F_L").allowed)
        assertFalse(OutgoingGuard.check(genericWrite, "S52_V130.6.52.128", null).allowed)
        assertTrue(OutgoingGuard.check(
            S52Sounds.buildWriteFrame(S52Sounds.SOUND_START, page), null, "AB1562F_R").allowed)
        assertTrue(OutgoingGuard.check(
            S52Sounds.buildEraseFrame(S52Sounds.SOUND_START), null, "AB1562F_L").allowed)
        val genericErase = RaceFrame.encode(
            RaceType.COMMAND, S52Sounds.CMD_ERASE,
            bytesOf(0x01, 0x02, 0x01) + le32(0x00F000) + le32(S52Sounds.SECTOR.toLong()),
        )
        assertFalse(OutgoingGuard.check(genericErase, null, "AB1562F_L").allowed)
    }

    @Test fun s52ReadShapesInGuard() {
        fun frame(cmd: Int, payload: ByteArray) =
            RaceFrame.encode(RaceType.COMMAND, cmd, payload)
        assertTrue(OutgoingGuard.check(frame(0x1C00, bytesOf(1, 0xFF, 1))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x1C00, bytesOf(1, 0xFF, 2))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C09, bytesOf(1, 0xFF))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C04, bytesOf(1, 0xFF))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x1C09, bytesOf(1, 0))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C08, bytesOf(1, 0xFF))).allowed)
        // 11-byte S52 hash; 10-byte AB157x hash still allowed.
        assertTrue(OutgoingGuard.check(frame(0x0431,
            bytesOf(1, 0xFF, 0) + le32(S52Sounds.SOUND_START.toLong()) + le32(0x1000))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x0431,
            bytesOf(0, 1) + le32(0x1000) + le32(0x1000))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x0431,
            bytesOf(1, 0xFE, 0) + le32(0x1000) + le32(0x1000))).allowed)
        // Relayed S52 reads / erase.
        val relayHash = frame(RaceID.RELAY, bytesOf(5, 1) + frame(0x0431,
            bytesOf(1, 0xFF, 0) + le32(S52Sounds.SOUND_START.toLong()) + le32(0x1000)))
        assertTrue(OutgoingGuard.check(relayHash).allowed)
        val relayErase = frame(RaceID.RELAY, bytesOf(5, 1) +
            S52Sounds.buildEraseFrame(S52Sounds.SOUND_START))
        assertTrue(OutgoingGuard.check(relayErase).allowed)
    }

    @Test fun imagePinAndHeaderAndRefusals() {
        try {
            S52Sounds.requireSoundImage(ByteArray(S52Sounds.SOUND_LENGTH))
            fail("zero image")
        } catch (_: S52Sounds.Refused) {
        }
        try {
            S52Sounds.requireSoundImage(ByteArray(16))
            fail("short image")
        } catch (_: S52Sounds.Refused) {
        }
        // Header: build an S52 sector from the documented layout.
        val sector = ByteArray(S52Sounds.SECTOR) { 0xFF.toByte() }
        val map = listOf(
            0x01, 0x3F, 0x00,
            0x01, 0x08, 0, 0, 0, 0, 0, 0, 0,
            0x02, 0x08, 0x00, 0xF0, 0x00, 0x08, 0x00, 0x00, 0x10, 0x00,
            0x04, 0x08, 0x00, 0x80, 0x13, 0x08, 0x00, 0x90, 0x0B, 0x00,
            0x05, 0x08, 0x00, 0x90, 0x00, 0x28, 0x00, 0x50, 0x00, 0x00,
            0x07, 0x08, 0x00, 0xE0, 0x12, 0x28, 0x00, 0xA0, 0x00, 0x00,
            0x08, 0x08, 0x00, 0xE0, 0x12, 0x28, 0x00, 0xA0, 0x00, 0x00,
        )
        map.forEachIndexed { i, b -> sector[i] = b.toByte() }
        sector[0x800] = 130.toByte(); sector[0x801] = 6
        sector[0x802] = 52; sector[0x803] = 0
        sector[0x804] = 128.toByte(); sector[0x805] = 0
        "S52_test".toByteArray(Charsets.US_ASCII).copyInto(sector, 0x809)
        sector[0x809 + 8] = 0
        "AB1562F_L".toByteArray(Charsets.US_ASCII).copyInto(sector, 0x81D)
        sector[0x81D + 9] = 0
        val header = S52Sounds.parseFirmwareHeader(sector)
        assertTrue(header.mapFits)
        assertEquals("130.6.52.128", header.version)
        assertEquals("S52_test", header.company)
        assertEquals("AB1562F_L", header.module)
        assertTrue(header.sideLeft)
        assertTrue(S52Sounds.isS52(header))
        assertFalse(S52Sounds.isS52(header.copy(module = "AB1562F_X")))
        assertFalse(S52Sounds.isS52(header.copy(version = "130.6.53.1")))
        assertFalse(S52Sounds.isS52(header.copy(company = "S705_test")))

        fun earbud(
            found: S52Sounds.Found = S52Sounds.Found.MISSING,
            updateState: Int? = 0xFFFF,
            reportedModule: String? = "AB1562F_L",
            soundPartition: S52Sounds.Partition? =
                S52Sounds.Partition(0, S52Sounds.SOUND_START, 0xB9000),
            updateArea: S52Sounds.Partition? =
                S52Sounds.Partition(0, 0x199000, 0x200000 - 0x199000 - 0x1000),
            hashFits: Boolean = true,
        ) = S52Sounds.EarbudSounds(
            connectedBud = true, sideLeft = true, header = header,
            reportedCompany = "S52_test", reportedModule = reportedModule,
            updateArea = updateArea, soundPartition = soundPartition,
            updateState = updateState, hashFits = hashFits,
            found = found, wrong = listOf(0, 3),
        )
        assertNull(S52Sounds.whyNot(earbud()))
        assertNull(S52Sounds.whyNot(earbud(found = S52Sounds.Found.DAMAGED)))
        assertNotNull(S52Sounds.whyNot(earbud(found = S52Sounds.Found.OTHER)))
        assertNotNull(S52Sounds.whyNot(earbud(updateState = 0x0300)))
        assertNotNull(S52Sounds.whyNot(earbud(updateState = null)))
        // Sounds-put-back note counts only when sounds are really there.
        assertNull(S52Sounds.whyNot(earbud(
            found = S52Sounds.Found.PRESENT, updateState = 0x0322)))
        assertNotNull(S52Sounds.whyNot(earbud(updateState = 0x0322)))
        // One-at-a-time maker update (Studio 2.7.1) is also at rest.
        assertNull(S52Sounds.whyNot(earbud(
            found = S52Sounds.Found.PRESENT, updateState = 0x0222)))
        assertNotNull(S52Sounds.whyNot(earbud(updateState = 0x0222)))
        assertNotNull(S52Sounds.whyNot(earbud(reportedModule = "AB1562F_R")))
        assertNotNull(S52Sounds.whyNot(earbud(hashFits = false)))
        assertNotNull(S52Sounds.whyNot(earbud(soundPartition = null)))
        assertNotNull(S52Sounds.whyNot(earbud(
            soundPartition = S52Sounds.Partition(0, 0x138000, 0xB8000))))
        assertNotNull(S52Sounds.whyNot(earbud(
            updateArea = S52Sounds.Partition(0, 0x199000, 0x60000))))
        // First sector written last.
        assertEquals(listOf(3, 5, 0), S52Sounds.sectorsToWrite(listOf(0, 3, 5)))
        assertEquals(listOf(0), S52Sounds.sectorsToWrite(emptyList()))
    }
}

class SerialRestoreTest {
    @Test fun mainSerialLimit12() {
        assertTrue(SerialRestore.isSerialRestorable("ABCDEFGHIJ"))
        assertTrue(SerialRestore.isSerialRestorable("ABCDEFGHIJKL")) // 12
        assertFalse(SerialRestore.isSerialRestorable("ABCDEFGHIJKLM")) // 13: never offer
        assertFalse(SerialRestore.isSerialRestorable("SHORT"))
        assertFalse(SerialRestore.isSerialRestorable(""))
        assertFalse(SerialRestore.isSerialRestorable(null as String?))
        assertFalse(SerialRestore.isSerialRestorable("ABCD EFGHIJ"))
        assertFalse(SerialRestore.isSerialRestorable("ABCDEFGHIJK\u0000"))
    }

    @Test fun leftRightLimitsByProject() {
        val thirteen = "ABCDEFGHIJKLM"
        val eighteen = "ABCDEFGHIJKLMNOPQR"
        assertFalse(SerialRestore.isSerialRestorable(thirteen, 0xFB17, "S705"))
        assertTrue(SerialRestore.isSerialRestorable(thirteen, 0xFB17, "S865"))
        assertTrue(SerialRestore.isSerialRestorable(eighteen, 0xFB18, "S865"))
        assertFalse(SerialRestore.isSerialRestorable(eighteen + "S", 0xFB18, "S865"))
        // Unknown project: conservative 12, no over-long offer.
        assertFalse(SerialRestore.isSerialRestorable(thirteen, 0xFB17, null))
        assertTrue(SerialRestore.isSerialRestorable("ABCDEFGHIJKL", 0xFB18, null))
        // Non-serial keys are never serial-restorable.
        assertFalse(SerialRestore.isSerialRestorable("ABCDEFGHIJ", 0xFB02, "S865"))
        // Byte form.
        assertTrue(SerialRestore.isSerialRestorable(
            "ABCDEFGHIJKL".toByteArray(Charsets.US_ASCII)))
        assertFalse(SerialRestore.isSerialRestorable(
            "ABCDEFGHIJKLM".toByteArray(Charsets.US_ASCII)))
        assertFalse(SerialRestore.isSerialRestorable(null as ByteArray?))
    }
}
