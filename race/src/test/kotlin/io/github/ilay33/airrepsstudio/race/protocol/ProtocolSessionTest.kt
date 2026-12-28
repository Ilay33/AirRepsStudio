package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.device.DemoBuds

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProtocolSessionTest {
    private class ProbeTransport(private val demo: DemoBuds) : EarbudTransport, ReadOnlyProtocolChannelProvider {
        override val activeAddress = "AA:BB:CC:DD:EE:FF"
        val raceWrites get() = demo.written
        var opened = 0
        val services = mutableListOf<String>()
        val probeWrites = mutableListOf<ByteArray>()
        var firstWriteGate: CompletableDeferred<Unit>? = null
        var reply: (ByteArray) -> ByteArray? = { null }
        override val isReady get() = demo.isReady
        override fun attach(listener: EarbudTransport.Listener) = demo.attach(listener)
        override fun write(frame: ByteArray) = demo.write(frame)
        override suspend fun openReadOnlyChannel(address: String, serviceUuid: String): ReadOnlyProtocolChannel {
            opened++
            assertEquals(activeAddress, address)
            services += serviceUuid
            return object : ReadOnlyProtocolChannel {
                private var next: ByteArray? = null
                override suspend fun write(frame: ByteArray) {
                    probeWrites += frame.copyOf()
                    firstWriteGate?.let { gate -> firstWriteGate = null; gate.await() }
                    next = reply(frame)
                }
                override suspend fun read(timeoutMillis: Long): ByteArray? = next.also { next = null }
                override fun close() = Unit
            }
        }
    }

    private fun TestScope.make(chip: String = "AB1562AE_HR"): Pair<BudsSession, ProbeTransport> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val demo = DemoBuds(scope, replyDelayMillis = 1, chipName = chip)
        val transport = ProbeTransport(demo)
        val session = BudsSession(transport, scope, keepAliveMillis = 0, requestTimeoutMillis = 300, compute = dispatcher)
        return session to transport
    }

    @Test fun huilianRequiresBothPositiveServiceIdentifiersBeforeOpeningChannel() = runTest {
        val (session, transport) = make()
        val spp = listOf(Huilian.SPP_UUID)
        assertFalse(Huilian.looksLikeHuilian(spp))
        runCatching { session.probeHuilian(transport.activeAddress, spp) }
        assertEquals(0, transport.opened)
        assertTrue(transport.probeWrites.isEmpty())
    }

    @Test fun huilianProbeSendsOnlyAllowlistedReadsAndMatchesReplyCommand() = runTest {
        val (session, transport) = make()
        transport.reply = { frame ->
            val cmd = frame[1].toInt() and 0xff
            // Wrong command first; ReplyReader must ignore it and find the matching response.
            byteArrayOf(0xC0.toByte(), 0x7E, 1, 9, 0xC0.toByte(), cmd.toByte(), 1, cmd.toByte())
        }
        val ids = listOf(Huilian.SPP_UUID, Huilian.AAP_UUID)
        val answers = session.probeHuilian(transport.activeAddress, ids)
        assertEquals(Huilian.allProbeReads.size, answers.size)
        assertTrue(answers.all { it.payload?.contentEquals(byteArrayOf(it.cmd.toByte())) == true })
        assertEquals(Huilian.allProbeReads.map { Huilian.readFrame(it.first).toList() }, transport.probeWrites.map { it.toList() })
        assertTrue(transport.probeWrites.all(Huilian.Guard::check))
    }

    @Test fun protocolProbeAndRaceRequestsShareOneSerializationLock() = runTest {
        val (session, transport) = make()
        val gate = CompletableDeferred<Unit>()
        transport.firstWriteGate = gate
        transport.reply = { frame ->
            val cmd = frame[1].toInt() and 0xff
            byteArrayOf(0xC0.toByte(), cmd.toByte(), 1, cmd.toByte())
        }

        val probe = async { session.probeHuilian(transport.activeAddress, listOf(Huilian.SPP_UUID, Huilian.AAP_UUID)) }
        runCurrent()
        assertEquals(1, transport.probeWrites.size)
        val writesBeforeCompetingRequest = transport.raceWrites.size

        val raceRequest = async {
            session.request(FlyccCommand.requestSettings()) { it is FlyccMessage.Settings }
        }
        runCurrent()
        assertEquals("RACE request must wait while the Huilian probe owns the session", writesBeforeCompetingRequest, transport.raceWrites.size)

        gate.complete(Unit)
        probe.await()
        raceRequest.await()
        assertEquals(Huilian.allProbeReads.size, transport.probeWrites.size)
        assertTrue(transport.raceWrites.size > writesBeforeCompetingRequest)
    }

    @Test fun hrOnlyIdentifiesAfterGuardedStatusReplyContainsCb() = runTest {
        val (session, transport) = make()
        val spp = listOf(HR.SPP_UUID)
        transport.reply = { "OK\r\nCB=1\r\nSN=REDACTME\r\n".toByteArray() }
        session.refresh()
        val result = session.probeHr(spp)
        assertTrue(result.isHR)
        assertEquals(HRControls.probeReads.map { HRControls.readFrame(it).toList() },
            transport.probeWrites.map { it.toList() })
        assertTrue(transport.probeWrites.all(HR.Guard::check))
        assertFalse(result.answer.keys.any { it.startsWith("SN") })
    }

    @Test fun hrRejectsChipWithoutSppEligibilityBeforeOpeningChannel() = runTest {
        val (session, transport) = make("AB1571AM_Earbuds")
        session.refresh()
        runCatching { session.probeHr(listOf(HR.SPP_UUID)) }
        assertEquals(0, transport.opened)
        assertTrue(transport.probeWrites.isEmpty())
    }
}
