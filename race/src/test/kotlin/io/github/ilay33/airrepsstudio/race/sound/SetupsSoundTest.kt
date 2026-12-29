package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.EQPreset
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Setups + Sound v2.0: share encode/decode round-trips and the Bass/Voice/Treble slider mapping. */
class SetupsSoundTest {

    @Test fun builtinsAreTheFiveSetups() {
        assertEquals(
            listOf("commute", "gym", "sleep", "calls", "quiet-home"),
            ListeningSetups.builtins.map { it.id },
        )
        // Every builtin is already sanitized, so applying/sharing changes nothing.
        for (setup in ListeningSetups.builtins) assertEquals(setup, setup.sanitized)
    }

    @Test fun codeAndLinkRoundTrip() {
        for (setup in ListeningSetups.builtins) {
            assertEquals(setup, ListeningSetups.decode(ListeningSetups.code(setup)))
            assertEquals(setup, ListeningSetups.decode(ListeningSetups.link(setup)))
            assertEquals(setup, ListeningSetups.decode(ListeningSetups.toJson(setup)))
        }
        val custom = ListeningSetup(
            id = "my-setup", name = "My \"Setup\" \\ test",
            noise = NoiseControl.ADAPTIVE, eq = EQPreset.HIFI,
            tone = listOf(1.0, -2.0, 3.0),
            options = mapOf(BudsOption.GAME_MODE to 1, BudsOption.WIND_NOISE to 0),
        )
        assertEquals(custom, ListeningSetups.decode(ListeningSetups.code(custom)))
    }

    @Test fun decodeFindsCodeInsideSharedMessage() {
        val setup = ListeningSetups.builtin("calls")!!
        val message = "Try this setup!\n${ListeningSetups.link(setup)}\n${ListeningSetups.code(setup)}"
        assertEquals(setup, ListeningSetups.decode(message))
        assertEquals(setup, ListeningSetups.decode("  ${ListeningSetups.code(setup)}  "))
    }

    @Test fun decodeRejectsGarbage() {
        assertNull(ListeningSetups.decode(null))
        assertNull(ListeningSetups.decode(""))
        assertNull(ListeningSetups.decode("hello world"))
        assertNull(ListeningSetups.decode("airreps-setup:v1:not!base64!"))
        assertNull(ListeningSetups.decode("{\"v\":2,\"noise\":\"ANC\"}"))
        assertNull(ListeningSetups.decode("{\"v\":1}"))
        assertNull(ListeningSetups.decode("{\"v\":1,\"noise\":\"LOUD\",\"eq\":\"MEGA\"}"))
    }

    @Test fun decodeSanitizesToneAndOptions() {
        val decoded = ListeningSetups.decode(
            "{\"v\":1,\"id\":\"x y!\",\"name\":\"  \",\"noise\":\"ANC\",\"eq\":\"HIFI\"," +
                "\"tone\":[99,-99,2.6,5]," +
                "\"options\":{\"WIND_NOISE\":1,\"ANC_FILTER\":9,\"HEY_SIRI\":1,\"GAME_MODE\":7}}",
        )!!
        assertEquals("xy", decoded.id)
        assertEquals("Setup", decoded.name)
        assertEquals(listOf(6.0, -6.0, 3.0), decoded.tone)
        // Only shareable options with allowed values survive.
        assertEquals(mapOf(BudsOption.WIND_NOISE to 1), decoded.options)
    }

    @Test fun orderedOptionsPutsHeySiriLastAndOffFirst() {
        // Studio 2.5.2 setup plan: in-ear on before Siri on, Siri off first.
        val on = ListeningSetups.orderedOptions(mapOf(
            BudsOption.HEY_SIRI to 1, BudsOption.GAME_MODE to 1,
            BudsOption.WEAR_DETECTION to 1)).map { it.key }
        assertEquals(listOf(BudsOption.GAME_MODE, BudsOption.WEAR_DETECTION,
            BudsOption.HEY_SIRI), on)
        val off = ListeningSetups.orderedOptions(mapOf(
            BudsOption.WEAR_DETECTION to 0, BudsOption.HEY_SIRI to 0)).map { it.key }
        assertEquals(listOf(BudsOption.HEY_SIRI, BudsOption.WEAR_DETECTION), off)
        // No Siri: order is untouched.
        val plain = ListeningSetups.orderedOptions(mapOf(
            BudsOption.GAME_MODE to 1, BudsOption.WIND_NOISE to 0)).map { it.key }
        assertEquals(listOf(BudsOption.GAME_MODE, BudsOption.WIND_NOISE), plain)
    }

    @Test fun sliderToneClampsToThreeWholeDb() {
        assertEquals(listOf(0.0, 0.0, 0.0), SoundSliders.clampTone(emptyList()))
        assertEquals(listOf(6.0, -6.0, 0.0), SoundSliders.clampTone(listOf(42.0, -42.0)))
        assertEquals(listOf(2.0, -1.0, 0.0), SoundSliders.clampTone(listOf(1.6, -1.4, Double.NaN, 5.0)))
    }

    @Test fun sliderMappingMatchesSoundAxesBands() {
        // Flat sliders are ten flat graphic bands.
        val flat = SoundSliders.bands(listOf(0.0, 0.0, 0.0))
        assertEquals(GraphicEQ.frequencies.size, flat.size)
        assertTrue(flat.all { it.gain == 0.0 })
        assertEquals(GraphicEQ.frequencies.toList(), flat.map { it.frequency })

        // Bass lifts only the low bands, voice the presence bands, treble the top.
        val bass = SoundSliders.gains(listOf(6.0, 0.0, 0.0))
        assertTrue(bass[0] > 0.0 && bass[1] > 0.0)
        assertEquals(0.0, bass[6], 0.0)
        assertEquals(0.0, bass[9], 0.0)
        val voice = SoundSliders.gains(listOf(0.0, 6.0, 0.0))
        assertEquals(0.0, voice[0], 0.0)
        assertTrue(voice[6] > voice[5] && voice[6] > voice[7])
        assertEquals(0.0, voice[9], 0.0)
        val treble = SoundSliders.gains(listOf(0.0, 0.0, 6.0))
        assertEquals(0.0, treble[0], 0.0)
        assertTrue(treble[8] > 0.0 && treble[9] > 0.0)

        // The mapping is exactly the existing SoundAxes mapping of the clamped tone.
        val tone = listOf(3.0, -2.0, 4.0)
        assertEquals(SoundAxes.gains(tone), SoundSliders.gains(tone))
        assertEquals(SoundAxes.bands(tone), SoundSliders.bands(tone))
        assertEquals(SoundAxes.gains(listOf(6.0, 0.0, 0.0)), SoundSliders.gains(listOf(99.0, 0.0, 0.0)))
    }

    @Test fun sliderFractionRoundTrips() {
        assertEquals(0.0, SoundSliders.dbToFraction(-6.0).toDouble(), 0.0)
        assertEquals(0.5, SoundSliders.dbToFraction(0.0).toDouble(), 0.0)
        assertEquals(1.0, SoundSliders.dbToFraction(6.0).toDouble(), 0.0)
        assertEquals(1.0, SoundSliders.dbToFraction(99.0).toDouble(), 0.0)
        for (db in -6..6) {
            assertEquals(db.toDouble(), SoundSliders.fractionToDb(SoundSliders.dbToFraction(db.toDouble())), 0.0)
        }
        assertEquals(-6.0, SoundSliders.fractionToDb(-1f), 0.0)
        assertEquals(6.0, SoundSliders.fractionToDb(2f), 0.0)
        assertEquals(0.0, SoundSliders.fractionToDb(Float.NaN), 0.0)
    }

    @Test fun readyMadeSoundsAreInRange() {
        assertEquals(
            listOf("balanced", "warm", "bright", "voice", "bass", "soft"),
            SoundSliders.readyMade.map { it.id },
        )
        for (sound in SoundSliders.readyMade) {
            assertEquals(sound.tone, SoundSliders.clampTone(sound.tone))
            assertFalse(sound.id.isBlank())
        }
        assertEquals(listOf(0.0, 0.0, 0.0), SoundSliders.readySound("balanced")!!.tone)
        assertNull(SoundSliders.readySound("nope"))
    }
}
