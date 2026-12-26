package com.ottertondev.onebuds.wear.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomEqTest {

    private fun record(name: String) = DeviceRecord(address = "AA:BB", name = name)

    @Test
    fun `custom eq editor is visible only on the confirmed models`() {
        listOf(BudsModel.BUDS3_FE, BudsModel.BUDS3_PRO, BudsModel.BUDS4_PRO).forEach { model ->
            assertTrue(model.name, model.capabilities.supportsCustomEqualizer)
            assertNotNull(model.name, model.capabilities.customEqEditor)
        }
        listOf(
            BudsModel.BUDS_FE, BudsModel.BUDS2, BudsModel.BUDS2_PRO,
            BudsModel.BUDS3, BudsModel.BUDS4, BudsModel.UNKNOWN,
        ).forEach { model ->
            assertFalse(model.name, model.capabilities.supportsCustomEqualizer)
            assertNull(model.name, model.capabilities.customEqEditor)
        }
    }

    @Test
    fun `custom eq visibility follows the device name lookup`() {
        assertNotNull(BudsModel.from(record("Kirati's Buds3 FE")).capabilities.customEqEditor)
        assertNotNull(BudsModel.from(record("Buds3 Pro")).capabilities.customEqEditor)
        assertNotNull(BudsModel.from(record("Buds4 Pro")).capabilities.customEqEditor)
        assertNull(BudsModel.from(record("Kirati's Buds FE")).capabilities.customEqEditor)
        assertNull(BudsModel.from(record("Galaxy Buds")).capabilities.customEqEditor)
    }

    @Test
    fun `confirmed layout is nine bands from 63 to 16k with gain -10 to 10`() {
        val layout = ConfirmedCustomEqLayout
        assertEquals(9, layout.bandCount)
        assertEquals(listOf("63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"), layout.labels)
        assertEquals(-10, layout.minGain)
        assertEquals(10, layout.maxGain)
    }

    @Test
    fun `layout normalizes and clamps stored bands`() {
        val layout = ConfirmedCustomEqLayout
        assertEquals(List(9) { 0 }, layout.normalize(null))
        assertEquals(List(9) { 0 }, layout.normalize(listOf(1, 2, 3)))
        assertEquals(
            listOf(-10, -5, 0, 5, 10, 0, 0, 0, 0),
            layout.normalize(listOf(-99, -5, 0, 5, 99, 0, 0, 0, 0)),
        )
    }

    @Test
    fun `vertical gain mapping is max at top center at zero and min at bottom`() {
        val layout = ConfirmedCustomEqLayout
        assertEquals(10, gainForHeight(layout, 0f, 100f))
        assertEquals(0, gainForHeight(layout, 50f, 100f))
        assertEquals(-10, gainForHeight(layout, 100f, 100f))
        assertEquals(10, gainForHeight(layout, -10f, 100f))
        assertEquals(-10, gainForHeight(layout, 140f, 100f))
        assertEquals(0, gainForHeight(layout, 50f, 0f))
        assertEquals(0f, fractionForGain(layout, 10), 0.0001f)
        assertEquals(0.5f, fractionForGain(layout, 0), 0.0001f)
        assertEquals(1f, fractionForGain(layout, -10), 0.0001f)
    }
}
