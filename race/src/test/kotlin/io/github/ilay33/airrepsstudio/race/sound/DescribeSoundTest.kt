package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.EQPreset

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DescribeSoundTest {
    private fun intent(text: String, region: DescribeRegion) =
        DescribeSound.parse(text).intents.firstOrNull { it.region == region }

    @Test fun tooMuchBassCutsBass() {
        val r = DescribeSound.parse("too much bass")
        assertTrue(r.understood)
        assertEquals(-3.0, intent("too much bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        val eq = r.applyTo(CustomEQ.new("A"))
        assertEquals(EQMode.GRAPHIC, eq.mode)
        assertTrue(eq.bands[0].gain < 0)
        assertTrue(eq.bands[9].gain == 0.0)
    }

    @Test fun vocalsShrillCutsPresenceNotBoostsVocals() {
        val r = DescribeSound.parse("vocals are shrill")
        assertNull(intent("vocals are shrill", DescribeRegion.VOCALS))
        assertTrue(intent("vocals are shrill", DescribeRegion.SHRILL)!!.deltaDb < 0)
        val eq = r.applyTo(CustomEQ.new("A"))
        assertTrue(eq.bands[7].gain < eq.bands[5].gain)
    }

    @Test fun pureVoiceBaseWithLessShrill() {
        val r = DescribeSound.parse("I like Pure Voice but less shrill")
        assertEquals(EQPreset.PURE_VOICE, r.basePreset)
        assertTrue(intent("I like Pure Voice but less shrill", DescribeRegion.SHRILL)!!.deltaDb < 0)
        val eq = r.applyTo(CustomEQ.new("A", EQPreset.HIFI))
        assertEquals(EQPreset.PURE_VOICE, eq.base)
        assertTrue(eq.bands[0].gain == 0.0) // flat on the named base, only the shrill cut
        assertTrue(eq.bands[7].gain < 0)
    }

    @Test fun modelPresetNamesResolve() {
        // On the Max V3, raw 2 is called "Pure Voice".
        val names = mapOf(EQPreset.SL_EQ to "Z EQ", EQPreset.PURE_VOICE to "Ultra Bass", EQPreset.ELECTRIC_SOUND to "Pure Voice")
        assertEquals(EQPreset.ELECTRIC_SOUND, DescribeSound.parse("like Pure Voice, less shrill", names).basePreset)
    }

    @Test fun moreAndSlightAndHebrewGerman() {
        assertTrue(intent("more punch", DescribeRegion.PUNCH)!!.deltaDb > 0)
        assertEquals(1.5, intent("a bit more treble", DescribeRegion.TREBLE)!!.deltaDb, 0.0)
        assertTrue(intent("יותר מדי באס", DescribeRegion.BASS)!!.deltaDb < 0)
        assertTrue(intent("קולות צורמים", DescribeRegion.SHRILL)!!.deltaDb < 0)
        assertTrue(intent("zu viel Bass", DescribeRegion.BASS)!!.deltaDb < 0)
        assertTrue(intent("weniger schrill", DescribeRegion.SHRILL)!!.deltaDb < 0)
    }

    @Test fun strengthScalesAndUnknownIsNotUnderstood() {
        val base = CustomEQ.new("A")
        val gentle = DescribeSound.parse("more bass").applyTo(base, 0.6)
        val strong = DescribeSound.parse("more bass").applyTo(base, 1.5)
        assertTrue(gentle.bands[0].gain in 0.1..2.9)
        assertTrue(strong.bands[0].gain > gentle.bands[0].gain)
        assertFalse(DescribeSound.parse("hello there").understood)
    }

    @Test fun tinyAmountSitsUnderSlightAndExistingMagnitudesStay() {
        // Existing scale kept: slight 1.5, default 3, strong 4.5; tiny is the new step under slight.
        assertEquals(1.0, intent("a tiny bit more bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(DescribeIntensity.TINY, intent("a tiny bit more bass", DescribeRegion.BASS)!!.intensity)
        assertEquals(1.5, intent("a bit more bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(3.0, intent("more bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(4.5, intent("a lot more bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(-1.0, intent("einen Hauch weniger Bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(1.0, intent("ganz leicht mehr Bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(1.0, intent("טיפה יותר באס", DescribeRegion.BASS)!!.deltaDb, 0.0)
    }

    @Test fun amountPhrasesWholeWordLongestWinsPerClause() {
        // "quite a bit" (moderate) beats the "a bit" inside it; "leicht" is not in "vielleicht".
        assertEquals(3.0, intent("quite a bit more bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(3.0, intent("vielleicht mehr Bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(1.5, intent("ein bisschen mehr Bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(-1.5, intent("a bitt less vocals", DescribeRegion.VOCALS)!!.deltaDb, 0.0)
        assertEquals(4.5, intent("alot more bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        // Each clause has its own amount.
        val r = DescribeSound.parse("a bit more bass and a lot less treble")
        assertEquals(1.5, r.intents.first { it.region == DescribeRegion.BASS }.deltaDb, 0.0)
        assertEquals(-4.5, r.intents.first { it.region == DescribeRegion.TREBLE }.deltaDb, 0.0)
    }

    @Test fun gentleDowngradesToSubtleButTinyStaysTiny() {
        val gentle = intent("a lot more bass gently", DescribeRegion.BASS)!!
        assertEquals(1.5, gentle.deltaDb, 0.0)
        assertTrue(gentle.gentle)
        assertEquals(1.5, intent("more bass, not too much", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(1.5, intent("mehr Bass, ohne zu übertreiben", DescribeRegion.BASS)!!.deltaDb, 0.0)
        assertEquals(1.0, intent("very gently more bass", DescribeRegion.BASS)!!.deltaDb, 0.0)
        // "not so shrill" softens the complaint one notch.
        assertEquals(-1.5, intent("not so shrill", DescribeRegion.SHRILL)!!.deltaDb, 0.0)
    }

    @Test fun wishWithoutDirectionAsksMoreOrLess() {
        val asked = DescribeSound.parse("a subtle change to the bass")
        assertEquals(DescribeRegion.BASS, asked.asksDirection)
        assertTrue(asked.intents.isEmpty())
        assertFalse(asked.understood)
        // The answer re-parses the same wish that way, keeping its amount.
        assertEquals(1.5, DescribeSound.parse("a subtle change to the bass", assuming = DescribeDirection.MORE)
            .intents.first().deltaDb, 0.0)
        assertEquals(-1.5, DescribeSound.parse("a subtle change to the bass", assuming = DescribeDirection.LESS)
            .intents.first().deltaDb, 0.0)
        assertEquals(DescribeRegion.TREBLE, DescribeSound.parse("die Höhen ändern").asksDirection)
        assertEquals(DescribeRegion.BASS, DescribeSound.parse("שינוי קטן לבאס").asksDirection)
        // A bare noun still reads as wanting more, and a concrete wish never asks.
        assertNull(DescribeSound.parse("bass").asksDirection)
        assertNull(DescribeSound.parse("more bass").asksDirection)
        assertNull(DescribeSound.parse("hello there").asksDirection)
    }

    @Test fun newBoostAndReduceCues() {
        assertTrue(intent("turn the bass up", DescribeRegion.BASS)!!.deltaDb > 0)
        assertTrue(intent("turn the treble down", DescribeRegion.TREBLE)!!.deltaDb < 0)
        assertTrue(intent("dreh die Höhen runter", DescribeRegion.TREBLE)!!.deltaDb < 0)
        assertTrue(intent("louder vocals", DescribeRegion.VOCALS)!!.deltaDb > 0)
        assertTrue(intent("quieter vocals", DescribeRegion.VOCALS)!!.deltaDb < 0)
        assertTrue(intent("tame the treble", DescribeRegion.TREBLE)!!.deltaDb < 0)
        assertTrue(intent("Bass rauf", DescribeRegion.BASS)!!.deltaDb > 0)
        assertTrue(intent("Höhen leiser", DescribeRegion.TREBLE)!!.deltaDb < 0)
    }

    @Test fun harshSSoundsIsOneChangeWithCueSpans() {
        val text = "a bit more bass, less harsh S sounds"
        val r = DescribeSound.parse(text)
        assertEquals(2, r.intents.size)
        val shrill = r.intents.first { it.region == DescribeRegion.SHRILL }
        assertEquals(-3.0, shrill.deltaDb, 0.0)
        fun words(intent: DescribeIntent) =
            (intent.cues + listOfNotNull(intent.span)).map { text.substring(it.start, it.start + it.length) }
        assertEquals(listOf("a bit", "more", "bass"), words(r.intents.first { it.region == DescribeRegion.BASS }))
        assertEquals(listOf("less", "harsh S sounds"), words(shrill))
        // "the s" inside "the sound" is not sibilance.
        assertNull(intent("the sound is dull", DescribeRegion.SHRILL))
        assertTrue(intent("the sound is dull", DescribeRegion.DULL)!!.deltaDb > 0)
    }

    @Test fun exactGainStepsClampsAndText() {
        assertEquals(3.5, GraphicGain.exact(3.54), 0.0)
        assertEquals(12.0, GraphicGain.exact(99.0), 0.0)
        assertEquals(-12.0, GraphicGain.exact(-99.0), 0.0)
        assertEquals("+3.5", GraphicGain.text(3.5))
        assertEquals("−2.0", GraphicGain.text(-2.0))
        assertEquals("0.0", GraphicGain.text(0.0))
        assertEquals(4.5, GraphicGain.parse("+4,5")!!, 0.0)
        assertNull(GraphicGain.parse("loud"))
        // An exact graphic EQ stays graphic through sanitizing (no flip to parametric).
        val eq = CustomEQ(name = "A", bands = GraphicEQ.bands(listOf(3.5)), mode = EQMode.GRAPHIC).sanitized
        assertEquals(EQMode.GRAPHIC, eq.mode)
        assertEquals(3.5, eq.bands[0].gain, 0.0)
    }

    @Test fun adaptOnlyAcrossMaxAndPro2() {
        fun preset(model: String?, device: String) = SharedPreset(
            name = "X", base = 0, curve = SharedPreset.Curve.Graphic(listOf(6, 6, 0, 0, 0, 0, 0, 0, 0, 0)),
            origin = SharedPreset.Origin(device, null, model),
        )
        val forMax = preset("tb-max-v3", "Max V3 TB")
        assertTrue(PresetAdapt.applies(forMax, "tb-pro2-v5.3"))
        assertFalse(PresetAdapt.applies(forMax, "tb-max-v3"))
        assertFalse(PresetAdapt.applies(forMax, "tb-pro3-v7"))
        assertFalse(PresetAdapt.applies(preset(null, "Pro 3 V7 TB"), "tb-pro2-v5.3"))
        // Origin device name alone is enough when the model id is missing.
        assertTrue(PresetAdapt.applies(preset(null, "Max V3 TB"), "tb-pro2-v5.3"))

        val adapted = PresetAdapt.adapted(forMax, "tb-pro2-v5.3", "(adapted)")
        assertEquals("X (adapted)", adapted.name)
        val bands = (adapted.curve as SharedPreset.Curve.Parametric).bands
        assertEquals(10, bands.size)
        // 6 dB pulled in (x0.9) plus the Max->Pro sub-bass estimate (+1.5 at 32 Hz).
        assertEquals(6.9, bands[0].gain, 0.001)
        assertTrue(bands.all { it.gain in -12.0..12.0 })
        // Reverse move negates the tilt; same-model is untouched.
        val back = PresetAdapt.adapted(preset("tb-pro2-v5.3", "Pro 2 V5.3 TB"), "tb-max-v3")
        assertEquals(3.9, (back.curve as SharedPreset.Curve.Parametric).bands[0].gain, 0.001)
        assertEquals(forMax, PresetAdapt.adapted(forMax, "tb-max-v3"))
    }
}
