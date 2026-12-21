package io.github.janhurn9400.flyeq.race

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
}
