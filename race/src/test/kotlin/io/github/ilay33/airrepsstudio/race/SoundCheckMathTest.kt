package io.github.ilay33.airrepsstudio.race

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
}
