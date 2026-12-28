package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.EQPreset

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How closely one EQ matches another, as a percentage for the match chips in the EQ list, the gallery and the
 * import preview. Additive companion to [SoundMatch]: that one ranks by shape distance to the user's own sound,
 * this one answers "how close is this preset to the EQ playing now" on a 0–100 scale.
 *
 * Both curves are compared as heard — the bands on top of their factory tuning — sampled as a magnitude response
 * at [SoundMatch.frequencies] (40 log-spaced points, 30 Hz–16 kHz), so band frequency, gain, Q, shelf kind and
 * base tuning all count, not just the raw gain numbers. Unlike [SoundMatch.distance] the mean level is not
 * removed: a curve that is the same shape but louder everywhere is not identical, so it scores below 100.
 *
 * Formula: `percent = round(100 * (1 - rmsDb / MAX_RMS_DB))`, clamped to 0..100, where `rmsDb` is the root mean
 * square of the response difference in dB. Identical curves are 100, a 1.5 dB RMS difference ([SoundMatch.CLOSE])
 * is 88, 3 dB is 75, 6 dB is 50, and anything at or beyond [MAX_RMS_DB] is 0.
 */
object EqMatch {
    /** RMS response difference (dB) at and beyond which two curves count as not matching at all (0%). */
    const val MAX_RMS_DB = 12.0

    /** Match percentage for an RMS difference in dB; null for NaN or a negative input, 0 for +infinity. */
    fun percentFromRmsDb(rmsDb: Double): Int? = when {
        rmsDb.isNaN() || rmsDb < 0.0 -> null
        rmsDb >= MAX_RMS_DB -> 0
        else -> (100.0 * (1.0 - rmsDb / MAX_RMS_DB)).roundToInt().coerceIn(0, 100)
    }

    /** Root mean square of the difference of two responses in dB; null when they cannot be compared. */
    fun rmsDb(a: DoubleArray, b: DoubleArray): Double? {
        if (a.isEmpty() || a.size != b.size) return null
        var sum = 0.0
        for (i in a.indices) {
            if (!a[i].isFinite() || !b[i].isFinite()) return null
            val d = a[i] - b[i]
            sum += d * d
        }
        return sqrt(sum / a.size)
    }

    /** Match percentage between two responses sampled at the same frequencies; null when they cannot be compared. */
    fun percent(a: DoubleArray, b: DoubleArray): Int? = rmsDb(a, b)?.let(::percentFromRmsDb)

    /**
     * An EQ as heard at [SoundMatch.frequencies]: its bands on top of its factory tuning (null base = the bands
     * alone). Null when the base tuning has not been read from the buds, so the heard curve is unknown.
     */
    fun response(sound: SoundMatch.Sound, stock: Map<EQPreset, StockCurve>): DoubleArray? {
        val own = AirohaPEQ.responseDB(sound.bands, SoundMatch.frequencies)
        val base = sound.base ?: return own
        val curve = stock[base]?.responseDB(SoundMatch.frequencies) ?: return null
        return DoubleArray(own.size) { own[it] + curve[it] }
    }

    /**
     * Match percentage between two EQs as heard. Without the factory tunings only the same base compares (the
     * bands alone, since the shared base cancels out), else null — the chip is then simply not shown.
     */
    fun percent(current: SoundMatch.Sound, candidate: SoundMatch.Sound, stock: Map<EQPreset, StockCurve>): Int? {
        val a = response(current, stock)
        val b = response(candidate, stock)
        if (a != null && b != null) return percent(a, b)
        if (current.base != candidate.base) return null
        return percent(
            AirohaPEQ.responseDB(current.bands, SoundMatch.frequencies),
            AirohaPEQ.responseDB(candidate.bands, SoundMatch.frequencies),
        )
    }

    /** Match percentage of a candidate EQ against a current curve already sampled as a response (e.g. a factory preset). */
    fun percent(currentResponse: DoubleArray, candidate: SoundMatch.Sound, stock: Map<EQPreset, StockCurve>): Int? =
        response(candidate, stock)?.let { percent(currentResponse, it) }

    /** Match percentage of a candidate already sampled as a response (e.g. a factory preset) against the current EQ. */
    fun percent(current: SoundMatch.Sound, candidateResponse: DoubleArray, stock: Map<EQPreset, StockCurve>): Int? =
        response(current, stock)?.let { percent(it, candidateResponse) }
}
