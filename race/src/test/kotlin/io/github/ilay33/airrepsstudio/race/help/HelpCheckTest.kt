package io.github.ilay33.airrepsstudio.race.help

import io.github.ilay33.airrepsstudio.race.protocol.Battery
import io.github.ilay33.airrepsstudio.race.protocol.Level
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpCheckTest {
    private fun input(
        ready: Boolean = true,
        silent: Boolean = false,
        battery: Battery? = Battery(Level(80, false), Level(75, false), Level(90, false), lidOpen = true),
        wear: Boolean? = true,
        noise: NoiseControl? = NoiseControl.ANC,
    ) = HelpCheck.Input(ready, silent, battery, wear, noise)

    private fun ids(i: HelpCheck.Input) = HelpCheck.findings(i).map { it.id }

    @Test fun healthyBudsAreAllGood() {
        val f = HelpCheck.findings(input())
        assertEquals(listOf(HelpCheck.FindingId.ALL_GOOD), f.map { it.id })
        assertEquals(HelpCheck.Severity.OK, HelpCheck.overall(f))
    }

    @Test fun notConnectedShortCircuits() {
        assertEquals(
            listOf(HelpCheck.FindingId.NOT_CONNECTED),
            ids(input(ready = false, battery = null, wear = null, noise = null)),
        )
    }

    @Test fun lowAndUnevenBatteryFlaggedWithValues() {
        val f = HelpCheck.findings(
            input(battery = Battery(Level(10, false), Level(70, false), Level(90, false), lidOpen = false)),
        )
        assertTrue(HelpCheck.FindingId.BATTERY_LOW in f.map { it.id })
        assertTrue(HelpCheck.FindingId.BATTERY_GAP in f.map { it.id })
        assertEquals(10, f.first { it.id == HelpCheck.FindingId.BATTERY_LOW }.value)
        assertEquals(60, f.first { it.id == HelpCheck.FindingId.BATTERY_GAP }.value)
        assertEquals(HelpCheck.Severity.ATTENTION, HelpCheck.overall(f))
    }

    @Test fun lowButChargingSideIsNotFlaggedLow() {
        val f = ids(
            input(battery = Battery(Level(10, true), Level(15, true), Level(90, true), lidOpen = true)),
        )
        assertTrue(HelpCheck.FindingId.BATTERY_LOW !in f)
    }

    @Test fun unreportedStateIsUnknownNotGuessed() {
        val f = HelpCheck.findings(input(battery = null, wear = null, noise = null))
        assertEquals(
            listOf(
                HelpCheck.FindingId.BATTERY_UNKNOWN,
                HelpCheck.FindingId.WEAR_UNKNOWN,
                HelpCheck.FindingId.LISTENING_UNKNOWN,
            ),
            f.map { it.id },
        )
        assertEquals(HelpCheck.Severity.UNKNOWN, HelpCheck.overall(f))
    }

    @Test fun silentWearOffAndListeningOff() {
        val f = ids(input(silent = true, wear = false, noise = NoiseControl.OFF))
        assertEquals(
            listOf(
                HelpCheck.FindingId.SILENT,
                HelpCheck.FindingId.WEAR_OFF,
                HelpCheck.FindingId.LISTENING_OFF,
            ),
            f,
        )
    }

    @Test fun problemsAreProblemFirstAndComplete() {
        assertEquals(HelpCheck.ProblemId.entries, HelpCheck.problems)
        assertEquals(5, HelpCheck.problems.size)
    }
}
