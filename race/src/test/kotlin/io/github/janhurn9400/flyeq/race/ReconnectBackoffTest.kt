package io.github.janhurn9400.flyeq.race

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
}
