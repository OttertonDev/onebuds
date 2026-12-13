package com.ottertondev.onebuds.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SppEncoderDecoderTest {

    @Test
    fun `frame layout matches the documented format`() {
        val frame = SppEncoder.encode(MessageIds.NOISE_CONTROL, byteArrayOf(0x01))

        assertEquals("length is 7 + payload", 8, frame.size)
        assertEquals(SppFrame.SOM, frame[0])
        assertEquals(0xDD.toByte(), frame[frame.size - 1])

        val header = (frame[1].toInt() and 0xFF) or ((frame[2].toInt() and 0xFF) shl 8)
        assertEquals("size field counts id, payload and crc", 4, SppFrame.readSize(header))
        assertEquals(MessageIds.NOISE_CONTROL, frame[3].toInt() and 0xFF)
        assertEquals(0x01.toByte(), frame[4])
    }

    @Test
    fun `empty payload frame is seven bytes`() {
        val frame = SppEncoder.encode(MessageIds.GET_ALL_DATA, byteArrayOf())
        assertEquals(7, frame.size)
    }

    @Test
    fun `checksum covers message id and payload only`() {
        val payload = byteArrayOf(0x03)
        val frame = SppEncoder.encode(MessageIds.EQUALIZER_PRESET, payload)
        val embedded = (frame[5].toInt() and 0xFF) or ((frame[6].toInt() and 0xFF) shl 8)
        val expected = Crc16.compute(frame, from = 3, until = 5)
        assertEquals(expected, embedded)
    }

    @Test
    fun `round trip through the decoder preserves the message`() {
        val original = SppMessage(MessageIds.AMBIENT_VOLUME, byteArrayOf(0x07, 0x02))
        val decoder = SppDecoder()
        decoder.feed(SppEncoder.encode(original))

        val decoded = decoder.next()
        assertEquals(original, decoded)
        assertNull("only one message in the buffer", decoder.next())
    }

    @Test
    fun `decoder handles a frame split across two reads`() {
        val original = SppMessage(MessageIds.EQUALIZER_PRESET, byteArrayOf(0x05))
        val frame = SppEncoder.encode(original)
        val decoder = SppDecoder()

        decoder.feed(frame, 3)
        assertNull("incomplete frame yields nothing", decoder.next())

        decoder.feed(frame.copyOfRange(3, frame.size))
        assertEquals(original, decoder.next())
    }

    @Test
    fun `decoder yields several frames from one read`() {
        val first = SppMessage(MessageIds.NOISE_CONTROL, byteArrayOf(0x00))
        val second = SppMessage(MessageIds.EQUALIZER_PRESET, byteArrayOf(0x02))
        val decoder = SppDecoder()
        decoder.feed(SppEncoder.encode(first) + SppEncoder.encode(second))

        assertEquals(first, decoder.next())
        assertEquals(second, decoder.next())
        assertNull(decoder.next())
    }

    @Test
    fun `decoder resynchronises after noise`() {
        val original = SppMessage(MessageIds.NOISE_CONTROL, byteArrayOf(0x02))
        val decoder = SppDecoder()
        decoder.feed(byteArrayOf(0x01, 0x02, 0x03))
        assertNull(decoder.next())

        decoder.feed(SppEncoder.encode(original))
        assertEquals(original, decoder.next())
    }

    @Test
    fun `decoder rejects a frame with a bad terminator and moves on`() {
        val frame = SppEncoder.encode(MessageIds.NOISE_CONTROL, byteArrayOf(0x01))
        frame[frame.size - 1] = 0x00
        val decoder = SppDecoder()
        decoder.feed(frame)
        assertNull("corrupt frame is skipped, not returned", decoder.next())
        assertEquals(1, decoder.malformedFrames)
    }

    @Test
    fun `checksum mismatch is counted but the message is still delivered`() {
        val frame = SppEncoder.encode(MessageIds.NOISE_CONTROL, byteArrayOf(0x01))
        frame[4] = 0x03
        val decoder = SppDecoder()
        decoder.feed(frame)

        val message = decoder.next()
        assertNotNull("a bad checksum must not hide a status update", message)
        assertEquals(1, decoder.checksumMismatches)
    }

    @Test
    fun `crc16 matches the XMODEM check value`() {
        assertEquals(0x31C3, Crc16.compute("123456789".toByteArray()))
    }

    @Test
    fun `a noise control frame has the exact XMODEM bytes`() {
        val frame = SppEncoder.encode(MessageIds.NOISE_CONTROL, byteArrayOf(0x01))
        assertArrayEquals(
            byteArrayOf(
                0xFD.toByte(),
                0x04,
                0x00,
                0x78,
                0x01,
                0xD1.toByte(),
                0x91.toByte(),
                0xDD.toByte(),
            ),
            frame,
        )
    }
}
