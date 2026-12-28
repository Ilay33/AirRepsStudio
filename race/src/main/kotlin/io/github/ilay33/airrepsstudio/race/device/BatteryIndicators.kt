package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.Battery
import io.github.ilay33.airrepsstudio.race.protocol.Level
import io.github.ilay33.airrepsstudio.race.sound.from

/** Values suitable for separate left, right, and case indicators without guessing missing readings. */
data class BatteryIndicators(
    val left: Indicator,
    val right: Indicator,
    val case: Indicator,
) {
    data class Indicator(val percent: Int?, val charging: Boolean) {
        val isKnown: Boolean get() = percent != null
    }

    companion object {
        fun from(battery: Battery?): BatteryIndicators = BatteryIndicators(
            left = battery?.left?.toIndicator() ?: Indicator(null, false),
            right = battery?.right?.toIndicator() ?: Indicator(null, false),
            case = battery?.case?.toIndicator() ?: Indicator(null, false),
        )

        private fun Level.toIndicator() =
            if (percent in 0..100) Indicator(percent, charging) else Indicator(null, false)
    }
}
