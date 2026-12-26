package io.github.ilay33.airrepsstudio.race

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AirReps Studio v2.0.0 firmware sync: ULTRA v1.8.0 Test 6 (S705) and
 * Test 7 (S865), next to retained Test 5 / Test 6. v1.7.0 stays recommended. */
class Studio200SyncTest {
    private val s705t6 = "V310.1.705.59_ultra_v1.8T6_TEST6_fota.bin"
    private val s865t7 = "V310.1.865.10_ultra_v1.8T7_TEST7_fota.bin"

    @Test fun ultraV18TesterCatalog() {
        for (f in listOf(s705t6, s865t7)) {
            assertTrue(f, f in FirmwareCatalog.packages)
            assertTrue(f, FirmwareCatalog.isTester(f))
            assertFalse(f, FirmwareCatalog.isSuperseded(f))
            assertFalse(f, FirmwareCatalog.isWithheld(f))
        }
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerFromVersions[s705t6])
        assertEquals(listOf("310.1.865.10"), FirmwareCatalog.testerFromVersions[s865t7])
        assertTrue(FirmwareCatalog.testerAllowed(s705t6, "V310.1.705.59.ULTRA.v1.7.0"))
        assertTrue(FirmwareCatalog.testerAllowed(s865t7, "V310.1.865.10.ULTRA.v1.7.0"))
        assertFalse(FirmwareCatalog.testerAllowed(s705t6, "V310.1.865.10.ULTRA.v1.7.0"))
        assertFalse(FirmwareCatalog.testerAllowed(s865t7, "V310.1.705.59.ULTRA.v1.7.0"))
        assertFalse(FirmwareCatalog.testerAllowed(s705t6, null))
        assertFalse(FirmwareCatalog.testerAllowed(s865t7, null))
        // Header SHA-256 gates (models.ts S705_ULTRA_V180_TEST6_BUILD /
        // S865_ULTRA_V180_TEST7_BUILD), also for a renamed local file.
        assertEquals(listOf("310.1.705.59"),
            FirmwareCatalog.testerHeaderShas["aee67c0de073f11a3fa1e37ba98862373f300fd4f553b270847649bacdee2673"])
        assertEquals(listOf("310.1.865.10"),
            FirmwareCatalog.testerHeaderShas["9817e91d6b6fa5b7f6a0882c47755da42a64ade6cc90050473f5719ffd93aa33"])
    }

    @Test fun retainedAndSuperseded() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        // Retained next to the new builds upstream (no supersededBy).
        // Studio v2.1.1 later superseded S705 Test 5 by the v1.8.0 final
        // (see Studio211SyncTest), so it is no longer visible.
        assertTrue(s705t6 in visible)
        assertFalse("V310.1.705.59_ultra_v1.8T5_TEST5_fota.bin" in visible)
        assertTrue(s865t7 in visible)
        assertTrue("V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin" in visible)
        // Superseded upstream: hidden, still header-SHA gated as local files.
        for (f in listOf(
            "V310.1.705.59_ultra_v1.8T4_TEST4_fota.bin",
            "V310.1.705.59_ultra_v1.8T2_TEST2_fota.bin",
            "V310.1.865.10_ultra_v1.8T5_TEST5_fota.bin")) {
            assertTrue(f, FirmwareCatalog.isSuperseded(f))
            assertFalse(f, f in visible)
        }
        assertTrue("fe1ad86cd0f80b024c882ba10ab523166d7b990e516406d5b414642ad48eb9ca" in FirmwareCatalog.testerHeaderShas)
        assertTrue("780a6ffc18caa71ad6ecb4ae6a436c24434750ec19edcc1da46292e762edd372" in FirmwareCatalog.testerHeaderShas)
        // v1.7.0 stays the recommended, listed build for both models.
        assertTrue("V310.1.705.59_ultra_v1.7.0_fota.bin" in visible)
        assertTrue("V310.1.865.10_ultra_v1.7.0_fota.bin" in visible)
        assertEquals("V310.1.705.59.ULTRA.v1.7.0",
            InstalledFirmwareVerify.ENTRIES.first { it.project == "S705" }.version)
        assertEquals("V310.1.865.10.ULTRA.v1.7.0",
            InstalledFirmwareVerify.ENTRIES.first { it.project == "S865" }.version)
    }

    @Test fun notes() {
        assertTrue(FirmwareNotes.note(s705t6)!!.contains("Test 6"))
        assertTrue(FirmwareNotes.note(s705t6)!!.contains("1.8 seconds"))
        assertTrue(FirmwareNotes.note(s705t6)!!.contains("one real pair"))
        assertTrue(FirmwareNotes.note(s865t7)!!.contains("Test 7"))
        assertTrue(FirmwareNotes.note(s865t7)!!.contains("Never run on real earbuds"))
        assertTrue(FirmwareNotes.note("V310.1.705.59_ultra_v1.8T4_TEST4_fota.bin")!!
            .contains("superseded by Test 5"))
    }

    @Test fun installedTesterV18() {
        val rofs = "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"
        val r6 = InstalledFirmwareVerify.classify("S705",
            "5981760ea00edb495c9aa4203723686105ad204424ba746a41f166cfa0dd5633", rofs)
        assertEquals("tester-build", r6.status)
        assertTrue(r6.detail.contains("v1.8T6"))
        assertTrue(r6.detail.contains("v1.7.0"))
        val r7 = InstalledFirmwareVerify.classify("S865",
            "cd584350300d896b25dd9f1d00d95c5a506025bde89969ab8d55f4e0b665b626", rofs)
        assertEquals("tester-build", r7.status)
        assertTrue(r7.detail.contains("v1.8T7"))
        assertTrue(r7.detail.contains("v1.7.0"))
        // CM4 lengths match the v1.7.0 partitions Session hashes.
        assertEquals(0x00195000, InstalledFirmwareVerify.ENTRIES
            .first { it.project == "S705" && it.version.endsWith("v1.8T6") }.cm4Length)
        assertEquals(0x0019D000, InstalledFirmwareVerify.ENTRIES
            .first { it.project == "S865" && it.version.endsWith("v1.8T7") }.cm4Length)
    }

    @Test fun appleModeRepairV18() {
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.8T6"))
        assertTrue(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10.ULTRA.v1.8T7"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59"))
        assertFalse(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10"))
    }

    /** Optimized paths (hidden-set filter, ASCII isTester scan, SHA length
     * guard, grouped classify) keep the exact gating semantics. */
    @Test fun optimizedPathsKeepGatingSemantics() {
        // isTester scan: TEST<digit> and tester, any ASCII case; confirmed
        // S62 TEST1 stays non-tester; v1.7.0 recommended stays non-tester.
        assertTrue(FirmwareCatalog.isTester("x_test9_y.bin"))
        assertTrue(FirmwareCatalog.isTester("x_TeStEr_y.bin"))
        assertFalse(FirmwareCatalog.isTester("S62_V31.6.62.15_ultra_chimes_TEST1_L_fota.bin"))
        assertFalse(FirmwareCatalog.isTester("V310.1.705.59_ultra_v1.7.0_fota.bin"))
        assertFalse(FirmwareCatalog.isTester("V310.1.865.10_ultra_v1.7.0_fota.bin"))
        // Non-ASCII falls back to regex/contains: a non-ASCII digit is not
        // TEST<digit>, Unicode case folding still matches tester.
        assertFalse(FirmwareCatalog.isTester("TEST\u0669"))
        assertTrue(FirmwareCatalog.isTester("te\u017Fter"))
        // Withheld header SHA: case-insensitive match kept, short/null no.
        assertTrue(FirmwareCatalog.isWithheldHeaderSha(
            FirmwareCatalog.withheldHeaderShas.first().uppercase()))
        assertFalse(FirmwareCatalog.isWithheldHeaderSha("abc"))
        assertFalse(FirmwareCatalog.isWithheldHeaderSha(null))
        // classify grouping: new tester CM4 with wrong ROFS is unrecognized
        // naming the build; unknown/null project stays unsupported.
        val wrong = InstalledFirmwareVerify.classify("S705",
            "5981760ea00edb495c9aa4203723686105ad204424ba746a41f166cfa0dd5633",
            "0000000000000000000000000000000000000000000000000000000000000000")
        assertEquals("unrecognized", wrong.status)
        assertTrue(wrong.detail.contains("v1.8T6"))
        assertEquals("unsupported",
            InstalledFirmwareVerify.classify(null, null, null).status)
        assertEquals("unsupported",
            InstalledFirmwareVerify.classify("S999", null, null).status)
    }
}
