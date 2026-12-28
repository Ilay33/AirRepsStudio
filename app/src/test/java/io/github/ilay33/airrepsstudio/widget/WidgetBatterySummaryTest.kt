package io.github.ilay33.airrepsstudio.widget

import io.github.ilay33.airrepsstudio.race.protocol.Level
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetBatterySummaryTest {
    @Test fun disconnectedSnapshotRestoresIndependentLastKnownReadings() {
        val previous = WidgetSnapshot(
            connected = true,
            left = Level(95, true),
            right = Level(81, false),
            case = Level(63, false),
            noise = NoiseControl.ANC,
        )

        val restored = WidgetSnapshot(connected = false).withLastKnownBattery(previous)

        assertEquals(false, restored.connected)
        assertEquals(Level(95, true), restored.left)
        assertEquals(Level(81, false), restored.right)
        assertEquals(Level(63, false), restored.case)
        assertEquals(NoiseControl.ANC, restored.noise)
    }

    @Test fun connectedSnapshotUsesCurrentPerPartReadings() {
        val previous = WidgetSnapshot(left = Level(95, false), right = Level(81, false), case = Level(63, false))
        val current = WidgetSnapshot(connected = true, left = Level(92, false), right = null, case = Level(62, true))

        val shown = current.withLastKnownBattery(previous)

        assertEquals(Level(92, false), shown.left)
        assertEquals(null, shown.right)
        assertEquals(Level(62, true), shown.case)
    }

    @Test fun keepsLeftRightAndCaseDistinctAndMarksChargingPart() {
        assertEquals(
            "L 95%⚡ · R 81% · Case 63%",
            widgetBatterySummary(Level(95, true), Level(81, false), Level(63, false)),
        )
    }

    @Test fun unknownOrOutOfRangePartsStayUnknownIndependently() {
        assertEquals("L – · R 81% · Case –", widgetBatterySummary(Level(101, true), Level(81, false), null))
    }

    @Test fun quickSettingsUsesCompactIndependentLeftRightAndCaseValues() {
        assertEquals("L95%⚡ R81% C63%", tileBatterySummary(Level(95, true), Level(81, false), Level(63, false)))
    }
}
