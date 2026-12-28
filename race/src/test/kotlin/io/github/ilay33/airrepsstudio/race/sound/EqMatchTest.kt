package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.EQPreset

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The match-% chips: identical is 100, far is 0, and unknown factory tunings compare only on the same base. */
class EqMatchTest {
    private fun flat(db: Double) = DoubleArray(SoundMatch.frequencies.size) { db }

    @Test fun identicalIs100AndFarIs0() {
        assertEquals(100, EqMatch.percent(flat(0.0), flat(0.0)))
        assertEquals(100, EqMatch.percent(flat(3.0), flat(3.0)))
        assertEquals(0, EqMatch.percent(flat(0.0), flat(EqMatch.MAX_RMS_DB)))
        assertEquals(0, EqMatch.percent(flat(0.0), flat(20.0)))
        assertEquals(0, EqMatch.percent(flat(-12.0), flat(12.0)))
    }

    @Test fun linearInRmsDb() {
        // A constant offset is its own RMS difference; level counts, the mean is not removed.
        assertEquals(88, EqMatch.percent(flat(0.0), flat(SoundMatch.CLOSE))) // 1.5 dB -> 87.5 -> 88
        assertEquals(75, EqMatch.percent(flat(0.0), flat(3.0)))
        assertEquals(50, EqMatch.percent(flat(0.0), flat(6.0)))
        assertEquals(50, EqMatch.percent(flat(6.0), flat(0.0))) // symmetric
        assertEquals(100, EqMatch.percentFromRmsDb(0.0))
        assertEquals(0, EqMatch.percentFromRmsDb(Double.POSITIVE_INFINITY))
    }

    @Test fun incomparableIsNull() {
        assertNull(EqMatch.percent(doubleArrayOf(), doubleArrayOf()))
        assertNull(EqMatch.percent(flat(0.0), doubleArrayOf(0.0, 1.0)))
        assertNull(EqMatch.percent(flat(0.0), flat(Double.NaN)))
        assertNull(EqMatch.percentFromRmsDb(Double.NaN))
        assertNull(EqMatch.percentFromRmsDb(-1.0))
    }

    @Test fun bandsCompareAsHeard() {
        val bass = listOf(PEQBand(100.0, 6.0, 0.8))
        val flatBands = GraphicEQ.bands(emptyList())
        assertEquals(100, EqMatch.percent(SoundMatch.Sound(bass, null), SoundMatch.Sound(bass, null), emptyMap()))
        assertEquals(100, EqMatch.percent(SoundMatch.Sound(flatBands, null), SoundMatch.Sound(emptyList(), null), emptyMap()))
        val vsFlat = EqMatch.percent(SoundMatch.Sound(flatBands, null), SoundMatch.Sound(bass, null), emptyMap())!!
        assertTrue(vsFlat in 1..99)
        // A stronger version of the same band is farther from flat than a weaker one.
        val weak = EqMatch.percent(SoundMatch.Sound(emptyList(), null), SoundMatch.Sound(listOf(PEQBand(100.0, 2.0, 0.8)), null), emptyMap())!!
        assertTrue(weak > vsFlat)
    }

    @Test fun unknownTuningOnlyComparesOnSameBase() {
        val bass = listOf(PEQBand(100.0, 5.0, 0.8))
        // Same base, tuning not read yet: the shared base cancels, identical bands are still 100.
        assertEquals(100, EqMatch.percent(SoundMatch.Sound(bass, EQPreset.SL_EQ), SoundMatch.Sound(bass, EQPreset.SL_EQ), emptyMap()))
        // Different bases without the tunings: unknown, no chip.
        assertNull(EqMatch.percent(SoundMatch.Sound(bass, EQPreset.SL_EQ), SoundMatch.Sound(bass, EQPreset.HIFI), emptyMap()))
        assertNull(EqMatch.percent(SoundMatch.Sound(bass, null), SoundMatch.Sound(bass, EQPreset.SL_EQ), emptyMap()))
        assertNull(EqMatch.response(SoundMatch.Sound(bass, EQPreset.SL_EQ), emptyMap()))
    }

    @Test fun responseOverloads() {
        val bass = SoundMatch.Sound(listOf(PEQBand(100.0, 5.0, 0.8)), null)
        val heard = EqMatch.response(bass, emptyMap())!!
        assertEquals(SoundMatch.frequencies.size, heard.size)
        assertEquals(100, EqMatch.percent(heard, bass, emptyMap()))
        assertEquals(100, EqMatch.percent(bass, heard, emptyMap()))
        assertNull(EqMatch.percent(flat(0.0), SoundMatch.Sound(bass.bands, EQPreset.SL_EQ), emptyMap()))
    }
}
