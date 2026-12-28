package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.sound.AirohaPEQ
import io.github.ilay33.airrepsstudio.race.sound.PEQBand

// Flycc vendor channel inside RACE id 0x2100 (AB1571AM). Mirror of RaceKit/Flycc.swift, see docs/protocol.md.
// Display names live in the app's string resources (German + English); the names here are for the log only.

object RaceID {
    const val VENDOR = 0x2100
    const val NVKEY_READ = 0x0A00
    const val TARGETS = 0x0D00

    /** Airoha DSP_REALTIME_PEQ: custom EQ curve, RAM only (verified 2026-12-03). */
    const val PEQ_REALTIME = 0x0E03

    /** Airoha SDK RACE_GET_MMI_COMMON_CONFIG (AB1568 branch), read only. Payload: module id u16 LE. */
    const val MMI_CONFIG_GET = 0x2C83

    /** Airoha SDK RACE_GET_A2DP_PARAMETER: codec, bit rate, latency of the audio stream (read only, [AudioLink]). */
    const val AUDIO_LINK = 0x0CCF

    /** Airoha SDK RACE_GET_BUILD_VERSION_INFO: board, SDK version, build time (read only, [BuildInfo]). */
    const val BUILD_INFO = 0x1E08

    // Custom EQ slots, as Flycc Android saves them (verified with the CLI 2026-12-05, PeqSlots.kt).
    const val NVKEY_WRITE = 0x0A01
    const val NVKEY_PREPARE = 0x0A03

    /** Relay to the partner bud: partner address (2 bytes from 0x0D00) + inner frame; answer as indication. */
    const val RELAY = 0x0D01
    const val PEQ_GROUP_APPLY = 0x09FD
    const val EQ_SELECT = 0x0900
    const val EQ_CURRENT = 0x0901
}

object VendorSub {
    const val INFO = 0x09
    const val SETTINGS = 0x0A
    const val STATUS = 0x0D
    const val CHALLENGE = 0x0E
    const val SET = 0x0F
}

/** Setting ids used with `0F <id> 00 00 <value>`. */
object SettingID {
    const val WEAR_DETECTION = 0x01
    const val ANC_FILTER = 0x08
    const val NOISE_CONTROL = 0x09
    const val EQ_PRESET = 0x0A
    const val GAME_MODE = 0x0B
    const val WIND_NOISE = 0x10
    const val HEAD_TRACKING = 0x14
    const val CONVERSATION_AWARENESS = 0x21
}

enum class NoiseControl(val raw: Int, val logName: String) {
    OFF(1, "Off"), ANC(2, "ANC"), TRANSPARENCY(3, "Transparency"), ADAPTIVE(4, "Adaptive");

    companion object {
        fun of(raw: Int): NoiseControl? = when (raw) {
            OFF.raw -> OFF; ANC.raw -> ANC; TRANSPARENCY.raw -> TRANSPARENCY; ADAPTIVE.raw -> ADAPTIVE
            else -> null
        }
    }
}

enum class EQPreset(val raw: Int, val displayName: String) {
    SL_EQ(0, "SL EQ"), PURE_VOICE(1, "Pure Voice"), ELECTRIC_SOUND(2, "Electric Sound"), HIFI(3, "HiFi"),
    ULTRA_BASS(4, "Ultra Bass");

    companion object {
        fun of(raw: Int): EQPreset? = when (raw) {
            SL_EQ.raw -> SL_EQ; PURE_VOICE.raw -> PURE_VOICE; ELECTRIC_SOUND.raw -> ELECTRIC_SOUND
            HIFI.raw -> HIFI; ULTRA_BASS.raw -> ULTRA_BASS
            else -> null
        }
    }
}

enum class ANCFilter(val raw: Int) {
    TRAFFIC(1), INDOOR(2), MEDITATION(3);

    companion object {
        fun of(raw: Int): ANCFilter? = when (raw) {
            TRAFFIC.raw -> TRAFFIC; INDOOR.raw -> INDOOR; MEDITATION.raw -> MEDITATION
            else -> null
        }
    }
}

/**
 * Further Flycc settings (`0F <id> 00 00 <value>`). In the `0A` settings array the value sits at index = setting id
 * (confirmed by the Flycc Android capture 2026-12-05). Writing needs approval per id in [OutgoingGuard].
 */
enum class BudsOption(val raw: Int, val logName: String) {
    WEAR_DETECTION(0x01, "Wear detection"),
    ANC_FILTER(0x08, "ANC filter"),
    GAME_MODE(0x0B, "Low-latency mode"),
    WIND_NOISE(0x10, "Wind noise reduction"),
    HEAD_TRACKING(0x14, "Head Tracking"),
    CONVERSATION_AWARENESS(0x21, "Conversation Awareness"),

    // Flycc Android capture 2026-12-05, verified with the CLI the same day (docs/protocol.md).
    PRESS_SENSITIVITY_LEFT(0x11, "Left stem sensitivity"),
    PRESS_SENSITIVITY_RIGHT(0x12, "Right stem sensitivity"),
    PRESS_TIMING(0x13, "Press timing"),
    WIND_SENSITIVITY(0x16, "Wind sensitivity"),
    END_CALL(0x1A, "End call"),
    CONNECTION_POPUP(0x03, "Connection popup"),
    HEY_SIRI(0x02, "Hey Siri"),
    CASE_CHIME(0x17, "Case sound"),
    DOUBLE_TAP_LEFT(0x04, "Double tap L"), DOUBLE_TAP_RIGHT(0x05, "Double tap R"),
    PRESS_AND_HOLD_LEFT(0x06, "Press and hold L"), PRESS_AND_HOLD_RIGHT(0x07, "Press and hold R"),
    TRIPLE_TAP_LEFT(0x0C, "Triple tap L"), TRIPLE_TAP_RIGHT(0x0D, "Triple tap R"),
    FIVE_TAPS_LEFT(0x0E, "Five taps L"), FIVE_TAPS_RIGHT(0x0F, "Five taps R"),
    TOUCH_WHILE_WORN(0x1E, "Touch while worn"),
    IN_EAR_SENSITIVITY_LEFT(0x1F, "In-ear sensitivity L"), IN_EAR_SENSITIVITY_RIGHT(0x20, "In-ear sensitivity R"),
    HEAD_GESTURES(0x22, "Head gestures"), MULTIPOINT(0x24, "Multipoint"),
    MULTIPOINT_SWITCHING(0x15, "Multipoint switching"),
    ADAPTIVE_ANC(0x1C, "Adaptive ANC"), VIVID_TRANSPARENCY(0x1D, "Vivid Transparency"),
    // Studio yfy.ts YFY_SETTING_ID (FlyCC SettingFragment): 35 L/R adapt, 24 crown, 25 ANC button, 27 Max color.
    LEFT_RIGHT_ADAPT(0x23, "Auto switch L/R"),
    DIGITAL_CROWN(0x18, "Digital Crown"), ANC_BUTTON(0x19, "ANC button"), MAX_COLOR(0x1B, "Max color");

    /** Same spelling as the Swift case and shared/fixtures/clone-models.json, e.g. `wearDetection`. Cached. */
    val key: String get() = KEYS[ordinal]

    /** Allowed values. For on/off options the first value is "off", the second "on". Cached, unmodifiable. */
    val values: List<Int> get() = VALUES[ordinal]

    private fun computeValues(): List<Int> = when (this) {
            WEAR_DETECTION, GAME_MODE, WIND_NOISE -> listOf(0, 1)
            ANC_FILTER -> ANCFilter.entries.map { it.raw }
            HEAD_TRACKING -> listOf(1, 2, 3)
            // 01 = on (capture: set to 01, read back 01). 02 stood there before it was switched on: off, unconfirmed.
            CONVERSATION_AWARENESS -> listOf(2, 1)
            PRESS_SENSITIVITY_LEFT, PRESS_SENSITIVITY_RIGHT -> PRESS_SENSITIVITY_RANGE.toList()
            PRESS_TIMING -> (0..2).flatMap { long -> (0..2).map { speed -> pressTiming(speed, long) } }
            WIND_SENSITIVITY -> listOf(0, 1, 2)
            END_CALL -> listOf(0, 1)
            CONNECTION_POPUP -> listOf(1, 0) // inverted: 0 = popup on
            HEY_SIRI, CASE_CHIME, TOUCH_WHILE_WORN, ADAPTIVE_ANC, VIVID_TRANSPARENCY -> listOf(0, 1)
            DOUBLE_TAP_LEFT, DOUBLE_TAP_RIGHT -> (0..4).toList()
            PRESS_AND_HOLD_LEFT, PRESS_AND_HOLD_RIGHT -> (0..11).toList()
            TRIPLE_TAP_LEFT, TRIPLE_TAP_RIGHT -> (0..2).toList()
            FIVE_TAPS_LEFT, FIVE_TAPS_RIGHT, MULTIPOINT_SWITCHING -> listOf(0, 1)
            IN_EAR_SENSITIVITY_LEFT, IN_EAR_SENSITIVITY_RIGHT -> (0..100).toList()
            LEFT_RIGHT_ADAPT -> listOf(0, 1, 2, 3) // bit0 on, bit1 non-Chinese prompt (FlyCC)
            DIGITAL_CROWN -> listOf(0, 1)
            ANC_BUTTON -> listOf(0, 1, 2, 3)
            MAX_COLOR -> (0..9).toList() // Widest (Gen2) range; Gen1 is clamped to 0..4 by flag in ExtraSetting/Session/UI
            HEAD_GESTURES -> listOf(0, 0x10, 0x11)
            MULTIPOINT -> listOf(2, 1)
        }

    val isToggle: Boolean get() = when (this) {
        WEAR_DETECTION, GAME_MODE, WIND_NOISE, CONVERSATION_AWARENESS, CONNECTION_POPUP, HEY_SIRI, CASE_CHIME -> true
        else -> false
    }
    /** True only when the firmware reports a value this app has verified for this option. */
    fun supportsReportedValue(value: Int?): Boolean = value != null && value in values
    val onValue: Int? get() = if (isToggle) values[1] else null
    val offValue: Int? get() = if (isToggle) values[0] else null

    companion object {
        // Built once: key/values/of were rebuilt (split, ranges to lists, linear scan) on every access,
        // including per recomposition of the option rows and per packet in describe().
        private val KEYS: List<String> by lazy {
            entries.map { e -> e.name.lowercase().split('_').let { p -> p.first() + p.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercase) } } }
        }
        private val VALUES: List<List<Int>> by lazy {
            entries.map { java.util.Collections.unmodifiableList(it.computeValues()) }
        }
        private val BY_RAW: Array<BudsOption?> by lazy {
            arrayOfNulls<BudsOption>(entries.maxOf { it.raw } + 1).also { a -> entries.forEach { a[it.raw] = it } }
        }

        fun of(raw: Int): BudsOption? = BY_RAW.getOrNull(raw)

        /** Default of the press sensitivity ("Reset" in Flycc). */
        const val PRESS_SENSITIVITY_DEFAULT = 75

        /** Flycc/Studio slider range 1–100 % (1 = firmest, 100 = lightest). */
        val PRESS_SENSITIVITY_RANGE = 1..100

        /** Press timing byte: low nibble press speed, high nibble long press, each 0 (faster/shorter) … 2. */
        fun pressTiming(speed: Int, longPress: Int): Int = (longPress shl 4) or speed
    }
}

data class Level(val percent: Int, val charging: Boolean) {
    constructor(byte: Int) : this(byte and 0x7F, byte and 0x80 != 0)
}

data class Battery(val left: Level, val right: Level, val case: Level, val lidOpen: Boolean) {
    companion object {
        /** From `<right> <left> <case> <flags>`. */
        fun of(right: Int, left: Int, case: Int, flags: Int) =
            Battery(Level(left), Level(right), Level(case), flags and 0x80 != 0)
    }
}

/** The settings array returned by `0x2100 / 0A` (payload incl. the leading 0A). */
class DeviceSettings(val raw: ByteArray) {
    val noiseControl: NoiseControl? get() = byte(NOISE_CONTROL_INDEX)?.let { NoiseControl.of(it) }
    val ancFilter: ANCFilter? get() = byte(ANC_FILTER_INDEX)?.let { ANCFilter.of(it) }
    val eqPreset: EQPreset?
        get() = eqSelection?.let { if (it <= EQPreset.entries.size) EQPreset.of(it - 1) else null }

    /** The selected EQ group as `0x0900` counts it: 1–5 factory presets, 6+ custom slots. */
    val eqSelection: Int?
        get() {
            val b = byte(EQ_PRESET_INDEX) ?: return null
            val groups = b shr 4
            val index = b and 0x0F
            if (groups !in GROUP_RANGE || index >= groups) return null
            return index + 1
        }

    /** How many factory presets the buds have (high nibble of the EQ byte, at most the five FlyEQ knows). */
    val eqPresetCount: Int?
        get() {
            val groups = (byte(EQ_PRESET_INDEX) ?: return null) shr 4
            return if (groups in GROUP_RANGE) minOf(groups, EQPreset.entries.size) else null
        }

    /** Layout of the Flycc settings answer as on AB1571AM. Used to allow experimental writes on other chips. */
    val looksLikeFlycc: Boolean
        get() = raw.size > EQ_PRESET_INDEX && raw.u8(0) == VendorSub.SETTINGS && noiseControl != null && eqSelection != null

    /**
     * The full AB1571AM layout (every known setting index present, 5 or more EQ groups). Custom EQ on unverified chips
     * needs it; a shorter layout such as the Max V3 TB's (31 bytes, 3 groups) only gets noise, presets and options.
     */
    val hasFullFlyccLayout: Boolean
        get() = looksLikeFlycc && raw.size > BudsOption.CONVERSATION_AWARENESS.raw && (eqPresetCount ?: 0) >= 5

    /** Raw value of a further setting (index = setting id). */
    fun value(option: BudsOption): Int? = byte(option.raw)

    /** On/off state of a switch option; null if unknown or not a switch. */
    fun isOn(option: BudsOption): Boolean? {
        val v = value(option) ?: return null
        val on = option.onValue ?: return null
        return v == on
    }

    data class Change(val index: Int, val before: Int, val after: Int)

    /** Every byte that differs. */
    fun diff(other: DeviceSettings): List<Change> {
        var out: MutableList<Change>? = null
        for (i in 0 until maxOf(raw.size, other.raw.size)) {
            val a = byte(i) ?: -1
            val b = other.byte(i) ?: -1
            if (a != b) (out ?: mutableListOf<Change>().also { out = it }) += Change(i, a, b)
        }
        return out ?: emptyList()
    }

    fun byte(i: Int): Int? = if (i in raw.indices) raw.u8(i) else null

    /** A copy with one byte changed (demo buds, tests). */
    fun with(index: Int, value: Int): DeviceSettings =
        DeviceSettings(raw.copyOf().also { it[index] = value.toByte() })

    override fun equals(other: Any?) = other is DeviceSettings && other.raw.contentEquals(raw)
    override fun hashCode() = raw.contentHashCode()

    companion object {
        const val NOISE_CONTROL_INDEX = 9
        const val ANC_FILTER_INDEX = 8

        /**
         * High nibble: number of EQ groups (5 factory presets, +1 per custom slot ever saved), low nibble: the
         * selected group, 0-based.
         */
        const val EQ_PRESET_INDEX = 10
        /** EQ groups the settings byte announces: AB1571AM 5 + 4 custom slots, the Max V3 TB (AB1562E) only 3. */
        val GROUP_RANGE = 3..9
    }
}

/** Everything we understand about a received frame. */
sealed class FlyccMessage {
    data class BatteryMsg(val battery: Battery) : FlyccMessage()
    data class Settings(val settings: DeviceSettings) : FlyccMessage()
    data class SetAck(val setting: Int, val ok: Boolean) : FlyccMessage()
    data class NoiseControlChanged(val value: NoiseControl) : FlyccMessage()
    data class GameModeChanged(val on: Boolean) : FlyccMessage()
    data class ConversationAwarenessChanged(val on: Boolean) : FlyccMessage()
    data class StatusEvent(val event: Int) : FlyccMessage()
    class Info(val data: ByteArray) : FlyccMessage()
    class NvkeyValue(val value: ByteArray) : FlyccMessage()

    /** Answer to `0x0E03`: status 00 = accepted. */
    data class PeqAck(val ok: Boolean) : FlyccMessage()
    data class Other(val packet: RacePacket) : FlyccMessage()

    companion object {
        fun of(p: RacePacket): FlyccMessage {
            val d = p.payload
            if (p.type == RaceType.COMMAND || p.type == RaceType.COMMAND_NO_RESPONSE) return Other(p)
            if (p.id == RaceID.PEQ_REALTIME) return PeqAck(d.isNotEmpty() && d.u8(0) == 0)
            if (p.id == RaceID.NVKEY_READ) return NvkeyValue(
                // Payload is le16(value size) + value; never let trailing bytes
                // past the declared size into the value (identity read-back
                // compares byte-equal, and the partner path truncates too).
                if (d.size > 2) d.copyOfRange(2, minOf(d.size, 2 + d.u16(0))) else ByteArray(0))
            if (p.id != RaceID.VENDOR || d.isEmpty()) return Other(p)
            return when (d.u8(0)) {
                VendorSub.STATUS -> when {
                    d.size >= 6 && (d.u8(1) == 0x00 || d.u8(1) == 0x05) ->
                        BatteryMsg(Battery.of(d.u8(2), d.u8(3), d.u8(4), d.u8(5)))
                    d.size >= 3 && d.u8(1) == 0x08 ->
                        NoiseControl.of(d.u8(2))?.let { NoiseControlChanged(it) } ?: StatusEvent(d.u8(1))
                    // AB1562E (Max V3 TB): 0D 01 <R> <L> <case> <flags> <mode> 00; Off is not pushed.
                    d.size >= 7 && d.u8(1) == 0x01 ->
                        NoiseControl.of(d.u8(6))?.let { NoiseControlChanged(it) } ?: StatusEvent(d.u8(1))
                    d.size >= 3 && d.u8(1) == 0x07 -> GameModeChanged(d.u8(2) != 0)
                    // ULTRA v1.7T1/v1.8T1: [0x0D, 0x21, 1=on/2=off] when CA changes on phone/iPhone.
                    d.size >= 3 && d.u8(1) == 0x21 && (d.u8(2) == 1 || d.u8(2) == 2) ->
                        ConversationAwarenessChanged(d.u8(2) == 1)
                    d.size >= 2 -> StatusEvent(d.u8(1))
                    else -> Other(p)
                }
                VendorSub.SETTINGS -> if (d.size > DeviceSettings.EQ_PRESET_INDEX) Settings(DeviceSettings(d)) else Other(p)
                VendorSub.SET -> if (d.size >= 5) SetAck(d.u8(1), d.u8(2) == 1 && d.u8(3) == 0 && d.u8(4) == 0) else Other(p)
                VendorSub.INFO -> Info(d)
                else -> Other(p)
            }
        }

        /** The battery part at the end of the `09` info answer has the same layout as the status push. */
        fun batteryFromInfo(d: ByteArray): Battery? {
            if (d.isEmpty() || d.u8(0) != VendorSub.INFO || d.size < 12) return null
            val n = d.size
            return Battery.of(d.u8(n - 4), d.u8(n - 3), d.u8(n - 2), d.u8(n - 1))
        }
    }
}

/** Frames the app sends. Every one of them must pass [OutgoingGuard]. */
object FlyccCommand {
    /** `0x2100 / 09`: device info. Flycc on iOS sends prj = 0x45. */
    fun requestInfo(prj: Int = 0x45): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, RaceID.VENDOR, bytesOf(VendorSub.INFO, 0x44, prj, 0x56, 0x49, 0x43, prj))

    /** `0x2100 / 0A`: read all settings. Starts the 0D status push. */
    fun requestSettings(): ByteArray = RaceFrame.encode(RaceType.COMMAND, RaceID.VENDOR, bytesOf(VendorSub.SETTINGS))

    /** `0x0A00`: read an NVKEY (read only). */
    fun requestNVKey(key: Int, maxLength: Int = 1000): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_READ, le16(key) + le16(maxLength))

    fun set(noise: NoiseControl): ByteArray = set(SettingID.NOISE_CONTROL, noise.raw)
    fun set(preset: EQPreset): ByteArray = set(SettingID.EQ_PRESET, preset.raw)
    fun set(option: BudsOption, value: Int): ByteArray = set(option.raw, value)

    /** `0x2C83`: read one MMI config module (SDK AB1568 branch, read only). */
    fun requestMMIConfig(module: Int): ByteArray = RaceFrame.encode(RaceType.COMMAND, RaceID.MMI_CONFIG_GET, le16(module))

    /** `0x0CCF`: audio stream info (read only, no payload). */
    fun requestAudioLink(): ByteArray = RaceFrame.encode(RaceType.COMMAND, RaceID.AUDIO_LINK, ByteArray(0))

    /** `0x1E08`: firmware build info (read only, no payload). */
    fun requestBuildInfo(): ByteArray = RaceFrame.encode(RaceType.COMMAND, RaceID.BUILD_INFO, ByteArray(0))

    /**
     * `0x0E03`: custom EQ curve (DSP realtime PEQ, RAM only). Coefficients for 44.1 and 48 kHz.
     * Replaces the active preset curve until a preset is selected again.
     */
    fun realtimePEQ(bands: List<PEQBand>, masterGain: Double = 0.0): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, RaceID.PEQ_REALTIME, AirohaPEQ.realtimePayload(bands, masterGain))

    /** `0x2100 / 0F <setting> 00 00 <value>`, byte layout exactly as Flycc. */
    internal fun set(setting: Int, value: Int): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, RaceID.VENDOR, bytesOf(VendorSub.SET, setting, 0, 0, value))
}

/** Chime / voice-prompt volume table, NVKEY 0xE084 (Studio dspControls.ts, AB157x layout). */
object ChimeVolume {
    const val KEY = 0xE084
    const val STOCK_LEVEL = 13
    fun isLayout(raw: ByteArray): Boolean {
        if (raw.size < 4) return false
        val levels = raw.u8(0)
        if (levels !in 2..101 || raw.size < 4 + levels || raw.u8(1) >= levels) return false
        for (i in 0 until levels) {
            val pct = raw.u8(4 + i)
            if (pct > 100 || (i > 0 && pct < raw.u8(3 + i))) return false
        }
        return true
    }
    /** Level, curve percent at that level (`byte[4 + level]`) and its approx. prompt gain. */
    data class Config(val level: Int, val maxLevel: Int, val percent: Int, val approxCentiDb: Int)

    /** Stock 865.10 prompt gain table (NVKEY 0xE014, 0.01 dB); site `promptGainDbForPercent`. */
    private val PROMPT_GAIN_CDB = intArrayOf(-5850, -5550, -5250, -4950, -4650, -4350, -4050, -3750,
        -3550, -3250, -2950, -2650, -2350, -2050, -1750, -1550)

    /** Approx. prompt gain (0.01 dB) the firmware derives from a curve percentage. */
    fun approxCentiDbForPercent(percent: Int): Int {
        val idx = (PROMPT_GAIN_CDB.size * percent.coerceIn(0, 100) / 100)
            .coerceAtMost(PROMPT_GAIN_CDB.size - 1)
        return PROMPT_GAIN_CDB[idx]
    }

    /** Parsed config, or null when the record is not the AB157x layout. */
    fun parse(raw: ByteArray): Config? = if (isLayout(raw)) {
        val percent = raw.u8(4 + raw.u8(1))
        Config(raw.u8(1), raw.u8(0) - 1, percent, approxCentiDbForPercent(percent))
    } else null
    /** Copy of [raw] with only byte[1] set (clamped); null when layout invalid. */
    fun encode(raw: ByteArray, level: Int): ByteArray? {
        if (!isLayout(raw)) return null
        return raw.copyOf().also { it[1] = level.coerceIn(0, raw.u8(0) - 1).toByte() }
    }
    val stockRaw: ByteArray = bytesOf(0x10, 0x0d, 0x0f, 0x00, 0x00, 0x07, 0x0d, 0x14,
        0x1b, 0x21, 0x28, 0x2f, 0x35, 0x3c, 0x43, 0x49, 0x50, 0x57, 0x5d, 0x64)
}
