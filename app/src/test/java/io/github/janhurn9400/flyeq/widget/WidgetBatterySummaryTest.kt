package io.github.janhurn9400.flyeq.widget

import io.github.janhurn9400.flyeq.race.Level
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetBatterySummaryTest {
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
