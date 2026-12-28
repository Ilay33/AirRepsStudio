package io.github.ilay33.airrepsstudio.race.help

import io.github.ilay33.airrepsstudio.race.protocol.LogEntry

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

    @Test fun plainLineAndMixedSeparatorAddress() {
        // Timestamp separators must not look like a MAC to the fast path,
        // and a mixed-separator MAC must still be caught by it.
        val plain = "2026-12-25T16:14:36Z RX CMD 0x0D00 Battery L 80 %"
        assertTrue(PacketLogExport.redact(plain) == plain)
        assertFalse(PacketLogExport.redact("peer 01:23-45:67-89:AB").contains("01:23-45:67-89:AB"))
        assertTrue(PacketLogExport.redact("S/N: ABC123").contains("S/N: [REDACTED]"))
    }

    @Test fun emptyLogExportsEmptyText() {
        assertTrue(PacketLogExport.text(emptyList()).isEmpty())
    }
}
