package io.github.ilay33.airrepsstudio.race.help

import io.github.ilay33.airrepsstudio.race.protocol.Battery
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl

/**
 * Help / "Something feels off?" guided check (additive, read-only).
 *
 * Pure logic over state the app already has: connection readiness, whether
 * the buds went silent (another app may hold the control channel), battery
 * both sides + case, the in-ear (wear detection) setting as reported, and
 * the current listening mode. Nothing here writes to the earbuds, and
 * anything not reported stays [Severity.UNKNOWN] instead of being guessed.
 * There is no live in-ear sensor reading in existing state, so in-ear is
 * the wear-detection setting only — the UI wording says so.
 */
object HelpCheck {
    enum class Severity { OK, ATTENTION, UNKNOWN }

    enum class FindingId {
        NOT_CONNECTED, SILENT, BATTERY_LOW, BATTERY_GAP, BATTERY_UNKNOWN,
        WEAR_OFF, WEAR_UNKNOWN, LISTENING_OFF, LISTENING_UNKNOWN, ALL_GOOD,
    }

    /** [value] carries the percent / gap where a finding has one. */
    data class Finding(val id: FindingId, val severity: Severity, val value: Int? = null)

    data class Input(
        val isReady: Boolean,
        val isSilent: Boolean,
        val battery: Battery?,
        /** Wear-detection setting as reported; null = not reported. */
        val wearDetection: Boolean?,
        val noiseControl: NoiseControl?,
    )

    const val LOW_PERCENT = 20
    const val GAP_PERCENT = 25

    fun findings(input: Input): List<Finding> {
        if (!input.isReady) {
            return listOf(Finding(FindingId.NOT_CONNECTED, Severity.ATTENTION))
        }
        // At most 5 findings (silent + low + gap + wear + listening).
        val out = ArrayList<Finding>(5)
        if (input.isSilent) out += Finding(FindingId.SILENT, Severity.ATTENTION)

        val battery = input.battery
        if (battery == null) {
            out += Finding(FindingId.BATTERY_UNKNOWN, Severity.UNKNOWN)
        } else {
            val low = minOf(battery.left.percent, battery.right.percent)
            // A low side that is charging in the case is already being fixed.
            val lowCharging = when (low) {
                battery.left.percent -> battery.left.charging
                else -> battery.right.charging
            }
            if (low <= LOW_PERCENT && !lowCharging) {
                out += Finding(FindingId.BATTERY_LOW, Severity.ATTENTION, low)
            }
            val gap = kotlin.math.abs(battery.left.percent - battery.right.percent)
            if (gap >= GAP_PERCENT) {
                out += Finding(FindingId.BATTERY_GAP, Severity.ATTENTION, gap)
            }
        }

        when (input.wearDetection) {
            false -> out += Finding(FindingId.WEAR_OFF, Severity.ATTENTION)
            null -> out += Finding(FindingId.WEAR_UNKNOWN, Severity.UNKNOWN)
            true -> Unit
        }

        when (input.noiseControl) {
            NoiseControl.OFF -> out += Finding(FindingId.LISTENING_OFF, Severity.ATTENTION)
            null -> out += Finding(FindingId.LISTENING_UNKNOWN, Severity.UNKNOWN)
            else -> Unit
        }

        if (out.isEmpty()) out += Finding(FindingId.ALL_GOOD, Severity.OK)
        return out
    }

    /** Worst severity wins; unknown never hides an attention finding. */
    fun overall(findings: List<Finding>): Severity {
        var unknown = false
        for (finding in findings) {
            when (finding.severity) {
                Severity.ATTENTION -> return Severity.ATTENTION
                Severity.UNKNOWN -> unknown = true
                Severity.OK -> Unit
            }
        }
        return if (unknown) Severity.UNKNOWN else Severity.OK
    }

    /** Common problems, problem-first; the UI maps each to a known fix. */
    enum class ProblemId { ONE_BUD_QUIET, ANC_WEAK, WONT_CONNECT, BATTERY_DRAINS, SOUND_WRONG }

    val problems: List<ProblemId> = ProblemId.entries
}
