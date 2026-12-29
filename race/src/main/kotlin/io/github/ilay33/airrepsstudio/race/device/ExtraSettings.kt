package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.VendorSub

/**
 * Settings in Flycc's `0A` settings array that FlyEQ can show but not change (read only, 2026-12-13).
 * Ids and value names from AirReps Studio (MIT), which cites Flycc's `SettingFragment`; value at index = setting id.
 * Nothing here is written (CLAUDE.md rules 3 and 6). `0xFF` = the model does not have it; the capability bits of the
 * `0x2100/09` info answer hide more, like Flycc does. Mirror of RaceKit/Sources/RaceKit/ExtraSettings.swift, checked
 * against shared/fixtures/extra-settings.json.
 */
enum class ExtraSetting(val key: String, val index: Int, val group: Group) {
    DOUBLE_TAP_LEFT("doubleTapLeft", 4, Group.CONTROLS),
    DOUBLE_TAP_RIGHT("doubleTapRight", 5, Group.CONTROLS),
    PRESS_AND_HOLD_LEFT("pressAndHoldLeft", 6, Group.CONTROLS),
    PRESS_AND_HOLD_RIGHT("pressAndHoldRight", 7, Group.CONTROLS),
    TRIPLE_TAP_LEFT("tripleTapLeft", 12, Group.CONTROLS),
    TRIPLE_TAP_RIGHT("tripleTapRight", 13, Group.CONTROLS),
    FIVE_TAPS_LEFT("fiveTapsLeft", 14, Group.CONTROLS),
    FIVE_TAPS_RIGHT("fiveTapsRight", 15, Group.CONTROLS),
    TOUCH_WHILE_WORN("touchWhileWorn", 30, Group.CONTROLS),
    IN_EAR_SENSITIVITY_LEFT("inEarSensitivityLeft", 31, Group.CONTROLS),
    IN_EAR_SENSITIVITY_RIGHT("inEarSensitivityRight", 32, Group.CONTROLS),
    HEY_SIRI("heySiri", 2, Group.FEATURES),
    CONNECTION_POPUP("connectionPopup", 3, Group.FEATURES),
    CASE_CHIME("caseChime", 23, Group.FEATURES),
    HEAD_GESTURES("headGestures", 34, Group.FEATURES),
    MULTIPOINT("multipoint", 36, Group.FEATURES),
    MULTIPOINT_SWITCHING("multipointSwitching", 21, Group.FEATURES),
    ADAPTIVE_ANC("adaptiveANC", 28, Group.FEATURES),
    VIVID_TRANSPARENCY("vividTransparency", 29, Group.FEATURES),
    DIGITAL_CROWN("digitalCrown", 24, Group.HEADPHONES),
    ANC_BUTTON("ancButton", 25, Group.HEADPHONES),
    MAX_COLOR("maxColor", 27, Group.HEADPHONES),
    LEFT_RIGHT_ADAPT("leftRightAdapt", 35, Group.FEATURES);

    enum class Group { CONTROLS, FEATURES, HEADPHONES }

    /** The value as read. Names are English keys from Flycc's lists (the app localizes them). */
    sealed interface Value {
        data object On : Value
        data object Off : Value
        data class Named(val name: String) : Value
        data class Percent(val percent: Int) : Value
        data class Raw(val value: Int) : Value
    }

    data class Reading(val setting: ExtraSetting, val value: Value) {
        /** For tests and the diagnostics export: "On", "Off", "42 %", the name, or "value 7". */
        val text: String
            get() = when (value) {
                Value.On -> "On"
                Value.Off -> "Off"
                is Value.Named -> value.name
                is Value.Percent -> "${value.percent} %"
                is Value.Raw -> "value ${value.value}"
            }
    }

    internal fun decode(v: Int, maxColorIsGen2: Boolean = false): Value? {
        fun name(list: List<String>): Value = list.getOrNull(v)?.let { Value.Named(it) } ?: Value.Raw(v)
        return when (this) {
            DOUBLE_TAP_LEFT, DOUBLE_TAP_RIGHT -> name(DOUBLE_TAP)
            PRESS_AND_HOLD_LEFT, PRESS_AND_HOLD_RIGHT -> name(PRESS_AND_HOLD)
            TRIPLE_TAP_LEFT, TRIPLE_TAP_RIGHT -> name(TRIPLE_TAP)
            FIVE_TAPS_LEFT, FIVE_TAPS_RIGHT -> name(FIVE_TAPS)
            ANC_BUTTON -> name(ANC_BUTTON_NAMES)
            // Gen1 has 5 colors (0..4), Gen2 10 (0..9); an out-of-range read shows as 0 like the site.
            MAX_COLOR -> Value.Named((if (maxColorIsGen2) MAX2_COLOR_NAMES else MAX_COLOR_NAMES)
                .let { it.getOrNull(v) ?: it[0] })
            LEFT_RIGHT_ADAPT -> if (v and 1 == 1) Value.On else Value.Off
            DIGITAL_CROWN -> if (v <= 1) name(DIGITAL_CROWN_NAMES) else Value.Raw(v)
            CONNECTION_POPUP -> if (v == 0) Value.On else Value.Off
            HEY_SIRI, CASE_CHIME, TOUCH_WHILE_WORN -> when (v) { 1 -> Value.On; 0 -> Value.Off; else -> Value.Raw(v) }
            ADAPTIVE_ANC, VIVID_TRANSPARENCY -> if (v != 0) Value.On else Value.Off
            IN_EAR_SENSITIVITY_LEFT, IN_EAR_SENSITIVITY_RIGHT -> if (v <= 100) Value.Percent(v) else null
            HEAD_GESTURES -> if (v and 0x10 == 0) Value.Off
                else Value.Named(if (v and 0x0F == 1) "On, shake to accept" else "On, nod to accept")
            MULTIPOINT -> when (v) { 1 -> Value.On; 2 -> Value.Off; else -> null }
            MULTIPOINT_SWITCHING -> when (v) { 0 -> Value.Named("Smart"); 1 -> Value.Named("Normal"); else -> null }
        }
    }

    companion object {
        val PRESS_AND_HOLD = listOf("Voice Control", "ANC / Transparency", "ANC / Off / Transparency",
            "Off / Transparency / Adaptive", "Off / Adaptive / ANC", "Transparency / Adaptive / ANC", "Off / Transparency",
            "Off / Adaptive", "Off / ANC", "Transparency / Adaptive", "Adaptive / ANC", "Off / Transparency / Adaptive / ANC")
        val DOUBLE_TAP = listOf("Voice Control", "Play / Pause", "Next Track", "Previous Track", "Off")
        val TRIPLE_TAP = listOf("Off", "ANC / Transparency", "ANC / Off / Transparency")
        val FIVE_TAPS = listOf("Off", "Low-latency mode on/off")
        val ANC_BUTTON_NAMES = listOf("ANC / Off", "Transparency / Off", "ANC / Transparency", "ANC / Off / Transparency")
        val DIGITAL_CROWN_NAMES = listOf("Back to Front", "Front to Back")
        /** Setting 27 Max colours 0..4 (FlyEQ main, final table). */
        val MAX_COLOR_NAMES = listOf("Space Gray", "Silver", "Green", "Sky Blue", "Pink")
        /** Ten colours 0..9 only when info flags2 bit 6 is set: + 5..9. */
        val MAX2_COLOR_NAMES = MAX_COLOR_NAMES + listOf("Midnight", "Starlight", "Blue", "Orange", "Purple")

        /** Max color generation from the `0x2100/09` info answer (flags2 `0x40`); no info = Gen 1. */
        fun maxColorIsGen2(info: ByteArray?): Boolean = Capabilities(info).maxColorIsGen2
        /** Highest legal Max color index for these buds: Gen 1 = 4, Gen 2 = 9. */
        fun maxColorLimit(info: ByteArray?): Int =
            (if (maxColorIsGen2(info)) MAX2_COLOR_NAMES else MAX_COLOR_NAMES).size - 1
        /** A Max color index clamped to the generation's range (site `setMaxColor`). Display only: writes refuse, below. */
        fun clampMaxColor(value: Int, info: ByteArray?): Int = value.coerceIn(0, maxColorLimit(info))

        /**
         * Colours setting 27 may be written to from [current] (upstream FlyEQ): the two tables never cross -
         * a current 0..4 stays in 0..4 and a current 5..9 stays in 5..9. The 5..9 table additionally needs
         * project 0x81 with info flags2 bit 6; without that proof (or with an unknown current) nothing is
         * writable, so a picked Max V3 / Gen 1 unit can never be written a 5..9 colour, nor the reverse.
         */
        fun maxColorChoices(current: Int?, info: ByteArray?): List<Int> = when {
            current == null -> emptyList()
            current in 0..4 -> (0..4).toList()
            current in 5..9 ->
                if (Capabilities(info).let { it.project == 0x81 && it.maxColorIsGen2 }) (5..9).toList()
                else emptyList()
            else -> emptyList()
        }

        /** Whether writing Max colour [value] from [current] is allowed; see [maxColorChoices]. */
        fun maxColorWriteAllowed(current: Int?, value: Int, info: ByteArray?): Boolean =
            value in maxColorChoices(current, info)

        /** What the buds report, in display order; settings the model does not have are left out. */
        fun read(settings: ByteArray, info: ByteArray?): List<Reading> {
            val raw = settings.map { it.toInt() and 0xFF }
            if (raw.size <= 10 || raw[0] != VendorSub.SETTINGS || raw[3] > 1) return emptyList()
            val caps = Capabilities(info)
            return entries.mapNotNull { s ->
                val v = raw.getOrNull(s.index) ?: return@mapNotNull null
                if (v == 0xFF || !caps.allows(s)) return@mapNotNull null
                s.decode(v, caps.maxColorIsGen2)?.let { Reading(s, it) }
            }
        }
    }

    private class Capabilities(info: ByteArray?) {
        val project: Int?
        val flags1: Int?
        val flags2: Int?

        init {
            val i = info?.map { it.toInt() and 0xFF }
            if (i != null && i.size >= 3 && i[0] == VendorSub.INFO) {
                project = i[1]; flags1 = i[2]
                flags2 = if (i.size > 7 && (i[1] != 0 || i[7] != 0)) i[7] else null
            } else { project = null; flags1 = null; flags2 = null }
        }

        val isMax get() = project == 0x80 || project == 0x81

        /** AirPods Max Gen 2 color table (site `maxColorIsGen2`: flags2 bit 6). */
        val maxColorIsGen2 get() = flags2 != null && flags2 and 0x40 != 0

        fun allows(s: ExtraSetting): Boolean = when (s) {
            DIGITAL_CROWN, ANC_BUTTON, MAX_COLOR -> isMax
            DOUBLE_TAP_LEFT, DOUBLE_TAP_RIGHT, PRESS_AND_HOLD_LEFT, PRESS_AND_HOLD_RIGHT, TRIPLE_TAP_LEFT, TRIPLE_TAP_RIGHT,
            IN_EAR_SENSITIVITY_RIGHT -> !isMax
            FIVE_TAPS_LEFT, FIVE_TAPS_RIGHT -> !isMax && (flags1 == null || flags1 and 0x10 != 0)
            HEY_SIRI -> flags1 == null || flags1 and 0x01 != 0
            CONNECTION_POPUP -> flags2 == null || flags2 and 0x10 != 0
            MULTIPOINT_SWITCHING -> flags2 == null || flags2 and 0x04 != 0
            else -> true
        }
    }
}
