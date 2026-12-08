package com.ottertondev.onebuds.protocol

/** Noise control mode as carried in one payload byte. */
enum class NoiseMode(val wire: Int) {
    OFF(0x00),
    CANCELLING(0x01),
    TRANSPARENT(0x02),
    ADAPTIVE(0x03),
    ;

    fun toPayload(): ByteArray = byteArrayOf(wire.toByte())

    companion object {
        fun fromWire(byte: Int): NoiseMode? = entries.firstOrNull { it.wire == byte }
    }
}
