package io.github.ilay33.airrepsstudio.race.help

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportSubmissionTest {
    @Test fun lastKnownSnapshotNamesEarbudsAfterLinkLost() {
        // Studio 2.5.2: after the link drops the report still names the
        // earbuds (model/chip/firmware only, no serial/MAC/custom name).
        val json = ReportSubmission.payloadJson(
            "connect", "The earbuds disconnected.", "",
            ReportSubmission.Summary(
                appVersion = "2.4.0", platform = "Android", os = "Android",
                language = "en", connected = false, demo = false,
                model = "AirPods Pro 2 V5.3 TB", modelId = "tb-pro2-v53",
                chip = "AB1571AM_Earbuds",
                firmware = "V310.1.705.59.ULTRA.v1.8.0",
                lastKnown = true,
            ),
        )
        assertTrue(json.contains("AirPods Pro 2 V5.3 TB"))
        assertTrue(json.contains("AB1571AM_Earbuds"))
        assertTrue(json.contains("V310.1.705.59.ULTRA.v1.8.0"))
        assertTrue(json.contains("\"lastKnown\": true"))
        assertTrue(json.contains("\"state\": \"disconnected\""))
        // Field names, not substrings: "webSerial": false is always present.
        assertFalse(json.contains("\"serial\"", ignoreCase = true))
        assertFalse(json.contains("\"macAddress\"", ignoreCase = true))
        assertTrue(json.contains("\"bluetoothName\": null"))
    }

    @Test fun liveSummaryHasNoLastKnownFlag() {
        val json = ReportSubmission.payloadJson(
            "other", "Something odd happened.", "",
            ReportSubmission.Summary(
                appVersion = "2.4.0", platform = "Android", os = "Android",
                language = "en", connected = true, demo = false,
                chip = "AB1571AM_Earbuds", firmware = "V310.1.705.59",
            ),
        )
        assertFalse(json.contains("lastKnown"))
    }
}
