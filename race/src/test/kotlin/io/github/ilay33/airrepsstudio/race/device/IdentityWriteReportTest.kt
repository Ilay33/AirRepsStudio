package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.help.ReportSubmission
import io.github.ilay33.airrepsstudio.race.protocol.BudsError
import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.hex
import io.github.ilay33.airrepsstudio.race.protocol.hexCompact
import io.github.ilay33.airrepsstudio.race.protocol.le16
import io.github.ilay33.airrepsstudio.race.sound.PEQSlots

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Lab identity-write guard/session and report payload (experimental features). */
@OptIn(ExperimentalCoroutinesApi::class)
class IdentityWriteReportTest {
    private fun writeFrame(key: Int, data: ByteArray) =
        RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_WRITE, le16(key) + data)
    private fun allowed(key: Int, data: ByteArray) = OutgoingGuard.check(writeFrame(key, data)).allowed
    private fun ascii(s: String) = s.toByteArray(Charsets.US_ASCII)

    @Test fun guardAllowsExactIdentityShapes() {
        assertTrue(allowed(0xFB01, ascii("DEMO123456")))          // 10
        assertTrue(allowed(0xFB01, ascii("DEMO12345678")))        // 12
        assertTrue(allowed(0xFB17, ascii("DEMO12345L")))
        assertTrue(allowed(0xFB18, ascii("DEMO12345678901234")))  // 18 (S865 max; session gates project)
        assertTrue(allowed(0xFB02, ascii("A3049")))
        assertTrue(allowed(0xFB07, ascii("DEMO")))
        assertTrue(allowed(0xFB19, ascii("DEMO1")))
        assertTrue(allowed(0xFB24, byteArrayOf(1)))
        assertTrue(allowed(0xFB24, byteArrayOf(1, 0)))
        assertTrue(allowed(0xFB00, byteArrayOf(1)))               // Apple mode, unchanged
        // Relayed to the partner bud as well.
        val relay = RaceFrame.encode(RaceType.COMMAND, RaceID.RELAY,
            bytesOf(5, 4) + writeFrame(0xFB01, ascii("DEMO123456")))
        assertTrue(OutgoingGuard.check(relay).allowed)
    }

    @Test fun guardRefusesBadShapesAndProtectedKeys() {
        // Serial too short / long / space / NUL / control.
        assertFalse(allowed(0xFB01, ascii("SHORT123")))
        assertFalse(allowed(0xFB01, ascii("DEMO123456789")))
        assertFalse(allowed(0xFB01, ascii("DEMO 23456")))
        assertFalse(allowed(0xFB01, ascii("DEMO12345") + byteArrayOf(0)))
        assertFalse(allowed(0xFB17, ascii("DEMO12345")))          // 9
        assertFalse(allowed(0xFB18, ascii("DEMO123456789012345"))) // 19
        assertFalse(allowed(0xFB02, ascii("B3049")))
        assertFalse(allowed(0xFB02, ascii("A304")))
        assertFalse(allowed(0xFB02, ascii("A30499")))
        assertFalse(allowed(0xFB07, ascii("")))
        assertFalse(allowed(0xFB07, ascii("DEMO1234567")))        // 11
        assertFalse(allowed(0xFB19, ascii("DEMO12345")))          // 9
        assertFalse(allowed(0xFB24, byteArrayOf(1, 0, 0)))
        assertFalse(allowed(0xFB00, byteArrayOf(0)))
        assertFalse(allowed(0xFB00, byteArrayOf(1, 0)))
        // Factory calibration, chip/firmware, private/pairing/unknown, factory EQ.
        for (key in listOf(0xE1E5, 0xE1C0, 0xFC06, 0x1002, 0xE410, 0xE411, 0x1234, 0xFB03, 0xFB10)) {
            assertFalse("0x%04X".format(key), allowed(key, ascii("DEMO123456")))
            assertFalse("0x%04X".format(key), allowed(key, byteArrayOf(1)))
        }
        assertNotNull(PEQSlots.checkIdentityWrite(0xE1E5, byteArrayOf(1)))
        assertNull(PEQSlots.checkIdentityWrite(0xFB01, ascii("DEMO123456")))
    }

    private fun TestScope.make(configure: DemoBuds.() -> Unit = {}): Pair<BudsSession, DemoBuds> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val buds = DemoBuds(scope, replyDelayMillis = 20, nvkeys = DemoStock.nvkeys)
            .apply { splitReplies = true }.apply(configure)
        val s = BudsSession(buds, scope, keepAliveMillis = 0, requestTimeoutMillis = 300, compute = dispatcher)
        runCurrent()
        return s to buds
    }

    @Test fun demoIdentityWriteVerifiesBothBudsAndBacksUp() = runTest {
        val (s, _) = make()
        s.refresh()
        var backup: BudsSession.LabIdentityBackup? = null
        val result = s.labWriteIdentity(0xFB01, ascii("NEW1234567")) { backup = it }
        assertTrue(result.verified)
        assertEquals("DEMO123456".toByteArray().hexCompact(), backup!!.agentHex)
        assertEquals(backup!!.agentHex, backup!!.partnerHex)
        val (agent, partner) = s.labReadIdentity(0xFB01)
        // Studio 2.3.1: a shorter serial is filled with spaces to the
        // exact record length (12 on S705) before writing.
        assertEquals("NEW1234567  ", String(agent, Charsets.US_ASCII))
        assertEquals("NEW1234567  ", String(partner, Charsets.US_ASCII))
        // The written serial never appears in the session log (TX or RX).
        val hexSerial = ascii("NEW1234567").hex()
        assertTrue(s.log.value.none { it.bytes.hex().contains(hexSerial) || it.text.contains("NEW1234567") })
    }

    @Test fun demoProjectLengthRefusal() = runTest {
        val (s, _) = make() // demo firmware V310.1.705.59 -> S705, L/R serial max 12
        s.refresh()
        try {
            s.labWriteIdentity(0xFB17, ascii("DEMO123456789")) // 13 > 12 on S705
            fail("expected refusal")
        } catch (e: BudsError.Blocked) {
            assertTrue(e.message!!.contains("S705"))
        }
        // 12 fits S705; both buds end with the same value (site relay behaviour).
        val ok = s.labWriteIdentity(0xFB17, ascii("DEMO12345678"))
        assertTrue(ok.verified)
        val (agent, partner) = s.labReadIdentity(0xFB17)
        assertEquals(String(agent, Charsets.US_ASCII), String(partner, Charsets.US_ASCII))
    }

    @Test fun reportPayloadHasNoIdentifiersAndValidates() {
        val summary = ReportSubmission.Summary(
            appVersion = "0.3.0", platform = "Android 16", os = "Android 16", language = "en",
            connected = true, demo = true, model = "Pro 2 V5.3 TB", modelId = "pro2",
            chip = "AB1571AM_Earbuds", firmware = "V310.1.705.59.ULTRA.v1.7.0",
            batteryLeft = 95, batteryRight = 81, batteryCase = 63,
            listeningMode = "ANC", qcVerdict = "identity 8/8 present")
        val payload = ReportSubmission.buildPayload(
            "connect", "Drops near AA:BB:CC:DD:EE:4F, serial DEMO1234567 fails", "me@example.com", summary)
        val json = ReportSubmission.payloadJson(payload)
        assertTrue(json.contains("\"schema\": \"airreps-studio-report-v1\""))
        assertTrue(json.contains("\"source\": \"android-app\""))
        assertTrue(json.contains("\"transport\": \"demo\""))
        assertTrue(json.contains("\"family\": \"yfy\""))
        assertTrue(json.contains("\"primary\": \"V310.1.705.59.ULTRA.v1.7.0\""))
        assertFalse(json.contains("AA:BB"))
        assertFalse(json.contains("DEMO1234567"))
        assertFalse(json.lowercase().contains("\"serial\""))
        assertFalse(json.lowercase().contains("\"mac\""))
        assertTrue(json.contains("[redacted]"))
        // Validation.
        assertEquals("category", ReportSubmission.validate("nope", "hello", ""))
        assertEquals("description-short", ReportSubmission.validate("app", "hi", ""))
        assertEquals("description-long", ReportSubmission.validate("app", "x".repeat(4001), ""))
        assertEquals("contact", ReportSubmission.validate("app", "hello", "x".repeat(121)))
        assertNull(ReportSubmission.validate("app", "hello", ""))
        // Multipart field names: report file + empty website honeypot, no turnstile.
        val body = String(ReportSubmission.multipartBody(payload, "BOUNDARY"), Charsets.UTF_8)
        assertTrue(body.contains("name=\"report\"; filename=\"report.json\""))
        assertTrue(body.contains("name=\"website\""))
        assertFalse(body.contains("cf-turnstile-response"))
        assertTrue(body.endsWith("--BOUNDARY--\r\n"))
    }
}
