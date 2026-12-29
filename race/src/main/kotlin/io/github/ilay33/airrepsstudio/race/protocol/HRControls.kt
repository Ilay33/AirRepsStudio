package io.github.ilay33.airrepsstudio.race.protocol

/**
 * Experimental HR (BullSuper) controls, ported from AirReps Studio v1.19.0 `src/lib/hr.ts`.
 * Not hardware-verified in this app: writes only run behind [ExperimentalGate] (known
 * family from the read-only probe + explicit confirmation), through [WriteGuard]'s
 * exact-shape allowlist, with read-before and read-back in [BudsSession].
 * Serial writes (`AT+SN*`) and OTA metadata (`AT+ICON`, `AT+EQE`) are absent: still blocked.
 */
object HRControls {
    /**
     * Extended read-only probe (Studio `handshakeAndRead`): every setting the controls can
     * change. Serial reads (`AT+SN*`) are never sent.
     */
    val probeReads: List<String> = listOf(
        "AT+CB", "AT+CA", "AT+CC", "AT+CD", "AT+CE", "AT+CF", "AT+CG", "AT+CH",
        "AT+CI", "AT+CJ", "AT+CK", "AT+CL", "AT+CO",
    )

    fun readFrame(cmd: String): ByteArray = "$cmd\r\n".toByteArray(Charsets.US_ASCII)

    /** Read-only allowlist check used by [HR.Guard]: exactly one probe read + CRLF. */
    fun isRead(frame: ByteArray): Boolean = probeReads.any { readFrame(it).contentEquals(frame) }

    /** Exact-shape allowlist for experimental writes; values range-checked here too. */
    object WriteGuard {
        fun check(frame: ByteArray): Boolean {
            val text = frame.toString(Charsets.US_ASCII)
            if (!text.endsWith("\r\n")) return false
            val cmd = text.dropLast(2)
            if (cmd.startsWith("AT+CA=")) {
                val name = cmd.drop(6)
                return name.length in 1..32 && name.all { it.code in 0x20..0x7E && it != '=' }
            }
            val eq = cmd.indexOf('=')
            if (eq <= 3 || !cmd.startsWith("AT+")) return false
            val key = cmd.substring(3, eq)
            val values = cmd.substring(eq + 1).split(',').map { it.toIntOrNull() ?: return false }
            fun one(range: IntRange) = values.size == 1 && values[0] in range
            return when (key) {
                "CE" -> one(0..3)
                "CF", "CG" -> one(0..100)
                "CH" -> one(0..5)
                "CI" -> values.size == 3 && values[0] in 1..5 && values[1] in 1..5 && values[2] in 1..15
                "CJ" -> values.size == 2 && values.all { it in 0..100 }
                "CD", "CK", "CL", "CO", "VAD", "HEAD", "YES", "NO" -> one(0..1)
                else -> false
            }
        }
    }

    /** One experimental write: AT line, the key read back to verify, and its expected value. */
    data class WriteSpec(val frame: ByteArray, val readKey: String, val expected: String?)

    private fun spec(cmd: String, key: String, expected: String?) =
        WriteSpec(readFrame(cmd), key, expected)

    /** 0 ANC, 1 off, 2 transparency, 3 adaptive. */
    fun noiseSpec(code: Int) = spec("AT+CE=$code", "CE", code.toString())
    fun ancStrengthSpec(pct: Int): WriteSpec {
        val v = pct.coerceIn(0, 100); return spec("AT+CF=$v", "CF", v.toString())
    }
    fun transparencyStrengthSpec(pct: Int): WriteSpec {
        val v = pct.coerceIn(0, 100); return spec("AT+CG=$v", "CG", v.toString())
    }
    /** Write is 0-based 0..5; read-back `CH=` is 1-based. */
    fun eqPresetSpec(preset: Int) = spec("AT+CH=$preset", "CH", (preset + 1).toString())
    fun keyMappingSpec(left: Int, right: Int, ancCycleMask: Int) =
        spec("AT+CI=$left,$right,$ancCycleMask", "CI", "$left,$right,$ancCycleMask")
    fun pressSensitivitySpec(left: Int, right: Int): WriteSpec {
        val l = left.coerceIn(0, 100); val r = right.coerceIn(0, 100)
        return spec("AT+CJ=$l,$r", "CJ", "$l,$r")
    }
    fun inEarSpec(on: Boolean) = spec("AT+CD=${if (on) 1 else 0}", "CD", if (on) "1" else "0")
    fun voiceWakeSpec(on: Boolean) = spec("AT+CK=${if (on) 1 else 0}", "CK", if (on) "1" else "0")
    fun gameModeSpec(on: Boolean) = spec("AT+CL=${if (on) 1 else 0}", "CL", if (on) "1" else "0")
    fun popupSpec(on: Boolean) = spec("AT+CO=${if (on) 1 else 0}", "CO", if (on) "1" else "0")
    fun conversationAwarenessSpec(on: Boolean) =
        spec("AT+VAD=${if (on) 1 else 0}", "VAD", if (on) "1" else "0")
    fun headGesturesSpec(on: Boolean) = spec("AT+HEAD=${if (on) 1 else 0}", "HEAD", if (on) "1" else "0")

    /** Complementary pair (Studio `setHeadGestureAccept`): two writes, in order, stop on failure. */
    fun headGestureAcceptSpecs(nodAccepts: Boolean): List<WriteSpec> = listOf(
        spec("AT+YES=${if (nodAccepts) 1 else 0}", "YES", if (nodAccepts) "1" else "0"),
        spec("AT+NO=${if (nodAccepts) 0 else 1}", "NO", if (nodAccepts) "0" else "1"),
    )

    fun bluetoothNameSpec(name: String): WriteSpec {
        val clean = name.trim()
        require(clean.length in 1..32 && clean.all { it.code in 0x20..0x7E && it != '=' }) {
            "Name must be 1-32 printable ASCII characters without ="
        }
        return spec("AT+CA=$clean", "CA", clean)
    }

    /** BullSuper chip-code -> Airoha IC (Studio `hrIcForChipCode`). */
    private val IC_MAP = mapOf(
        "02" to "AB1562", "02E" to "AB1562E", "03" to "AB1562A", "03E" to "AB1562AE",
        "03M" to "AB1562AM", "04" to "AB1562", "04E" to "AB1562E", "05E" to "AB1562AE",
        "06E" to "AB1562AE", "14E" to "AB1563E", "15E" to "AB1563E",
    )

    fun icForChipCode(code: String?): String? = IC_MAP[code?.trim()?.uppercase()]

    /**
     * Known HR family: `CB=` answered, its chip code maps to AB1562/AB1563, and (when the
     * RACE chip name is known) it agrees. Null = unknown hardware: writes stay off.
     * Identity carries the exact `CB=` value, so a confirmation cannot move to another pair.
     */
    fun knownFamily(chipName: String?, answer: Map<String, String>): String? {
        val cb = answer["CB"] ?: return null
        val code = cb.split(',').firstOrNull()?.trim()?.uppercase() ?: return null
        val ic = icForChipCode(code) ?: return null
        if (chipName != null && HR.CHIP_FAMILIES.none { chipName.uppercase().startsWith(it) }) return null
        return "hr-$ic-$cb"
    }

    /** Settings parsed from the extended probe; null fields were not answered. */
    data class Settings(
        val identity: String? = null, val bluetoothName: String? = null,
        val battery: CloneBattery? = null, val noiseMode: CloneNoiseMode? = null,
        val ancStrength: Int? = null, val transparencyStrength: Int? = null,
        val eqPreset: Int? = null, val inEar: Boolean? = null, val voiceWake: Boolean? = null,
        val gameMode: Boolean? = null, val popup: Boolean? = null,
        val keyLeft: Int? = null, val keyRight: Int? = null, val ancCycleMask: Int? = null,
        val pressLeft: Int? = null, val pressRight: Int? = null,
        /** OTA board profile from VER= (e.g. A5G_BY_G25_M05_ST_001_20250701_L), null when unanswered. Last: positional callers keep their shape. */
        val otaVersion: String? = null,
        /** BullSuper chip code from CB= (e.g. 05E), null when unanswered. */
        val chipCode: String? = null,
    ) {
        /** The first five VER= segments: the board profile builds are locked to. */
        val hrDeviceType: String?
            get() = otaVersion?.trim()?.uppercase()?.split('_')?.filter { it.isNotEmpty() }
                ?.takeIf { it.size >= 5 }?.take(5)?.joinToString("_")

        /**
         * Display name only (Studio 2.5.3): A5G_BY_G25_M05_ST on an
         * AB1562A* IC is the Pro 2 V5.3 HR (one owner). No build exists
         * for this profile and none follows from the name; the iOS
         * pairing verdict stays none.
         */
        val displayModelName: String?
            get() = if (hrDeviceType == "A5G_BY_G25_M05_ST" &&
                icForChipCode(chipCode)?.startsWith("AB1562A") == true
            ) "AirPods Pro 2 V5.3 HR" else null
    }

    fun parseSettings(chipName: String?, answer: Map<String, String>): Settings {
        fun int(key: String) = answer[key]?.trim()?.toIntOrNull()
        fun bool(key: String) = int(key)?.let { it == 1 }
        val ci = answer["CI"]?.split(',')?.map { it.trim().toIntOrNull() }
        val cj = answer["CJ"]?.split(',')?.map { it.trim().toIntOrNull() }
        return Settings(
            identity = knownFamily(chipName, answer),
            bluetoothName = answer["CA"],
            battery = answer["CC"]?.let { HR.parseBattery(it) },
            noiseMode = int("CE")?.let { HR.noiseMode(it) },
            ancStrength = int("CF"), transparencyStrength = int("CG"),
            eqPreset = answer["CH"]?.let { HR.eqPreset(it) },
            inEar = bool("CD"), voiceWake = bool("CK"), gameMode = bool("CL"), popup = bool("CO"),
            keyLeft = ci?.getOrNull(0), keyRight = ci?.getOrNull(1), ancCycleMask = ci?.getOrNull(2),
            pressLeft = cj?.getOrNull(0), pressRight = cj?.getOrNull(1),
            otaVersion = answer["VER"],
            chipCode = answer["CB"]?.split(',')?.firstOrNull()?.trim()?.uppercase(),
        )
    }
}
