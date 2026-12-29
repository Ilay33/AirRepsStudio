package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.Fixtures
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.VendorSub
import io.github.ilay33.airrepsstudio.race.protocol.hex

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Read-only settings against shared/fixtures/extra-settings.json (from tools/make_extra_settings_fixture.py). */
class ExtraSettingsTest {
    @Test fun sharedCases() {
        val cases = Fixtures.json("extra-settings.json").getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.size >= 5)
        for (c in cases) {
            val info = c["info"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.let(::hex)
            val got = ExtraSetting.read(hex(c.getValue("settings").jsonPrimitive.content), info).map { listOf(it.setting.key, it.text) }
            val want = c.getValue("expect").jsonArray.map { r -> r.jsonArray.map { it.jsonPrimitive.content } }
            assertEquals(c.getValue("label").jsonPrimitive.content, want, got)
        }
    }

    /** Max color: Gen 1 clamps to 0..4, Gen 2 (info flags2 0x40) to 0..9 (site yfy.ts). */
    @Test fun maxColorGenerationClamp() {
        fun info(flags2: Int) = byteArrayOf(VendorSub.INFO.toByte(), 0x80.toByte(), 0, 0, 0, 5, 1, flags2.toByte())
        val raw = ByteArray(40) { 0xFF.toByte() }
        raw[0] = VendorSub.SETTINGS.toByte(); raw[3] = 0; raw[27] = 7 // Blue, ten-colour table only
        fun color(flags2: Int) = ExtraSetting.read(raw, info(flags2))
            .first { it.setting == ExtraSetting.MAX_COLOR }.value
        assertEquals(ExtraSetting.Value.Named("Blue"), color(0x40))
        assertEquals(ExtraSetting.Value.Named("Space Gray"), color(0x00)) // out of five-colour range reads as 0
        // Final table (FlyEQ main): 0..9 in order, 6 = Starlight, 7 = Blue.
        assertEquals(listOf("Space Gray", "Silver", "Green", "Sky Blue", "Pink",
            "Midnight", "Starlight", "Blue", "Orange", "Purple"), ExtraSetting.MAX2_COLOR_NAMES)
        raw[27] = 6
        assertEquals(ExtraSetting.Value.Named("Starlight"), color(0x40))
        raw[27] = 3
        assertEquals(ExtraSetting.Value.Named("Sky Blue"), color(0x00))
        assertEquals(9, ExtraSetting.maxColorLimit(info(0x40)))
        assertEquals(4, ExtraSetting.maxColorLimit(info(0x00)))
        assertEquals(4, ExtraSetting.maxColorLimit(null))
        assertEquals(4, ExtraSetting.clampMaxColor(7, info(0x00)))
        assertEquals(7, ExtraSetting.clampMaxColor(7, info(0x40)))
        assertEquals(0, ExtraSetting.clampMaxColor(-1, info(0x40)))
        assertEquals(5, ExtraSetting.MAX_COLOR_NAMES.size)
        assertEquals(10, ExtraSetting.MAX2_COLOR_NAMES.size)
    }

    /**
     * Max colour writes never cross 0..4 <-> 5..9 (upstream FlyEQ): 5..9 only from a current 5..9 on
     * project 0x81 with flags2 bit 6. A picked Max V3 / Gen 1 unit reporting 0..4 cannot write 5..9
     * even when the info flag is set, and a 5..9 unit cannot be written back down. Session refuses
     * via [ExtraSetting.maxColorWriteAllowed]; the contextual guard re-checks the frame at send.
     */
    @Test fun maxColorWriteNeverCrossesTables() {
        fun info(project: Int, flags2: Int) =
            byteArrayOf(VendorSub.INFO.toByte(), project.toByte(), 0, 0, 0, 5, 1, flags2.toByte())
        val gen2 = info(0x81, 0x40)
        // Current 0..4 (Max V3 / Gen 1): stays 0..4 whatever the flag says.
        assertEquals((0..4).toList(), ExtraSetting.maxColorChoices(2, gen2))
        assertTrue(ExtraSetting.maxColorWriteAllowed(2, 4, gen2))
        assertFalse(ExtraSetting.maxColorWriteAllowed(2, 5, gen2))
        assertFalse(ExtraSetting.maxColorWriteAllowed(0, 9, gen2))
        assertTrue(ExtraSetting.maxColorWriteAllowed(0, 4, null))
        // Current 5..9 with project 0x81 + flags2 bit 6: stays 5..9, never back down.
        assertEquals((5..9).toList(), ExtraSetting.maxColorChoices(7, gen2))
        assertTrue(ExtraSetting.maxColorWriteAllowed(7, 9, gen2))
        assertFalse(ExtraSetting.maxColorWriteAllowed(7, 4, gen2))
        assertFalse(ExtraSetting.maxColorWriteAllowed(7, 0, gen2))
        // Current 5..9 without the full proof: nothing writable.
        assertTrue(ExtraSetting.maxColorChoices(7, info(0x80, 0x40)).isEmpty())
        assertTrue(ExtraSetting.maxColorChoices(7, info(0x81, 0x00)).isEmpty())
        assertFalse(ExtraSetting.maxColorWriteAllowed(7, 7, null))
        // Unknown current: band unproven, refuse everything.
        assertTrue(ExtraSetting.maxColorChoices(null, gen2).isEmpty())
        assertTrue(ExtraSetting.maxColorChoices(0xFF, gen2).isEmpty())
        assertFalse(ExtraSetting.maxColorWriteAllowed(null, 0, gen2))
        // Guard with context (what BudsSession.send passes): same refusals on the frame.
        fun frame(v: Int) = RaceFrame.encode(RaceType.COMMAND, 0x2100,
            byteArrayOf(VendorSub.SET.toByte(), 27, 0, 0, v.toByte()))
        assertFalse(OutgoingGuard.check(frame(5), null, null, gen2, 2).allowed)
        assertTrue(OutgoingGuard.check(frame(4), null, null, gen2, 2).allowed)
        assertTrue(OutgoingGuard.check(frame(9), null, null, gen2, 7).allowed)
        assertFalse(OutgoingGuard.check(frame(0), null, null, gen2, 7).allowed)
        assertFalse(OutgoingGuard.check(frame(7), null, null).allowed) // no context: 5..9 unproven
        // Stateless shape check keeps the plain 0..9 allowlist (context lives in Session/guard overload).
        assertTrue(OutgoingGuard.check(frame(9)).allowed)
        assertFalse(OutgoingGuard.check(frame(10)).allowed)
    }

    /** None of these may become writable by accident: their ids stay out of the outgoing allowlist. */
    @Test fun neverWritable() {
        for (s in ExtraSetting.entries.filter { it !in setOf(ExtraSetting.CONNECTION_POPUP, ExtraSetting.HEY_SIRI, ExtraSetting.CASE_CHIME, ExtraSetting.DOUBLE_TAP_LEFT, ExtraSetting.DOUBLE_TAP_RIGHT, ExtraSetting.PRESS_AND_HOLD_LEFT, ExtraSetting.PRESS_AND_HOLD_RIGHT, ExtraSetting.TRIPLE_TAP_LEFT, ExtraSetting.TRIPLE_TAP_RIGHT, ExtraSetting.FIVE_TAPS_LEFT, ExtraSetting.FIVE_TAPS_RIGHT, ExtraSetting.TOUCH_WHILE_WORN, ExtraSetting.IN_EAR_SENSITIVITY_LEFT, ExtraSetting.IN_EAR_SENSITIVITY_RIGHT, ExtraSetting.HEAD_GESTURES, ExtraSetting.MULTIPOINT, ExtraSetting.MULTIPOINT_SWITCHING, ExtraSetting.ADAPTIVE_ANC, ExtraSetting.VIVID_TRANSPARENCY, ExtraSetting.LEFT_RIGHT_ADAPT, ExtraSetting.DIGITAL_CROWN, ExtraSetting.ANC_BUTTON, ExtraSetting.MAX_COLOR) }) { // popup writable since 2026-12-22
            assertNull(s.key, BudsOption.entries.firstOrNull { it.raw == s.index })
            val frame = RaceFrame.encode(RaceType.COMMAND, 0x2100, byteArrayOf(VendorSub.SET.toByte(), s.index.toByte(), 0, 0, 1))
            assertFalse(s.key, OutgoingGuard.check(frame).allowed)
        }
    }
}
