package com.ottertondev.onebuds.wear.ui

import androidx.compose.ui.graphics.Color
import com.ottertondev.onebuds.protocol.BudsPlacement
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.wear.ui.theme.OneBudsColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargingDisplayTest {

    @Test
    fun `charging is shown only for components parsed as charging`() {
        val status = BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.CASE,
            leftCharging = true,
            rightCharging = false,
            caseCharging = null,
        )

        val gauges = batteryGauges(status)
        assertTrue(gauges.first { it.side == BatteryGaugeSide.LEFT }.charging)
        assertFalse(gauges.first { it.side == BatteryGaugeSide.RIGHT }.charging)
        assertFalse(gauges.first { it.side == BatteryGaugeSide.CASE }.charging)
    }

    @Test
    fun `missing charging state never shows a glyph`() {
        val status = BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.CASE,
        )

        assertFalse(batteryGauges(status).any { it.charging })
        assertFalse(batteryGauges(null).any { it.charging })
    }

    @Test
    fun `open case buds keep their bud icons while charging`() {
        val status = BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.CASE,
            leftCharging = false,
            rightCharging = true,
            caseCharging = true,
        )

        val gauges = batteryGauges(status)
        val left = gauges.first { it.side == BatteryGaugeSide.LEFT }
        val right = gauges.first { it.side == BatteryGaugeSide.RIGHT }
        val case = gauges.first { it.side == BatteryGaugeSide.CASE }

        assertFalse(left.usesCaseIcon)
        assertFalse(right.usesCaseIcon)
        assertTrue(case.usesCaseIcon)
        assertFalse(left.charging)
        assertTrue(right.charging)
        assertTrue(case.charging)
    }

    @Test
    fun `charging rings use charging green and non-charging rings keep white`() {
        assertEquals(OneBudsColors.ChargingGreen, batteryRingColor(charging = true))
        assertEquals(Color.White, batteryRingColor(charging = false))
    }
}
