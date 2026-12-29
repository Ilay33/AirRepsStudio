package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.ChimeVolume
import io.github.ilay33.airrepsstudio.race.protocol.DeviceSettings
import io.github.ilay33.airrepsstudio.race.protocol.EQPreset
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.sound.DspControls

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Earbud-settings backup (Studio `settingsBackup.ts`, minus what must never travel):
 * the user-configurable settings the earbuds report, as one versioned JSON file.
 *
 * Included: every [BudsOption] the site backs up (gestures, Hey Siri, popup, case
 * chime, multipoint, Adaptive ANC / Vivid Transparency, sensitivities, head
 * gestures, L/R adapt, ANC filter, head tracking, …), the listening mode, the
 * active factory EQ preset, and the Pro DSP values the site includes (chime
 * volume level, ANC/transparency gain trim, A2DP latency).
 *
 * Never included: serial numbers, Bluetooth name/address, identity records, raw
 * NVKEY payloads (so no custom PEQ coefficient slots — only the factory preset
 * index), or the Max-only crown/ANC-button/color options the site leaves out.
 * Parsing is strict and whole-file: an unknown key anywhere (a smuggled
 * `serial`, `coefHex`, …) rejects the file before anything is written.
 */
data class EarbudSettingsBackup(
    val createdAt: String,
    /** Clone-model id or display name when known; never a Bluetooth name. */
    val model: String? = null,
    /** TigerBuilder project code (e.g. "S705") when known. */
    val project: String? = null,
    val chip: String? = null,
    val firmware: String? = null,
    val options: Map<BudsOption, Int> = emptyMap(),
    val noiseControl: NoiseControl? = null,
    /** Active factory EQ preset only; a custom slot selection is not backed up. */
    val eqPreset: EQPreset? = null,
    val chimeLevel: Int? = null,
    val ancGain: DspControls.AncGain? = null,
    val a2dpLatency: DspControls.A2dpLatency? = null,
) {
    /**
     * How this backup stands against the connected earbuds (Studio 2.1.4:
     * a matching name alone is not proof the backup is theirs). Project or
     * chip corroboration counts; the model/name matching by itself does not,
     * and a different project/chip is a mismatch. Firmware is not judged:
     * an update changes it on the same pair.
     */
    fun matchAgainst(
        currentModel: String?, currentProject: String?, currentChip: String?,
    ): BackupMatch {
        if (project != null && currentProject != null) {
            return if (project == currentProject) BackupMatch.CORROBORATED else BackupMatch.MISMATCH
        }
        if (chip != null && currentChip != null) {
            if (chip != currentChip) return BackupMatch.MISMATCH
            if (model != null && model == currentModel) return BackupMatch.CORROBORATED
        }
        return if (model != null && model == currentModel) BackupMatch.NAME_ONLY else BackupMatch.UNKNOWN
    }

    val itemCount: Int
        get() = options.size + (if (noiseControl != null) 1 else 0) + (if (eqPreset != null) 1 else 0) +
            (if (chimeLevel != null) 1 else 0) + (if (ancGain != null) 1 else 0) +
            (if (a2dpLatency != null) 1 else 0)

    fun toJson(): String = buildJsonObject {
        put("kind", KIND)
        put("version", VERSION)
        put("createdAt", createdAt)
        putJsonObject("device") {
            model?.let { put("model", it) }
            project?.let { put("project", it) }
            chip?.let { put("chip", it) }
            firmware?.let { put("firmware", it) }
        }
        putJsonObject("settings") {
            for ((option, value) in options.entries.sortedBy { it.key.raw }) put(option.key, value)
            noiseControl?.let { put("noiseControl", noiseName(it)) }
            eqPreset?.let { put("eqPreset", it.raw) }
        }
        if (chimeLevel != null || ancGain != null || a2dpLatency != null) {
            putJsonObject("dsp") {
                chimeLevel?.let { put("chimeLevel", it) }
                ancGain?.let {
                    put("ancGainCentiDb", it.ancCentiDb)
                    put("passthruGainCentiDb", it.passthruCentiDb)
                }
                a2dpLatency?.let {
                    put("a2dpNormalMs", it.normalMs)
                    put("a2dpGameMs", it.gameMs)
                }
            }
        }
    }.toString()

    /**
     * Every backed-up item against [current], in restore order (DSP first,
     * then options, listening mode and the EQ preset, Hey Siri last like
     * Studio 2.5.2: switching it can drop the link for a few seconds, so
     * nothing else may still be waiting behind it).
     * [BackupChange.supported] is false when the connected earbuds do not
     * report the item, so it must be skipped, never written blind.
     */
    fun entries(
        current: EarbudSettingsBackup,
        eqPresetCount: Int? = null,
        noiseSupported: Boolean = true,
        unsupportedOptions: Set<BudsOption> = emptySet(),
        chimeMaxLevel: Int? = null,
    ): List<BackupChange> {
        val out = mutableListOf<BackupChange>()
        a2dpLatency?.let {
            out += BackupChange(
                BackupItem.A2dpLatency,
                current.a2dpLatency?.let { c -> listOf(c.normalMs, c.gameMs) },
                listOf(it.normalMs, it.gameMs),
                supported = current.a2dpLatency != null,
            )
        }
        chimeLevel?.let {
            out += BackupChange(
                BackupItem.ChimeVolume,
                current.chimeLevel?.let { c -> listOf(c) },
                listOf(it),
                supported = current.chimeLevel != null && (chimeMaxLevel == null || it <= chimeMaxLevel),
            )
        }
        ancGain?.let {
            out += BackupChange(
                BackupItem.AncGain,
                current.ancGain?.let { c -> listOf(c.ancCentiDb, c.passthruCentiDb) },
                listOf(it.ancCentiDb, it.passthruCentiDb),
                supported = current.ancGain != null,
            )
        }
        fun optionChange(option: BudsOption, value: Int) = BackupChange(
            BackupItem.Option(option),
            current.options[option]?.let { listOf(it) },
            listOf(value),
            supported = option in current.options && option !in unsupportedOptions,
        )
        for ((option, value) in options.entries.sortedBy { it.key.raw }) {
            if (option != BudsOption.HEY_SIRI) out += optionChange(option, value)
        }
        noiseControl?.let {
            out += BackupChange(
                BackupItem.ListeningMode,
                current.noiseControl?.let { c -> listOf(c.raw) },
                listOf(it.raw),
                supported = current.noiseControl != null && noiseSupported,
            )
        }
        eqPreset?.let {
            out += BackupChange(
                BackupItem.EqPreset,
                current.eqPreset?.let { c -> listOf(c.raw) },
                listOf(it.raw),
                // A custom slot may be active now (eqPreset null); the factory
                // preset can still be selected when the buds announce it.
                supported = eqPresetCount != null && it.raw < eqPresetCount,
            )
        }
        // Hey Siri after the EQ preset, always last (Studio 2.5.2).
        options[BudsOption.HEY_SIRI]?.let { out += optionChange(BudsOption.HEY_SIRI, it) }
        return out
    }

    /** Only what would change (or cannot be written) — the confirm-dialog list. */
    fun changes(
        current: EarbudSettingsBackup,
        eqPresetCount: Int? = null,
        noiseSupported: Boolean = true,
        unsupportedOptions: Set<BudsOption> = emptySet(),
        chimeMaxLevel: Int? = null,
    ): List<BackupChange> = entries(current, eqPresetCount, noiseSupported, unsupportedOptions, chimeMaxLevel)
        .filter { !it.supported || it.current != it.backup }

    companion object {
        const val KIND = "earbud-settings-backup"
        const val VERSION = 1
        const val MAX_CHIME_LEVEL = 15

        /** Options the site backs up: all of [BudsOption] except the Max-only three. */
        val BACKED_UP_OPTIONS: List<BudsOption> = BudsOption.entries.filter {
            it != BudsOption.DIGITAL_CROWN && it != BudsOption.ANC_BUTTON && it != BudsOption.MAX_COLOR
        }

        // Parse tables, built once instead of per file: allowed keys per
        // object, option lookup by backup key, the createdAt shape.
        private val ROOT_KEYS = setOf("kind", "version", "createdAt", "device", "settings", "dsp")
        private val DEVICE_KEYS = setOf("model", "project", "chip", "firmware")
        private val DSP_KEYS = setOf(
            "chimeLevel", "ancGainCentiDb", "passthruGainCentiDb", "a2dpNormalMs", "a2dpGameMs")
        private val OPTIONS_BY_KEY: Map<String, BudsOption> = BACKED_UP_OPTIONS.associateBy { it.key }
        private val CREATED_AT = Regex(
            """\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d+)?)?(Z|[+-]\d{2}:?\d{2})?""")

        private fun noiseName(mode: NoiseControl): String = when (mode) {
            NoiseControl.OFF -> "off"
            NoiseControl.ANC -> "anc"
            NoiseControl.TRANSPARENCY -> "transparency"
            NoiseControl.ADAPTIVE -> "adaptive"
        }

        private fun noiseOf(name: String): NoiseControl? = when (name) {
            "off" -> NoiseControl.OFF
            "anc" -> NoiseControl.ANC
            "transparency" -> NoiseControl.TRANSPARENCY
            "adaptive" -> NoiseControl.ADAPTIVE
            else -> null
        }

        /**
         * A backup from settings read off the earbuds. Only values the firmware
         * reports as supported are kept (`0xFF`/unknown bytes are left out), so
         * the same snapshot doubles as "what these buds offer" for diffing.
         */
        fun capture(
            settings: DeviceSettings,
            createdAt: String,
            model: String? = null,
            project: String? = null,
            chip: String? = null,
            firmware: String? = null,
            chimeLevel: Int? = null,
            ancGain: DspControls.AncGain? = null,
            a2dpLatency: DspControls.A2dpLatency? = null,
        ): EarbudSettingsBackup = EarbudSettingsBackup(
            createdAt = createdAt,
            model = model, project = project, chip = chip, firmware = firmware,
            options = BACKED_UP_OPTIONS.mapNotNull { option ->
                settings.value(option)?.takeIf { it in option.values }?.let { option to it }
            }.toMap(),
            noiseControl = settings.noiseControl,
            eqPreset = settings.eqPreset,
            chimeLevel = chimeLevel?.takeIf { it in 0..MAX_CHIME_LEVEL },
            ancGain = ancGain?.takeIf {
                it.ancCentiDb in DspControls.ANC_GAIN_RANGE && it.passthruCentiDb in DspControls.PASSTHRU_GAIN_RANGE
            },
            a2dpLatency = a2dpLatency?.takeIf { validLatency(it.normalMs, it.gameMs) },
        )

        private fun validLatency(normalMs: Int, gameMs: Int): Boolean =
            normalMs in 80..200 && gameMs in 60..140 && normalMs % 5 == 0 && gameMs % 5 == 0

        /** Strict whole-file parse; throws [IllegalArgumentException] on anything off. */
        fun parse(text: String): EarbudSettingsBackup {
            val root = try {
                Json.parseToJsonElement(text).jsonObject
            } catch (e: Exception) {
                throw IllegalArgumentException("not a JSON object", e)
            }
            require(root.keys.all { it in ROOT_KEYS }) {
                "unknown field in backup"
            }
            require(root.string("kind") == KIND) { "not an earbud settings backup" }
            require(root.int("version") == VERSION) { "unsupported backup version" }
            val createdAt = root.string("createdAt")
            require(createdAt != null && createdAt.length <= 40 &&
                createdAt.matches(CREATED_AT)) {
                "invalid createdAt"
            }

            val device = root["device"]?.takeIf { it !is JsonNull }?.let {
                try { it.jsonObject } catch (e: Exception) { throw IllegalArgumentException("invalid device", e) }
            }
            require(device == null || device.keys.all { it in DEVICE_KEYS }) {
                "unknown device field in backup"
            }
            fun deviceString(key: String): String? {
                val value = device?.string(key) ?: return null
                require(value.isNotBlank() && value.length <= 80 && value.none { it.code < 0x20 }) {
                    "invalid device.$key"
                }
                return value
            }

            val settings = root["settings"]?.let {
                try { it.jsonObject } catch (e: Exception) { throw IllegalArgumentException("invalid settings", e) }
            } ?: throw IllegalArgumentException("missing settings")
            val byKey = OPTIONS_BY_KEY
            require(settings.keys.all { it in byKey || it == "noiseControl" || it == "eqPreset" }) {
                "unknown setting in backup"
            }
            val options = mutableMapOf<BudsOption, Int>()
            for ((key, option) in byKey) {
                val value = settings.int(key) ?: continue
                require(value in option.values) { "value out of range for $key" }
                options[option] = value
            }
            val noiseControl = settings.string("noiseControl")?.let {
                noiseOf(it) ?: throw IllegalArgumentException("invalid noiseControl")
            }
            val eqPreset = settings.int("eqPreset")?.let {
                EQPreset.of(it) ?: throw IllegalArgumentException("invalid eqPreset")
            }

            val dsp = root["dsp"]?.takeIf { it !is JsonNull }?.let {
                try { it.jsonObject } catch (e: Exception) { throw IllegalArgumentException("invalid dsp", e) }
            }
            require(dsp == null || dsp.keys.all { it in DSP_KEYS }) { "unknown dsp field in backup" }
            val chimeLevel = dsp?.int("chimeLevel")?.also {
                require(it in 0..MAX_CHIME_LEVEL) { "chimeLevel out of range" }
            }
            val ancCenti = dsp?.int("ancGainCentiDb")
            val passthruCenti = dsp?.int("passthruGainCentiDb")
            require((ancCenti == null) == (passthruCenti == null)) { "incomplete anc gain" }
            val ancGain = if (ancCenti != null && passthruCenti != null) {
                require(ancCenti in DspControls.ANC_GAIN_RANGE &&
                    passthruCenti in DspControls.PASSTHRU_GAIN_RANGE) { "anc gain out of range" }
                DspControls.AncGain(ancCenti, passthruCenti)
            } else null
            val normalMs = dsp?.int("a2dpNormalMs")
            val gameMs = dsp?.int("a2dpGameMs")
            require((normalMs == null) == (gameMs == null)) { "incomplete a2dp latency" }
            val a2dpLatency = if (normalMs != null && gameMs != null) {
                require(validLatency(normalMs, gameMs)) { "a2dp latency out of range" }
                DspControls.A2dpLatency(normalMs, gameMs)
            } else null

            val backup = EarbudSettingsBackup(
                createdAt = createdAt,
                model = deviceString("model"), project = deviceString("project"),
                chip = deviceString("chip"), firmware = deviceString("firmware"),
                options = options, noiseControl = noiseControl, eqPreset = eqPreset,
                chimeLevel = chimeLevel, ancGain = ancGain, a2dpLatency = a2dpLatency,
            )
            require(backup.itemCount > 0) { "empty backup" }
            return backup
        }

        private fun JsonObject.string(key: String): String? {
            val element = this[key] ?: return null
            if (element is JsonNull) return null
            val primitive = element as? JsonPrimitive ?: throw IllegalArgumentException("invalid $key")
            require(primitive.isString) { "invalid $key" }
            return primitive.content
        }

        private fun JsonObject.int(key: String): Int? {
            val element = this[key] ?: return null
            if (element is JsonNull) throw IllegalArgumentException("invalid $key")
            val primitive = element as? JsonPrimitive ?: throw IllegalArgumentException("invalid $key")
            // -?\d+ by hand: a Regex compile per int field bought nothing.
            val content = primitive.content
            var digitsAt = if (content.startsWith("-")) 1 else 0
            var isInt = digitsAt < content.length
            while (isInt && digitsAt < content.length) {
                if (content[digitsAt] !in '0'..'9') isInt = false
                digitsAt++
            }
            require(!primitive.isString && isInt) { "invalid $key" }
            return primitive.intOrNull ?: throw IllegalArgumentException("invalid $key")
        }
    }
}

/** See [EarbudSettingsBackup.matchAgainst]. [NAME_ONLY] must never be shown as proof of ownership. */
enum class BackupMatch { CORROBORATED, NAME_ONLY, MISMATCH, UNKNOWN }

/** One backed-up item. Values travel as ints (see [BackupChange]). */
sealed interface BackupItem {
    data class Option(val option: BudsOption) : BackupItem
    data object ListeningMode : BackupItem
    data object EqPreset : BackupItem
    data object ChimeVolume : BackupItem
    data object AncGain : BackupItem
    data object A2dpLatency : BackupItem
}

/**
 * One item compared with the connected earbuds. [current]/[backup] are the raw
 * values: one int for options, listening mode, EQ preset and chime level;
 * `[anc, passthru]` centi-dB for gain; `[normal, game]` ms for latency.
 * [current] is null when the earbuds do not report the item.
 */
data class BackupChange(
    val item: BackupItem,
    val current: List<Int>?,
    val backup: List<Int>,
    val supported: Boolean,
) {
    val unchanged: Boolean get() = supported && current == backup
}

enum class RestoreStatus { RESTORED, UNCHANGED, SKIPPED, FAILED, NOT_ATTEMPTED }

data class RestoreItemResult(
    val item: BackupItem,
    val status: RestoreStatus,
    val error: String? = null,
)
