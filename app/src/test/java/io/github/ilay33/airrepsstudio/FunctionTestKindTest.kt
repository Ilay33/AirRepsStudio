package io.github.ilay33.airrepsstudio

import io.github.ilay33.airrepsstudio.race.protocol.EQPreset
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Swipe-to-confirm classification (FlyEQ 0.9.20): only steps that write to the earbuds need the swipe. */
class FunctionTestKindTest {
    @Test fun readAndWatchStepsDoNotWrite() {
        assertFalse(FunctionTest.Kind.Battery.writesToBuds)
        assertFalse(FunctionTest.Kind.TouchNoise.writesToBuds)
        assertFalse(FunctionTest.Kind.CaseLid.writesToBuds)
    }

    @Test fun writeStepsNeedSwipeConfirm() {
        assertTrue(FunctionTest.Kind.Noise(NoiseControl.ANC).writesToBuds)
        assertTrue(FunctionTest.Kind.Preset(EQPreset.SL_EQ).writesToBuds)
        assertTrue(FunctionTest.Kind.CustomEQ.writesToBuds)
        assertTrue(FunctionTest.Kind.EqGroups.writesToBuds)
        assertTrue(FunctionTest.Kind.SlotSave.writesToBuds)
        // Options toggles every shown option and back, so it writes too.
        assertTrue(FunctionTest.Kind.Options.writesToBuds)
    }
}
