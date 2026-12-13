package com.ottertondev.onebuds.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusParserTest {

    private fun payload(vararg values: Pair<Int, Int>, size: Int = 60): ByteArray {
        val bytes = ByteArray(size)
        for ((index, value) in values) bytes[index] = value.toByte()
        return bytes
    }

    @Test
    fun `reads battery placement and noise mode from a large status payload`() {
        val status = StatusParser.parseExtended(
            payload(
                2 to 88,
                3 to 91,
                6 to 0x11,
                7 to 42,
                12 to NoiseMode.CANCELLING.wire,
                23 to 2,
                24 to 1,
                26 to 1,
                size = 60,
            )
        )

        assertEquals(88, status.leftBattery)
        assertEquals(91, status.rightBattery)
        assertNull("neither bud is in the case", status.caseBattery)
        assertEquals(true, status.leftWorn)
        assertEquals(true, status.rightWorn)
        assertEquals(NoiseMode.CANCELLING, status.noiseMode)
        assertEquals(2, status.ambientVolume)
        assertEquals(1, status.ancLevel)
        assertEquals(true, status.conversationDetection)
    }

    @Test
    fun `placement nibbles distinguish worn and case states`() {
        val leftWearing = StatusParser.parseExtended(payload(6 to 0x10))
        assertEquals(true, leftWearing.leftWorn)
        assertEquals(false, leftWearing.rightWorn)

        val rightWearing = StatusParser.parseExtended(payload(6 to 0x01))
        assertEquals(false, rightWearing.leftWorn)
        assertEquals(true, rightWearing.rightWorn)

        val leftInCase = StatusParser.parseExtended(payload(6 to 0x30))
        assertEquals(false, leftInCase.leftWorn)
        assertEquals(false, leftInCase.rightWorn)

        val bothIdle = StatusParser.parseExtended(payload(6 to 0x22))
        assertEquals(false, bothIdle.leftWorn)
        assertEquals(false, bothIdle.rightWorn)

        val closedCase = StatusParser.parseExtended(payload(6 to 0x04))
        assertEquals(false, closedCase.leftWorn)
        assertEquals(false, closedCase.rightWorn)
    }

    @Test
    fun `unknown placement nibble does not invent wear`() {
        val status = StatusParser.parseExtended(payload(6 to 0x5F, 7 to 42))

        assertNull(status.leftWorn)
        assertNull(status.rightWorn)
        assertNull("unknown placement cannot say a bud is in the case", status.caseBattery)
    }

    @Test
    fun `case battery is reported only when a bud is in the case`() {
        val wornOnly = StatusParser.parseExtended(payload(6 to 0x11, 7 to 42))
        assertNull(wornOnly.caseBattery)

        val leftInCase = StatusParser.parseExtended(payload(6 to 0x30, 7 to 42))
        assertEquals(42, leftInCase.caseBattery)

        val rightClosedCase = StatusParser.parseExtended(payload(6 to 0x04, 7 to 42))
        assertEquals(42, rightClosedCase.caseBattery)
    }

    @Test
    fun `short payload yields a partial status with unknown battery and placement`() {
        val status = StatusParser.parseExtended(
            payload(2 to 50, 3 to 51, 6 to 0x11, size = 7)
        )

        assertNull("battery needs payload size > 7", status.leftBattery)
        assertNull(status.rightBattery)
        assertNull(status.caseBattery)
        assertNull(status.leftWorn)
        assertNull(status.rightWorn)
        assertNull(status.noiseMode)
        assertNull(status.ambientVolume)
    }

    @Test
    fun `eight-byte 0x61 payload starts the battery block`() {
        val outOfCase = StatusParser.parseExtended(
            payload(2 to 50, 3 to 51, 6 to 0x11, 7 to 42, size = 8)
        )
        assertEquals(50, outOfCase.leftBattery)
        assertEquals(51, outOfCase.rightBattery)
        assertNull(outOfCase.caseBattery)

        val inCase = StatusParser.parseExtended(
            payload(2 to 50, 3 to 51, 6 to 0x30, 7 to 42, size = 8)
        )
        assertEquals(42, inCase.caseBattery)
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
    fun `zero case battery is treated as unknown`() {
        assertNull(StatusParser.parseExtended(payload(6 to 0x30, 7 to 0, size = 60)).caseBattery)
        assertEquals(42, StatusParser.parseExtended(payload(6 to 0x30, 7 to 42, size = 60)).caseBattery)
    }

    @Test
    fun `verified 60-byte 0x61 capture reads 100 98 73`() {
        val status = StatusParser.parse(
            SppMessage(
                MessageIds.EXTENDED_STATUS,
                payload(
                    2 to 100, 3 to 98, 6 to 0x31, 7 to 73,
                    12 to NoiseMode.CANCELLING.wire, 23 to 4, 24 to 4,
                    size = 60,
                ),
            ),
        )

        assertEquals(100, status?.leftBattery)
        assertEquals(98, status?.rightBattery)
        assertEquals(73, status?.caseBattery)
        assertEquals(false, status?.leftWorn)
        assertEquals(true, status?.rightWorn)
    }

    @Test
    fun `legacy 0x60 reads battery placement and case at BudBuddy offsets`() {
        val status = StatusParser.parse(
            SppMessage(
                MessageIds.EXTENDED_STATUS_LEGACY,
                payload(1 to 97, 2 to 96, 5 to 0x31, 6 to 73, size = 7),
            ),
        )!!

        assertEquals(97, status.leftBattery)
        assertEquals(96, status.rightBattery)
        assertEquals(73, status.caseBattery)
        assertEquals(false, status.leftWorn)
        assertEquals(true, status.rightWorn)
    }

    @Test
    fun `legacy 0x60 payload of six bytes yields no battery or placement`() {
        val status = StatusParser.parse(
            SppMessage(
                MessageIds.EXTENDED_STATUS_LEGACY,
                payload(1 to 1, 2 to 4, size = 6),
            ),
        )!!

        assertNull(status.leftBattery)
        assertNull(status.rightBattery)
        assertNull(status.caseBattery)
        assertNull(status.leftWorn)
        assertNull(status.rightWorn)
    }

    @Test
    fun `legacy 0x60 case battery is unknown without a bud in the case`() {
        val status = StatusParser.parse(
            SppMessage(
                MessageIds.EXTENDED_STATUS_LEGACY,
                payload(5 to 0x11, 6 to 73, size = 7),
            ),
        )!!

        assertNull(status.caseBattery)
    }

    @Test
    fun `legacy 0x60 battery bytes outside 0 to 100 are unknown`() {
        val status = StatusParser.parse(
            SppMessage(
                MessageIds.EXTENDED_STATUS_LEGACY,
                payload(1 to 151, 2 to 4, 5 to 0x31, 6 to 73, size = 7),
            ),
        )!!

        assertNull(status.leftBattery)
        assertEquals(4, status.rightBattery)
        assertEquals(73, status.caseBattery)
    }

    @Test
    fun `battery bytes outside 0 to 100 are unknown`() {
        val status = StatusParser.parse(
            SppMessage(
                MessageIds.EXTENDED_STATUS,
                payload(2 to 151, 3 to 4, 6 to 0x30, 7 to 97, size = 60),
            ),
        )

        assertNull(status?.leftBattery)
        assertEquals(4, status?.rightBattery)
        assertEquals(97, status?.caseBattery)
    }

    @Test
    fun `a short 0x61 frame does not overwrite a known 97 percent battery`() {
        val known = BudsStatus(leftBattery = 97, rightBattery = 97, caseBattery = 97)
        val short = StatusParser.parse(
            SppMessage(
                MessageIds.EXTENDED_STATUS,
                payload(2 to 0x01, 3 to 0x04, 6 to 0x30, size = 7),
            ),
        )!!

        val merged = known.merge(short)

        assertEquals(97, merged.leftBattery)
        assertEquals(97, merged.rightBattery)
        assertEquals(97, merged.caseBattery)
    }

    @Test
    fun `placement nibbles map to the five named states without guessing`() {
        assertEquals(
            BudsPlacement.DISCONNECTED,
            StatusParser.parseExtended(payload(6 to 0x00)).leftPlacement,
        )
        assertEquals(
            BudsPlacement.WEARING,
            StatusParser.parseExtended(payload(6 to 0x11)).leftPlacement,
        )
        assertEquals(
            BudsPlacement.IDLE,
            StatusParser.parseExtended(payload(6 to 0x22)).leftPlacement,
        )
        assertEquals(
            BudsPlacement.CASE,
            StatusParser.parseExtended(payload(6 to 0x33)).leftPlacement,
        )
        assertEquals(
            BudsPlacement.CLOSED_CASE,
            StatusParser.parseExtended(payload(6 to 0x44)).leftPlacement,
        )
        assertEquals(
            BudsPlacement.UNKNOWN,
            StatusParser.parseExtended(payload(6 to 0x5A)).leftPlacement,
        )
        assertEquals(
            BudsPlacement.CASE,
            StatusParser.parseExtended(payload(6 to 0x43)).rightPlacement,
        )
        assertNull(
            "a missing placement byte stays unknown",
            StatusParser.parseExtended(payload(6 to 0x11, size = 7)).leftPlacement,
        )
    }

    @Test
    fun `merge keeps known placement when the update is partial`() {
        val known = BudsStatus(
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.CASE,
        )
        val partial = BudsStatus(leftPlacement = BudsPlacement.CLOSED_CASE)

        val merged = known.merge(partial)

        assertEquals(BudsPlacement.CLOSED_CASE, merged.leftPlacement)
        assertEquals(BudsPlacement.CASE, merged.rightPlacement)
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
