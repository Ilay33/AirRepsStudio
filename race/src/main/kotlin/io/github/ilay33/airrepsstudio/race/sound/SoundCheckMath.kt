package io.github.ilay33.airrepsstudio.race.sound

import kotlin.math.pow

/** Local-only acoustic bench helpers, matching AirReps Studio's browser `audioBench.ts`. */
object SoundCheckMath {
    const val SAFE_MAX_GAIN = 0.35
    const val SWEEP_MIN_HZ = 20.0
    const val SWEEP_MAX_HZ = 20_000.0

    /** UI value 0..1 mapped through Studio's perceptual taper and hard linear gain ceiling. */
    fun volumeToSafeGain(volume: Double): Double {
        if (!volume.isFinite() || volume <= 0.0) return 0.0
        return minOf(SAFE_MAX_GAIN, volume.coerceIn(0.0, 1.0).pow(1.8) * SAFE_MAX_GAIN)
    }

    /** Logarithmic sweep mapping used by Studio; values outside the range are clamped. */
    fun sweepProgressToHz(progress: Double): Double {
        val p = if (progress.isFinite()) progress.coerceIn(0.0, 1.0) else 0.0
        return SWEEP_MIN_HZ * (SWEEP_MAX_HZ / SWEEP_MIN_HZ).pow(p)
    }

    fun hzToSweepProgress(hz: Double): Double {
        if (!hz.isFinite()) return 0.0
        return (kotlin.math.ln(hz.coerceIn(SWEEP_MIN_HZ, SWEEP_MAX_HZ) / SWEEP_MIN_HZ) /
            kotlin.math.ln(SWEEP_MAX_HZ / SWEEP_MIN_HZ)).coerceIn(0.0, 1.0)
    }

    const val SWEEP_DURATION_SEC = 12.0
    const val DEFAULT_VOLUME = 0.5

    /** Equal-power stereo pan gains (Web Audio StereoPanner law): pan -1..1 -> (left, right). */
    fun panGains(pan: Double): Pair<Double, Double> {
        val p = if (pan.isFinite()) pan.coerceIn(-1.0, 1.0) else 0.0
        val angle = (p + 1.0) * kotlin.math.PI / 4.0
        return kotlin.math.cos(angle) to kotlin.math.sin(angle)
    }

    /**
     * Live EQ reference loop, matching Studio's `audioBench.ts`: 2-bar,
     * 32-step (16th-note) groove at 104 BPM. Bass C2 -> Ab1 -> F1 -> G1,
     * electric-piano chords and bell plucks; null = rest on that step.
     */
    const val REF_BPM = 104
    const val REF_STEPS = 32
    const val REF_STEP_SEC = 60.0 / REF_BPM / 4.0

    val REF_BASS_HZ: List<Double?> = listOf(
        65.41, null, null, 65.41, null, null, 77.78, null,
        51.91, null, null, 51.91, null, null, 58.27, null,
        43.65, null, null, 43.65, null, null, 51.91, null,
        49.0, null, null, 49.0, null, 58.27, 65.41, null,
    )

    /** Chord tones by step: Cm9, Abmaj9, Fm9, G9sus4. */
    val REF_CHORDS: Map<Int, List<Double>> = mapOf(
        0 to listOf(261.63, 311.13, 392.0, 466.16, 587.33),
        8 to listOf(207.65, 261.63, 311.13, 392.0, 466.16),
        16 to listOf(174.61, 207.65, 261.63, 311.13, 392.0),
        24 to listOf(196.0, 261.63, 293.66, 349.23, 440.0),
    )

    val REF_PLUCK_HZ: List<Double?> = listOf(
        null, null, 1174.66, null, null, 1046.5, null, null,
        null, null, 932.33, null, null, 783.99, null, null,
        null, null, 1046.5, null, null, 932.33, null, null,
        null, null, 880.0, null, 1046.5, null, 1174.66, null,
    )
}
