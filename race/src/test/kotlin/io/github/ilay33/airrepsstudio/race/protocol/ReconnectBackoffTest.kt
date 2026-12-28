package io.github.ilay33.airrepsstudio.race.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectBackoffTest {
    @Test fun retryDelayGrowsAndCaps() {
        val backoff = ReconnectBackoff(initialMillis = 2_000, maximumMillis = 15_000)

        assertEquals(2_000, backoff.nextDelayMillis())
        assertEquals(4_000, backoff.nextDelayMillis())
        assertEquals(8_000, backoff.nextDelayMillis())
        assertEquals(15_000, backoff.nextDelayMillis())
        assertEquals(15_000, backoff.nextDelayMillis())
    }

    @Test fun successfulReconnectResetsRetryDelay() {
        val backoff = ReconnectBackoff(initialMillis = 2_000, maximumMillis = 15_000)
        repeat(4) { backoff.nextDelayMillis() }

        backoff.reset()

        assertEquals(2_000, backoff.nextDelayMillis())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveInitialDelay() {
        ReconnectBackoff(initialMillis = 0, maximumMillis = 15_000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMaximumBelowInitialDelay() {
        ReconnectBackoff(initialMillis = 5_000, maximumMillis = 2_000)
    }

    @Test fun equalInitialAndMaximumStaysConstant() {
        val backoff = ReconnectBackoff(initialMillis = 3_000, maximumMillis = 3_000)

        assertEquals(3_000, backoff.nextDelayMillis())
        assertEquals(3_000, backoff.nextDelayMillis())
    }
}
