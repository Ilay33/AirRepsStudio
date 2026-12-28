package io.github.ilay33.airrepsstudio.race.help

import io.github.ilay33.airrepsstudio.race.device.DemoBuds
import io.github.ilay33.airrepsstudio.race.protocol.BudsError
import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.protocol.ChipInfo
import io.github.ilay33.airrepsstudio.race.protocol.FlyccCommand
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RacePacket
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.SettingID
import io.github.ilay33.airrepsstudio.race.protocol.VendorSub
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.hex
import io.github.ilay33.airrepsstudio.race.protocol.hexBytes
import io.github.ilay33.airrepsstudio.race.protocol.le16

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LabConsoleTest {
    private fun ok(input: String): LabPacketConsole.Parsed =
        (LabPacketConsole.parse(input) as LabPacketConsole.ParseResult.Ok).parsed

    private fun err(input: String): LabPacketConsole.ParseError =
        (LabPacketConsole.parse(input) as LabPacketConsole.ParseResult.Err).error

    @Test fun parsesHexWithSeparatorsAndPrefixes() {
        val p = ok("0x05, 5a:02 00 00 0D")
        assertTrue(p.allowed)
        assertEquals(LabPacketConsole.Kind.READ_ONLY, p.kind)
        assertEquals(RaceID.TARGETS, p.packet.id)
    }

    @Test fun rejectsBadHexAndBadFrames() {
        assertEquals(LabPacketConsole.ParseError.EMPTY, err("  "))
        assertEquals(LabPacketConsole.ParseError.INVALID_CHARACTERS, err("05 ZZ 02"))
        assertEquals(LabPacketConsole.ParseError.ODD_HEX, err("05 5A 0"))
        assertEquals(LabPacketConsole.ParseError.NOT_A_FRAME, err("05 5A 02 00 00"))
        assertEquals(LabPacketConsole.ParseError.NOT_COMMAND, err("05 5B 02 00 00 0D"))
        assertEquals(LabPacketConsole.ParseError.TOO_LARGE,
            err("AA ".repeat(LabPacketConsole.MAX_FRAME_BYTES + 1)))
        // "0x" is stripped left-to-right without re-scanning joined text,
        // and an invalid character beats the odd-digit error.
        assertEquals(LabPacketConsole.ParseError.ODD_HEX, err("00x05 5A 02 00 00 0D"))
        assertEquals(LabPacketConsole.ParseError.INVALID_CHARACTERS, err("05 5A 0Z"))
        assertEquals(0x10L, LabCustomDump.parseHex("0x0X10"))
        assertNull(LabCustomDump.parseHex("0X0x10"))
    }

    @Test fun guardBlockedFrameIsParsedButNotAllowed() {
        val frame = RaceFrame.encode(RaceType.COMMAND, 0x1234, ByteArray(0))
        val p = ok(frame.hex())
        assertFalse(p.allowed)
        assertEquals(LabPacketConsole.Kind.WRITE, p.kind)
    }

    @Test fun classifiesReadsAndWrites() {
        fun kind(frame: ByteArray) = LabPacketConsole.parseFrame(frame)!!.kind
        assertEquals(LabPacketConsole.Kind.READ_ONLY,
            kind(FlyccCommand.requestNVKey(0xFB01)))
        assertEquals(LabPacketConsole.Kind.READ_ONLY,
            kind(RaceFrame.encode(RaceType.COMMAND, 0x0403, bytesOf(0, 1, 0, 0x10, 0, 0))))
        assertEquals(LabPacketConsole.Kind.WRITE,
            kind(RaceFrame.encode(RaceType.COMMAND, RaceID.VENDOR,
                bytesOf(VendorSub.SET, SettingID.NOISE_CONTROL, 0, 0, 2))))
        assertEquals(LabPacketConsole.Kind.WRITE,
            kind(RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_PREPARE, le16(4))))
        assertEquals(LabPacketConsole.Kind.WRITE,
            kind(RaceFrame.encode(RaceType.COMMAND, 0x2C01, bytesOf(1, 1, 2))))
        val relayRead = RaceFrame.encode(RaceType.COMMAND, RaceID.RELAY,
            bytesOf(0x05, 0x04) + FlyccCommand.requestNVKey(0xFB01))
        assertEquals(LabPacketConsole.Kind.READ_ONLY, kind(relayRead))
        assertEquals(0xFB01, LabPacketConsole.parseFrame(relayRead)!!.privateKey)
    }

    @Test fun privateWriteIsMaskedInPreviewAndGuardReason() {
        // Invalid serial shape: guard refuses, and the typed value must not echo back.
        val frame = RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_WRITE,
            le16(0xFB01) + "SHORT".toByteArray(Charsets.US_ASCII))
        val p = ok(frame.hex())
        assertFalse(p.allowed)
        assertEquals("WRITE 0A01", p.ackText)
        assertTrue(p.maskedHex.contains("hidden"))
        assertFalse(p.maskedHex.contains("53 48 4F 52 54"))
        assertFalse(p.guardReason.contains("53 48 4F 52 54"))
    }

    @Test fun privateReadResponseIsMasked() {
        val request = RaceFrame.decode(FlyccCommand.requestNVKey(0xFB01))
        val secret = "SECRET1234".toByteArray(Charsets.US_ASCII)
        val response = RacePacket(RaceType.RESPONSE, RaceID.NVKEY_READ, le16(secret.size) + secret)
        val masked = LabPacketConsole.maskedResponseHex(request, response)
        assertTrue(masked.contains("hidden"))
        assertFalse(masked.contains(secret.hex()))
        val publicRequest = RaceFrame.decode(FlyccCommand.requestNVKey(ChipInfo.NAME_KEY))
        assertEquals(response.bytes.hex(),
            LabPacketConsole.maskedResponseHex(publicRequest, response))
    }

    @Test fun customDumpBounds() {
        assertNull(LabCustomDump.validate(0x0046F000, 0x00030000))
        assertNull(LabCustomDump.validate(0, LabCustomDump.MAX_LENGTH.toLong()))
        assertEquals(LabCustomDump.Error.START_NOT_ALIGNED, LabCustomDump.validate(0x101, 0x100))
        assertEquals(LabCustomDump.Error.LENGTH_NOT_ALIGNED, LabCustomDump.validate(0, 0x101))
        assertEquals(LabCustomDump.Error.LENGTH_NOT_POSITIVE, LabCustomDump.validate(0, 0))
        assertEquals(LabCustomDump.Error.TOO_LARGE,
            LabCustomDump.validate(0, LabCustomDump.MAX_LENGTH.toLong() + 0x100))
        assertEquals(LabCustomDump.Error.OUT_OF_BOUNDS, LabCustomDump.validate(0xFF0000, 0x20000))
        assertEquals(0x46F000L, LabCustomDump.parseHex("0x0046F000"))
        assertEquals(0x10000L, LabCustomDump.parseHex("10000"))
        assertNull(LabCustomDump.parseHex("0xZZ"))
        assertNull(LabCustomDump.parseHex(""))
        assertEquals("custom_0046F000_00030000.bin", LabCustomDump.fileName(0x46F000, 0x30000))
    }

    private fun TestScope.make(nvkeys: Map<Int, ByteArray> = emptyMap()): Pair<BudsSession, DemoBuds> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val demo = DemoBuds(scope, replyDelayMillis = 1, nvkeys = nvkeys)
        val session = BudsSession(demo, scope, keepAliveMillis = 0,
            requestTimeoutMillis = 300, compute = dispatcher)
        return session to demo
    }

    @Test fun demoReadFrameAnswers() = runTest {
        val (session, _) = make()
        val result = session.labSendPacket(hexBytes("05 5A 02 00 00 0D")!!)
        assertTrue(result.readOnly)
        assertFalse(result.timedOut)
        assertTrue(result.responseHex!!.contains("05 04"))
    }

    @Test fun demoPrivateReadIsMaskedInResultAndLog() = runTest {
        val secret = "SECRET1234".toByteArray(Charsets.US_ASCII)
        val (session, _) = make(mapOf(0xFB01 to secret))
        val result = session.labSendPacket(FlyccCommand.requestNVKey(0xFB01))
        assertTrue(result.responseHex!!.contains("hidden"))
        assertFalse(result.responseHex!!.contains(secret.hex()))
        val logHex = session.log.value.joinToString(" ") { it.bytes.hex() }
        assertFalse(logHex.contains(secret.hex()))
    }

    @Test fun demoWriteNeedsConfirmAndTypedAck() = runTest {
        val (session, demo) = make()
        val frame = RaceFrame.encode(RaceType.COMMAND, RaceID.VENDOR,
            bytesOf(VendorSub.SET, SettingID.NOISE_CONTROL, 0, 0, 2))
        try {
            session.labSendPacket(frame)
            fail("write without gates must be blocked")
        } catch (_: BudsError.Blocked) {
        }
        try {
            session.labSendPacket(frame, writeConfirmed = true, typedAck = "WRITE 0000")
            fail("write with wrong ack must be blocked")
        } catch (_: BudsError.Blocked) {
        }
        assertTrue(demo.written.isEmpty())
        val result = session.labSendPacket(frame,
            writeConfirmed = true, typedAck = "WRITE 2100")
        assertFalse(result.readOnly)
        assertFalse(result.timedOut)
        assertTrue(demo.written.any { it.contentEquals(frame) })
    }

    @Test fun demoGuardBlockedFrameNeverReachesTransport() = runTest {
        val (session, demo) = make()
        try {
            session.labSendPacket(RaceFrame.encode(RaceType.COMMAND, 0x1234, ByteArray(0)),
                writeConfirmed = true, typedAck = "WRITE 1234")
            fail("guard-blocked frame must throw")
        } catch (_: BudsError.Blocked) {
        }
        assertTrue(demo.written.isEmpty())
    }

    @Test fun demoCustomDumpReadsPatternPages() = runTest {
        val (session, _) = make()
        var progress: Pair<Int, Int>? = null
        val bytes = session.dumpFlash(0x1000, 512) { done, total -> progress = done to total }
        assertEquals(512, bytes.size)
        assertEquals(0x10.toByte(), bytes[0])
        assertEquals(0x11.toByte(), bytes[256])
        assertEquals(2 to 2, progress)
    }
}
