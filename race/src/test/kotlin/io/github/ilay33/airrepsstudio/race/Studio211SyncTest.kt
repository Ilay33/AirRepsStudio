package io.github.ilay33.airrepsstudio.race

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AirReps Studio v2.1.1 firmware sync: S705 ULTRA v1.8.0 final
 * (test-listed, not recommended), Test 8 / Test 10, withdrawn Test 9
 * (S705 + S865), S705 Test 5 superseded by the final, and the guide-only
 * S52 iOS 27 TEST1 dual pack. v1.7.0 stays recommended. */
class Studio211SyncTest {
    private val final = "V310.1.705.59_ultra_v1.8.0_fota.bin"
    private val t8 = "V310.1.705.59_ultra_v1.8T8_TEST8_fota.bin"
    private val t10 = "V310.1.705.59_ultra_v1.8T10_TEST10_fota.bin"
    private val t9s705 = "V310.1.705.59_ultra_v1.8T9_RC1_fota.bin"
    private val t9s865 = "V310.1.865.10_ultra_v1.8T9_RC1_fota.bin"
    private val s52l = "S52_V130.6.52.128_ios27_TEST1_L_fota.bin"
    private val s52r = "S52_V130.6.52.128_ios27_TEST1_R_fota.bin"
    private val s52sound = "S52_V130.6.52.128_sounds_fs.bin"

    @Test fun s705FinalAndTestsListedAsTester() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        for (f in listOf(final, t8, t10)) {
            assertTrue(f, f in FirmwareCatalog.packages)
            assertTrue(f, f in visible)
            assertTrue(f, FirmwareCatalog.isTester(f))
            assertFalse(f, FirmwareCatalog.isSuperseded(f))
            assertFalse(f, FirmwareCatalog.isWithheld(f))
            assertEquals(f, listOf("310.1.705.59"), FirmwareCatalog.testerFromVersions[f])
            assertTrue(f, FirmwareCatalog.testerAllowed(f, "V310.1.705.59.ULTRA.v1.7.0"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, "V310.1.865.10.ULTRA.v1.7.0"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, null))
        }
        // Header SHA-256 gates, also for a renamed local file.
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "7feae4f88efdd067e04b289b82a9dafe1d0606ccd742e652ee48310cf1fca7aa"])
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "488f2477f6175d64d696dbf45250aebd38273e355631f2f0ea3b90c5717801a7"])
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "a41cd777bedb5b02f9ec87e61f17059ef660dd558c63026fbf07f0ab6dce76fb"])
        assertEquals("04fc31377738504d032fe9cd23b4ea1c5cf8b62463665579ded4454118eb5881",
            FirmwareCatalog.packageFileShas[final])
        // Test-listed, not recommended: v1.7.0 is still first/recommended.
        assertTrue("V310.1.705.59_ultra_v1.7.0_fota.bin" in visible)
        assertEquals("V310.1.705.59.ULTRA.v1.7.0",
            InstalledFirmwareVerify.ENTRIES.first { it.project == "S705" }.version)
        assertEquals("latest",
            InstalledFirmwareVerify.ENTRIES.first { it.project == "S705" }.channel)
    }

    @Test fun withdrawnTest9AndSupersededTest5HiddenButGated() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        for (f in listOf(t9s705, t9s865,
            "V310.1.705.59_ultra_v1.8T5_TEST5_fota.bin")) {
            assertTrue(f, FirmwareCatalog.isSuperseded(f))
            assertFalse(f, f in visible)
            assertTrue(f, FirmwareCatalog.isTester(f))
        }
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerFromVersions[t9s705])
        assertEquals(listOf("310.1.865.10"), FirmwareCatalog.testerFromVersions[t9s865])
        assertTrue(FirmwareCatalog.testerAllowed(t9s705, "V310.1.705.59.ULTRA.v1.7.0"))
        assertTrue(FirmwareCatalog.testerAllowed(t9s865, "V310.1.865.10.ULTRA.v1.7.0"))
        assertFalse(FirmwareCatalog.testerAllowed(t9s705, "V310.1.865.10.ULTRA.v1.7.0"))
        assertFalse(FirmwareCatalog.testerAllowed(t9s865, null))
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "d6802052b1fbfefd492444166ed8fceba6b4c097977a7e3febcd76ab4d76f42d"])
        assertEquals(listOf("310.1.865.10"), FirmwareCatalog.testerHeaderShas[
            "c9c81640920de6ed2da1bb0709f1939fd4fd1a88710dc249dd27f5c5911f477c"])
        // S705 Test 6 / S865 Test 6 (visible again) / S865 Test 7 stay listed.
        for (f in listOf("V310.1.705.59_ultra_v1.8T6_TEST6_fota.bin",
            "V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin",
            "V310.1.865.10_ultra_v1.8T7_TEST7_fota.bin")) {
            assertTrue(f, f in visible)
            assertFalse(f, FirmwareCatalog.isSuperseded(f))
        }
    }

    @Test fun s52GuideOnlyDualPack() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        for (f in listOf(s52l, s52r)) {
            assertTrue(f, f in FirmwareCatalog.packages)
            assertTrue(f, f in visible)
            assertTrue(f, FirmwareCatalog.isTester(f))
            assertTrue(f, FirmwareCatalog.isS52GuidePackage(f))
            assertTrue(f, FirmwareCatalog.isGuideOnlyPackage(f))
            assertEquals(f, listOf("130.6.52.128", "130.6.52.29"),
                FirmwareCatalog.testerFromVersions[f])
            assertTrue(f, FirmwareCatalog.testerAllowed(f, "130.6.52.128"))
            assertTrue(f, FirmwareCatalog.testerAllowed(f, "V130.6.52.29"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, "130.6.52.127"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, null))
            // Guide-only: the generic install path stays blocked because
            // S52 is a sound-wiping project (UI pill + flash preflight).
            assertEquals(f, "S52", FirmwareFileVerify.extractProjectCode(f))
            assertTrue(f, FirmwareCatalog.updateWipesSounds(
                FirmwareFileVerify.extractProjectCode(f)))
        }
        assertEquals(listOf("130.6.52.128", "130.6.52.29"), FirmwareCatalog.testerHeaderShas[
            "ef100cf8419495fc199467a852fd1449aea9eaf075bc187faffd35603fc88590"])
        assertEquals(listOf("130.6.52.128", "130.6.52.29"), FirmwareCatalog.testerHeaderShas[
            "92e32e27f399bf7c3c28a9e87f0f595c0e7762d72b90764628953ea96eee836f"])
        assertEquals("AB1562F", FirmwareCatalog.S52_GUIDE_CHIP)
        assertEquals(listOf("130.6.52.128", "130.6.52.29"),
            FirmwareCatalog.s52GuideFromVersions)
        assertTrue(s52sound in FirmwareCatalog.packages)
        assertTrue(FirmwareCatalog.isS52GuidePackage(s52sound))
        assertEquals(s52sound, FirmwareCatalog.s52GuideSoundFile)
        assertEquals("6fd07497d98eddeb085d1003996727090f2505183bd3ce4c6ed3f9acb65b1026",
            FirmwareCatalog.packageFileShas[s52sound])
        assertTrue(FirmwareCatalog.updateWipesSounds("S52"))
    }

    @Test fun notes() {
        val n = FirmwareNotes.note(final)!!
        assertTrue(n.contains("not recommended"))
        assertTrue(n.contains("first second of iPhone recording"))
        assertTrue(n.contains("Apple TV volume"))
        assertTrue(n.contains("Mac recording"))
        assertTrue(n.contains("no improvement to two-device"))
        assertTrue(n.contains("nod"))
        assertTrue(n.contains("roll back once"))
        assertTrue(FirmwareNotes.note(t8)!!.contains("nod correction"))
        assertTrue(FirmwareNotes.note(t8)!!.contains("never run on real earbuds"))
        assertTrue(FirmwareNotes.note(t10)!!.contains("diagnostic only"))
        assertTrue(FirmwareNotes.note(t10)!!.contains("only if asked"))
        assertTrue(FirmwareNotes.note(t9s705)!!.contains("Withdrawn"))
        assertTrue(FirmwareNotes.note(t9s865)!!.contains("Withdrawn"))
        assertTrue(FirmwareNotes.note(
            "V310.1.705.59_ultra_v1.8T5_TEST5_fota.bin")!!
            .contains("superseded by the v1.8.0 final"))
        for (f in listOf(s52l, s52r)) {
            assertTrue(f, FirmwareNotes.note(f)!!.contains("guide-only"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("AB1562F"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("not normally installable"))
        }
        assertTrue(FirmwareNotes.note(s52sound)!!.contains("guide-only"))
    }

    @Test fun installedVerifyPendingEntries() {
        val pending = InstalledFirmwareVerify.PENDING_STUDIO_2_1_1
        fun entry(project: String, version: String) =
            pending.first { it.project == project && it.version == version }
        assertEquals("tester-build",
            entry("S705", "V310.1.705.59.ULTRA.v1.8.0").channel)
        assertEquals("7feae4f88efdd067e04b289b82a9dafe1d0606ccd742e652ee48310cf1fca7aa",
            entry("S705", "V310.1.705.59.ULTRA.v1.8.0").headerSha)
        assertEquals("04fc31377738504d032fe9cd23b4ea1c5cf8b62463665579ded4454118eb5881",
            entry("S705", "V310.1.705.59.ULTRA.v1.8.0").fileSha)
        assertEquals("488f2477f6175d64d696dbf45250aebd38273e355631f2f0ea3b90c5717801a7",
            entry("S705", "V310.1.705.59.ULTRA.v1.8T8").headerSha)
        assertEquals("a41cd777bedb5b02f9ec87e61f17059ef660dd558c63026fbf07f0ab6dce76fb",
            entry("S705", "V310.1.705.59.ULTRA.v1.8T10").headerSha)
        assertEquals("withdrawn",
            entry("S705", "V310.1.705.59.ULTRA.v1.8T9").channel)
        assertEquals("withdrawn",
            entry("S865", "V310.1.865.10.ULTRA.v1.8T9").channel)
        assertEquals("guide-only",
            entry("S52", "V130.6.52.128_ios27_TEST1_L").channel)
        assertEquals("guide-only",
            entry("S52", "V130.6.52.128_ios27_TEST1_R").channel)
        // No invented CM4/ROFS hashes: pending builds are not classify
        // entries, and S52 stays unsupported there.
        assertTrue(InstalledFirmwareVerify.ENTRIES.none {
            it.version.endsWith("v1.8.0") || it.version.endsWith("v1.8T8") ||
                it.version.endsWith("v1.8T9") || it.version.endsWith("v1.8T10") ||
                it.project == "S52"
        })
        assertEquals("unsupported", InstalledFirmwareVerify.classify(
            "S52", "ef100cf8419495fc199467a852fd1449aea9eaf075bc187faffd35603fc88590",
            "6fd07497d98eddeb085d1003996727090f2505183bd3ce4c6ed3f9acb65b1026").status)
    }
}
