package io.github.ilay33.airrepsstudio.race

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Studio119SyncTest {
    @Test fun testerCatalogSync() {
        assertTrue(FirmwareCatalog.isTester("V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin"))
        assertTrue(FirmwareCatalog.testerAllowed("V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin", "V310.1.705.59.ULTRA.v1.7.0"))
        assertTrue(FirmwareCatalog.isTester("V310.1.865.10_ultra_v1.8.0_TEST1_fota.bin"))
        assertFalse(FirmwareCatalog.isTester("S62_V31.6.62.15_ultra_chimes_TEST1_L_fota.bin"))
        assertTrue(FirmwareCatalog.maxWarning("H20_V152.6.20.126_ultra_name_ios27_TEST1_fota.bin")!!.contains("can't be recovered"))
        assertTrue("V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin" in FirmwareCatalog.packages)
    }
    @Test fun appleModeGate() {
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.7T1"))
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.7.0"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.5.0"))
        assertTrue(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10.ULTRA.v1.5.0"))
        assertFalse(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10"))
    }
    @Test fun appleModeGuardExactShape() {
        fun frame(data: ByteArray) = RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_WRITE, le16(0xFB00) + data)
        assertTrue(OutgoingGuard.check(frame(byteArrayOf(1))).allowed)
        assertFalse(OutgoingGuard.check(frame(byteArrayOf(0))).allowed)
        assertFalse(OutgoingGuard.check(frame(byteArrayOf(1, 0))).allowed)
    }
    @Test fun conversationAwarenessEvent() {
        fun msg(v: Int): FlyccMessage {
            val bytes = RaceFrame.encode(RaceType.INDICATION, RaceID.VENDOR, bytesOf(0x0D, 0x21, v))
            return FlyccMessage.of(RaceFrame.decodeOrNull(bytes)!!)
        }
        assertEquals(FlyccMessage.ConversationAwarenessChanged(true), msg(1))
        assertEquals(FlyccMessage.ConversationAwarenessChanged(false), msg(2))
    }
    @Test fun installedTesterBuild() {
        val r = InstalledFirmwareVerify.classify("S705",
            "05f242de1fc81ac692bca42954215d9f19513ecbd53e08ff7f73fd00e9fa0309",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", r.status)
    }
}
