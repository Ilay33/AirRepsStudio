package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.device.BackupMatch
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.device.DeviceProfile
import io.github.ilay33.airrepsstudio.race.device.EarbudSettingsBackup
import io.github.ilay33.airrepsstudio.race.device.ExtraSetting
import io.github.ilay33.airrepsstudio.race.device.IdentityCheck
import io.github.ilay33.airrepsstudio.race.device.NameRestore
import io.github.ilay33.airrepsstudio.race.device.UnknownDevice
import io.github.ilay33.airrepsstudio.race.protocol.Bes
import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.FlyccMessage
import io.github.ilay33.airrepsstudio.race.protocol.HR
import io.github.ilay33.airrepsstudio.race.protocol.HRControls
import io.github.ilay33.airrepsstudio.race.help.ReportSubmission
import io.github.ilay33.airrepsstudio.race.protocol.Huilian
import io.github.ilay33.airrepsstudio.race.protocol.HuilianEq
import io.github.ilay33.airrepsstudio.race.protocol.HuilianMaker
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.hex
import io.github.ilay33.airrepsstudio.race.protocol.le16
import io.github.ilay33.airrepsstudio.race.sound.PEQBand
import io.github.ilay33.airrepsstudio.race.sound.PEQSlots

import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** All AirReps Studio sync tests in one file, by upstream version:
 * v1.19, v1.22, v2.0.0, v2.1.1 (updated for v2.2.0 recommended
 * ULTRA v1.8.0 S705 / S52 three pairs), v2.1.4, v2.3.3. Method names keep
 * their version prefix so duplicates stay distinct. */
class StudioSyncTest {

    // ---- Studio v1.19 sync ----

    @Test fun v119_testerCatalogSync() {
        assertTrue(FirmwareCatalog.isTester("V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin"))
        assertTrue(FirmwareCatalog.testerAllowed("V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin", "V310.1.705.59.ULTRA.v1.7.0"))
        assertTrue(FirmwareCatalog.isTester("V310.1.865.10_ultra_v1.8.0_TEST1_fota.bin"))
        assertFalse(FirmwareCatalog.isTester("S62_V31.6.62.15_ultra_chimes_TEST1_L_fota.bin"))
        assertTrue(FirmwareCatalog.maxWarning("H20_V152.6.20.126_ultra_name_ios27_TEST1_fota.bin")!!.contains("can't be recovered"))
        // Superseded: not in the offered packages any more, gate kept.
        assertFalse("V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin" in FirmwareCatalog.packages)
    }
    @Test fun v119_appleModeGate() {
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.7T1"))
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.7.0"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.5.0"))
        assertTrue(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10.ULTRA.v1.5.0"))
        assertFalse(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10"))
    }
    @Test fun v119_appleModeGuardExactShape() {
        fun frame(data: ByteArray) = RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_WRITE, le16(0xFB00) + data)
        assertTrue(OutgoingGuard.check(frame(byteArrayOf(1))).allowed)
        assertFalse(OutgoingGuard.check(frame(byteArrayOf(0))).allowed)
        assertFalse(OutgoingGuard.check(frame(byteArrayOf(1, 0))).allowed)
    }
    @Test fun v119_conversationAwarenessEvent() {
        fun msg(v: Int): FlyccMessage {
            val bytes = RaceFrame.encode(RaceType.INDICATION, RaceID.VENDOR, bytesOf(0x0D, 0x21, v))
            return FlyccMessage.of(RaceFrame.decodeOrNull(bytes)!!)
        }
        assertEquals(FlyccMessage.ConversationAwarenessChanged(true), msg(1))
        assertEquals(FlyccMessage.ConversationAwarenessChanged(false), msg(2))
    }
    @Test fun v119_installedTesterBuild() {
        val r = InstalledFirmwareVerify.classify("S705",
            "05f242de1fc81ac692bca42954215d9f19513ecbd53e08ff7f73fd00e9fa0309",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", r.status)
    }

    // ---- Studio v1.22 sync ----

    @Test fun v122_ultraV18TesterCatalog() {
        // Studio v2.0.0 superseded S705 Test 4 by Test 5 (see StudioSyncTest);
        // Studio v2.1.1 then superseded S705 Test 5 by the v1.8.0 final
        // (see StudioSyncTest), so only S865 Test 6 is checked listed here.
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

    @Test fun v122_supersededNotListed() {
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

    @Test fun v122_soundWipingProjects() {
        for (p in listOf("S25", "S30", "S32", "S52", "S230", "S400", "S410"))
            assertTrue(p, FirmwareCatalog.updateWipesSounds(p))
        for (p in listOf("S705", "S865", "H230", "H23", null, ""))
            assertFalse("$p", FirmwareCatalog.updateWipesSounds(p))
        assertTrue(FirmwareCatalog.soundWipingReason("S52").contains("erases the sounds"))
    }

    @Test fun v122_s230VersusH230() {
        assertEquals("H230", FirmwareFileVerify.extractProjectCode("152.6.230.5"))
        assertEquals("S230", FirmwareFileVerify.extractProjectCode("130.6.230.5"))
        assertEquals("H20", FirmwareFileVerify.extractProjectCode("152.6.20.126"))
        assertEquals("S20", FirmwareFileVerify.extractProjectCode("130.6.20.1"))
        assertEquals("H23", FirmwareFileVerify.extractProjectCode("152.6.23.50"))
        assertEquals("H230", FirmwareFileVerify.extractProjectCode("H230_V152.6.230.5_ultra_name_fota.bin"))
        assertEquals("S705", FirmwareFileVerify.extractProjectCode("V310.1.705.59.ULTRA.v1.8T4"))
    }

    @Test fun v122_h23RelaxedButGated() {
        val f = "H23_V152.6.23.50_ios27_tester_fota.bin"
        // Studio v2.5.2 does not offer it: not in packages, filtered
        // out of a live catalog too, note gone; gates below stay.
        assertFalse(f in FirmwareCatalog.packages)
        assertTrue(FirmwareCatalog.isSuperseded(f))
        assertTrue(FirmwareCatalog.visiblePackages(listOf(f)).isEmpty())
        assertNull(FirmwareNotes.note(f))
        assertTrue(FirmwareCatalog.isTester(f))
        assertTrue(FirmwareCatalog.testerAllowed(f, "152.6.23.41"))
        assertTrue(FirmwareCatalog.testerAllowed(f, "152.6.23.50"))
        assertFalse(FirmwareCatalog.testerAllowed(f, "152.6.23.45"))
        assertTrue(f in FirmwareCatalog.maxUnrecoverableFiles)
        assertTrue("52235baa816f14d0df83137d6d2266169d079c6c71d1712eb0d70b99eeb005cd" in FirmwareCatalog.testerHeaderShas)
    }

    @Test fun v122_appleModeRepairV18() {
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.8T4"))
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.8T2"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59"))
        assertTrue(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10.ULTRA.v1.8T6"))
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.8T5"))
    }

    @Test fun v122_installedTesterV18() {
        val r = InstalledFirmwareVerify.classify("S705",
            "e50ca092c0fcb7be764f54a937b3bbaac15f8c759dbf7bd42c4f82ac5b033aa1",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", r.status)
        assertTrue(r.detail.contains("ULTRA.v1.8.0"))
        val r5 = InstalledFirmwareVerify.classify("S865",
            "3b297d965569c9bb6493f8a1c15c6b7c1ee713a68666dba9ee018ed8b55b99cf",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", r5.status)
        // Finished v1.8.0 is the same code as Test 5: the reported
        // version string decides, finished first when unreported.
        val cm4 = "c9801508ddc48f5cdd655a791b33f0e35ae946cf6db4baad76c23c18e27d4b22"
        val rofs = "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"
        val fin = InstalledFirmwareVerify.classify("S705", cm4, rofs,
            "V310.1.705.59.ULTRA.v1.8.0")
        assertEquals("latest", fin.status)
        assertTrue(fin.detail.contains("ULTRA.v1.8.0"))
        assertFalse(fin.detail.contains("tester"))
        val t5 = InstalledFirmwareVerify.classify("S705", cm4, rofs,
            "V310.1.705.59.ULTRA.v1.8T5")
        assertEquals("tester-build", t5.status)
        assertTrue(t5.detail.contains("v1.8T5"))
        assertEquals("latest",
            InstalledFirmwareVerify.classify("S705", cm4, rofs).status)
    }

    @Test fun v122_logOnlyStatusEventsAreSafe() {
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

    // ---- Studio v2.00 sync ----
    /** AirReps Studio v2.0.0 firmware sync: ULTRA v1.8.0 Test 6 (S705) and
     * Test 7 (S865), next to retained Test 5 / Test 6. v1.7.0 stays recommended. */

    private val s705t6 = "V310.1.705.59_ultra_v1.8T6_TEST6_fota.bin"
    private val s865t7 = "V310.1.865.10_ultra_v1.8T7_TEST7_fota.bin"

    @Test fun v200_ultraV18TesterCatalog() {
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

    @Test fun v200_retainedAndSuperseded() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        // Retained next to the new builds upstream (no supersededBy).
        // Studio v2.1.1 later superseded S705 Test 5 by the v1.8.0 final
        // (see StudioSyncTest), so it is no longer visible.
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
        // Studio v2.2.0: S705 recommended is v1.8.0, S865 stays
        // v1.7.0; both v1.7.0 builds stay listed.
        assertTrue("V310.1.705.59_ultra_v1.7.0_fota.bin" in visible)
        assertTrue("V310.1.865.10_ultra_v1.7.0_fota.bin" in visible)
        assertEquals("V310.1.705.59.ULTRA.v1.8.0",
            InstalledFirmwareVerify.RECOMMENDED["S705"])
        assertEquals("V310.1.865.10.ULTRA.v1.7.0",
            InstalledFirmwareVerify.RECOMMENDED["S865"])
    }

    @Test fun v200_notes() {
        assertTrue(FirmwareNotes.note(s705t6)!!.contains("Test 6"))
        assertTrue(FirmwareNotes.note(s705t6)!!.contains("1.8 seconds"))
        assertTrue(FirmwareNotes.note(s705t6)!!.contains("one real pair"))
        assertTrue(FirmwareNotes.note(s865t7)!!.contains("Test 7"))
        assertTrue(FirmwareNotes.note(s865t7)!!.contains("Never run on real earbuds"))
        // Superseded Test 4 note is unreachable and removed.
        assertNull(FirmwareNotes.note("V310.1.705.59_ultra_v1.8T4_TEST4_fota.bin"))
    }

    @Test fun v200_installedTesterV18() {
        val rofs = "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"
        val r6 = InstalledFirmwareVerify.classify("S705",
            "5981760ea00edb495c9aa4203723686105ad204424ba746a41f166cfa0dd5633", rofs)
        assertEquals("tester-build", r6.status)
        assertTrue(r6.detail.contains("v1.8T6"))
        assertTrue(r6.detail.contains("ULTRA.v1.8.0"))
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

    @Test fun v200_appleModeRepairV18() {
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.8T6"))
        assertTrue(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10.ULTRA.v1.8T7"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59"))
        assertFalse(IdentityCheck.repairFirmwareOk("S865", "V310.1.865.10"))
    }

    /** Optimized paths (hidden-set filter, ASCII isTester scan, SHA length
     * guard, grouped classify) keep the exact gating semantics. */
    @Test fun v200_optimizedPathsKeepGatingSemantics() {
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

    // ---- Studio v2.11 sync ----
    /** AirReps Studio v2.1.1 firmware sync, updated for v2.2.0: S705
     * ULTRA v1.8.0 is now recommended (no longer tester-gated), Test 8 /
     * Test 10 stay tester, withdrawn Test 9 (S705 + S865), S705 Test 5
     * superseded by the final, and the guide-only S52 iOS 27 TEST1 dual
     * pack (worked on three real pairs, incl. one from .11). S865 stays
     * on v1.7.0 recommended. */

    private val final = "V310.1.705.59_ultra_v1.8.0_fota.bin"
    private val t8 = "V310.1.705.59_ultra_v1.8T8_TEST8_fota.bin"
    private val t10 = "V310.1.705.59_ultra_v1.8T10_TEST10_fota.bin"
    private val t9s705 = "V310.1.705.59_ultra_v1.8T9_RC1_fota.bin"
    private val t9s865 = "V310.1.865.10_ultra_v1.8T9_RC1_fota.bin"
    private val s52l = "S52_V130.6.52.128_ios27_TEST1_L_fota.bin"
    private val s52r = "S52_V130.6.52.128_ios27_TEST1_R_fota.bin"
    private val s52sound = "S52_V130.6.52.128_sounds_fs.bin"

    @Test fun v211_s705FinalRecommendedAndTestsListedAsTester() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        // Studio v2.2.0: v1.8.0 recommended for S705, no tester gate
        // by name or header SHA; other tester builds keep theirs.
        assertTrue(final in FirmwareCatalog.packages)
        assertTrue(final in visible)
        assertFalse(FirmwareCatalog.isTester(final))
        assertFalse(FirmwareCatalog.isSuperseded(final))
        assertFalse(FirmwareCatalog.isWithheld(final))
        assertEquals(null, FirmwareCatalog.testerFromVersions[final])
        assertEquals(null, FirmwareCatalog.testerHeaderShas[
            "7feae4f88efdd067e04b289b82a9dafe1d0606ccd742e652ee48310cf1fca7aa"])
        for (f in listOf(t8, t10)) {
            assertFalse(f, f in FirmwareCatalog.packages)
            // Studio v2.3.1: Test 8 superseded by v1.9.0 Test 1; v2.4.5:
            // Test 10 superseded by Test 12. Neither listed, both gated.
            assertFalse(f, f in visible)
            assertTrue(f, FirmwareCatalog.isTester(f))
            assertTrue(f, FirmwareCatalog.isSuperseded(f))
            assertFalse(f, FirmwareCatalog.isWithheld(f))
            assertEquals(f, listOf("310.1.705.59"), FirmwareCatalog.testerFromVersions[f])
            assertTrue(f, FirmwareCatalog.testerAllowed(f, "V310.1.705.59.ULTRA.v1.7.0"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, "V310.1.865.10.ULTRA.v1.7.0"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, null))
        }
        // Header SHA-256 gates for the tester builds, also renamed.
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "488f2477f6175d64d696dbf45250aebd38273e355631f2f0ea3b90c5717801a7"])
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "a41cd777bedb5b02f9ec87e61f17059ef660dd558c63026fbf07f0ab6dce76fb"])
        assertEquals("04fc31377738504d032fe9cd23b4ea1c5cf8b62463665579ded4454118eb5881",
            FirmwareCatalog.packageFileShas[final])
        // Recommended: S705 v1.8.0, S865 stays v1.7.0. v1.7.0 S705
        // stays listed as the rollback, channel older in verify.
        assertTrue("V310.1.705.59_ultra_v1.7.0_fota.bin" in visible)
        assertEquals("V310.1.705.59.ULTRA.v1.8.0",
            InstalledFirmwareVerify.RECOMMENDED["S705"])
        assertEquals("V310.1.865.10.ULTRA.v1.7.0",
            InstalledFirmwareVerify.RECOMMENDED["S865"])
        assertEquals("older", InstalledFirmwareVerify.ENTRIES
            .first { it.project == "S705" && it.version.endsWith("v1.7.0") }.channel)
        assertEquals("latest", InstalledFirmwareVerify.ENTRIES
            .first { it.project == "S865" }.channel)
    }

    @Test fun v211_withdrawnTest9AndSupersededTest5HiddenButGated() {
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

    @Test fun v211_s52GuideOnlyDualPack() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        for (f in listOf(s52l, s52r)) {
            assertTrue(f, f in FirmwareCatalog.packages)
            assertTrue(f, f in visible)
            assertTrue(f, FirmwareCatalog.isTester(f))
            assertTrue(f, FirmwareCatalog.isS52GuidePackage(f))
            assertTrue(f, FirmwareCatalog.isGuideOnlyPackage(f))
            // Studio v2.1.5: .11 experimental-eligible like .128.
            assertEquals(f, listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11"),
                FirmwareCatalog.testerFromVersions[f])
            assertTrue(f, FirmwareCatalog.testerAllowed(f, "130.6.52.128"))
            assertTrue(f, FirmwareCatalog.testerAllowed(f, "V130.6.52.29"))
            assertTrue(f, FirmwareCatalog.testerAllowed(f, "130.6.52.11"))
            assertTrue(f, FirmwareCatalog.testerAllowed(f, "V130.6.52.11"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, "130.6.52.110"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, "130.6.52.127"))
            assertFalse(f, FirmwareCatalog.testerAllowed(f, null))
            // Guide-only: the generic install path stays blocked because
            // S52 is a sound-wiping project (UI pill + flash preflight).
            assertEquals(f, "S52", FirmwareFileVerify.extractProjectCode(f))
            assertTrue(f, FirmwareCatalog.updateWipesSounds(
                FirmwareFileVerify.extractProjectCode(f)))
        }
        assertEquals(listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11"), FirmwareCatalog.testerHeaderShas[
            "ef100cf8419495fc199467a852fd1449aea9eaf075bc187faffd35603fc88590"])
        assertEquals(listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11"), FirmwareCatalog.testerHeaderShas[
            "92e32e27f399bf7c3c28a9e87f0f595c0e7762d72b90764628953ea96eee836f"])
        assertEquals("AB1562F", FirmwareCatalog.S52_GUIDE_CHIP)
        assertEquals(listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11"),
            FirmwareCatalog.s52GuideFromVersions)
        // .11 eligibility must not ungate install: guide-only + sound-wiping stay.
        assertTrue(FirmwareCatalog.isGuideOnlyPackage(s52l))
        assertTrue(FirmwareCatalog.isGuideOnlyPackage(s52r))
        assertTrue(FirmwareCatalog.updateWipesSounds("S52"))
        assertTrue(s52sound in FirmwareCatalog.packages)
        assertTrue(FirmwareCatalog.isS52GuidePackage(s52sound))
        assertEquals(s52sound, FirmwareCatalog.s52GuideSoundFile)
        assertEquals("6fd07497d98eddeb085d1003996727090f2505183bd3ce4c6ed3f9acb65b1026",
            FirmwareCatalog.packageFileShas[s52sound])
        assertTrue(FirmwareCatalog.updateWipesSounds("S52"))
    }

    @Test fun v211_notes() {
        val n = FirmwareNotes.note(final)!!
        assertTrue(n.contains("Recommended ULTRA v1.8.0"))
        assertFalse(n.contains("not recommended"))
        assertTrue(n.contains("first second"))
        assertTrue(n.contains("dictation"))
        assertTrue(n.contains("Apple TV volume"))
        assertTrue(n.contains("Conversation Awareness"))
        assertTrue(n.contains("Forget This Device"))
        assertTrue(n.contains("resets the earbuds name and settings"))
        assertTrue(n.contains("No improvement to two-device"))
        assertTrue(n.contains("12 seconds"))
        assertTrue(n.contains("short pieces"))
        assertTrue(n.contains("iPhone microphone"))
        assertTrue(n.contains("second device can still stop playback"))
        assertTrue(n.contains("nod"))
        assertTrue(FirmwareNotes.note("V310.1.705.59_ultra_v1.7.0_fota.bin")!!
            .contains("Previous"))
        assertTrue(FirmwareNotes.note("V310.1.865.10_ultra_v1.7.0_fota.bin")!!
            .contains("Recommended ULTRA v1.7.0 Pro 3"))
        // Superseded/withdrawn notes are unreachable and removed.
        for (f in listOf(t8, t10, t9s705, t9s865,
            "V310.1.705.59_ultra_v1.8T5_TEST5_fota.bin"))
            assertNull(f, FirmwareNotes.note(f))
        for (f in listOf(s52l, s52r)) {
            assertTrue(f, FirmwareNotes.note(f)!!.lowercase().contains("guide-only"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("AB1562F"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("not normally installable"))
            // Studio 2.7.1: three real pairs, nobody from .27/.29 yet.
            assertTrue(f, FirmwareNotes.note(f)!!.contains("130.6.52.11"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("three real pairs"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("one from .11"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("nobody has started from .27 or .29 yet"))
            assertFalse(f, FirmwareNotes.note(f)!!.contains("you would be first"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("may not start"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("cannot be repaired"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("newer .128 chime set"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("save a copy first"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("older chimes cannot be restored"))
            assertTrue(f, FirmwareNotes.note(f)!!.contains("no way back to .11"))
        }
        assertTrue(FirmwareNotes.note(s52sound)!!.contains("guide-only"))
    }

    @Test fun v211_installedVerifyPendingEntries() {
        val pending = InstalledFirmwareVerify.PENDING_STUDIO_2_1_1
        fun entry(project: String, version: String) =
            pending.first { it.project == project && it.version == version }
        // Finished v1.8.0 left pending: its partition hashes are the
        // Test 5 ones, verified on real earbuds.
        assertTrue(pending.none { it.version.endsWith("ULTRA.v1.8.0") })
        assertEquals("latest", InstalledFirmwareVerify.ENTRIES
            .first { it.version.endsWith("ULTRA.v1.8.0") }.channel)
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
            it.version.endsWith("v1.8T8") ||
                it.version.endsWith("v1.8T9") || it.version.endsWith("v1.8T10") ||
                it.project == "S52"
        })
        assertEquals("unsupported", InstalledFirmwareVerify.classify(
            "S52", "ef100cf8419495fc199467a852fd1449aea9eaf075bc187faffd35603fc88590",
            "6fd07497d98eddeb085d1003996727090f2505183bd3ce4c6ed3f9acb65b1026").status)
    }

    // ---- Studio v2.14 sync ----
    /**
     * AirReps Studio v2.1.4 sync, adapted to Android paths: Huilian second ask
     * (session probe/handshake), report row kind never the name, HR auto
     * other-channel fallback, Huilian "H2S Ultra." naming, and backup matching
     * where a name alone is not proof.
     */


    @Test fun v214_huilianH2sUltraDotNamingIsDisplayOnly() {
        val dotted = Huilian.parseSettings(mapOf(
            0x03 to "277".toByteArray(),
            0x04 to "H2S Ultra.".toByteArray(),
            0x08 to byteArrayOf(3),
        ))
        assertEquals(3, dotted.productType)
        assertEquals("AirPods Pro 2 V5.4 / V5.3", dotted.displayModelName)
        // Identity/gates unchanged: knownFamily reads the 277 model first,
        // so the display name makes no catalog claim.
        assertEquals("huilian-277", dotted.identity)

        // Product type as text answers the same.
        val dottedText = Huilian.parseSettings(mapOf(
            0x03 to "277".toByteArray(),
            0x04 to "H2S Ultra.".toByteArray(),
            0x08 to "03".toByteArray(),
        ))
        assertEquals("AirPods Pro 2 V5.4 / V5.3", dottedText.displayModelName)

        // The catalog spelling names the same model.
        assertEquals("AirPods Pro 2 V5.4 / V5.3",
            Huilian.Settings(model = "377", product = "H2S Ultra").displayModelName)

        // Dot variant without the 277 / type-03 pair is not guessed.
        assertNull(Huilian.Settings(model = "377", product = "H2S Ultra.", productType = 3).displayModelName)
        assertNull(Huilian.Settings(model = "277", product = "H2S Ultra.", productType = 1).displayModelName)
        assertNull(Huilian.Settings(model = "277", product = "H2S Ultra.").displayModelName)
        assertNull(Huilian.Settings(model = "377H3", product = "H3Pro").displayModelName)
    }

    @Test fun v214_reportRowKindNeverName() {
        assertEquals("airpods-like", UnknownDevice.pickedRowKind("AirPods Pro"))
        assertEquals("airpods-like", UnknownDevice.pickedRowKind("  airpods"))
        assertEquals("other-name", UnknownDevice.pickedRowKind("Owner's buds"))
        assertEquals("no-name", UnknownDevice.pickedRowKind(null))
        assertEquals("no-name", UnknownDevice.pickedRowKind("  "))

        val json = UnknownDevice.fromAndroid(
            name = "Owner's AirPods Pro", connected = true, deviceClass = 0x240404, type = 3,
            uuids = listOf("1101"),
        ).json()
        assertFalse("name" in json)
        assertEquals("other-name", json["rowKind"]?.jsonPrimitive?.content)
        assertFalse(json.toString().contains("Owner"))
    }

    @Test fun v214_hrAutoTryOtherChannelOnlyWhenTigerBuilderListedButSilent() {
        val both = listOf(HR.SPP_UUID, HR.TIGERBUILDER_UUID)
        assertTrue(HR.shouldAutoTryOtherChannel(null, both, raceSilent = true))
        assertTrue(HR.shouldAutoTryOtherChannel("AB1562AE_Earbuds", both, raceSilent = true))
        // Short-form UUIDs from the SDP cache count too.
        assertTrue(HR.shouldAutoTryOtherChannel(null,
            listOf("1101", "00000000-0000-0000-0099-AABBCCDDEEFF"), raceSilent = true))
        // Answered on the TigerBuilder channel: no auto probe.
        assertFalse(HR.shouldAutoTryOtherChannel(null, both, raceSilent = false))
        // A channel not listed, or an unknown cache: never auto-probe.
        assertFalse(HR.shouldAutoTryOtherChannel(null, listOf(HR.SPP_UUID), raceSilent = true))
        assertFalse(HR.shouldAutoTryOtherChannel(null, listOf(HR.TIGERBUILDER_UUID), raceSilent = true))
        assertFalse(HR.shouldAutoTryOtherChannel(null, null, raceSilent = true))
        // A chip already read that is not an HR family stays out.
        assertFalse(HR.shouldAutoTryOtherChannel("AB1571AM_Earbuds", both, raceSilent = true))
    }

    @Test fun v214_backupNameOnlyIsNotProof() {
        fun backup(model: String? = null, project: String? = null, chip: String? = null) =
            EarbudSettingsBackup(createdAt = "2026-12-27T00:00:00Z",
                model = model, project = project, chip = chip,
                options = mapOf(BudsOption.HEY_SIRI to 1))

        // Only the model/name matches: not proof.
        assertEquals(BackupMatch.NAME_ONLY,
            backup(model = "tb-pro2-v5.3").matchAgainst("tb-pro2-v5.3", null, null))
        assertEquals(BackupMatch.NAME_ONLY,
            backup(model = "tb-pro2-v5.3").matchAgainst("tb-pro2-v5.3", "S705", null))
        // Project corroborates; a different project is a mismatch.
        assertEquals(BackupMatch.CORROBORATED,
            backup(model = "tb-pro2-v5.3", project = "S705")
                .matchAgainst("tb-pro2-v5.3", "S705", "AB1571AM_Earbuds"))
        assertEquals(BackupMatch.MISMATCH,
            backup(model = "tb-pro2-v5.3", project = "S705")
                .matchAgainst("tb-pro2-v5.3", "S865", "AB1571AM_Earbuds"))
        // Chip + model corroborates; a different chip is a mismatch.
        assertEquals(BackupMatch.CORROBORATED,
            backup(model = "tb-pro2-v5.3", chip = "AB1571AM_Earbuds")
                .matchAgainst("tb-pro2-v5.3", null, "AB1571AM_Earbuds"))
        assertEquals(BackupMatch.MISMATCH,
            backup(model = "tb-pro2-v5.3", chip = "AB1571AM_Earbuds")
                .matchAgainst("tb-pro2-v5.3", null, "AB1562AE_Earbuds"))
        // Nothing comparable, or a different name with nothing else: unknown.
        assertEquals(BackupMatch.UNKNOWN, backup().matchAgainst(null, null, null))
        assertEquals(BackupMatch.UNKNOWN,
            backup(model = "tb-pro2-v5.3").matchAgainst("tb-pro3-v7", null, null))
    }

    // ---- Studio v2.3.0 sync ----
    /** ULTRA v1.9.0 Test 1 tester (S705): nod correction saved in both
     * earbuds, off until set, rollback v1.8.0; Test 8 first-pair notes. */

    private val t1v19 = "V310.1.705.59_ultra_v1.9T1_TEST1_fota.bin"

    @Test fun v230_v19Test1TesterCatalog() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        assertFalse(t1v19 in FirmwareCatalog.packages)
        // Studio v2.4.1+: finished v1.9.0 supersedes Test 1 (see v245).
        assertFalse(t1v19 in visible)
        assertTrue(FirmwareCatalog.isTester(t1v19))
        assertTrue(FirmwareCatalog.isSuperseded(t1v19))
        assertFalse(FirmwareCatalog.isWithheld(t1v19))
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerFromVersions[t1v19])
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "99d20bd4a277c9b6bdfc401fee69d8c0fec886afd7dc79af91b0847ed8fa85ef"])
        assertNull(FirmwareCatalog.packageFileShas[t1v19])
        assertTrue(FirmwareCatalog.testerAllowed(t1v19, "V310.1.705.59.ULTRA.v1.8.0"))
        assertFalse(FirmwareCatalog.testerAllowed(t1v19, "V310.1.865.10.ULTRA.v1.7.0"))
        // v1.8.0 stays recommended; Studio v2.3.1: Test 8 is superseded
        // by v1.9.0 Test 1, no longer listed, still tester-gated.
        assertEquals("V310.1.705.59.ULTRA.v1.8.0",
            InstalledFirmwareVerify.RECOMMENDED["S705"])
        assertFalse(t8 in visible)
        assertTrue(FirmwareCatalog.isSuperseded(t8))
        assertTrue(FirmwareCatalog.isTester(t8))
        // Superseded Test 1 / Test 8 notes removed; finished v1.9.0
        // note (v245) carries the nod-save guidance now.
        assertNull(FirmwareNotes.note(t1v19))
        assertNull(FirmwareNotes.note(t8))
    }

    @Test fun v230_nodSaveGatesAndReport() {
        assertTrue(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.9T1"))
        assertTrue(TestBuilds.savesNods("V310.1.705.59.ULTRA.v1.9T1"))
        assertFalse(TestBuilds.savesNods("V310.1.705.59.ULTRA.v1.8T8"))
        assertFalse(TestBuilds.savesNods("V310.1.705.59.ULTRA.v1.8.0"))
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.9T1x"))
        assertEquals(setOf(0xC1, 0xC2), NodCorrection.SAVE_VALUES)
        assertFalse(0xC1 in NodCorrection.VALUES)
        // Saved bytes: own any+same, other unknown (FF), then failed.
        val r = NodCorrection.parseReport(
            bytesOf(0x0D, 0x43, 0x01, 0, 1, 0, 0xDD, 8, 3, 0, 0x03, 0xFF))!!
        assertEquals(-35, r.left)
        assertEquals(NodCorrection.Saved(any = true, same = true, failed = false), r.savedOwn)
        assertNull(r.savedOther)
        val r2 = NodCorrection.parseReport(
            bytesOf(0x0D, 0x43, 0x01, 0, 1, 0, 0xDD, 8, 3, 0, 0x83, 0x01))!!
        assertEquals(true, r2.savedOwn!!.failed)
        assertEquals(NodCorrection.Saved(any = true, same = false, failed = false), r2.savedOther)
        // v1.8T8 report has no saved bytes.
        val old = NodCorrection.parseReport(
            bytesOf(0x0D, 0x43, 0x01, 0, 1, 0, 0, 8, 3, 0))!!
        assertNull(old.savedOwn)
        assertNull(old.savedOther)
        // Identity repair gate covers v1.9T1, still never stock.
        assertTrue(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59.ULTRA.v1.9T1"))
        assertFalse(IdentityCheck.repairFirmwareOk("S705", "V310.1.705.59"))
        // Installed verify classifies v1.9T1 as tester-build.
        val c = InstalledFirmwareVerify.classify("S705",
            "5c08ce347a9c441f68b3dd33b4c88236712227f85cfd6ff09d1bee4b6e889e0a",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", c.status)
        // Same CM4 as finished v1.9.0, which classify now names first.
        assertTrue(c.detail.contains("v1.9.0"))
    }

    // ---- Studio v2.3.1 sync ----
    /** Huilian on iPhone: look for "StarFun BLE" in Bluefy (Help note,
     * string resources). ULTRA v1.9.0 Test 1 works on its first real
     * pair and takes the place of Test 8. A shorter serial/maker record
     * shifts everything after it: the identity check finds it and the
     * Lab write fills it up with spaces to the exact length. */

    @Test fun v231_test8SupersededByV19Test1() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        // Since Studio v2.4.1 Test 1 itself is superseded by v1.9.0.
        assertFalse(t1v19 in visible)
        assertFalse(t8 in visible)
        assertTrue(FirmwareCatalog.isSuperseded(t8))
        // Still tester-gated as a local/renamed file, by name and SHA.
        assertTrue(FirmwareCatalog.isTester(t8))
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerFromVersions[t8])
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "488f2477f6175d64d696dbf45250aebd38273e355631f2f0ea3b90c5717801a7"])
        assertNull(FirmwareNotes.note(t1v19))
        assertNull(FirmwareNotes.note(t8))
    }

    @Test fun v231_serialMakerLengthPad() {
        assertEquals(12, IdentityCheck.expectedLength(0xFB01, "S705"))
        assertEquals(12, IdentityCheck.expectedLength(0xFB17, "S705"))
        assertEquals(18, IdentityCheck.expectedLength(0xFB18, "S865"))
        assertEquals(10, IdentityCheck.expectedLength(0xFB07, null))
        assertNull(IdentityCheck.expectedLength(0xFB17, null))
        assertNull(IdentityCheck.expectedLength(0xFB02, "S705"))
        fun text(b: ByteArray) = String(b, Charsets.US_ASCII)
        assertEquals("ABCDEFGHIJ  ",
            text(IdentityCheck.padToExpected(0xFB01, "ABCDEFGHIJ".toByteArray(), "S705")))
        assertEquals("Apple     ",
            text(IdentityCheck.padToExpected(0xFB07, "Apple".toByteArray(), null)))
        assertEquals("ABCDEFGHIJKL",
            text(IdentityCheck.padToExpected(0xFB01, "ABCDEFGHIJKL".toByteArray(), "S705")))
        // Over-long stays over-long; unknown project never pads L/R.
        assertEquals(13, IdentityCheck.padToExpected(
            0xFB01, "ABCDEFGHIJKLM".toByteArray(), "S705").size)
        assertEquals(10, IdentityCheck.padToExpected(
            0xFB17, "ABCDEFGHIJ".toByteArray(), null).size)
        // Guard shapes: padded serial/maker allowed, inner space in a
        // serial or a leading space still refused.
        assertNull(PEQSlots.checkIdentityWrite(0xFB01, "ABCDEFGHIJ  ".toByteArray()))
        assertNull(PEQSlots.checkIdentityWrite(0xFB07, "Apple Inc.".toByteArray()))
        assertNull(PEQSlots.checkIdentityWrite(0xFB07, "Apple     ".toByteArray()))
        assertTrue(PEQSlots.checkIdentityWrite(0xFB01, "ABC DEFGHIJ".toByteArray()) != null)
        assertTrue(PEQSlots.checkIdentityWrite(0xFB07, " Apple".toByteArray()) != null)
        assertTrue(PEQSlots.checkIdentityWrite(0xFB01, "ABCDEFGHIJKLM".toByteArray()) != null)
    }

    @Test fun v231_identityCheckFindsTooShort() {
        val short = IdentityCheck.Result(
            records = listOf(
                IdentityCheck.Record(0xFB01, "Serial", true, 10, tooShort = true),
                IdentityCheck.Record(0xFB07, "Maker", true, 10),
            ),
            mode = 1, model = "A3049", project = "S705",
            partnerMode = 1, partnerChecked = true)
        assertTrue(short.verdict.contains("shorter than it has to be"))
        assertFalse(short.appleModeOnlyFault)
    }

    // ---- Studio v2.3.3 sync ----
    /** HR earbuds that answer correctly but send the CB= version line late
     * were turned away as unknown because only that line was waited for.
     * The first correct line is accepted; CB= is still read when it comes.
     * Owner has not tried it on those earbuds yet. */

    @Test fun v233_hrLateVersionLineAcceptedOnFirstLine() {
        // Arrival order: battery first, version line last.
        var raw = "OK\r\nCC=80,75,40\r\n"
        assertTrue(HR.handshakeAccepted(raw))
        assertTrue(HR.isHR(HR.parse(raw)))
        // No version yet: recognised, but the write identity stays unknown.
        assertNull(HR.version(HR.parse(raw)))
        assertNull(HRControls.knownFamily("AB1562AE_Earbuds", HR.parse(raw)))
        raw += "CE=1\r\n"
        assertTrue(HR.handshakeAccepted(raw))
        assertNull(HR.version(HR.parse(raw)))
        // The late version line is still picked up when it arrives.
        raw += "CB=03E,1\r\n"
        assertTrue(HR.handshakeAccepted(raw))
        assertEquals("03E", HR.version(HR.parse(raw)))
        assertEquals("hr-AB1562AE-03E,1",
            HRControls.knownFamily("AB1562AE_Earbuds", HR.parse(raw)))
        // Version first, as before, still works.
        assertTrue(HR.handshakeAccepted("CB=03E,1\r\nCC=80,75,40\r\n"))
        // No correct HR line, no acceptance: errors, unknown keys and a
        // dropped serial line never count.
        assertFalse(HR.handshakeAccepted(""))
        assertFalse(HR.handshakeAccepted("ERROR\r\n"))
        assertFalse(HR.handshakeAccepted("XX=1\r\n"))
        assertFalse(HR.handshakeAccepted("SN=ABC123\r\nOK\r\n"))
    }

    // ---- Studio v2.4.1-v2.4.5 sync ----
    /** Finished ULTRA v1.9.0 tester-gated (same code as Test 1, which
     * it supersedes; pulled Test 2 never listed), two-devices Test 12
     * superseding Test 11/Test 10, nod starting values -35/+15 with
     * upright off. v1.8.0 stays recommended for S705 throughout. */

    private val v19 = "V310.1.705.59_ultra_v1.9.0_fota.bin"
    private val t2v19 = "V310.1.705.59_ultra_v1.9T2_TEST2_fota.bin"
    private val t12 = "V310.1.705.59_ultra_v1.8T12_TEST12_fota.bin"
    private val t11 = "V310.1.705.59_ultra_v1.8T11_TEST11_fota.bin"

    @Test fun v245_finishedV19AndTest12ListedTester() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        for (f in listOf(v19, t12)) {
            assertTrue(f, f in FirmwareCatalog.packages)
            assertTrue(f, f in visible)
            assertTrue(f, FirmwareCatalog.isTester(f))
            assertFalse(f, FirmwareCatalog.isSuperseded(f))
            assertFalse(f, FirmwareCatalog.isWithheld(f))
            assertEquals(f, listOf("310.1.705.59"),
                FirmwareCatalog.testerFromVersions[f])
            assertTrue(f, FirmwareCatalog.testerAllowed(
                f, "V310.1.705.59.ULTRA.v1.8.0"))
            assertFalse(f, FirmwareCatalog.testerAllowed(
                f, "V310.1.865.10.ULTRA.v1.7.0"))
        }
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "be4794aba0573ad33123b38a7eb958229ef80850deb47cf5a82f6548512da559"])
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "dee00be7ce6b00052c7b1b14e5ba15d400b908d651a4989db939eb833c6304cb"])
        assertEquals("111d33475c1f503c7d0f7edac78993260f111855347c86abb21b3d6a2c34102c",
            FirmwareCatalog.packageFileShas[v19])
        assertEquals("7ef287718288837f97b3d062a6bba825df49e9954c298358084a53f3f6f3018b",
            FirmwareCatalog.packageFileShas[t12])
        assertEquals("V310.1.705.59.ULTRA.v1.8.0",
            InstalledFirmwareVerify.RECOMMENDED["S705"])
        val n19 = FirmwareNotes.note(v19)!!
        assertTrue(n19.contains("same code as v1.9.0 Test 1"))
        assertTrue(n19.contains("misses your nods even sitting still"))
        assertTrue(n19.contains("second pair"))
        assertTrue(n19.contains("v1.8.0 stays recommended"))
        assertTrue(n19.contains("12 seconds"))
        assertNull(FirmwareNotes.note(t1v19))
        assertNull(FirmwareNotes.note(t2v19))
        val n12 = FirmwareNotes.note(t12)!!
        assertTrue(n12.contains("one real pair with an iPhone and a Windows PC"))
        assertTrue(n12.contains("Nobody has tried it with a Mac yet"))
        assertTrue(n12.contains("Do not use it with an Apple TV"))
        assertTrue(n12.contains("off until you choose a round"))
        assertTrue(n12.contains("takes the place of Test 11"))
        assertTrue(n12.contains("v1.8.0 stays recommended"))
        // Installed verify: finished v1.9.0 and Test 12 classify.
        val c19 = InstalledFirmwareVerify.classify("S705",
            "5c08ce347a9c441f68b3dd33b4c88236712227f85cfd6ff09d1bee4b6e889e0a",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", c19.status)
        assertTrue(c19.detail.contains("v1.9.0"))
        val c12 = InstalledFirmwareVerify.classify("S705",
            "7de9e89ae06326012dcf8e955aa88c685e8933011401393cb8a4a320972bfa24",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a")
        assertEquals("tester-build", c12.status)
        assertTrue(c12.detail.contains("v1.8T12"))
    }

    @Test fun v245_supersededAndPulledStayGatedNotListed() {
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        // None of them is in packages any more. A live catalog
        // naming any of them is filtered the same way.
        val live = FirmwareCatalog.visiblePackages(
            listOf(t1v19, t10, t11, t2v19, v19, t12))
        assertEquals(listOf(v19, t12), live)
        for (f in listOf(t1v19, t10, t11, t2v19)) {
            assertTrue(f, FirmwareCatalog.isSuperseded(f))
            assertFalse(f, f in visible)
            assertTrue(f, FirmwareCatalog.isTester(f))
            assertEquals(f, listOf("310.1.705.59"),
                FirmwareCatalog.testerFromVersions[f])
        }
        for (f in listOf(t1v19, t10, t11, t2v19))
            assertFalse(f, f in FirmwareCatalog.packages)
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "0c866fdc7e314d60280e48bd059c165b6b854e66015dcd19805f24d33eb66d11"])
        assertEquals(listOf("310.1.705.59"), FirmwareCatalog.testerHeaderShas[
            "e1800e0cf00d6f91c6944d74f443713097f79142df9d5c1f7907780106d33c90"])
        assertNull(FirmwareCatalog.packageFileShas[t11])
        assertNull(FirmwareCatalog.packageFileShas[t2v19])
        assertNull(FirmwareNotes.note(t11))
        assertNull(FirmwareNotes.note(t2v19))
        assertNull(FirmwareNotes.note(t10))
        // Parallel tester lists stay aligned.
        assertEquals(FirmwareCatalog.testerFromVersions.size,
            FirmwareCatalog.testerHeaderShas.size)
        assertEquals(FirmwareCatalog.testerFromVersions.values.toList(),
            FirmwareCatalog.testerHeaderShas.values.toList())
    }

    @Test fun v245_nodFamilyGatesAndDefaults() {
        assertTrue(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.9.0"))
        assertTrue(TestBuilds.savesNods("V310.1.705.59.ULTRA.v1.9.0"))
        assertTrue(TestBuilds.savesNods("V310.1.705.59.ULTRA.v1.9T1"))
        assertFalse(TestBuilds.savesNods("V310.1.705.59.ULTRA.v1.8T8"))
        // Pulled Test 2 and near misses get nothing.
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.9T2"))
        assertFalse(TestBuilds.savesNods("V310.1.705.59.ULTRA.v1.9T2"))
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.9.0x"))
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.9.1"))
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.8.0"))
        assertEquals(
            NodCorrection.Setting(upright = false, left = -35, right = 15),
            NodCorrection.DEFAULT)
        assertTrue(NodCorrection.isValidAngle(NodCorrection.DEFAULT.left))
        assertTrue(NodCorrection.isValidAngle(NodCorrection.DEFAULT.right))
        // Guard: save/clear on finished v1.9.0 and Test 1, refused on
        // Test 8, pulled Test 2, stock and two-devices Test 12.
        fun setting33(value: Int): ByteArray = RaceFrame.encode(
            RaceType.COMMAND, RaceID.VENDOR, bytesOf(0x0F, 33, 0, 0, value))
        for (fw in listOf(TestBuilds.NOD_SAVE_FIRMWARE,
            TestBuilds.NOD_TEST1_FIRMWARE)) {
            assertTrue(fw, OutgoingGuard.check(setting33(0xC1), fw).allowed)
            assertTrue(fw, OutgoingGuard.check(setting33(0xC2), fw).allowed)
            assertTrue(fw, OutgoingGuard.check(setting33(0xC0), fw).allowed)
        }
        for (fw in listOf(TestBuilds.NOD_FIRMWARE,
            "V310.1.705.59.ULTRA.v1.9T2", "V310.1.705.59.ULTRA.v1.8.0",
            TestBuilds.TWO_DEVICES_FIRMWARE, null)) {
            assertFalse("$fw", OutgoingGuard.check(setting33(0xC1), fw).allowed)
            assertFalse("$fw", OutgoingGuard.check(setting33(0xC2), fw).allowed)
        }
    }

    @Test fun v245_twoDevicesTest12RoundsLineAndGuard() {
        assertTrue(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T12"))
        assertFalse(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T10"))
        assertFalse(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T11"))
        assertFalse(TestBuilds.isTwoDevicesFirmware("V310.1.705.59.ULTRA.v1.8T12x"))
        // Rounds: 1 all off, 2 C, 3 C+D, 4 A+C+D (A d0/d1, C d2/d3, D d5/d6).
        assertEquals(listOf(0xD0, 0xD2, 0xD5), TwoDevices.roundCommands(1))
        assertEquals(listOf(0xD0, 0xD3, 0xD5), TwoDevices.roundCommands(2))
        assertEquals(listOf(0xD0, 0xD3, 0xD6), TwoDevices.roundCommands(3))
        assertEquals(listOf(0xD1, 0xD3, 0xD6), TwoDevices.roundCommands(4))
        assertEquals(setOf(0xD0, 0xD1, 0xD2, 0xD3, 0xD4, 0xD5, 0xD6),
            TwoDevices.VALUES)
        // 0D 44 03 + 15 bytes; switches byte A=1, C=2, D=4.
        val payload = bytesOf(
            0x0D, 0x44, 0x03,
            9, 0x40, 0xE2, 0x01,
            8, 2, 0x10, 0x20, 0x4C,
            0x80 or 1 or 0x04, 0x80 or 2 or 0x08 or 0x20, 0,
            1 or (3 shl 4), 2, 0x05,
        )
        assertEquals(18, payload.size)
        assertEquals(TwoDevices.LINE_BYTES, payload.size)
        val line = TwoDevices.parseLine(payload)!!
        assertEquals(TwoDevices.Switches(a = true, c = false, d = true),
            line.switches)
        assertTrue(TwoDevices.switchesInWords(line.switches)
            .contains("A on, C off, D on"))
        // Old Test 10/11 line formats are not parsed any more.
        for (third in listOf(0x01, 0x02)) {
            val old = payload.copyOf()
            old[2] = third.toByte()
            assertNull(TwoDevices.parseLine(old))
        }
        assertNull(TwoDevices.parseLine(payload.copyOf(17)))
        // Play-didnt-move marker is local log text only.
        assertEquals("MARK: I pressed play, but the sound didn't move",
            TwoDevices.lineInWords(TwoDevices.markerLine()))
        // Guard: D commands only on Test 12, exact allowlist.
        fun setting33(value: Int): ByteArray = RaceFrame.encode(
            RaceType.COMMAND, RaceID.VENDOR, bytesOf(0x0F, 33, 0, 0, value))
        for (v in TwoDevices.VALUES) {
            assertTrue("$v", OutgoingGuard.check(
                setting33(v), TestBuilds.TWO_DEVICES_FIRMWARE).allowed)
            assertFalse("$v", OutgoingGuard.check(
                setting33(v), "V310.1.705.59.ULTRA.v1.8T10").allowed)
            assertFalse("$v", OutgoingGuard.check(
                setting33(v), TestBuilds.NOD_SAVE_FIRMWARE).allowed)
        }
        assertFalse(OutgoingGuard.check(
            setting33(0xD7), TestBuilds.TWO_DEVICES_FIRMWARE).allowed)
    }

    // ---- Studio v2.4.6 + FlyEQ main sync ----
    /** H3slimC (chip 247, type 03) is the Pro 3 V7/V6 Huilian, display
     * only; BES 0x0131 is write-like and blocked, four getters left;
     * bes-pro2-cs metadata; Max colour final table. */
    @Test fun v246_h3slimcBesAndMaxColour() {
        val h3 = Huilian.parseSettings(mapOf(
            0x03 to "247".toByteArray(),
            0x04 to "H3slimC".toByteArray(),
            0x08 to "03".toByteArray(),
        ))
        assertEquals(3, h3.productType)
        assertEquals("AirPods Pro 3 V7/V6 Huilian", h3.displayModelName)
        // Recognition only: identity/gates unchanged, no catalog claim.
        assertEquals("huilian-247", h3.identity)
        assertNull(Huilian.Settings(model = "247", product = "H3slimC", productType = 1).displayModelName)
        assertNull(Huilian.Settings(model = "247", product = "H3slimC").displayModelName)
        assertNull(Huilian.Settings(model = "377H3", product = "H3slimC", productType = 3).displayModelName)

        assertEquals(4, Bes.Read.entries.size)
        assertFalse(Bes.Guard.check(Bes.query(0x0131, 0x14)))

        val bes = CloneModels.model("bes-pro2-cs")!!
        assertEquals(listOf("BES2600"), bes.chips)
        assertEquals(listOf(BudsOption.WEAR_DETECTION, BudsOption.GAME_MODE), bes.options)
        assertEquals(listOf(NoiseControl.OFF, NoiseControl.ANC, NoiseControl.TRANSPARENCY), bes.noiseModes)
        assertEquals(listOf("bes-pro2-cs"), CloneModels.candidatesForGuess("bes").map { it.id })

        assertEquals("Starlight", ExtraSetting.MAX2_COLOR_NAMES[6])
        assertEquals("Blue", ExtraSetting.MAX2_COLOR_NAMES[7])
        assertEquals(4, ExtraSetting.maxColorLimit(null))
    }

    // Recommended like the site: heading + status card, no row badge.
    // One pick per project; dual L/R packs count as two files.
    @Test fun recommendedLikeSite() {
        assertEquals(8, FirmwareCatalog.recommendedByProject.size)
        assertEquals(12, FirmwareCatalog.recommendedFiles.size)
        val visible = FirmwareCatalog.visiblePackages(FirmwareCatalog.packages)
        for (f in FirmwareCatalog.recommendedFiles) {
            assertTrue(f, f in FirmwareCatalog.packages)
            assertTrue(f, f in visible)
            assertTrue(f, FirmwareCatalog.isRecommended(f))
            assertFalse(f, FirmwareCatalog.isTester(f))
            assertFalse(f, FirmwareCatalog.isSuperseded(f))
            assertFalse(f, FirmwareCatalog.isWithheld(f))
        }
        // Tester, superseded and withheld builds are never recommended.
        for (f in listOf(
            "V310.1.705.59_ultra_v1.9.0_fota.bin",
            "V310.1.705.59_ultra_v1.8T12_TEST12_fota.bin",
            "V310.1.705.59_ultra_v1.8T8_TEST8_fota.bin",
            "S52_V130.6.52.128_ios27_TEST1_L_fota.bin",
            "S62_V31.6.62.15_icloud_beta_L_fota.bin",
            "V310.1.705.59_ultra_v1.7.0_fota.bin",
        )) assertFalse(f, FirmwareCatalog.isRecommended(f))
        assertEquals(listOf("V310.1.705.59_ultra_v1.8.0_fota.bin"),
            FirmwareCatalog.recommendedForProject("S705"))
        assertEquals(2, FirmwareCatalog.recommendedForProject("H25").size)
        assertEquals(2, FirmwareCatalog.recommendedForProject("s45").size)
        assertTrue(FirmwareCatalog.recommendedForProject(null).isEmpty())
        assertTrue(FirmwareCatalog.recommendedForProject("S605").isEmpty())
        assertNull(FirmwareCatalog.recommendedVersionForProject("S605"))
        // Consistent with the installed-firmware verify map.
        assertEquals(InstalledFirmwareVerify.RECOMMENDED["S705"],
            FirmwareCatalog.recommendedVersionForProject("S705"))
        assertEquals(InstalledFirmwareVerify.RECOMMENDED["S865"],
            FirmwareCatalog.recommendedVersionForProject("S865"))
        assertTrue(FirmwareCatalog.isRecommendedInstalled(
            "S705", "V310.1.705.59.ULTRA.v1.8.0"))
        assertTrue(FirmwareCatalog.isRecommendedInstalled(
            "H230", "V152.6.230.5.ULTRA"))
        assertFalse(FirmwareCatalog.isRecommendedInstalled(
            "S705", "V310.1.705.59.ULTRA.v1.7.0"))
        assertFalse(FirmwareCatalog.isRecommendedInstalled("S705", null))
        assertTrue(FirmwareCatalog.isTesterFirmware("V310.1.705.59.ULTRA.v1.8T6"))
        assertTrue(FirmwareCatalog.isTesterFirmware("V310.1.705.59.ULTRA.v1.9.0"))
        assertFalse(FirmwareCatalog.isTesterFirmware("V310.1.705.59.ULTRA.v1.8.0"))
        assertFalse(FirmwareCatalog.isTesterFirmware(null))
    }

    // Unused tests cleanup: superseded/pulled/withheld/not-offered
    // builds are out of the offered packages and notes, still-offered
    // tester builds stay, and every tester/withheld gate stays.
    @Test fun unusedTestsNotListedButStillGated() {
        val hidden = FirmwareCatalog.supersededFiles + FirmwareCatalog.withheldFiles
        for (f in hidden) {
            assertFalse(f, f in FirmwareCatalog.packages)
            assertNull(f, FirmwareNotes.note(f))
        }
        // A live catalog naming them is filtered the same way.
        val live = FirmwareCatalog.visiblePackages(
            FirmwareCatalog.packages + hidden)
        for (f in hidden) assertFalse(f, f in live)
        // Still offered tester builds stay listed (incl. S705 Test 6).
        for (f in listOf(
            "V310.1.705.59_ultra_v1.9.0_fota.bin",
            "V310.1.705.59_ultra_v1.8T12_TEST12_fota.bin",
            "V310.1.705.59_ultra_v1.8T6_TEST6_fota.bin",
            "V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin",
            "V310.1.865.10_ultra_v1.8T7_TEST7_fota.bin",
            "V310.1.605.27_ultra_chimes_TEST1_fota.bin",
            "H22_V152.6.22.131_ios27_TEST1_fota.bin",
            "S52_V130.6.52.128_ios27_TEST1_L_fota.bin",
            "S52_V130.6.52.128_ios27_TEST1_R_fota.bin")) {
            assertTrue(f, f in FirmwareCatalog.packages)
            assertTrue(f, f in live)
            assertTrue(f, FirmwareCatalog.isTester(f))
        }
        // Studio 2.6.0: the two S505 iCloud files left the tester
        // maps for onlyFrom; limited gates still total 38.
        assertEquals(36, FirmwareCatalog.testerFromVersions.size)
        assertEquals(36, FirmwareCatalog.testerHeaderShas.size)
        assertEquals(38, FirmwareCatalog.limitedFromVersions.size)
        assertEquals(38, FirmwareCatalog.limitedHeaderShas.size)
        assertEquals(4, FirmwareCatalog.withheldHeaderShas.size)
        for (f in FirmwareCatalog.supersededFiles)
            assertTrue(f, FirmwareCatalog.isTester(f))
        assertFalse(FirmwareCatalog.isTester(
            "S62_V31.6.62.15_ultra_chimes_TEST1_L_fota.bin"))
        // Verify recognition kept for owners still on an old test:
        // exact reported version decides v1.8.0 vs v1.8T5 (same code).
        val cm4 = "c9801508ddc48f5cdd655a791b33f0e35ae946cf6db4baad76c23c18e27d4b22"
        val rofs = "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"
        assertEquals("latest", InstalledFirmwareVerify.classify(
            "S705", cm4, rofs, "V310.1.705.59.ULTRA.v1.8.0").status)
        assertEquals("tester-build", InstalledFirmwareVerify.classify(
            "S705", cm4, rofs, "V310.1.705.59.ULTRA.v1.8T5").status)
    }

    // Borrowed version: company names no TigerBuilder project (Airoha_L)
    // while the version borrows one (31.3.45.121 claims S45). No offer,
    // no catalog fit, flash refused first; confirmed base/project and
    // confirmation do not lift it.
    @Test fun borrowedVersionGate() {
        assertEquals("S45", FirmwareFileVerify.extractProjectCode("31.3.45.121"))
        assertTrue(FirmwareCatalog.borrowsVersion("Airoha_L"))
        assertTrue(FirmwareCatalog.borrowsVersion(" Airoha_L "))
        assertFalse(FirmwareCatalog.borrowsVersion("S505_cc ultra"))
        assertFalse(FirmwareCatalog.borrowsVersion("S45_cc"))
        assertFalse(FirmwareCatalog.borrowsVersion(null))
        assertFalse(FirmwareCatalog.borrowsVersion(""))
        assertFalse(FirmwareCatalog.borrowsVersion("  "))
        assertTrue(FirmwareCatalog.borrowedVersionReason("Airoha_L")
            .endsWith("Nothing was written."))
        // No recommended/Get offer and nothing fits, even for claimed S45.
        assertTrue(FirmwareCatalog.recommendedForProject("S45", "Airoha_L").isEmpty())
        assertNull(FirmwareCatalog.recommendedVersionForProject("S45", "Airoha_L"))
        assertFalse(FirmwareCatalog.isRecommendedInstalled(
            "S45", "V31.6.45.153.ULTRA", "Airoha_L"))
        assertFalse(FirmwareCatalog.catalogFits(
            "S45_V31.6.45.153_ultra_chimes_L_fota.bin", "S45", "Airoha_L"))
        assertTrue(FirmwareCatalog.catalogFits(
            "S45_V31.6.45.153_ultra_chimes_L_fota.bin", "S45", "S45_cc"))
        // Confirmed tester base does not lift it.
        assertFalse(FirmwareCatalog.testerAllowed(
            "V310.1.705.59_ultra_v1.9.0_fota.bin", "310.1.705.59", "Airoha_L"))
        // Max preflight: borrowed before sound-wiping (S52 pack) and
        // before confirmation (none given here).
        val pkg = FotaPackageInfo(0, "00", "00", true, 0, "130.6.52.128",
            "S52", "AB1562F", null, emptyList(), emptyList(), false)
        val plan = MaxPreflight.plan("S52", "AB1562F", "130.6.52.128", pkg,
            "S52_V130.6.52.128_ios27_TEST1_L_fota.bin", 90, null, company = "Airoha_L")
        assertTrue(plan is MaxPreflight.Plan.Refused)
        val refused = plan as MaxPreflight.Plan.Refused
        assertEquals(MaxPreflight.Refusal.BORROWED_VERSION, refused.refusal)
        assertTrue(refused.reason.endsWith("Nothing was written."))
        // AE info parse: company at info[9..29], module at info[29..49].
        val info = ByteArray(49)
        "Airoha_L".toByteArray(Charsets.US_ASCII).copyInto(info, 9)
        "AB1562AE_ENC+_L".toByteArray(Charsets.US_ASCII).copyInto(info, 29)
        val payload = bytesOf(0, 1, 0xFF, 49) + info
        assertEquals("Airoha_L" to "AB1562AE_ENC+_L", S52Sounds.parseAeInfo(payload))
        // Profile storage round-trips the company.
        val profile = DeviceProfile(name = "Buds", fotaCompany = "Airoha_L")
        assertEquals("Airoha_L",
            DeviceProfile.listFromJson(DeviceProfile.listToJson(listOf(profile)))[0].fotaCompany)
    }

    // ---- Studio v2.5.3 sync ----

    @Test fun v253_nameHalfStateOfferedAgain() {
        val saved = DeviceProfile(name = "Mine", bluetoothName = "Mine")
        // Bluetooth name kept, phone-visible copy reset: names differ and
        // the saved name is offered even though the reported name matches.
        val half = NameRestore.onSeen(saved, "Mine", nameMismatch = true)
        assertEquals("Mine", half.pendingNameRestore)
        assertTrue(half.namesDiffer)
        // Still half on the next connection: offer stays, not finished.
        val again = NameRestore.onSeen(half, "Mine", nameMismatch = true)
        assertEquals("Mine", again.pendingNameRestore)
        // Every copy agrees again: finished, never asked again.
        val done = NameRestore.onSeen(half, "Mine", nameMismatch = false)
        assertNull(done.pendingNameRestore)
        assertEquals("Mine", done.restoredName)
        // Phone-visible name is the reset one: same offer.
        assertEquals("Mine",
            NameRestore.onSeen(saved, "AirPods Pro", nameMismatch = true).pendingNameRestore)
        // namesDiffer persists in the profile backup.
        val round = DeviceProfile.listFromJson(DeviceProfile.listToJson(listOf(half)))[0]
        assertTrue(round.namesDiffer)
        assertEquals("Mine", round.pendingNameRestore)
    }

    @Test fun v253_namePreExistingMismatchNoOffer() {
        val before = DeviceProfile(name = "Mine", bluetoothName = "Mine", namesDiffer = true)
        val seen = NameRestore.onSeen(before, "Mine", nameMismatch = true)
        assertNull(seen.pendingNameRestore)
        assertTrue(seen.namesDiffer)
    }

    @Test fun v253_newNameOnOneBudNotReplaced() {
        val pending = DeviceProfile(name = "Mine", bluetoothName = "Mine",
            pendingNameRestore = "Mine", namesDiffer = true)
        // The owner renamed; it reached only one bud, so copies differ.
        val seen = NameRestore.onSeen(pending, "New Name", nameMismatch = true)
        assertNull(seen.pendingNameRestore)
        assertEquals("New Name", seen.bluetoothName)
    }

    @Test fun v253_huilianExactCombinationDisplayOnly() {
        val s = Huilian.Settings(model = "377H3", product = "H3sProMax.", productType = 3)
        assertEquals("AirPods Pro 2 V5.4 Huilian", s.displayModelName)
        // Identity and gates unchanged; no catalog build follows the name.
        assertEquals("huilian-377H3", s.identity)
        assertFalse(FirmwareCatalog.catalogFits(
            "huilian_h2sultra_ultra_chimes.up", "S505", null))
        // Exact combination only.
        assertNull(Huilian.Settings(model = "377H3", product = "H3sProMax.", productType = 1)
            .displayModelName)
        assertNull(Huilian.Settings(model = "377", product = "H3sProMax.", productType = 3)
            .displayModelName)
        assertNull(Huilian.Settings(model = "377H3", product = "H3sProMax", productType = 3)
            .displayModelName)
        assertNull(Huilian.Settings(model = "SL6801", product = "H3sProMax.", productType = 3)
            .displayModelName)
    }

    @Test fun v253_hrExactCombinationDisplayOnly() {
        val answer = mapOf(
            "CB" to "05E,1", "VER" to "A5G_BY_G25_M05_ST_001_20250701_L")
        val s = HRControls.parseSettings("AB1562AE", answer)
        assertEquals("A5G_BY_G25_M05_ST", s.hrDeviceType)
        assertEquals("AirPods Pro 2 V5.3 HR", s.displayModelName)
        // Exact combination only: other IC / other profile get no name.
        assertNull(HRControls.parseSettings("AB1563E",
            mapOf("CB" to "14E,1", "VER" to "A5G_BY_G25_M05_ST_001_20250701_L")).displayModelName)
        assertNull(HRControls.parseSettings("AB1562AE",
            mapOf("CB" to "05E,1", "VER" to "A5G_BY_G23_M03_EQ2_012_20250715_L")).displayModelName)
        assertNull(HRControls.parseSettings("AB1562AE", mapOf("CB" to "05E,1")).displayModelName)
    }

    @Test fun v253_makerHasNoUpdate() {
        assertTrue(FirmwareCatalog.makerHasNothing(huilianProductMode = "H3sProMax."))
        assertTrue(FirmwareCatalog.makerHasNothing(huilianProductMode = "H2S Ultra."))
        assertTrue(FirmwareCatalog.makerHasNothing(huilianProductMode = "H3slimC"))
        assertTrue(FirmwareCatalog.makerHasNothing(hrDeviceType = "A5G_BY_G25_M05_ST"))
        assertTrue(FirmwareCatalog.makerHasNothing(hrDeviceType = "A5G_HZ_G23_M05_ST"))
        assertFalse(FirmwareCatalog.makerHasNothing(huilianProductMode = "H2S Ultra"))
        assertFalse(FirmwareCatalog.makerHasNothing(hrDeviceType = "A5G_BY_G23_M03_EQ2"))
        assertFalse(FirmwareCatalog.makerHasNothing())
    }

    @Test fun v253_adaptiveTextSelection() {
        assertTrue(CloneModels.adaptiveIsFixed("31.6.505.190"))
        assertTrue(CloneModels.adaptiveIsFixed("V310.6.505.190.ULTRA"))
        // The other board of the model and the S705 follow the noise.
        assertFalse(CloneModels.adaptiveIsFixed("130.6.52.128"))
        assertFalse(CloneModels.adaptiveIsFixed("V310.1.705.59.ULTRA.v1.8.0"))
        assertFalse(CloneModels.adaptiveIsFixed(null))
    }

    @Test fun v253_testerAdvisoriesAndNotes() {
        assertEquals(FirmwareCatalog.TesterAdvisory.ONE_OWNER,
            FirmwareCatalog.testerAdvisory("S505_V310.6.505.190_ultra_chimes_TEST1_L_fota.bin"))
        assertEquals(FirmwareCatalog.TesterAdvisory.ROUGH_START,
            FirmwareCatalog.testerAdvisory("S505_V310.6.505.190_icloud_beta_R_fota.bin"))
        assertEquals(FirmwareCatalog.TesterAdvisory.ROUGH_START,
            FirmwareCatalog.testerAdvisory("renamed.bin",
                "7d50a27fba3383dea640adb41f68256d1dd9a994e7c5a5ea5b886734af680284"))
        assertNull(FirmwareCatalog.testerAdvisory("S505_V310.6.505.190_ultra_chimes_L_fota.bin"))
        val chimes = FirmwareNotes.note("S505_V310.6.505.190_ultra_chimes_TEST1_L_fota.bin")!!
        assertTrue(chimes.contains("one real pair"))
        assertTrue(chimes.contains("Chimes + Name pack"))
        val icloud = FirmwareNotes.note("S505_V310.6.505.190_icloud_beta_L_fota.bin")!!
        assertTrue(icloud.contains("finished, no longer a test build"))
        assertTrue(icloud.contains("five real pairs"))
        assertTrue(icloud.contains("three of four owners"))
        for (file in listOf(
            "S65_V31.6.65.6_ultra_chimes_TEST1_L_fota.bin",
            "S45_V31.6.45.153_ultra_chimes_TEST1_L_fota.bin",
            "S235_V31.6.235.138_ultra_chimes_TEST1_L_fota.bin")) {
            assertTrue(FirmwareNotes.note(file)!!.contains("Chimes + Name pack"))
        }
        assertTrue(FirmwareNotes.note("V310.1.705.59_ultra_v1.8.0_fota.bin")!!
            .contains("Siri stops listening"))
        assertTrue(FirmwareNotes.note("V310.1.705.59_ultra_v1.9.0_fota.bin")!!
            .contains("Siri stops listening"))
    }

    // ---- Studio 2.6.0 + 2.7.0 + 2.7.1 sync ----

    @Test fun v260_icloudFinishedOnlyFrom() {
        val l = "S505_V310.6.505.190_icloud_beta_L_fota.bin"
        val r = "S505_V310.6.505.190_icloud_beta_R_fota.bin"
        for (f in listOf(l, r)) {
            assertFalse(f, FirmwareCatalog.isTester(f))
            assertTrue(f, FirmwareCatalog.isLimited(f))
            assertTrue(f, f in FirmwareCatalog.visiblePackages(FirmwareCatalog.packages))
            assertTrue(f, FirmwareCatalog.limitedAllowed(f, "31.6.505.190"))
            assertTrue(f, FirmwareCatalog.limitedAllowed(f, "V310.6.505.190"))
            assertFalse(f, FirmwareCatalog.limitedAllowed(f, "31.6.505.191"))
            assertFalse(f, FirmwareCatalog.limitedAllowed(f, null))
        }
        assertEquals(listOf("31.6.505.190", "310.6.505.190"),
            FirmwareCatalog.onlyFromHeaderShas[
                "7d50a27fba3383dea640adb41f68256d1dd9a994e7c5a5ea5b886734af680284"])
        assertEquals(listOf("31.6.505.190", "310.6.505.190"),
            FirmwareCatalog.onlyFromHeaderShas[
                "d2c859209d4ecf1031ed7837dc886820f81f51c0de78d2d0c56a022c134d9204"])
        // Withheld and pulled Test 2 stay hidden and gated.
        assertTrue(FirmwareCatalog.withheldFiles.all {
            it !in FirmwareCatalog.visiblePackages(FirmwareCatalog.packages) })
        assertFalse("V310.1.705.59_ultra_v1.9T2_TEST2_fota.bin" in
            FirmwareCatalog.visiblePackages(FirmwareCatalog.packages))
        assertFalse(TestBuilds.isNodFirmware("V310.1.705.59.ULTRA.v1.9T2"))
    }

    @Test fun v260_chosenIcloud() {
        assertTrue(FirmwareCatalog.chosenOverRecommended(
            "S505", "V310.6.505.190.ICLOUD"))
        assertFalse(FirmwareCatalog.chosenOverRecommended(
            "S705", "V310.1.705.59.ULTRA.v1.8.0.ICLOUD"))
        assertFalse(FirmwareCatalog.chosenOverRecommended(
            "S505", "V310.6.505.190"))
        assertFalse(FirmwareCatalog.chosenOverRecommended(
            "S505", "V310.6.505.190.ICLOUD", company = "borrowed"))
    }

    @Test fun v260_s505Identity() {
        assertTrue(IdentityCheck.checkApplies("S505", "31.6.505.190"))
        assertTrue(IdentityCheck.checkApplies("S505", "V310.6.505.190.ICLOUD"))
        assertFalse(IdentityCheck.checkApplies("S505", "130.6.52.128"))
        assertFalse(IdentityCheck.checkApplies("S505", "31.6.505.1900"))
        assertTrue(IdentityCheck.repairFirmwareOk("S505", "31.6.505.190", partnerFirmware = ""))
        assertFalse(IdentityCheck.appleModeWorthAHint("S505", "31.6.505.190"))
        assertTrue(IdentityCheck.appleModeWorthAHint(
            "S705", "V310.1.705.59.ULTRA.v1.8.0"))
        assertEquals(7, IdentityCheck.keysFor("S505").size)
        assertEquals(setOf(0xFB00), IdentityCheck.neededKeys("S505", "31.6.505.190"))
        assertEquals(Int.MAX_VALUE, IdentityCheck.maxLength(0xFB01, "S505"))
        val result = IdentityCheck.Result(
            records = listOf(
                IdentityCheck.Record(0xFB00, "Apple mode", true, 1),
                IdentityCheck.Record(0xFB01, "Serial", false, null)),
            mode = 0, model = null, partnerMode = 1, partnerChecked = true,
            project = "S505", firmware = "31.6.505.190")
        assertTrue(result.appleModeOnlyFault)
    }

    @Test fun v271_s52From27AndOneAtATime() {
        assertTrue(FirmwareCatalog.testerAllowed(s52l, "130.6.52.27"))
        assertTrue(FirmwareCatalog.isTester(s52l))
        assertTrue(FirmwareCatalog.isGuideOnlyPackage(s52l))
        assertTrue(FirmwareCatalog.updateWipesSounds("S52"))
        assertTrue(S52Sounds.isAtRest(0x0222, S52Sounds.Found.PRESENT))
        assertTrue(S52Sounds.isAtRest(0x0322, S52Sounds.Found.PRESENT))
        assertFalse(S52Sounds.isAtRest(0x0222, S52Sounds.Found.MISSING))
        assertTrue(FirmwareNotes.note(s52l)!!.contains(".27"))
        assertTrue(FirmwareNotes.note("V310.1.705.59_ultra_v1.8.0_fota.bin")!!
            .contains("hiss"))
    }

    @Test fun v270_huilianMakerParseAndCombine() {
        // Build a minimal SLEQ first list: input volume + one peaking band.
        val values = listOf(
            intArrayOf(0, HuilianEq.KIND_INPUT_VOLUME, 0),
            intArrayOf(0, HuilianEq.KIND_FREQ, 0),
            intArrayOf(0, HuilianEq.KIND_Q, 0),
            intArrayOf(0, HuilianEq.KIND_GAIN, 0),
            intArrayOf(0, HuilianEq.KIND_FILTER_TYPE, 0),
            intArrayOf(0, HuilianEq.KIND_ENABLE, 0),
        )
        val floats = listOf(-3.0f, 100.0f, 1.0f, 6.0f, 1.0f, 1.0f)
        val lists = 1; val sumsAt = 10 + 2 * lists; val start = sumsAt + 4
        val file = ByteArray(start + values.size * 8)
        "SLEQ".toByteArray().copyInto(file)
        file[5] = lists.toByte()
        file[8] = (start and 0xFF).toByte(); file[9] = (start shr 8).toByte()
        file[10] = (values.size and 0xFF).toByte()
        val crc = HuilianEq.crc16Ccitt(0xFFFF, file, 0, sumsAt)
        file[sumsAt] = (crc and 0xFF).toByte(); file[sumsAt + 1] = (crc shr 8).toByte()
        values.forEachIndexed { i, v ->
            val o = start + i * 8
            file[o] = v[0].toByte(); file[o + 1] = v[1].toByte(); file[o + 2] = v[2].toByte()
            val bits = java.lang.Float.floatToIntBits(floats[i])
            for (b in 0..3) file[o + 4 + b] = (bits shr (8 * b)).toByte()
        }
        val maker = HuilianMaker.parse(file)!!
        assertEquals(-3.0, maker.gainDb, 0.001)
        assertEquals(1, maker.bands.size)
        assertEquals(6.0, maker.bands[0].gain, 0.001)
        val caps = HuilianEq.Caps(10, listOf(0, 1, 2, 3, 221, 252))
        assertTrue(caps.supportsPreGain)
        val flat = HuilianMaker.bandsOnTop(maker, emptyList(), caps, null)
        assertEquals(0.0, flat.levelDb, 0.001)
        val boosted = HuilianMaker.bandsOnTop(
            maker, listOf(PEQBand(100.0, 12.0, 1.0)), caps, null)
        assertTrue(boosted.levelDb <= 0.0)
        assertTrue(HuilianMaker.readFlashGuardCheck(
            HuilianMaker.readFlashFrame(0x3000, 200)))
        assertFalse(HuilianMaker.readFlashGuardCheck(
            HuilianMaker.readFlashFrame(0x3000, 201)))
        assertTrue(HuilianEq.guardCheck(HuilianMaker.readFlashFrame(0x3000, 200)))
    }

    @Test fun v270_reportSaidModel() {
        assertEquals("model", ReportSubmission.validate(
            "connect", "cannot connect", "", saidModel = null, needModel = true))
        assertNull(ReportSubmission.validate(
            "connect", "cannot connect", "",
            saidModel = ReportSubmission.MODEL_UNSURE, needModel = true))
        val json = ReportSubmission.payloadJson("connect", "cannot connect", "",
            ReportSubmission.Summary(
                appVersion = "test", platform = "Android", os = "Android",
                language = "en", connected = false, demo = false,
                saidModel = ReportSubmission.MODEL_UNLISTED,
                saidName = "  Shop   Name ABC1234567  "))
        assertTrue(json.contains("\"saidModel\": \"not in the list\""))
        assertTrue(json.contains("Shop Name [redacted]"))
        val (clean, masked) = ReportSubmission.cleanSaidName("x".repeat(100))
        assertEquals(80, clean!!.length); assertEquals(0, masked)
        assertNull(ReportSubmission.cleanSaidName("   ").first)
    }
}
