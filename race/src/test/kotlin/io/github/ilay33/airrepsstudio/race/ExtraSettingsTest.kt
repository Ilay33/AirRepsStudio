package io.github.ilay33.airrepsstudio.race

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

    /** None of these may become writable by accident: their ids stay out of the outgoing allowlist. */
    @Test fun neverWritable() {
        for (s in ExtraSetting.entries.filter { it !in setOf(ExtraSetting.CONNECTION_POPUP, ExtraSetting.HEY_SIRI, ExtraSetting.CASE_CHIME, ExtraSetting.DOUBLE_TAP_LEFT, ExtraSetting.DOUBLE_TAP_RIGHT, ExtraSetting.PRESS_AND_HOLD_LEFT, ExtraSetting.PRESS_AND_HOLD_RIGHT, ExtraSetting.TRIPLE_TAP_LEFT, ExtraSetting.TRIPLE_TAP_RIGHT, ExtraSetting.FIVE_TAPS_LEFT, ExtraSetting.FIVE_TAPS_RIGHT, ExtraSetting.TOUCH_WHILE_WORN, ExtraSetting.IN_EAR_SENSITIVITY_LEFT, ExtraSetting.IN_EAR_SENSITIVITY_RIGHT, ExtraSetting.HEAD_GESTURES, ExtraSetting.MULTIPOINT, ExtraSetting.MULTIPOINT_SWITCHING, ExtraSetting.ADAPTIVE_ANC, ExtraSetting.VIVID_TRANSPARENCY) }) { // popup writable since 2026-12-22
            assertNull(s.key, BudsOption.entries.firstOrNull { it.raw == s.index })
            val frame = RaceFrame.encode(RaceType.COMMAND, 0x2100, byteArrayOf(VendorSub.SET.toByte(), s.index.toByte(), 0, 0, 1))
            assertFalse(s.key, OutgoingGuard.check(frame).allowed)
        }
    }
}
