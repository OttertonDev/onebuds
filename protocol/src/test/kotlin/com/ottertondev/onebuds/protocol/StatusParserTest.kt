package com.ottertondev.onebuds.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusParserTest {

    private fun payload(vararg values: Pair<Int, Int>, size: Int = 32): ByteArray {
        val bytes = ByteArray(size)
        for ((index, value) in values) bytes[index] = value.toByte()
        return bytes
    }

    @Test
    fun `reads battery placement and noise mode from a status payload`() {
        val status = StatusParser.parseExtended(
            payload(
                2 to 88,
                3 to 91,
                6 to 0x03,
                7 to 42,
                12 to NoiseMode.CANCELLING.wire,
                23 to 2,
                24 to 1,
                26 to 1,
            )
        )

        assertEquals(88, status.leftBattery)
        assertEquals(91, status.rightBattery)
        assertEquals(42, status.caseBattery)
        assertEquals(true, status.leftWorn)
        assertEquals(true, status.rightWorn)
        assertEquals(NoiseMode.CANCELLING, status.noiseMode)
        assertEquals(2, status.ambientVolume)
        assertEquals(1, status.ancLevel)
        assertEquals(true, status.conversationDetection)
    }

    @Test
    fun `placement bitfield distinguishes each bud`() {
        val leftOnly = StatusParser.parseExtended(payload(6 to 0x01))
        assertEquals(true, leftOnly.leftWorn)
        assertEquals(false, leftOnly.rightWorn)

        val rightOnly = StatusParser.parseExtended(payload(6 to 0x02))
        assertEquals(false, rightOnly.leftWorn)
        assertEquals(true, rightOnly.rightWorn)
    }

    @Test
    fun `short payload yields a partial status instead of throwing`() {
        val status = StatusParser.parseExtended(payload(2 to 50, 3 to 51, size = 4))

        assertEquals(50, status.leftBattery)
        assertEquals(51, status.rightBattery)
        assertNull("field beyond the payload stays unknown", status.noiseMode)
        assertNull(status.caseBattery)
        assertNull(status.ambientVolume)
    }

    @Test
    fun `unknown noise mode byte is not invented`() {
        val status = StatusParser.parseExtended(payload(12 to 0x09))
        assertNull(status.noiseMode)
    }

    @Test
    fun `noise control change notification carries the mode in its first byte`() {
        val status = StatusParser.parseNoiseControlChanged(byteArrayOf(NoiseMode.TRANSPARENT.wire.toByte()))
        assertEquals(NoiseMode.TRANSPARENT, status?.noiseMode)

        assertNull("unknown mode byte", StatusParser.parseNoiseControlChanged(byteArrayOf(0x7F)))
        assertNull("empty payload", StatusParser.parseNoiseControlChanged(byteArrayOf()))
    }

    @Test
    fun `merge keeps known values when the update is partial`() {
        val known = BudsStatus(leftBattery = 80, rightBattery = 81, noiseMode = NoiseMode.OFF)
        val partial = BudsStatus(noiseMode = NoiseMode.ADAPTIVE)

        val merged = known.merge(partial)

        assertEquals(80, merged.leftBattery)
        assertEquals(81, merged.rightBattery)
        assertEquals(NoiseMode.ADAPTIVE, merged.noiseMode)
    }

    @Test
    fun `parser routes only the ids it understands`() {
        assertNull(StatusParser.parse(SppMessage(0x11, byteArrayOf(1))))
        assertEquals(
            NoiseMode.OFF,
            StatusParser.parse(
                SppMessage(MessageIds.NOISE_CONTROL_CHANGED, byteArrayOf(0x00))
            )?.noiseMode,
        )
    }
}
