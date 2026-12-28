package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.device.DeviceProfile
import io.github.ilay33.airrepsstudio.race.device.NameRestore
import io.github.ilay33.airrepsstudio.race.sound.GraphicEQ

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HuilianEqTest {
    private val gainOnly = HuilianEq.Caps(14, listOf(HuilianEq.KIND_GAIN, HuilianEq.KIND_INPUT_VOLUME))

    @Test fun fourteenBandLayoutFromSpareFrequencies() {
        val file = HuilianEq.build(0.0,
            HuilianEq.FOURTEEN.map { HuilianEq.Band(it, 0.0, HuilianEq.WIDE_Q) },
            gainOnly, null)
        val parsed = HuilianEq.parse(file, gainOnly)
        assertNotNull(parsed.layout)
        assertEquals(HuilianEq.FOURTEEN, parsed.layout!!.bands.map { it.freq })
        assertEquals("UDEQ", String(file.copyOfRange(0, 4), Charsets.US_ASCII))
    }

    @Test fun buildParseRoundTripKeepsKinds() {
        val caps = HuilianEq.Caps(2, listOf(0, 2, 1, 3, 252, 221))
        val bands = listOf(HuilianEq.Band(100.0, 3.0, 1.0, 1, true),
            HuilianEq.Band(1000.0, -2.0, 1.4, 1, false))
        val parsed = HuilianEq.parse(HuilianEq.build(-3.0, bands, caps, null), caps)
        assertEquals(-3.0, parsed.preGain!!, 0.001)
        assertEquals(2, parsed.bands!!.size)
        assertEquals(3.0, parsed.bands[0].gain, 0.001)
        assertFalse(parsed.bands[1].enabled)
        assertTrue(HuilianEq.verify(parsed.bands, bands))
    }

    @Test fun damagedFileKeepsLayout() {
        val bands = HuilianEq.FOURTEEN.map { HuilianEq.Band(it, 1.0, HuilianEq.WIDE_Q) }
        val file = HuilianEq.build(0.0, bands, gainOnly, null)
        file[file.size - 1] = (file[file.size - 1] + 1).toByte() // break data CRC
        val parsed = HuilianEq.parse(file, gainOnly)
        assertEquals(null, parsed.bands)
        assertNotNull(parsed.layout)
    }

    @Test fun tenBandCurveFittedToFourteenFixedBands() {
        val layout = HuilianEq.Layout(
            HuilianEq.FOURTEEN.map { HuilianEq.LayoutBand(it, HuilianEq.WIDE_Q, 0) },
            listOf(HuilianEq.KIND_GAIN))
        val curve = GraphicEQ.bands(listOf(0.0, 0.0, 0.0, 0.0, 0.0, 6.0, 0.0, 0.0, 0.0, 0.0))
        val (bands, error) = HuilianEq.bandsFor(curve, gainOnly, layout)
        assertEquals(14, bands.size)
        assertEquals(HuilianEq.FOURTEEN, bands.map { it.freq })
        val at1k = bands.first { it.freq == 1000.0 }.gain
        val at600 = bands.first { it.freq == 600.0 }.gain
        assertTrue("1k gain $at1k should exceed 600Hz $at600", at1k > at600)
        assertTrue("error $error", error < 2.5)
        assertTrue(bands.all { abs(it.gain) <= 12.0 })
    }

    @Test fun saveFramesGuardShape() {
        val frames = HuilianEq.saveFrames(ByteArray(130) { it.toByte() })
        assertEquals(3, frames.size)
        assertTrue(frames.all { HuilianEq.guardCheck(it) })
        assertFalse(HuilianEq.guardCheck(byteArrayOf(0xC0.toByte(), 0xA4.toByte(), 1, 0)))
        assertTrue(HuilianEq.guardCheck(HuilianEq.readLengthFrame()))
        assertTrue(HuilianEq.guardCheck(HuilianEq.readChunkFrame(200, 0)))
        assertFalse(HuilianEq.guardCheck(HuilianEq.readChunkFrame(201, 0)))
    }

    @Test fun nameRestoreInterruptedAndNoReask() {
        val p = DeviceProfile(name = "Mine", bluetoothName = "Mine",
            pendingNameRestore = "Mine")
        val seen = NameRestore.onSeen(p, "Mine") // restore landed, unrecorded
        assertEquals(null, seen.pendingNameRestore)
        assertEquals("Mine", seen.restoredName)
        val again = NameRestore.onSeen(seen, "Mine")
        assertEquals(null, again.pendingNameRestore)
        val reset = NameRestore.onSeen(
            DeviceProfile(name = "Mine", bluetoothName = "Mine"), "AirPods Pro")
        assertEquals("Mine", reset.pendingNameRestore)
        assertEquals("Mine", reset.bluetoothName) // not overwritten
        val kept = NameRestore.kept(reset, "AirPods Pro")
        assertEquals(null, kept.pendingNameRestore)
    }
}
