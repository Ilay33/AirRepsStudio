package io.github.janhurn9400.flyeq.race

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionFoundationTest {
    @Test fun serializesAndWritesThroughSimulator() = runTest {
        val transport = SimulatedTransport()
        val manager = EarbudSessionManager(transport, backgroundScope)
        manager.connect(EarbudDevice("hash", "Demo earbuds", TransportKind.SIMULATED))
        val first = async { manager.execute(SessionCommand("read", CommandTier.READ_ONLY, byteArrayOf(1))) }
        val second = async { manager.execute(SessionCommand("set", CommandTier.REVERSIBLE, byteArrayOf(2))) }
        first.await(); second.await()
        assertEquals(listOf(1, 2), transport.written.map { it.single().toInt() })
    }

    @Test fun rejectsDangerousAndMismatchedTransport() = runTest {
        val transport = SimulatedTransport()
        val manager = EarbudSessionManager(transport, backgroundScope)
        assertFalse(runCatching { manager.connect(EarbudDevice("hash", "Demo", TransportKind.BLE_GATT)) }.isSuccess)
        manager.connect(EarbudDevice("hash", "Demo", TransportKind.SIMULATED))
        assertFalse(runCatching { manager.execute(SessionCommand("erase", CommandTier.DANGEROUS, byteArrayOf(0))) }.isSuccess)
        assertEquals(0, transport.written.size)
    }
}
