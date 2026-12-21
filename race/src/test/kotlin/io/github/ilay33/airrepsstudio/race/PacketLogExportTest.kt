package io.github.ilay33.airrepsstudio.race

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketLogExportTest {
    @Test fun exportRedactsSerialAndBluetoothAddressAndOmitsRawBytes() {
        val entry = LogEntry(0, LogEntry.Direction.INFO, "SN=ABC123 MAC=01:23:45:67:89:AB peer 02:34:56:78:9A:BC ready", byteArrayOf(0x41, 0x42))

        val text = PacketLogExport.text(listOf(entry))

        assertTrue(text.contains("SN=[REDACTED]"))
        assertTrue(text.contains("MAC=[REDACTED]"))
        assertTrue(text.contains("peer [REDACTED ADDRESS]"))
        assertFalse(text.contains("ABC123"))
        assertFalse(text.contains("01:23:45:67:89:AB"))
        assertFalse(text.contains("02:34:56:78:9A:BC"))
        assertFalse(text.contains("41 42"))
    }

    @Test fun redactHandlesLabelVariantsAndHyphenatedAddresses() {
        val line = "serial number: XYZ-9, bt address = 01-23-45-67-89-ab, mode=anc"

        val redacted = PacketLogExport.redact(line)

        assertTrue(redacted.contains("serial number: [REDACTED]"))
        assertFalse(redacted.contains("XYZ-9"))
        assertFalse(redacted.contains("01-23-45-67-89-ab"))
        assertTrue(redacted.contains("mode=anc"))
    }

    @Test fun emptyLogExportsEmptyText() {
        assertTrue(PacketLogExport.text(emptyList()).isEmpty())
    }
}
