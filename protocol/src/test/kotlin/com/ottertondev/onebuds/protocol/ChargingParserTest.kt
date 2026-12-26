package com.ottertondev.onebuds.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChargingParserTest {

    private fun payload(vararg values: Pair<Int, Int>, size: Int = 60): ByteArray {
        val bytes = ByteArray(size)
        for ((index, value) in values) bytes[index] = value.toByte()
        return bytes
    }

    @Test
    fun `0x61 charges left right and case from the fallback byte at 43`() {
        val status = StatusParser.parseExtended(
            payload(6 to 0x33, 7 to 86, 43 to 0x03, size = 60),
        )

        assertEquals(true, status.leftCharging)
        assertEquals(true, status.rightCharging)
        assertEquals(true, status.caseCharging)
    }

    @Test
    fun `0x61 charging is false when bits are clear or not in case`() {
        val clear = StatusParser.parseExtended(payload(6 to 0x33, 43 to 0x00))
        assertEquals(false, clear.leftCharging)
        assertEquals(false, clear.rightCharging)
        assertEquals(false, clear.caseCharging)

        val worn = StatusParser.parseExtended(payload(6 to 0x11, 43 to 0x03))
        assertEquals(false, worn.leftCharging)
        assertEquals(false, worn.rightCharging)
        assertEquals(false, worn.caseCharging)

        val unknownPlacement = StatusParser.parseExtended(payload(6 to 0x5F, 43 to 0x03))
        assertEquals(false, unknownPlacement.leftCharging)
        assertEquals(false, unknownPlacement.rightCharging)
        assertEquals(false, unknownPlacement.caseCharging)
    }

    @Test
    fun `0x61 case charging can be true while a bud is not charging`() {
        val status = StatusParser.parseExtended(payload(6 to 0x31, 43 to 0x02))

        assertEquals(false, status.leftCharging)
        assertEquals(false, status.rightCharging)
        assertEquals(true, status.caseCharging)
    }

    @Test
    fun `0x61 charging offset follows the payload size`() {
        assertEquals(42, StatusParser.chargingIndexFor(62))
        assertEquals(43, StatusParser.chargingIndexFor(64))
        assertEquals(43, StatusParser.chargingIndexFor(44))
        assertEquals(36, StatusParser.chargingIndexFor(41))
        assertEquals(36, StatusParser.chargingIndexFor(37))
        assertEquals(43, StatusParser.chargingIndexFor(60))
        assertNull(StatusParser.chargingIndexFor(43))

        val size62 = StatusParser.parseExtended(
            payload(6 to 0x33, 42 to 0x03, 43 to 0x00, size = 62),
        )
        assertEquals(true, size62.leftCharging)
        val size44 = StatusParser.parseExtended(payload(6 to 0x33, 43 to 0x03, size = 44))
        assertEquals(true, size44.leftCharging)
        val size37 = StatusParser.parseExtended(payload(6 to 0x33, 36 to 0x03, size = 37))
        assertEquals(true, size37.leftCharging)
    }

    @Test
    fun `0x61 charging is unknown when the payload has no charging byte`() {
        val size43 = StatusParser.parseExtended(payload(6 to 0x33, size = 43))
        assertNull(size43.leftCharging)
        assertNull(size43.rightCharging)
        assertNull(size43.caseCharging)

        val short = StatusParser.parseExtended(payload(6 to 0x33, size = 7))
        assertNull(short.leftCharging)
        assertNull(short.rightCharging)
        assertNull(short.caseCharging)
    }

    @Test
    fun `0x60 charges from payload byte 7`() {
        val charging = StatusParser.parseLegacyExtended(
            payload(5 to 0x33, 6 to 86, 7 to 0x03, size = 8),
        )
        assertEquals(true, charging.leftCharging)
        assertEquals(true, charging.rightCharging)
        assertEquals(true, charging.caseCharging)

        val notCharging = StatusParser.parseLegacyExtended(
            payload(5 to 0x33, 7 to 0x00, size = 8),
        )
        assertEquals(false, notCharging.leftCharging)
        assertEquals(false, notCharging.rightCharging)
        assertEquals(false, notCharging.caseCharging)

        val unknown = StatusParser.parseLegacyExtended(
            payload(5 to 0x33, size = 7),
        )
        assertNull(unknown.leftCharging)
        assertNull(unknown.rightCharging)
        assertNull(unknown.caseCharging)
    }

    @Test
    fun `merge never carries stale charging forward`() {
        val charging = BudsStatus(
            leftCharging = true,
            rightCharging = true,
            caseCharging = true,
        )

        val stale = charging.merge(BudsStatus(noiseMode = NoiseMode.OFF))
        assertNull(stale.leftCharging)
        assertNull(stale.rightCharging)
        assertNull(stale.caseCharging)

        val updated = charging.merge(
            BudsStatus(leftCharging = false, rightCharging = false, caseCharging = false),
        )
        assertEquals(false, updated.leftCharging)
        assertEquals(false, updated.rightCharging)
        assertEquals(false, updated.caseCharging)
    }
}
