package com.ottertondev.onebuds.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BudsRequestsTest {

    private fun assertMessage(expectedId: Int, expectedPayload: ByteArray, message: SppMessage) {
        assertEquals(expectedId, message.id)
        assertEquals(false, message.isResponse)
        assertArrayEquals(expectedPayload, message.payload)
    }

    @Test
    fun `get all data is id 0x26 with an empty payload`() {
        assertMessage(0x26, ByteArray(0), BudsRequests.getAllData())
    }

    @Test
    fun `noise control carries the mode byte`() {
        assertMessage(0x78, byteArrayOf(0x01), BudsRequests.noiseControl(NoiseMode.CANCELLING))
        assertMessage(0x78, byteArrayOf(0x02), BudsRequests.noiseControl(NoiseMode.TRANSPARENT))
    }

    @Test
    fun `eq preset carries the preset index`() {
        assertMessage(0x86, byteArrayOf(0x01), BudsRequests.eqPreset(EqPreset.BASS_BOOST))
    }

    @Test
    fun `custom eq is a band count followed by signed gains`() {
        val bands = listOf(0, -1, 2, -3, 4, -5, 6, -7, 8)
        val payload = byteArrayOf(
            9,
            0, 0xFF.toByte(), 2, 0xFD.toByte(), 4, 0xFB.toByte(), 6, 0xF9.toByte(), 8,
        )

        assertMessage(0x89, payload, BudsRequests.customEq(bands))
    }

    @Test
    fun `custom eq rejects a wrong band count`() {
        try {
            BudsRequests.customEq(listOf(0, 1, 2))
            fail("expected a band count guard")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("bands"))
        }
    }

    @Test
    fun `custom eq rejects a gain outside a signed byte`() {
        try {
            BudsRequests.customEq(List(9) { 200 })
            fail("expected a gain guard")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("out of range"))
        }
    }

    @Test
    fun `ambient volume and anc level are one byte each`() {
        assertMessage(0x84, byteArrayOf(3), BudsRequests.ambientVolume(3))
        assertMessage(0x83, byteArrayOf(5), BudsRequests.ancLevel(5))
    }

    @Test
    fun `stereo balance accepts the documented 0 to 32 range`() {
        assertMessage(0x8F, byteArrayOf(16), BudsRequests.stereoBalance(16))
        assertMessage(0x8F, byteArrayOf(0), BudsRequests.stereoBalance(0))
        assertMessage(0x8F, byteArrayOf(32), BudsRequests.stereoBalance(32))
    }

    @Test
    fun `stereo balance rejects values outside the range`() {
        try {
            BudsRequests.stereoBalance(33)
            fail("expected a balance guard")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("out of range"))
        }
    }

    @Test
    fun `toggles are a single 0 or 1 byte`() {
        assertMessage(0x6F, byteArrayOf(1), BudsRequests.oneEarbudNoiseControl(true))
        assertMessage(0x6F, byteArrayOf(0), BudsRequests.oneEarbudNoiseControl(false))
        assertMessage(0x8B, byteArrayOf(1), BudsRequests.ambientDuringCalls(true))
        assertMessage(0x6E, byteArrayOf(0), BudsRequests.inEarDetectionForCalls(false))
        assertMessage(0x8A, byteArrayOf(1), BudsRequests.conversationDetection(true))
    }

    @Test
    fun `find my buds picks the id by ring-while-worn`() {
        assertMessage(0xA0, ByteArray(0), BudsRequests.findMyBudsStart())
        assertMessage(0xA0, ByteArray(0), BudsRequests.findMyBudsStart(ringWhileWorn = false))
        assertMessage(0xA6, ByteArray(0), BudsRequests.findMyBudsStart(ringWhileWorn = true))
        assertMessage(0xA1, ByteArray(0), BudsRequests.findMyBudsStop())
    }

    @Test
    fun `mute is two bytes, left then right`() {
        assertMessage(0xA2, byteArrayOf(1, 1), BudsRequests.mute(left = true, right = true))
        assertMessage(0xA2, byteArrayOf(1, 0), BudsRequests.mute(left = true, right = false))
        assertMessage(0xA2, byteArrayOf(0, 1), BudsRequests.mute(left = false, right = true))
    }

    @Test
    fun `every request frames into one whole unfragmented message`() {
        val messages = listOf(
            BudsRequests.getAllData(),
            BudsRequests.noiseControl(NoiseMode.OFF),
            BudsRequests.eqPreset(EqPreset.NORMAL),
            BudsRequests.customEq(List(9) { 0 }),
            BudsRequests.ambientVolume(1),
            BudsRequests.ancLevel(1),
            BudsRequests.stereoBalance(16),
            BudsRequests.conversationDetection(true),
            BudsRequests.oneEarbudNoiseControl(true),
            BudsRequests.ambientDuringCalls(true),
            BudsRequests.inEarDetectionForCalls(true),
            BudsRequests.findMyBudsStart(),
            BudsRequests.findMyBudsStop(),
            BudsRequests.mute(true, true),
        )

        for (message in messages) {
            val encoded = SppEncoder.encode(message)
            val decoder = SppDecoder()
            decoder.feed(encoded)

            assertEquals(message, decoder.next())
            assertEquals("one frame only", null, decoder.next())
            assertEquals("no checksum drift", 0, decoder.checksumMismatches)
        }
    }

    @Test
    fun `eq preset mapping includes custom wire 7`() {
        assertMessage(0x86, byteArrayOf(0x00), BudsRequests.eqPreset(EqPreset.NORMAL))
        assertMessage(0x86, byteArrayOf(0x01), BudsRequests.eqPreset(EqPreset.BASS_BOOST))
        assertMessage(0x86, byteArrayOf(0x02), BudsRequests.eqPreset(EqPreset.SOFT))
        assertMessage(0x86, byteArrayOf(0x03), BudsRequests.eqPreset(EqPreset.DYNAMIC))
        assertMessage(0x86, byteArrayOf(0x04), BudsRequests.eqPreset(EqPreset.CLEAR))
        assertMessage(0x86, byteArrayOf(0x05), BudsRequests.eqPreset(EqPreset.TREBLE_BOOST))
        assertMessage(0x86, byteArrayOf(0x07), BudsRequests.eqPreset(EqPreset.CUSTOM))
    }
}
