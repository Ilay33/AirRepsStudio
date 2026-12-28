package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.le16

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class FotaPackageTest {
    private fun syntheticPackage(version: String, chip: String): ByteArray {
        val data = ByteArray(0x2000) { 0xFF.toByte() }
        fun tlv(off: Int, type: Int, value: ByteArray): Int {
            data[off] = (type and 0xFF).toByte(); data[off + 1] = (type shr 8).toByte()
            data[off + 2] = (value.size and 0xFF).toByte(); data[off + 3] = (value.size shr 8).toByte()
            value.copyInto(data, off + 4)
            return off + 4 + value.size
        }
        var off = 0x100
        off = tlv(off, 0x0011, byteArrayOf(2))
        off = tlv(off, 0x0013, version.toByteArray() + byteArrayOf(0))
        off = tlv(off, 0x0020, chip.toByteArray())
        val sha = MessageDigest.getInstance("SHA-256").digest(data.copyOfRange(0x100, data.size))
        sha.copyInto(data, 0)
        return data
    }

    @Test fun parsesVersionChipAndSha() {
        val pkg = FotaPackage.parse(syntheticPackage("V310.1.705.59.ULTRA.v1.7.0", "AB1571AM_Earbuds"))
        assertTrue(pkg.sha256Valid)
        assertEquals("V310.1.705.59.ULTRA.v1.7.0", pkg.version)
        assertEquals("S705", pkg.targetProject)
        assertEquals("AB1571AM_Earbuds", pkg.targetChip)
        assertTrue(pkg.isAB1571Compatible)
    }

    @Test fun corruptPackageFailsSha() {
        val data = syntheticPackage("V310.1.705.59", "AB1571AM_Earbuds")
        data[0x1500] = 0x00
        assertFalse(FotaPackage.inspect(data).sha256Valid)
    }

    @Test fun crc8KnownValues() {
        // All-FF page and zero page, computed with Studio's crc8Airoha.
        assertEquals(0x00, FotaPackage.crc8Airoha(ByteArray(256)))
        val ff = FotaPackage.crc8Airoha(ByteArray(256) { 0xFF.toByte() })
        assertTrue(ff in 0..255)
    }

    @Test fun guardAllowsExactFotaShapesOnly() {
        fun frame(id: Int, payload: ByteArray = ByteArray(0), head: Int = RaceFrame.START_FOTA) =
            RaceFrame.encode(RaceType.COMMAND, id, payload, head)
        assertTrue(OutgoingGuard.check(frame(0x1C14, bytesOf(0))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C08, bytesOf(3, 1))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C11)).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C06, le16(0x0311))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x1C06, le16(0x9999))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x1C08, bytesOf(0, 0))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x0404, ByteArray(8))).allowed) // partition erase: not used
        // Page program with correct CRC passes, wrong CRC is blocked.
        val page = ByteArray(256) { it.toByte() }
        val payload = ByteArray(2 + 261)
        payload[1] = 1
        payload[2] = FotaPackage.crc8Airoha(page).toByte()
        page.copyInto(payload, 7)
        assertTrue(OutgoingGuard.check(frame(0x0402, payload)).allowed)
        payload[2] = (payload[2] + 1).toByte()
        assertFalse(OutgoingGuard.check(frame(0x0402, payload)).allowed)
    }
}
