package io.github.ilay33.airrepsstudio.race

/**
 * Read-only iPhone identity records check, mirroring AirReps Studio's
 * `iphoneIdentity.ts` (MIT). The eight NVKEY records the firmware loads as one
 * set; if any is missing, iOS shows model/serial as unknown. Verified upstream
 * for S865; here it only reports presence/length, mode and model number —
 * serial/build bytes are dropped, never shown or logged.
 */
object IdentityCheck {
    data class Record(val key: Int, val label: String, val present: Boolean?, val length: Int?)
    data class Result(val records: List<Record>, val mode: Int?, val model: String?) {
        val verdict: String get() = when {
            records.any { it.present == false } -> "Missing identity records — iPhone may show model/serial as unknown"
            mode == 0 -> "Apple mode is off — iPhone may show model/serial as unknown"
            records.any { it.present == null } -> "Inconclusive — some records could not be read"
            else -> "All identity records present"
        }
    }

    val KEYS = listOf(
        0xFB00 to "Apple mode", 0xFB01 to "Serial", 0xFB17 to "Serial (left)",
        0xFB18 to "Serial (right)", 0xFB02 to "Model number", 0xFB07 to "Maker",
        0xFB19 to "Build", 0xFB24 to "Extra",
    )

    suspend fun run(session: BudsSession): Result {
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
            Record(key, label, b?.let { it.isNotEmpty() }, b?.size)
        }
        return Result(records, mode, model)
    }
}
