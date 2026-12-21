package io.github.ilay33.airrepsstudio.race

import java.security.MessageDigest

/**
 * Verify-only firmware package inspection. This never sends a Bluetooth command
 * and never writes flash; it only hashes a local file and checks whether the
 * package's project code matches the connected earbuds' firmware string.
 * Project-code extraction mirrors AirReps Studio's `extractProjectCode`.
 */
object FirmwareFileVerify {
    enum class Verdict { MATCH, MISMATCH, UNKNOWN_DEVICE, UNKNOWN_PACKAGE, EMPTY }

    data class Report(
        val fileName: String,
        val sizeBytes: Long,
        val sha256: String,
        val packageVersion: String?,
        val packageProject: String?,
        val deviceProject: String?,
        val verdict: Verdict,
    )

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** Project code (S705, H25, F01, ...) from a version string or file name. */
    fun extractProjectCode(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim()
        Regex("^(S\\d{2,4}|F01|H\\d{2,3})(?:[_\\s-]|$)", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { return it.groupValues[1].uppercase() }
        val dotted = Regex("V?(\\d+)\\.(\\d+)\\.(\\d+)\\.(\\d+)", RegexOption.IGNORE_CASE).find(trimmed)
        if (dotted != null) {
            val major = dotted.groupValues[1]
            val projNum = dotted.groupValues[3]
            if (projNum == "1") return "F01"
            if (major == "152" || projNum in setOf("20", "22", "230") ||
                (projNum == "25" && major in setOf("31", "310"))
            ) return "H$projNum"
            return "S$projNum"
        }
        return null
    }

    /** Dotted version (V310.1.705.59) mentioned in a file name, if any. */
    fun extractVersion(fileName: String): String? =
        Regex("V\\d+\\.\\d+\\.\\d+\\.\\d+", RegexOption.IGNORE_CASE)
            .find(fileName)?.value?.uppercase()

    fun inspect(fileName: String, bytes: ByteArray, deviceFirmware: String?): Report {
        val packageProject = extractProjectCode(extractVersion(fileName) ?: fileName)
        val deviceProject = extractProjectCode(deviceFirmware)
        val verdict = when {
            bytes.isEmpty() -> Verdict.EMPTY
            packageProject == null -> Verdict.UNKNOWN_PACKAGE
            deviceProject == null -> Verdict.UNKNOWN_DEVICE
            packageProject == deviceProject -> Verdict.MATCH
            else -> Verdict.MISMATCH
        }
        return Report(
            fileName = fileName,
            sizeBytes = bytes.size.toLong(),
            sha256 = sha256Hex(bytes),
            packageVersion = extractVersion(fileName),
            packageProject = packageProject,
            deviceProject = deviceProject,
            verdict = verdict,
        )
    }
}
