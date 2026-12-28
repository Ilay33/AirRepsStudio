package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.device.DemoBluetrumBuds
import io.github.ilay33.airrepsstudio.race.device.DemoHrBuds
import io.github.ilay33.airrepsstudio.race.device.DemoHuilianBuds
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareCatalog
import io.github.ilay33.airrepsstudio.race.firmware.FotaPackageInfo
import io.github.ilay33.airrepsstudio.race.firmware.MaxPreflight
import io.github.ilay33.airrepsstudio.race.sound.PEQBand

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Experimental Huilian/HR/Bluetrum controls + Max preflight: frame encode, exact-shape
 * guards, parse, gate and demo buds. No hardware; writes must stay blocked without a
 * known identity + explicit confirmation.
 */
class ExperimentalFamiliesTest {

    // ---- Huilian ----

    @Test fun huilianWriteGuardExactShapes() {
        assertTrue(Huilian.WriteGuard.check(Huilian.noiseSpec(1).frame))
        assertTrue(Huilian.WriteGuard.check(Huilian.popupSpec(false).frame))
        assertTrue(Huilian.WriteGuard.check(Huilian.eqPresetSpec(170).frame))
        assertTrue(Huilian.WriteGuard.check(Huilian.bluetoothNameSpec("Buds").frame))
        assertTrue(Huilian.WriteGuard.check(Huilian.customEqGainSpec(listOf(3.0, -2.0), -3.0).frame))
        // Out-of-set values, flash/OTA/serial/hearing writes: never.
        for (f in listOf(
            byteArrayOf(0xC0.toByte(), 0x69, 1, 9),
            byteArrayOf(0xC0.toByte(), 0x60, 1, 0),
            byteArrayOf(0xC0.toByte(), 0x83.toByte(), 1, 0),
            byteArrayOf(0xC0.toByte(), 0xA4.toByte(), 1, 0),
            byteArrayOf(0xC0.toByte(), 0x61, 1, 0),
            byteArrayOf(0xC0.toByte(), 0x72, 1, 0),
            byteArrayOf(0xC0.toByte(), 0xA0.toByte(), 1, 99),
        )) assertFalse(Huilian.WriteGuard.check(f))
        // Read guard still refuses every write frame.
        assertFalse(Huilian.Guard.check(Huilian.noiseSpec(1).frame))
        assertTrue(Huilian.Guard.check(Huilian.readFrame(0x50)))
        assertFalse(Huilian.Guard.check(Huilian.readFrame(0x51))) // serial never read
        assertFalse(Huilian.Guard.check(Huilian.readFrame(0x06))) // MAC never read
    }

    @Test fun huilianHandshakeAndDemo() {
        var n = 0
        val hs = Huilian.handshake { len -> ByteArray(len) { ('A'.code + (n++ % 26)).toByte() } }
        assertTrue(Huilian.WriteGuard.check(hs.first))
        assertTrue(Huilian.WriteGuard.check(hs.second))
        assertTrue(hs.firstOk(byteArrayOf(0xC0.toByte(), 1, 2, 0x53, 0x4C)))
        assertFalse(hs.verify(ByteArray(48)))
        val demo = DemoHuilianBuds()
        val settings = demo.settings()
        assertEquals("huilian-377H3", settings.identity)
        assertEquals(CloneNoiseMode.ANC, settings.noiseMode)
        demo.handle(Huilian.noiseSpec(2).frame)
        assertEquals(CloneNoiseMode.TRANSPARENCY, demo.settings().noiseMode)
        assertNull(Huilian.knownFamily("UnknownBuds", "Generic"))
    }

    // ---- HR ----

    @Test fun hrWriteGuardExactShapes() {
        assertTrue(HRControls.WriteGuard.check(HRControls.noiseSpec(0).frame))
        assertTrue(HRControls.WriteGuard.check(HRControls.ancStrengthSpec(100).frame))
        assertTrue(HRControls.WriteGuard.check(HRControls.keyMappingSpec(5, 5, 15).frame))
        assertTrue(HRControls.WriteGuard.check(HRControls.bluetoothNameSpec("Pro 2").frame))
        for (s in listOf("AT+SN=123\r\n", "AT+ICON=2\r\n", "AT+EQE=1\r\n", "AT+CE=9\r\n",
            "AT+CF=101\r\n", "AT+CH=6\r\n", "AT+CI=5,5,0\r\n", "AT+CA=a=b\r\n", "AT+CE=1")) {
            assertFalse(s, HRControls.WriteGuard.check(s.toByteArray()))
        }
        assertTrue(HR.Guard.check(HRControls.readFrame("AT+CE")))
        assertFalse(HR.Guard.check(HRControls.readFrame("AT+SN")))
        assertFalse(HR.Guard.check(HRControls.noiseSpec(1).frame))
    }

    @Test fun hrIdentityAndDemo() {
        val demo = DemoHrBuds()
        val settings = HRControls.parseSettings("AB1562AE_HR", demo.answer())
        assertEquals("hr-AB1562AE-03E,1", settings.identity)
        assertEquals(CloneNoiseMode.OFF, settings.noiseMode)
        demo.handle(HRControls.noiseSpec(0).frame)
        assertEquals("0", demo.values["CE"])
        assertNull(HRControls.knownFamily("AB1571AM", mapOf("CB" to "03E,1")))
        assertNull(HRControls.knownFamily("AB1562AE", mapOf("CB" to "99Z,1")))
        assertNull(HRControls.knownFamily("AB1562AE", emptyMap()))
    }

    // ---- Bluetrum ----

    @Test fun bluetrumFramesGuardAndDemo() {
        val anc = BluetrumControls.ancFrame(CloneNoiseMode.TRANSPARENCY, 5, -5)
        assertEquals(16, anc.size)
        assertEquals(0x21, anc[6].toInt() and 0xFF)
        assertEquals(0, anc[6].toInt() and 0x02) // save_flag never set
        assertTrue(Bluetrum.verifyCrc16(anc))
        assertTrue(BluetrumControls.WriteGuard.check(anc))
        val eq = BluetrumControls.eqFrame(
            listOf(PEQBand(60.0, 5.0, 0.8), PEQBand(1000.0, 0.0, 0.8)), 1, 12)
        assertTrue(BluetrumControls.WriteGuard.check(eq))
        assertTrue(Bluetrum.verifyCrc16(eq))
        val aec = BluetrumControls.aecFrame(Bluetrum.Aec(8, 20, 8, 0, 0, 0))
        assertTrue(BluetrumControls.WriteGuard.check(aec))
        assertFalse(BluetrumControls.WriteGuard.check(Bluetrum.FOT_AUTH_MAGIC))
        val badAnc = anc.copyOf(); badAnc[6] = 0x03 // save_flag set + bad CRC
        assertFalse(BluetrumControls.WriteGuard.check(badAnc))
        val demo = DemoBluetrumBuds()
        assertEquals("bluetrum-eq1-12bands", demo.settings().identity)
        assertTrue(BluetrumControls.parseAncAck(demo.handle(anc)!!) == true)
        assertEquals(CloneNoiseMode.TRANSPARENCY, demo.noiseMode)
        assertTrue(BluetrumControls.isAecOk(demo.handle(aec)!!))
        assertNull(BluetrumControls.knownFamily(null, true))
        assertNull(BluetrumControls.knownFamily(Bluetrum.EqCaps(1, 12, true), false))
    }

    // ---- Gate ----

    @Test fun gateRequiresKnownIdentityAndConfirmation() {
        ExperimentalGate.requireConfirmed(
            ExperimentalConfirmation(ExperimentalFamily.HR, "hr-AB1562AE-03E,1"),
            ExperimentalFamily.HR, "hr-AB1562AE-03E,1")
        for ((conf, identity) in listOf<Pair<ExperimentalConfirmation?, String?>>(
            null to "hr-x",
            ExperimentalConfirmation(ExperimentalFamily.HR, "hr-x", confirmed = false) to "hr-x",
            ExperimentalConfirmation(ExperimentalFamily.HUILIAN, "hr-x") to "hr-x",
            ExperimentalConfirmation(ExperimentalFamily.HR, "other") to "hr-x",
            ExperimentalConfirmation(ExperimentalFamily.HR, "hr-x") to null,
        )) {
            try {
                ExperimentalGate.requireConfirmed(conf, ExperimentalFamily.HR, identity)
                fail("gate must refuse: $conf / $identity")
            } catch (_: BudsError.Blocked) {
            }
        }
    }

    // ---- Max preflight ----

    private fun pkg(
        project: String = "H20", chip: String = "AB1562AE", shaValid: Boolean = true,
        headerSha: String = "00".repeat(32),
    ) = FotaPackageInfo(
        fileSize = 1024, headerSha256 = headerSha, computedSha256 = headerSha,
        sha256Valid = shaValid, compressionType = 0, version = "V152.6.20.126.ULTRA",
        targetProject = project, targetChip = chip, targetBoard = null,
        movers = emptyList(), regionShas = emptyList(), nvdmIncompatible = false)

    private fun plan(
        device: String? = "H20", chip: String? = "AB1562AE_Earbuds",
        firmware: String? = "V152.6.20.126", p: FotaPackageInfo = pkg(),
        file: String? = "H20_V152.6.20.126_ultra_name_fota.bin", battery: Int? = 80,
        conf: ExperimentalConfirmation? = ExperimentalConfirmation(ExperimentalFamily.MAX, "H20"),
    ) = MaxPreflight.plan(device, chip, firmware, p, file, battery, conf)

    @Test fun maxPreflightOkAndRefusals() {
        assertTrue(plan() is MaxPreflight.Plan.Ok)
        fun refused(plan: MaxPreflight.Plan, why: MaxPreflight.Refusal) {
            assertTrue(plan is MaxPreflight.Plan.Refused)
            assertEquals(why, (plan as MaxPreflight.Plan.Refused).refusal)
        }
        refused(plan(conf = null), MaxPreflight.Refusal.NOT_CONFIRMED)
        refused(plan(conf = ExperimentalConfirmation(ExperimentalFamily.MAX, "H230")),
            MaxPreflight.Refusal.NOT_CONFIRMED)
        refused(plan(device = null), MaxPreflight.Refusal.UNKNOWN_DEVICE)
        refused(plan(device = "H230",
            conf = ExperimentalConfirmation(ExperimentalFamily.MAX, "H230")),
            MaxPreflight.Refusal.MISMATCH)
        refused(plan(device = "H25", p = pkg(project = "H25"),
            conf = ExperimentalConfirmation(ExperimentalFamily.MAX, "H25")),
            MaxPreflight.Refusal.DUAL_CUP_NEEDS_PAIR)
        refused(plan(file = "H20_V152.6.20.126_ultra_name_L_fota.bin"),
            MaxPreflight.Refusal.SIDE_SPECIFIC)
        refused(plan(chip = "AB1571AM_Earbuds"), MaxPreflight.Refusal.CHIP_MISMATCH)
        refused(plan(p = pkg(chip = "AB1571AM")), MaxPreflight.Refusal.CHIP_MISMATCH)
        refused(plan(battery = null), MaxPreflight.Refusal.BATTERY)
        refused(plan(battery = 10), MaxPreflight.Refusal.BATTERY)
        // Held build by header SHA.
        val held = FirmwareCatalog.withheldHeaderShas.first()
        refused(plan(p = pkg(headerSha = held)), MaxPreflight.Refusal.WITHHELD)
        // Tester build on wrong base version, allowed on its base.
        val testerSha = "9e088ab175442829ee215a0baaf5a19da0afe83033af2f4e9cc707ba2343caf4"
        refused(plan(firmware = "V152.6.20.125", p = pkg(headerSha = testerSha)),
            MaxPreflight.Refusal.TESTER_OTHER_VERSION)
        assertTrue(plan(p = pkg(headerSha = testerSha)) is MaxPreflight.Plan.Ok)
        assertTrue(FirmwareCatalog.isMaxPackage("H25_V310.6.25.13_ultra_chimes_L_fota.bin"))
        assertFalse(FirmwareCatalog.isMaxPackage("V310.1.705.59_ultra_fota.bin"))
    }

    @Test fun maxFotaGuardShapes() {
        fun frame(id: Int, payload: ByteArray) = RaceFrame.encode(RaceType.COMMAND, id, payload)
        assertTrue(OutgoingGuard.check(frame(0x1C00, bytesOf(1, 0xFF, 0))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C08, bytesOf(1, 0xFF))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C0A, bytesOf(1, 2))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x0430, bytesOf(1, 2, 1, 0))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x0404,
            bytesOf(1, 2, 1) + le32(0x10000) + le32(4096))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C06, bytesOf(1, 2, 0x11, 0x02))).allowed)
        assertTrue(OutgoingGuard.check(frame(0x1C02, bytesOf(1, 2))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x1C00, bytesOf(0))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x0404,
            bytesOf(1, 2, 1) + le32(0) + le32(8192))).allowed)
        assertFalse(OutgoingGuard.check(frame(0x1C02, bytesOf(0))).allowed)
        assertNotNull(MaxPreflight.sideHint("H25_chimes_R_fota.bin"))
        assertNull(MaxPreflight.sideHint("H20_ultra_name_fota.bin"))
        assertArrayEquals(byteArrayOf(1, 2), bytesOf(1, 2))
    }
}
