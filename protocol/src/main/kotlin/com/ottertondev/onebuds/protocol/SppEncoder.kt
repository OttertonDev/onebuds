package com.ottertondev.onebuds.protocol

import java.io.ByteArrayOutputStream

/**
 * Builds frames. The caller supplies a message id and payload; everything about
 * layout, size arithmetic and checksum is the codec's business.
 */
object SppEncoder {

    fun encode(message: SppMessage): ByteArray =
        encode(message.id, message.payload, message.isResponse)

    fun encode(id: Int, payload: ByteArray, isResponse: Boolean = false): ByteArray {
        require(id in 0..0xFF) { "message id out of range: $id" }
        require(payload.size + SppFrame.SIZE_BIAS <= SppFrame.SIZE_MASK) {
            "payload too large for one frame: ${payload.size}"
        }

        var header = SppFrame.headerFor(payload.size)
        if (isResponse) header = header or (1 shl 12)

        val out = ByteArrayOutputStream(SppFrame.frameLength(payload.size))
        out.write(SppFrame.SOM.toInt())
        out.write(header and 0xFF)
        out.write((header shr 8) and 0xFF)
        out.write(id)
        out.write(payload)

        // The checksum covers the message id and payload, nothing else.
        val crc = Crc16.compute(out.toByteArray(), from = 3, until = out.size())
        out.write(crc and 0xFF)
        out.write((crc shr 8) and 0xFF)
        out.write(SppFrame.EOM.toInt())

        return out.toByteArray()
    }
}
