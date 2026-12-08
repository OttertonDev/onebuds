package com.ottertondev.onebuds.protocol

/** A whole, unfragmented message decoded from the wire. */
data class SppMessage(
    val id: Int,
    val payload: ByteArray,
    val isResponse: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SppMessage) return false
        return id == other.id &&
            isResponse == other.isResponse &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int =
        31 * (31 * id + isResponse.hashCode()) + payload.contentHashCode()

    fun payloadByte(index: Int): Int = payload[index].toInt() and 0xFF
}
