package com.ottertondev.onebuds.wear.ui

import com.ottertondev.onebuds.protocol.MessageIds
import com.ottertondev.onebuds.protocol.SppMessage
import com.ottertondev.onebuds.protocol.StatusParser
import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryDisplayTest {

    @Test
    fun `unknown case battery is not shown as zero percent`() {
        assertEquals("--", batteryText(null, isCase = true))
        assertEquals("--", batteryText(0, isCase = true))
    }

    @Test
    fun `known case battery and bud percentages remain literal`() {
        assertEquals("64%", batteryText(64, isCase = true))
        assertEquals("0%", batteryText(0))
        assertEquals("82%", batteryText(82))
    }

    @Test
    fun `a parsed realistic 97 percent frame displays as 97`() {
        val payload = ByteArray(60).apply {
            this[2] = 97
            this[3] = 97
            this[6] = 0x33
            this[7] = 97
        }
        val status = StatusParser.parse(
            SppMessage(MessageIds.EXTENDED_STATUS, payload),
        )!!

        assertEquals(97, status.leftBattery)
        assertEquals("97%", batteryText(status.leftBattery))
        assertEquals("97%", batteryText(status.caseBattery, isCase = true))
    }

    @Test
    fun `unknown and out-of-range battery show a placeholder`() {
        assertEquals("--", batteryText(null))
        assertEquals("--", batteryText(151))
        assertEquals("--", batteryText(-1))
    }
}