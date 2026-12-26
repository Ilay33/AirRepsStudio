package io.github.ilay33.airrepsstudio.race

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Studio122SyncTest {
    @Test fun ultraV18TesterCatalog() {
        // Studio v2.0.0 superseded S705 Test 4 by Test 5 (see Studio200SyncTest);
        // Studio v2.1.1 then superseded S705 Test 5 by the v1.8.0 final
        // (see Studio211SyncTest), so only S865 Test 6 is checked listed here.
        for (f in listOf(
            "V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin")) {
            assertTrue(f, f in FirmwareCatalog.packages)
            assertTrue(f, FirmwareCatalog.isTester(f))
            assertFalse(f, FirmwareCatalog.isSuperseded(f))
        }
        assertTrue(FirmwareCatalog.testerAllowed(
            "V310.1.705.59_ultra_v1.8T4_TEST4_fota.bin", "V310.1.705.59.ULTRA.v1.7.0"))
        assertTrue(FirmwareCatalog.testerAllowed(
            "V310.1.705.59_ultra_v1.8T5_TEST5_fota.bin", "V310.1.705.59.ULTRA.v1.7.0"))
        assertTrue(FirmwareCatalog.testerAllowed(
            "V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin", "V310.1.865.10.ULTRA.v1.7.0"))
        assertFalse(FirmwareCatalog.testerAllowed(
            "V310.1.705.59_ultra_v1.8T4_TEST4_fota.bin", "V310.1.865.10.ULTRA.v1.7.0"))
        assertFalse(FirmwareCatalog.testerAllowed(
            "V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin", null))
        assertEquals(listOf("310.1.705.59"),
            FirmwareCatalog.testerHeaderShas["fe1ad86cd0f80b024c882ba10ab523166d7b990e516406d5b414642ad48eb9ca"])
        assertEquals(listOf("310.1.865.10"),
            FirmwareCatalog.testerHeaderShas["3d1091ccbf361ab0eef0c7c9beb3e3c0b81b57c22cc411a8e0d5fc809cee25f4"])
        assertTrue("ffee981ea4ca5f32196e9d5ba049a6d7c116f67c3f16e52d0eafb731728b25c8" in FirmwareCatalog.testerHeaderShas)
        assertEquals(listOf("310.1.705.59"),
            FirmwareCatalog.testerHeaderShas["a847fa5cf9914775d2c90b6e66d34116a3b35e46a180e08b42bfa08078431b77"])
        // Superseded in v1.22.1 stay header-SHA gated as local files.
        assertTrue("a05d9d6027802330bb74b77ac5c634fedff375f10ebeab7cd889eb88f9c5ea90" in FirmwareCatalog.testerHeaderShas)
        assertTrue("780a6ffc18caa71ad6ecb4ae6a436c24434750ec19edcc1da46292e762edd372" in FirmwareCatalog.testerHeaderShas)
    }

    @Test fun supersededNotListed() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        for (f in FirmwareCatalog.supersededFiles) assertFalse(f, f in visible)
        assertFalse("V310.1.705.59_ultra_v1.8T5_TEST5_fota.bin" in visible)
        assertFalse("V310.1.705.59_ultra_v1.8T4_TEST4_fota.bin" in visible)
        assertTrue("V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin" in visible)
        assertFalse("V310.1.705.59_ultra_v1.8T2_TEST2_fota.bin" in visible)
        assertFalse("V310.1.865.10_ultra_v1.8T5_TEST5_fota.bin" in visible)
        assertTrue("V310.1.705.59_ultra_v1.7.0_fota.bin" in visible)
        assertTrue("V310.1.865.10_ultra_v1.7.0_fota.bin" in visible)
    }

    @Test fun soundWipingProjects() {
        for (p in listOf("S25", "S30", "S32", "S52", "S230", "S400", "S410"))
            assertTrue(p, FirmwareCatalog.updateWipesSounds(p))
        for (p in listOf("S705", "S865", "H230", "H23", null, ""))
            assertFalse("$p", FirmwareCatalog.updateWipesSounds(p))
        assertTrue(FirmwareCatalog.soundWipingReason("S52").contains("erases the sounds"))
    }

    @Test fun s230VersusH230() {
        assertEquals("H230", FirmwareFileVerify.extractProjectCode("152.6.230.5"))
        assertEquals("S230", FirmwareFileVerify.extractProjectCode("130.6.230.5"))
        assertEquals("H20", FirmwareFileVerify.extractProjectCode("152.6.20.126"))
        assertEquals("S20", FirmwareFileVerify.extractProjectCode("130.6.20.1"))
        assertEquals("H23", FirmwareFileVerify.extractProjectCode("152.6.23.50"))
        assertEquals("H230", FirmwareFileVerify.extractProjectCode("H230_V152.6.230.5_ultra_name_fota.bin"))
        assertEquals("S705", FirmwareFileVerify.extractProjectCode("V310.1.705.59.ULTRA.v1.8T4"))
    }

    @Test fun h23RelaxedButGated() {
        val f = "H23_V152.6.23.50_ios27_tester_fota.bin"
        assertTrue(FirmwareCatalog.isTester(f))
        assertTrue(FirmwareCatalog.testerAllowed(f, "152.6.23.41"))
        assertTrue(FirmwareCatalog.testerAllowed(f, "152.6.23.50"))
        assertFalse(FirmwareCatalog.testerAllowed(f, "152.6.23.45"))
        assertTrue(f in FirmwareCatalog.maxUnrecoverableFiles)
        assertTrue("52235baa816f14d0df83137d6d2266169d079c6c71d1712eb0d70b99eeb005cd" in FirmwareCatalog.testerHeaderShas)
    }

    @Test fun appleModeRepairV18() {
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.8T4"))
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.8T2"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59"))
        assertTrue(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10.ULTRA.v1.8T6"))
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.8T5"))
    }

    @Test fun installedTesterV18() {
        val r = InstalledFirmwareVerify.classify("S705",
            "e50ca092c0fcb7be764f54a937b3bbaac15f8c759dbf7bd42c4f82ac5b033aa1",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", r.status)
        assertTrue(r.detail.contains("v1.7.0"))
        val r5 = InstalledFirmwareVerify.classify("S865",
            "3b297d965569c9bb6493f8a1c15c6b7c1ee713a68666dba9ee018ed8b55b99cf",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", r5.status)
        val r6 = InstalledFirmwareVerify.classify("S705",
            "c9801508ddc48f5cdd655a791b33f0e35ae946cf6db4baad76c23c18e27d4b22",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", r6.status)
    }

    @Test fun logOnlyStatusEventsAreSafe() {
        fun msg(hex: String): FlyccMessage {
            val bytes = RaceFrame.encode(RaceType.INDICATION, RaceID.VENDOR,
                hex.split(" ").map { it.toInt(16).toByte() }.toByteArray())
            return FlyccMessage.of(RaceFrame.decodeOrNull(bytes)!!)
        }
        assertEquals(FlyccMessage.StatusEvent(0x40), msg("0d 40 01 4c 00 10 70 0c 02 7a 01 01"))
        assertEquals(FlyccMessage.StatusEvent(0x41),
            msg("0d 41 01 ff d7 00 00 00 bc 02 c6 02 b1 01 fc 00 fd fe 00 00 00 00 00 00 00"))
        assertEquals(FlyccMessage.ConversationAwarenessChanged(true), msg("0d 21 01"))
    }
}
