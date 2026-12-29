package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.ANCFilter
import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.EQPreset
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.protocol.hex

import java.util.Base64
import kotlin.math.roundToInt

/**
 * Setups + Sound v2.0 (additive): one-tap listening setups and the three
 * Bass / Voice / Treble sliders. Pure logic only — this file sends nothing.
 * The UI applies a setup through the existing AppModel APIs
 * (setNoise / setEQ / setOption / previewSound), each re-checked against
 * the existing guards there, so nothing here can widen what may be written.
 *
 * A setup is shareable as text: [ListeningSetups.code] is
 * `airreps-setup:v1:` + base64url(JSON), [ListeningSetups.link] is the same
 * payload as an `airreps://setup/…` link. [ListeningSetups.decode] accepts
 * either, the raw JSON, or a whole shared message containing one of them,
 * and only ever returns a sanitized setup: unknown noise/EQ names are
 * dropped, tone is clamped to the slider range, and options are limited to
 * [ListeningSetups.shareableOptions] with values the option itself allows.
 * There is deliberately no deep-link handler yet; importing is by paste.
 */
data class ListeningSetup(
    val id: String,
    val name: String,
    val noise: NoiseControl?,
    val eq: EQPreset?,
    /** Bass, voice, treble in dB ([SoundAxes] axes), each -6..+6. */
    val tone: List<Double> = listOf(0.0, 0.0, 0.0),
    val options: Map<BudsOption, Int> = emptyMap(),
) {
    /** Clamped/filtered copy that is always safe to show, share and apply. */
    val sanitized: ListeningSetup
        get() = copy(
            id = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(40)
                .ifEmpty { "custom" },
            name = name.trim().take(40).ifEmpty { "Setup" },
            tone = SoundSliders.clampTone(tone),
            options = options.filter { (option, value) ->
                option in ListeningSetups.shareableOptions && value in option.values
            },
        )

    val hasTone: Boolean get() = tone.any { it != 0.0 }
}

object ListeningSetups {
    const val CODE_PREFIX = "airreps-setup:v1:"
    const val LINK_PREFIX = "airreps://setup/"
    private const val VERSION = 1
    private const val MAX_INPUT_CHARS = 4_000

    // Compiled once instead of on every decode (Regex is thread-safe).
    private val VERSION_REGEX = Regex("\"v\"\\s*:\\s*(-?\\d+)")
    private val ID_REGEX = Regex("\"id\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    private val NAME_REGEX = Regex("\"name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    private val NOISE_REGEX = Regex("\"noise\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    private val EQ_REGEX = Regex("\"eq\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    private val TONE_REGEX = Regex("\"tone\"\\s*:\\s*\\[([^\\]]*)\\]")
    private val OPTIONS_REGEX = Regex("\"options\"\\s*:\\s*\\{([^}]*)\\}")
    private val OPTION_ENTRY_REGEX = Regex("\"([A-Z_]+)\"\\s*:\\s*(-?\\d+)")

    /**
     * The only options a setup may carry. All are already approved writes
     * (see OutgoingGuard) and the UI still re-checks
     * AppModel.optionWritable before sending any of them.
     */
    val shareableOptions: Set<BudsOption> = setOf(
        BudsOption.ANC_FILTER,
        BudsOption.WIND_NOISE,
        BudsOption.CONVERSATION_AWARENESS,
        BudsOption.ADAPTIVE_ANC,
        BudsOption.VIVID_TRANSPARENCY,
        BudsOption.GAME_MODE,
    )

    /** Ready-made setups. Names here are the share/import fallback; the UI shows localized names by id. */
    val builtins: List<ListeningSetup> = listOf(
        ListeningSetup(
            id = "commute", name = "Commute",
            noise = NoiseControl.ANC, eq = EQPreset.ULTRA_BASS,
            tone = listOf(2.0, 1.0, 0.0),
            options = mapOf(
                BudsOption.ANC_FILTER to ANCFilter.TRAFFIC.raw,
                BudsOption.WIND_NOISE to 1,
                BudsOption.ADAPTIVE_ANC to 1,
            ),
        ),
        ListeningSetup(
            id = "gym", name = "Gym",
            noise = NoiseControl.ANC, eq = EQPreset.ELECTRIC_SOUND,
            tone = listOf(4.0, 0.0, 2.0),
            options = mapOf(
                BudsOption.ANC_FILTER to ANCFilter.INDOOR.raw,
                BudsOption.WIND_NOISE to 1,
            ),
        ),
        ListeningSetup(
            id = "sleep", name = "Sleep",
            noise = NoiseControl.ANC, eq = EQPreset.SL_EQ,
            tone = listOf(-2.0, -1.0, -3.0),
            options = mapOf(
                BudsOption.ANC_FILTER to ANCFilter.MEDITATION.raw,
                // Conversation Awareness values are [2 = off, 1 = on].
                BudsOption.CONVERSATION_AWARENESS to 2,
            ),
        ),
        ListeningSetup(
            id = "calls", name = "Calls",
            noise = NoiseControl.TRANSPARENCY, eq = EQPreset.PURE_VOICE,
            tone = listOf(-2.0, 4.0, 1.0),
            options = mapOf(
                BudsOption.CONVERSATION_AWARENESS to 1,
                BudsOption.VIVID_TRANSPARENCY to 1,
            ),
        ),
        ListeningSetup(
            id = "quiet-home", name = "Quiet home",
            noise = NoiseControl.TRANSPARENCY, eq = EQPreset.HIFI,
            tone = listOf(0.0, 0.0, 0.0),
            options = mapOf(
                BudsOption.CONVERSATION_AWARENESS to 1,
                BudsOption.VIVID_TRANSPARENCY to 1,
            ),
        ),
    )

    /**
     * Apply order for a setup's options (Studio 2.5.2): Hey Siri goes last
     * (switching it can drop the link), with in-ear detection before it when
     * Siri turns on; turning Siri off goes first, before in-ear detection
     * changes. Shareable setups carry neither option today, so this only
     * orders what a future setup may hold; it widens nothing.
     */
    fun orderedOptions(options: Map<BudsOption, Int>): List<Map.Entry<BudsOption, Int>> {
        val entries = options.entries.toList()
        val siri = entries.firstOrNull { it.key == BudsOption.HEY_SIRI } ?: return entries
        val rest = entries.filter { it.key != BudsOption.HEY_SIRI }
        if (siri.value == 0) return listOf(siri) + rest
        val wear = rest.filter { it.key == BudsOption.WEAR_DETECTION }
        return rest.filter { it.key != BudsOption.WEAR_DETECTION } + wear + siri
    }

    private val builtinsById: Map<String, ListeningSetup> = builtins.associateBy { it.id }

    fun builtin(id: String): ListeningSetup? = builtinsById[id]

    // ---- Share encoding: JSON, base64url without padding ----

    fun toJson(setup: ListeningSetup): String {
        val s = setup.sanitized
        // Built directly: no intermediate tone/options strings.
        return buildString {
            append("{\"v\":").append(VERSION)
            append(",\"id\":\"").append(escape(s.id)).append('"')
            append(",\"name\":\"").append(escape(s.name)).append('"')
            s.noise?.let { append(",\"noise\":\"").append(it.name).append('"') }
            s.eq?.let { append(",\"eq\":\"").append(it.name).append('"') }
            append(",\"tone\":[")
            s.tone.forEachIndexed { index, value ->
                if (index > 0) append(',')
                append(value.roundToInt())
            }
            append(']')
            append(",\"options\":{")
            s.options.entries.sortedBy { it.key.raw }
                .forEachIndexed { index, (option, value) ->
                    if (index > 0) append(',')
                    append('"').append(option.name).append("\":").append(value)
                }
            append('}')
            append('}')
        }
    }

    private fun payload(setup: ListeningSetup): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(toJson(setup).toByteArray(Charsets.UTF_8))

    /** Pasteable code, e.g. `airreps-setup:v1:eyJ2Ijox…`. */
    fun code(setup: ListeningSetup): String = CODE_PREFIX + payload(setup)

    /** The same setup as a link-shaped string, e.g. `airreps://setup/eyJ2Ijox…`. */
    fun link(setup: ListeningSetup): String = LINK_PREFIX + payload(setup)

    /**
     * Reads a setup from a code, a link, raw JSON, or a shared message
     * containing one of those. Null when nothing valid is found — importing
     * never throws and never returns an unsanitized setup.
     */
    fun decode(text: String?): ListeningSetup? {
        val input = text?.trim()?.take(MAX_INPUT_CHARS)?.takeIf { it.isNotEmpty() } ?: return null
        val json = when {
            input.contains(CODE_PREFIX) -> decodePayload(tokenAfter(input, CODE_PREFIX))
            input.contains(LINK_PREFIX) -> decodePayload(tokenAfter(input, LINK_PREFIX))
            input.startsWith("{") -> input
            else -> decodePayload(input.filter { !it.isWhitespace() })
        } ?: return null
        return fromJson(json)
    }

    /** The base64url token right after [prefix] in a longer shared message. */
    private fun tokenAfter(input: String, prefix: String): String =
        input.substringAfter(prefix).takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' || it == '=' }

    private fun decodePayload(payload: String): String? {
        if (payload.isEmpty()) return null
        return runCatching {
            String(Base64.getUrlDecoder().decode(payload), Charsets.UTF_8)
        }.getOrNull()
    }

    fun fromJson(json: String): ListeningSetup? {
        val text = json.trim()
        if (!text.startsWith("{") || !text.endsWith("}")) return null
        val version = VERSION_REGEX.find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (version != null && version != VERSION) return null

        fun stringField(field: String): String? {
            val regex = when (field) {
                "id" -> ID_REGEX
                "name" -> NAME_REGEX
                "noise" -> NOISE_REGEX
                "eq" -> EQ_REGEX
                else -> return null
            }
            return regex.find(text)?.groupValues?.get(1)?.let(::unescape)
        }

        val noise = stringField("noise")?.let { name ->
            NoiseControl.entries.firstOrNull { it.name == name }
        }
        val eq = stringField("eq")?.let { name ->
            EQPreset.entries.firstOrNull { it.name == name }
        }
        val tone = TONE_REGEX.find(text)?.groupValues?.get(1)
            ?.split(',')?.mapNotNull { it.trim().toDoubleOrNull() }
            ?: emptyList()
        val options = mutableMapOf<BudsOption, Int>()
        val optionsBody = OPTIONS_REGEX.find(text)?.groupValues?.get(1)
        if (optionsBody != null) {
            for (match in OPTION_ENTRY_REGEX.findAll(optionsBody)) {
                val option = BudsOption.entries.firstOrNull { it.name == match.groupValues[1] }
                    ?: continue
                val value = match.groupValues[2].toIntOrNull() ?: continue
                if (option in shareableOptions && value in option.values) options[option] = value
            }
        }
        // A payload with nothing at all to apply is not a setup.
        if (noise == null && eq == null && tone.all { it == 0.0 } && options.isEmpty()) return null
        return ListeningSetup(
            id = stringField("id") ?: "custom",
            name = stringField("name") ?: "Setup",
            noise = noise,
            eq = eq,
            tone = tone,
            options = options,
        ).sanitized
    }

    private fun escape(value: String): String = buildString {
        for (c in value) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
        }
    }

    private fun unescape(value: String): String = buildString {
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    'n' -> { append('\n'); i += 2 }
                    'r' -> { append('\r'); i += 2 }
                    't' -> { append('\t'); i += 2 }
                    'u' -> {
                        val hex = value.substring(i + 2, minOf(i + 6, value.length))
                        val code = hex.toIntOrNull(16)
                        if (code != null && hex.length == 4) { append(code.toChar()); i += 6 }
                        else { append(next); i += 2 }
                    }
                    else -> { append(next); i += 2 }
                }
            } else {
                append(c); i++
            }
        }
    }
}

/**
 * The three Sound sliders (Bass / Voice / Treble). They map onto the
 * existing [SoundAxes] graphic-EQ bands — the same axes "Find my sound"
 * and AppModel.previewSound / addFoundEQ already use — so a slider sound
 * previews and saves exactly like a found sound, with no new EQ format.
 */
object SoundSliders {
    const val MIN = -6.0
    const val MAX = 6.0

    /** A ready-made sound: an id the UI localizes, plus its slider tone. */
    data class ReadySound(val id: String, val tone: List<Double>)

    val readyMade: List<ReadySound> = listOf(
        ReadySound("balanced", listOf(0.0, 0.0, 0.0)),
        ReadySound("warm", listOf(3.0, 0.0, -1.0)),
        ReadySound("bright", listOf(-1.0, 0.0, 3.0)),
        ReadySound("voice", listOf(-1.0, 4.0, 1.0)),
        ReadySound("bass", listOf(5.0, 0.0, 0.0)),
        ReadySound("soft", listOf(-1.0, -1.0, -3.0)),
    )

    private val readyMadeById: Map<String, ReadySound> = readyMade.associateBy { it.id }

    fun readySound(id: String): ReadySound? = readyMadeById[id]

    // Hoisted: clampTone runs on every slider move.
    private val MIN_DB = MIN.roundToInt()
    private val MAX_DB = MAX.roundToInt()

    private fun clampAxis(value: Double?): Double =
        (value ?: 0.0).let { if (it.isFinite()) it else 0.0 }
            .roundToInt().coerceIn(MIN_DB, MAX_DB).toDouble()

    /** Exactly three whole-dB values in [MIN]..[MAX]; missing axes are 0. */
    fun clampTone(tone: List<Double>): List<Double> = listOf(
        clampAxis(tone.getOrNull(0)),
        clampAxis(tone.getOrNull(1)),
        clampAxis(tone.getOrNull(2)),
    )

    /** The ten graphic-band gains (32 Hz … 16 kHz) a slider tone produces. */
    fun gains(tone: List<Double>): List<Double> = SoundAxes.gains(clampTone(tone))

    /** The ten graphic bands a slider tone produces. */
    fun bands(tone: List<Double>): List<PEQBand> = SoundAxes.bands(clampTone(tone))

    /** Slider position 0f..1f for a dB value (for fraction-based controls). */
    fun dbToFraction(db: Double): Float =
        ((clampAxis(db) - MIN) / (MAX - MIN)).toFloat()

    /** Whole-dB value for a slider position 0f..1f. */
    fun fractionToDb(fraction: Float): Double {
        val f = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0.5f
        return (MIN + f * (MAX - MIN)).roundToInt()
            .coerceIn(MIN_DB, MAX_DB).toDouble()
    }
}
