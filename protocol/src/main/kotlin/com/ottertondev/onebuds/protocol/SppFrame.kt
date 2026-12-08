package com.ottertondev.onebuds.protocol

/**
 * Delimiter and header arithmetic for the buds' framed serial protocol.
 *
 * A frame is
 * `SOM | header(2, LE) | messageId | payload | crc16(2, LE) | EOM`,
 * where the header carries `1 + payload.size + 2` in its low ten bits and the
 * frame is `7 + payload.size` bytes long. See `docs/PROTOCOL.md`.
 */
object SppFrame {

    const val SOM: Byte = 0xFD.toByte()
    const val EOM: Byte = 0xDD.toByte()

    /** Bytes of overhead around the payload: SOM + header + id + crc + EOM. */
    const val OVERHEAD = 7

    /** The size field counts the message id and the CRC alongside the payload. */
    const val SIZE_BIAS = 3

    const val SIZE_MASK = 0x3FF

    private const val TYPE_RESPONSE = 0x1000
    private const val TYPE_FRAGMENT = 0x2000

    /** Header value for a whole (unfragmented) message carrying [payloadLength] bytes. */
    fun headerFor(payloadLength: Int): Int = payloadLength + SIZE_BIAS

    /** Total on-wire length of a frame whose payload is [payloadLength] bytes. */
    fun frameLength(payloadLength: Int): Int = payloadLength + OVERHEAD

    fun readSize(header: Int): Int = header and SIZE_MASK

    fun isResponse(header: Int): Boolean = header and TYPE_RESPONSE != 0

    fun isFragment(header: Int): Boolean = header and TYPE_FRAGMENT != 0

    fun payloadLength(header: Int): Int = (readSize(header) - SIZE_BIAS).coerceAtLeast(0)

    /** Frames larger than this are treated as corrupt input and abandoned by the reader. */
    const val MAX_FRAME_LENGTH = 1024
}
