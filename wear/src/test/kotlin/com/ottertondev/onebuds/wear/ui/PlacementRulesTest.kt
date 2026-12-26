package com.ottertondev.onebuds.wear.ui

import com.ottertondev.onebuds.protocol.BudsPlacement
import com.ottertondev.onebuds.protocol.BudsStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementRulesTest {

    @Test
    fun `a bud in the closed case is hidden from the battery row`() {
        val status = BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CLOSED_CASE,
            rightPlacement = BudsPlacement.IDLE,
        )

        val gauges = batteryGauges(status)

        assertEquals(2, gauges.size)
        assertEquals(
            listOf(BatteryGaugeSide.RIGHT, BatteryGaugeSide.CASE),
            gauges.map { it.side },
        )
        assertFalse(gauges.any { it.side == BatteryGaugeSide.LEFT })
    }

    @Test
    fun `a bud in the open case keeps its bud icon`() {
        val status = BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.IDLE,
        )

        val gauges = batteryGauges(status)

        assertEquals(3, gauges.size)
        val left = gauges.first { it.side == BatteryGaugeSide.LEFT }
        assertFalse(left.usesCaseIcon)
        assertEquals(57, left.percent)
        val right = gauges.first { it.side == BatteryGaugeSide.RIGHT }
        assertFalse(right.usesCaseIcon)
        val case = gauges.last()
        assertEquals(BatteryGaugeSide.CASE, case.side)
        assertTrue(case.usesCaseIcon)
    }
    @Test
    fun `both buds in the open case keep their bud icons and only the case uses the case icon`() {
        val status = BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.CASE,
        )

        val gauges = batteryGauges(status)

        assertEquals(
            listOf(BatteryGaugeSide.LEFT, BatteryGaugeSide.RIGHT, BatteryGaugeSide.CASE),
            gauges.map { it.side },
        )
        assertFalse(gauges.first { it.side == BatteryGaugeSide.LEFT }.usesCaseIcon)
        assertFalse(gauges.first { it.side == BatteryGaugeSide.RIGHT }.usesCaseIcon)
        assertTrue(gauges.first { it.side == BatteryGaugeSide.CASE }.usesCaseIcon)
    }
    @Test
    fun `worn or disconnected buds are normal and hide the case battery`() {
        val status = BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.DISCONNECTED,
        )

        val gauges = batteryGauges(status)

        assertEquals(2, gauges.size)
        assertEquals(
            listOf(BatteryGaugeSide.LEFT, BatteryGaugeSide.RIGHT),
            gauges.map { it.side },
        )
    }

    @Test
    fun `idle out buds are normal and hide the case battery`() {
        val status = BudsStatus(
            leftPlacement = BudsPlacement.IDLE,
            rightPlacement = BudsPlacement.IDLE,
        )

        val gauges = batteryGauges(status)

        assertEquals(2, gauges.size)
        assertFalse(gauges.any { it.side == BatteryGaugeSide.CASE })
    }

    @Test
    fun `missing or unknown placement shows everything`() {
        val missing = batteryGauges(
            BudsStatus(leftBattery = 57, rightBattery = 22, caseBattery = 86),
        )
        assertEquals(3, missing.size)

        val unknown = batteryGauges(
            BudsStatus(
                leftBattery = 57,
                rightBattery = 22,
                caseBattery = 86,
                leftPlacement = BudsPlacement.WEARING,
                rightPlacement = BudsPlacement.UNKNOWN,
            ),
        )
        assertEquals(3, unknown.size)
    }
    @Test
    fun `both buds in the closed case is the asleep presentation`() {
        val presentation = placementPresentation(
            BudsStatus(
                leftPlacement = BudsPlacement.CLOSED_CASE,
                rightPlacement = BudsPlacement.CLOSED_CASE,
            ),
        )

        assertTrue(presentation.asleep)
        assertEquals(BudVisibility.HIDDEN, presentation.left)
        assertEquals(BudVisibility.HIDDEN, presentation.right)
        assertFalse(presentation.showCaseBattery)
        assertEquals(
            0,
            batteryGauges(
                BudsStatus(
                    leftPlacement = BudsPlacement.CLOSED_CASE,
                    rightPlacement = BudsPlacement.CLOSED_CASE,
                ),
            ).size,
        )
    }

    @Test
    fun `one bud worn is only confident when both placements are known`() {
        val oneSided = placementPresentation(
            BudsStatus(
                leftPlacement = BudsPlacement.WEARING,
                rightPlacement = BudsPlacement.IDLE,
            ),
        )
        assertTrue(oneSided.oneBudWorn)
        assertFalse(oneSided.bothWorn)

        val unknownOther = placementPresentation(
            BudsStatus(
                leftPlacement = BudsPlacement.WEARING,
                rightPlacement = BudsPlacement.UNKNOWN,
            ),
        )
        assertFalse(unknownOther.oneBudWorn)

        val missingOther = placementPresentation(
            BudsStatus(leftPlacement = BudsPlacement.WEARING),
        )
        assertFalse(missingOther.oneBudWorn)

        val bothWorn = placementPresentation(
            BudsStatus(
                leftPlacement = BudsPlacement.WEARING,
                rightPlacement = BudsPlacement.WEARING,
            ),
        )
        assertFalse(bothWorn.oneBudWorn)
        assertTrue(bothWorn.bothWorn)
    }
}