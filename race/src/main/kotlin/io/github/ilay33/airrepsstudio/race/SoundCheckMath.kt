package io.github.ilay33.airrepsstudio.race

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
}
