package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.protocol.hexCompact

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
        MessageDigest.getInstance("SHA-256").digest(bytes).hexCompact()

    // Compiled once and memoized: the catalog panel calls extractProjectCode for
    // every package on every recomposition, and this used to compile two Regex
    // objects per call. Cache is bounded; "" stands for a null result.
    private val projectPrefix = Regex("^(S\\d{2,4}|F01|H\\d{2,3})(?:[_\\s-]|$)", RegexOption.IGNORE_CASE)
    private val dottedVersion = Regex("V?(\\d+)\\.(\\d+)\\.(\\d+)\\.(\\d+)", RegexOption.IGNORE_CASE)
    private val versionInName = Regex("V\\d+\\.\\d+\\.\\d+\\.\\d+", RegexOption.IGNORE_CASE)
    private val projectCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Project code (S705, H25, F01, ...) from a version string or file name. */
    fun extractProjectCode(text: String?): String? {
        if (text.isNullOrBlank()) return null
        projectCache[text]?.let { return it.ifEmpty { null } }
        val result = extractProjectCodeUncached(text)
        if (projectCache.size > 512) projectCache.clear()
        projectCache[text] = result ?: ""
        return result
    }

    private fun extractProjectCodeUncached(text: String): String? {
        val trimmed = text.trim()
        projectPrefix.find(trimmed)?.let { return it.groupValues[1].uppercase() }
        val dotted = dottedVersion.find(trimmed)
        if (dotted != null) {
            val major = dotted.groupValues[1]
            val projNum = dotted.groupValues[3]
            if (projNum == "1") return "F01"
            // Number alone does not tell (Studio v1.21.2): 152.6.230.x is a Max
            // (H230), 130.6.230.x are small earbuds (S230); a Max package would
            // destroy them. Same for 20/22/23: only 152.x is a Max.
            if (major == "152" || (projNum == "25" && (major == "31" || major == "310"))
            ) return "H$projNum" 
            return "S$projNum"
        }
        return null
    }

    /** Dotted version (V310.1.705.59) mentioned in a file name, if any. */
    fun extractVersion(fileName: String): String? =
        versionInName.find(fileName)?.value?.uppercase()

    fun inspect(fileName: String, bytes: ByteArray, deviceFirmware: String?): Report {
        val packageVersion = extractVersion(fileName)
        val packageProject = extractProjectCode(packageVersion ?: fileName)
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
            packageVersion = packageVersion,
            packageProject = packageProject,
            deviceProject = deviceProject,
            verdict = verdict,
        )
    }
}
