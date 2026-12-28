package io.github.ilay33.airrepsstudio.race.protocol

/** Bounded retry schedule for an interrupted Bluetooth control link. */
class ReconnectBackoff(
    private val initialMillis: Long = 2_000,
    private val maximumMillis: Long = 15_000,
) {
    init {
        require(initialMillis > 0)
        require(maximumMillis >= initialMillis)
    }

    private var nextMillis = initialMillis

    /** Return this delay, then grow the next delay up to [maximumMillis]. */
    fun nextDelayMillis(): Long = nextMillis.also {
        nextMillis = (nextMillis * 2).coerceAtMost(maximumMillis)
    }

    /** A successful link starts a fresh retry sequence. */
    fun reset() {
        nextMillis = initialMillis
    }
}
