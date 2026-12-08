package com.ottertondev.onebuds.protocol

/**
 * Incremental decoder. Feed it whatever the socket returned; it yields whole
 * messages and keeps the remainder buffered.
 *
 * The reader is deliberately forgiving about framing noise: a Bluetooth stream
 * can hand us a partial frame, several frames at once, or garbage after a
 * reconnect. Losing alignment for one frame is recoverable; dropping a status
 * update is not.
 */
class SppDecoder {

    private var buffer = ByteArray(INITIAL_CAPACITY)
    private var length = 0

    /** Diagnostics for the caller: frames seen with a checksum we disagree with. */
    var checksumMismatches: Int = 0
        private set

    /** Diagnostics: frames whose declared size or terminator did not hold together. */
    var malformedFrames: Int = 0
        private set

    fun feed(bytes: ByteArray, count: Int = bytes.size) {
        ensureCapacity(length + count)
        System.arraycopy(bytes, 0, buffer, length, count)
        length += count
    }

    /**
     * Returns the next complete message, or null when more bytes are needed.
     * Call repeatedly until it returns null.
     */
    fun next(): SppMessage? {
        while (true) {
            val start = indexOfSom()
            if (start < 0) {
                // Nothing that could begin a frame; keep only enough to detect a
                // split SOM across reads (SOM is one byte, so drop everything).
                length = 0
                return null
            }
            if (start > 0) discard(start)
            if (length < 3) return null

            val header = (buffer[1].toInt() and 0xFF) or ((buffer[2].toInt() and 0xFF) shl 8)
            val frameLength = if (SppFrame.isFragment(header)) {
                SppFrame.MAX_FRAME_LENGTH + 1
            } else {
                SppFrame.frameLength(SppFrame.payloadLength(header))
            }

            if (frameLength > SppFrame.MAX_FRAME_LENGTH) {
                malformedFrames++
                discard(1)
                continue
            }
            if (length < frameLength) return null

            if (buffer[frameLength - 1] != SppFrame.EOM) {
                malformedFrames++
                discard(1)
                continue
            }

            val payloadSize = SppFrame.payloadLength(header)
            val id = buffer[3].toInt() and 0xFF
            val payload = buffer.copyOfRange(4, 4 + payloadSize)

            val expected = (buffer[4 + payloadSize].toInt() and 0xFF) or
                ((buffer[5 + payloadSize].toInt() and 0xFF) shl 8)
            val actual = Crc16.compute(buffer, from = 3, until = 4 + payloadSize)
            if (actual != expected) checksumMismatches++

            val message = SppMessage(id, payload, SppFrame.isResponse(header))
            discard(frameLength)
            return message
        }
    }

    fun reset() {
        length = 0
        checksumMismatches = 0
        malformedFrames = 0
    }

    private fun indexOfSom(): Int {
        for (i in 0 until length) {
            if (buffer[i] == SppFrame.SOM) return i
        }
        return -1
    }

    private fun discard(count: Int) {
        val remaining = length - count
        if (remaining > 0) System.arraycopy(buffer, count, buffer, 0, remaining)
        length = remaining
    }

    private fun ensureCapacity(needed: Int) {
        if (needed <= buffer.size) return
        var size = buffer.size
        while (size < needed) size *= 2
        buffer = buffer.copyOf(size)
    }

    private companion object {
        const val INITIAL_CAPACITY = 256
    }
}
