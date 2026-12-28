package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.Battery
import io.github.ilay33.airrepsstudio.race.sound.from

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryIndicatorsTest {
    @Test fun mapsEachPartAndItsChargingBitIndependently() {
        val result = BatteryIndicators.from(Battery.of(right = 81, left = 0x80 or 95, case = 0x80 or 63, flags = 0x80))

        assertEquals(BatteryIndicators.Indicator(95, true), result.left)
        assertEquals(BatteryIndicators.Indicator(81, false), result.right)
        assertEquals(BatteryIndicators.Indicator(63, true), result.case)
    }

    @Test fun absentOrInvalidLevelsStayUnknown() {
        assertEquals(BatteryIndicators.Indicator(null, false), BatteryIndicators.from(null).left)
        val result = BatteryIndicators.from(Battery.of(right = 0xFF, left = 127, case = 0xE5, flags = 0))

        assertEquals(BatteryIndicators.Indicator(null, false), result.left)
        assertEquals(BatteryIndicators.Indicator(null, false), result.right)
        assertEquals(BatteryIndicators.Indicator(null, false), result.case)
    }
}
