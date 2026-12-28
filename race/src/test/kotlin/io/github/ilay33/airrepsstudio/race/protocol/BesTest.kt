package io.github.ilay33.airrepsstudio.race.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * BES2600 read-only decoding (HBluetooth, issue #13), same vectors as RaceKit (shared/fixtures/bes-reads.json).
 * Everything here is checked against the documented bytes; none of it is verified on real BES buds.
 */
class BesTest {
    private val dir = File(System.getProperty("fixtures") ?: "../../shared/fixtures")
    private val bes = Json.parseToJsonElement(File(dir, "bes-reads.json").readText()).jsonObject["bes"]!!.jsonObject

    private fun bytes(hex: String) = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    @Test fun guardAllowsOnlyTheFourGetters() {
        for (f in bes["allowedFrames"]!!.jsonArray) assertTrue(f.jsonPrimitive.content, Bes.Guard.check(bytes(f.jsonPrimitive.content)))
        for (f in bes["blockedFrames"]!!.jsonArray) assertFalse(f.jsonPrimitive.content, Bes.Guard.check(bytes(f.jsonPrimitive.content)))
        assertTrue(Bes.Read.entries.all { Bes.Guard.check(it.frame) })
        assertEquals(4, Bes.Read.entries.size)
        // 0x0131 normal EQ switches the maker EQ: write-like, blocked.
        assertFalse(Bes.Guard.check(bytes("A500063101140000")))
        assertFalse(Bes.Guard.check(Bes.query(0x0131, 0x14)))
    }

    @Test fun getterFramesMatchTheDocumentedBytes() {
        val allowed = bes["allowedFrames"]!!.jsonArray.map { it.jsonPrimitive.content.uppercase() }.toSet()
        val built = Bes.Read.entries.map { it.frame.joinToString("") { b -> "%02X".format(b) } }.toSet()
        assertEquals(allowed, built)
        // Spot-check one by hand: battery query A5 00 06 0F 01 27 00 00.
        assertTrue(Bes.Read.Battery.frame.contentEquals(bytes("A500060F01270000")))
    }

    @Test fun framingLengthIsBodyPlusOne() {
        val body = byteArrayOf(0x12, 0x01, 0x39, 0x00, 0x01)
        val framed = Bes.frame(body)
        assertEquals(0xA5.toByte(), framed[0])
        assertEquals(0x00.toByte(), framed[1])
        assertEquals((body.size + 1).toByte(), framed[2])
        assertTrue(framed.copyOfRange(3, framed.size).contentEquals(body))
    }

    @Test fun batteryParserMasksTopBit() {
        for (b in bes["battery"]!!.jsonArray.map { it.jsonObject }) {
            val bat = Bes.parseBattery(bytes(b["stream"]!!.jsonPrimitive.content))!!
            assertEquals(b["left"]!!.jsonPrimitive.content.toInt(), bat.left.percent)
            assertEquals(b["right"]!!.jsonPrimitive.content.toInt(), bat.right.percent)
            assertEquals(b["case"]!!.jsonPrimitive.content.toInt(), bat.case.percent)
        }
    }

    @Test fun batteryParserReportsOutOfRangeAsUnknown() {
        val v = bes["batteryUnknownCase"]!!.jsonObject
        val bat = Bes.parseBattery(bytes(v["stream"]!!.jsonPrimitive.content))!!
        assertNull(bat.case.percent)   // 0x7F = 127 is out of range
        assertEquals(75, bat.left.percent)
        assertEquals(80, bat.right.percent)
    }

    @Test fun batteryParserRejectsShortFrames() {
        assertNull(Bes.parseBattery(bytes("A500060F01270000")))
    }

    @Test fun detectionSpotsTheBESService() {
        assertTrue(Bes.canProbe(listOf(Bes.SERVICE_UUID)))
        assertFalse(Bes.canProbe(listOf("180A")))
        assertFalse(Bes.canProbe(null))
    }

    @Test fun maskedReplyAndNameRecognition() {
        // HBluetooth masks the connection: the reply first byte may lose its top bit.
        assertTrue(Bes.replyComplete(bytes("A500060F01270000")))
        assertTrue(Bes.replyComplete(bytes("2500060F01270000")))
        assertFalse(Bes.replyComplete(bytes("A50006")))
        assertFalse(Bes.replyComplete(bytes("1100060F01270000")))
        assertTrue(Bes.looksLikeBesName("Pro 2 CsPro2 Hyb"))
        assertFalse(Bes.looksLikeBesName("AirPods Pro"))
        assertFalse(Bes.looksLikeBesName(null))
    }
}
