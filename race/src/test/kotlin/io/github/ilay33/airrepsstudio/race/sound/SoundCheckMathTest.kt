package io.github.ilay33.airrepsstudio.race.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundCheckMathTest {
    @Test fun volumeCannotExceedStudioSafetyCeiling() {
        assertEquals(0.0, SoundCheckMath.volumeToSafeGain(Double.NaN), 0.0)
        assertEquals(0.0, SoundCheckMath.volumeToSafeGain(-1.0), 0.0)
        assertTrue(SoundCheckMath.volumeToSafeGain(0.5) in 0.0..SoundCheckMath.SAFE_MAX_GAIN)
        assertEquals(SoundCheckMath.SAFE_MAX_GAIN, SoundCheckMath.volumeToSafeGain(1.0), 0.0)
        assertEquals(SoundCheckMath.SAFE_MAX_GAIN, SoundCheckMath.volumeToSafeGain(10.0), 0.0)
    }

    @Test fun logarithmicSweepMapsEndpointsAndRoundTrips() {
        assertEquals(20.0, SoundCheckMath.sweepProgressToHz(0.0), 0.0)
        assertEquals(20_000.0, SoundCheckMath.sweepProgressToHz(1.0), 0.0001)
        for (hz in listOf(20.0, 40.0, 100.0, 1_000.0, 10_000.0, 20_000.0)) {
            assertEquals(hz, SoundCheckMath.sweepProgressToHz(SoundCheckMath.hzToSweepProgress(hz)), 0.0001)
        }
    }

    @Test fun referenceLoopMatchesStudio104BpmTables() {
        assertEquals(104, SoundCheckMath.REF_BPM)
        assertEquals(32, SoundCheckMath.REF_STEPS)
        assertEquals(60.0 / 104 / 4, SoundCheckMath.REF_STEP_SEC, 1e-12)
        assertEquals(32, SoundCheckMath.REF_BASS_HZ.size)
        assertEquals(32, SoundCheckMath.REF_PLUCK_HZ.size)
        assertEquals(setOf(0, 8, 16, 24), SoundCheckMath.REF_CHORDS.keys)
        assertTrue(SoundCheckMath.REF_CHORDS.values.all { it.size == 5 })
    }

    @Test fun panGainsAreHardAtEdgesAndEqualAtCenter() {
        val (ll, lr) = SoundCheckMath.panGains(-1.0)
        assertEquals(1.0, ll, 1e-9); assertEquals(0.0, lr, 1e-9)
        val (rl, rr) = SoundCheckMath.panGains(1.0)
        assertEquals(0.0, rl, 1e-9); assertEquals(1.0, rr, 1e-9)
        val (cl, cr) = SoundCheckMath.panGains(0.0)
        assertEquals(cl, cr, 1e-9)
        assertEquals(cl, SoundCheckMath.panGains(Double.NaN).first, 1e-9)
    }
}
