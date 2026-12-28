package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.protocol.hex
import io.github.ilay33.airrepsstudio.race.protocol.hexCompact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareFileVerifyTest {
    @Test fun projectCodeFromDottedVersion() {
        assertEquals("S705", FirmwareFileVerify.extractProjectCode("V310.1.705.59.ULTRA.v1.7.0"))
        assertEquals("S865", FirmwareFileVerify.extractProjectCode("V310.1.865.10"))
        assertEquals("H25", FirmwareFileVerify.extractProjectCode("V310.6.25.13"))
        assertEquals("F01", FirmwareFileVerify.extractProjectCode("V31.1.1.5"))
        assertEquals("S505", FirmwareFileVerify.extractProjectCode("S505_V310.6.505.190_ultra_fota.bin"))
        assertNull(FirmwareFileVerify.extractProjectCode(null))
        assertNull(FirmwareFileVerify.extractProjectCode("random.bin"))
    }

    @Test fun matchingPackageForConnectedBuds() {
        val report = FirmwareFileVerify.inspect(
            "V310.1.705.59_ultra_v1.7.0_fota.bin",
            byteArrayOf(1, 2, 3),
            "V310.1.705.59.ULTRA.v1.7.0",
        )
        assertEquals(FirmwareFileVerify.Verdict.MATCH, report.verdict)
        assertEquals("V310.1.705.59", report.packageVersion)
        assertEquals("S705", report.packageProject)
        assertEquals("S705", report.deviceProject)
        assertEquals(3L, report.sizeBytes)
        assertEquals(64, report.sha256.length)
    }

    @Test fun wrongProjectIsMismatch() {
        val report = FirmwareFileVerify.inspect(
            "V310.1.865.10_ultra_fota.bin", byteArrayOf(1), "V310.1.705.59.ULTRA.v1.7.0",
        )
        assertEquals(FirmwareFileVerify.Verdict.MISMATCH, report.verdict)
    }

    @Test fun unknownDeviceAndEmptyFile() {
        assertEquals(
            FirmwareFileVerify.Verdict.UNKNOWN_DEVICE,
            FirmwareFileVerify.inspect("V310.1.705.59_fota.bin", byteArrayOf(1), null).verdict,
        )
        assertEquals(
            FirmwareFileVerify.Verdict.EMPTY,
            FirmwareFileVerify.inspect("V310.1.705.59_fota.bin", ByteArray(0), "V310.1.705.59").verdict,
        )
        assertEquals(
            FirmwareFileVerify.Verdict.UNKNOWN_PACKAGE,
            FirmwareFileVerify.inspect("firmware.bin", byteArrayOf(1), "V310.1.705.59").verdict,
        )
    }

    @Test fun visiblePackagesMemoizedAndWithheldHidden() {
        val names = FirmwareCatalog.packages
        val visible = FirmwareCatalog.visiblePackages(names)
        assertSame(visible, FirmwareCatalog.visiblePackages(names))
        assertTrue(visible.none { FirmwareCatalog.isWithheld(it) })
        assertTrue(visible.none { FirmwareCatalog.isSuperseded(it) })
        assertEquals(
            names.size -
                FirmwareCatalog.withheldFiles.count { it in names } -
                FirmwareCatalog.supersededFiles.count { it in names },
            visible.size,
        )
        assertSame(FirmwareCatalog.visibleByProject(names), FirmwareCatalog.visibleByProject(names))
    }

    @Test fun hexFormattingUnchanged() {
        assertEquals("05 5A FF 00", byteArrayOf(5, 0x5A, -1, 0).hex())
        assertEquals("", ByteArray(0).hex())
        assertEquals("5aff", byteArrayOf(5, 0x5A, -1, 0).hexCompact(1, 3))
    }

    @Test fun sha256KnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            FirmwareFileVerify.sha256Hex("abc".toByteArray()),
        )
    }
}
