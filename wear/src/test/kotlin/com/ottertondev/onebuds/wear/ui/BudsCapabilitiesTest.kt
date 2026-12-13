package com.ottertondev.onebuds.wear.ui

import com.ottertondev.onebuds.protocol.NoiseMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudsCapabilitiesTest {

    private fun record(name: String, modelName: String? = null) =
        DeviceRecord(address = "AA:BB", name = name, modelName = modelName)

    @Test
    fun `buds3 fe exposes both levels but hides adaptive and conversation`() {
        val caps = BudsModel.from(record("Kirati's Buds3 FE")).capabilities

        assertEquals(0..4, caps.ancLevels)
        assertEquals(0..4, caps.ambientLevels)
        assertFalse(caps.supportsAdaptive)
        assertFalse(caps.supportsConversationDetection)
        assertTrue(caps.supportsCustomEqualizer)
        assertTrue(caps.supportsEqPresets)
        assertEquals(
            listOf(NoiseMode.OFF, NoiseMode.TRANSPARENT, NoiseMode.CANCELLING),
            caps.noiseModes,
        )
    }

    @Test
    fun `regular buds fe is pill only`() {
        val caps = BudsModel.from(record("Kirati's Buds FE")).capabilities

        assertNull(caps.ancLevels)
        assertNull(caps.ambientLevels)
        assertFalse(caps.supportsAdaptive)
        assertFalse(caps.supportsConversationDetection)
        assertFalse(caps.supportsEqPresets)
        assertEquals(
            listOf(NoiseMode.OFF, NoiseMode.TRANSPARENT, NoiseMode.CANCELLING),
            caps.noiseModes,
        )
    }

    @Test
    fun `model matching prefers fe and pro variants`() {
        assertEquals(BudsModel.BUDS3_FE, BudsModel.from(record("Buds3 FE")))
        assertEquals(BudsModel.BUDS_FE, BudsModel.from(record("Buds FE")))
        assertEquals(BudsModel.BUDS3_PRO, BudsModel.from(record("Buds3 Pro")))
        assertEquals(BudsModel.BUDS4_PRO, BudsModel.from(record("Buds4 Pro")))
        assertEquals(BudsModel.BUDS2_PRO, BudsModel.from(record("Buds2 Pro")))
        assertEquals(BudsModel.BUDS2, BudsModel.from(record("Buds2")))
        assertEquals(BudsModel.BUDS3, BudsModel.from(record("Buds3")))
        assertEquals(BudsModel.BUDS4, BudsModel.from(record("Buds4")))
    }

    @Test
    fun `unknown is conservative`() {
        val caps = BudsModel.from(record("Galaxy Buds")).capabilities

        assertNull(caps.ancLevels)
        assertNull(caps.ambientLevels)
        assertFalse(caps.supportsAdaptive)
        assertFalse(caps.supportsConversationDetection)
        assertFalse(caps.supportsCustomEqualizer)
        assertFalse(caps.supportsEqPresets)
        assertEquals(3, caps.noiseModes.size)
    }

    @Test
    fun `pro models keep adaptive and conversation`() {
        val caps = BudsModel.from(record("Buds3 Pro")).capabilities

        assertTrue(caps.supportsAdaptive)
        assertTrue(caps.supportsConversationDetection)
        assertTrue(caps.supportsEqPresets)
        assertEquals(0..4, caps.ancLevels)
        assertEquals(0..2, caps.ambientLevels)
    }
}