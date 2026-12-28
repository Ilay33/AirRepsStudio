package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify
import io.github.ilay33.airrepsstudio.race.protocol.BudsSession

/**
 * iPhone identity records check + Apple-mode repair, mirroring AirReps Studio's
 * `iphoneIdentity.ts` (MIT) v1.19.0 for S865 (Pro 3 V7 TB) and S705 (Pro 2 V5.3 TB).
 * Serial/build bytes are dropped, never shown or logged.
 */
object IdentityCheck {
    data class Record(val key: Int, val label: String, val present: Boolean?, val length: Int?,
                      val tooLong: Boolean = false, val tooShort: Boolean = false)
    data class Result(val records: List<Record>, val mode: Int?, val model: String?,
                      val project: String? = null, val firmware: String? = null,
                      val partnerMode: Int? = null, val partnerChecked: Boolean = false) {
        val verdict: String get() = when {
            records.any { it.tooLong } -> "An identity record is longer than this firmware accepts — iPhone may show model/serial as unknown"
            records.any { it.tooShort } -> "A serial or maker record is shorter than it has to be — everything after it moves, so a Mac or iPhone may show nonsense or unknown. Fill it up in Device, Advanced Lab, Identity write."
            records.any { it.present == false } -> "Missing identity records — iPhone may show model/serial as unknown"
            mode == 0 || partnerMode == 0 -> "Apple mode is off — iPhone may show model/serial as unknown"
            records.any { it.present == null } -> "Inconclusive — some records could not be read"
            else -> "All identity records present"
        }
        /** Switch is the only fault: mode 0/missing on a bud, every other needed record present and fits. */
        val appleModeOnlyFault: Boolean get() =
            partnerChecked &&
            records.all { it.label == "Apple mode" || (it.present == true && !it.tooLong && !it.tooShort) } &&
            (mode != 1 || partnerMode != 1)
    }

    val KEYS = listOf(
        0xFB00 to "Apple mode", 0xFB01 to "Serial", 0xFB17 to "Serial (left)",
        0xFB18 to "Serial (right)", 0xFB02 to "Model number", 0xFB07 to "Maker",
        0xFB19 to "Build", 0xFB24 to "Extra",
    )

    /** Max record lengths this firmware accepts (upstream identityRules). */
    fun maxLength(key: Int, project: String?): Int = when (key) {
        0xFB00 -> 1; 0xFB01 -> 12
        0xFB17, 0xFB18 -> if (project == "S705") 12 else 18
        0xFB02 -> 5; 0xFB07 -> 10; 0xFB19 -> 8; else -> 2
    }

    /**
     * Exact length a serial/maker record has to have (Studio v2.3.1):
     * replaced by a shorter one, everything after it moves and a Mac
     * shows nonsense. Null where the exact length is not known (L/R
     * serials without a known project, other records) — never guess.
     */
    fun expectedLength(key: Int, project: String?): Int? = when (key) {
        0xFB01 -> 12
        0xFB17, 0xFB18 -> when (project?.uppercase()) { "S705" -> 12; "S865" -> 18; else -> null }
        0xFB07 -> 10
        else -> null
    }

    /**
     * [data] filled up with trailing spaces to [expectedLength] when it
     * is a shorter serial/maker value; unchanged otherwise (an over-long
     * value stays over-long and the write guard refuses it).
     */
    fun padToExpected(key: Int, data: ByteArray, project: String?): ByteArray {
        val expected = expectedLength(key, project) ?: return data
        if (data.isEmpty() || data.size >= expected) return data
        return data + ByteArray(expected - data.size) { ' '.code.toByte() }
    }

    val S705_ULTRA_V17 = Regex("""^V?310\.1\.705\.59\.ULTRA\.v1\.[789](\.\d+|T\d+)\b""", RegexOption.IGNORE_CASE)
    val S865_ULTRA = Regex("""^V?310\.1\.865\.10\.ULTRA\b""", RegexOption.IGNORE_CASE)

    /** Repair gate: S865 ULTRA (v1.5+) or S705 ULTRA v1.7/v1.7T1 only. Never stock. */
    fun repairFirmwareOk(project: String?, firmware: String?, partnerFirmware: String? = null): Boolean {
        val re = when (project) { "S705" -> S705_ULTRA_V17; "S865" -> S865_ULTRA; else -> return false }
        if (firmware == null || !re.containsMatchIn(firmware.trim())) return false
        // Null = partner not asked (agent-only display check). A blank string
        // was asked and read back empty: not confirmed, never a pass.
        return partnerFirmware == null || re.containsMatchIn(partnerFirmware.trim())
    }

    suspend fun run(session: BudsSession): Result {
        val chip = session.state.value.chip
        val project = FirmwareFileVerify.extractProjectCode(chip?.firmware)
        var mode: Int? = null
        var model: String? = null
        val records = KEYS.map { (key, label) ->
            var bytes: ByteArray? = null
            repeat(2) { if (bytes == null) bytes = runCatching { session.readNVKey(key, 3000) }.getOrNull() }
            val b = bytes
            if (b != null && b.isNotEmpty()) {
                if (key == 0xFB00) mode = b[0].toInt() and 0xFF
                if (key == 0xFB02) {
                    val text = b.takeWhile { it.toInt() != 0 }.toByteArray().toString(Charsets.US_ASCII).trim()
                    if (text.matches(Regex("A\\d{4}"))) model = text
                }
            }
            val expected = expectedLength(key, project)
            Record(key, label, b?.let { it.isNotEmpty() }, b?.size,
                tooLong = b != null && b.size > maxLength(key, project),
                tooShort = b != null && b.isNotEmpty() && expected != null && b.size < expected)
        }
        val partnerMode = session.readPartnerAppleMode()
        return Result(records, mode, model, project, chip?.firmware,
            partnerMode, partnerChecked = partnerMode != null)
    }
}
