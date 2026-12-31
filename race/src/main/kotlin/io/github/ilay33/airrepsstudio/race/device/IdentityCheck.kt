package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify
import io.github.ilay33.airrepsstudio.race.protocol.BudsSession

/**
 * iPhone identity records check + Apple-mode repair, mirroring AirReps Studio's
 * `iphoneIdentity.ts` / `appleModeBuilds.ts` (MIT), Studio 2.6.0: S865
 * (Pro 3 V7 TB), S705 (Pro 2 V5.3 TB) and the Pro 2 V5.2 TB (S505) on
 * 505.190 only - official, chimes and iCloud Connect builds share the
 * switch. Serial/build bytes are dropped, never shown or logged.
 */
object IdentityCheck {
    data class Record(val key: Int, val label: String, val present: Boolean?, val length: Int?,
                      val tooLong: Boolean = false, val tooShort: Boolean = false)
    data class Result(val records: List<Record>, val mode: Int?, val model: String?,
                      val project: String? = null, val firmware: String? = null,
                      val partnerMode: Int? = null, val partnerChecked: Boolean = false) {
        /** Records this firmware sends nothing without (Studio 2.6.0 `needed`). */
        val neededKeys: Set<Int> get() = neededKeys(project, firmware)
        val verdict: String get() = when {
            records.any { it.key in neededKeys && it.tooLong } -> "An identity record is longer than this firmware accepts — iPhone may show model/serial as unknown"
            records.any { it.key in neededKeys && it.tooShort } -> "A serial or maker record is shorter than it has to be — everything after it moves, so a Mac or iPhone may show nonsense or unknown. Fill it up in Device, Advanced Lab, Identity write."
            records.any { it.key in neededKeys && it.label != "Apple mode" && it.present == false } -> "Missing identity records — iPhone may show model/serial as unknown"
            mode == 0 || partnerMode == 0 -> "Apple mode is off — iPhone may show model/serial as unknown"
            records.any { it.key in neededKeys && it.present == null } -> "Inconclusive — some records could not be read"
            else -> "All identity records present"
        }
        /** Switch is the only fault: mode 0/missing on a bud, every other needed record present and fits. */
        val appleModeOnlyFault: Boolean get() =
            partnerChecked &&
            records.all { it.label == "Apple mode" || it.key !in neededKeys ||
                (it.present == true && !it.tooLong && !it.tooShort) } &&
            (mode != 1 || partnerMode != 1)
    }

    val KEYS = listOf(
        0xFB00 to "Apple mode", 0xFB01 to "Serial", 0xFB17 to "Serial (left)",
        0xFB18 to "Serial (right)", 0xFB02 to "Model number", 0xFB07 to "Maker",
        0xFB19 to "Build", 0xFB24 to "Extra",
    )

    /** Records read for [project]: the S505 sends seven (no Extra). */
    fun keysFor(project: String?): List<Pair<Int, String>> =
        if (project == "S505") KEYS.filter { it.first != 0xFB24 } else KEYS

    /**
     * Records nothing is sent without (Studio 2.6.0): official S865/S705
     * need all eight, ULTRA v1.7+ need mode/serial/model, the S505 on
     * 505.190 only the switch - the rest get a built-in default or are
     * cut off, so a missing or long one does no harm there.
     */
    fun neededKeys(project: String?, firmware: String?): Set<Int> = when {
        project == "S505" -> setOf(0xFB00)
        firmware != null && ULTRA_FILLS_GAPS.containsMatchIn(firmware.trim()) ->
            setOf(0xFB00, 0xFB01, 0xFB02)
        else -> KEYS.map { it.first }.toSet()
    }
    val ULTRA_FILLS_GAPS = Regex(
        """^V?310\.1\.(865\.10|705\.59)\.ULTRA\.v1\.[7-9]""", RegexOption.IGNORE_CASE)

    /** Max record lengths this firmware accepts (upstream identityRules). */
    fun maxLength(key: Int, project: String?): Int = when {
        key == 0xFB00 -> 1
        // The S505 cuts off what is too long; no length refuses the set.
        project == "S505" -> Int.MAX_VALUE
        key == 0xFB01 -> 12
        key == 0xFB17 || key == 0xFB18 -> if (project == "S705") 12 else 18
        key == 0xFB02 -> 5; key == 0xFB07 -> 10; key == 0xFB19 -> 8; else -> 2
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
    /** The one S505 version with the switch, both spellings; keeps the S52 board out. */
    val S505_WITH_SWITCH = Regex("""^V?(31|310)\.6\.505\.190(?!\d)""", RegexOption.IGNORE_CASE)
    /** S505 only: with 1 here the earbuds take details from 0xFB10/0xFB11 instead. */
    const val OTHER_IDENTITY_KEY = 0xFB15

    /** Whether the iPhone check applies to this pair at all (Studio 2.6.0). */
    fun checkApplies(project: String?, firmware: String?): Boolean = when (project) {
        "S865", "S705" -> true
        "S505" -> firmware != null && S505_WITH_SWITCH.containsMatchIn(firmware.trim())
        else -> false
    }

    /**
     * Whether to say unasked that Apple mode is off (Studio 2.6.0
     * `appleModeWorthAHint`): only where it hides features (S865/S705
     * ULTRA). The S505 check is offered on the Device page, not hinted.
     */
    fun appleModeWorthAHint(project: String?, firmware: String?): Boolean =
        project in setOf("S865", "S705") && repairFirmwareOk(project, firmware)

    /**
     * Repair gate: S865 ULTRA (v1.5+), S705 ULTRA v1.7+ - never stock
     * there - or S505 on 505.190, official or not (Studio 2.6.0). On
     * the S505 the partner version cannot be asked (it keeps none in
     * 0xFC06), so [partnerFirmware] does not gate it.
     */
    fun repairFirmwareOk(project: String?, firmware: String?, partnerFirmware: String? = null): Boolean {
        if (project == "S505")
            return firmware != null && S505_WITH_SWITCH.containsMatchIn(firmware.trim())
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
        val records = keysFor(project).map { (key, label) ->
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
