package com.ottertondev.onebuds.protocol

/**
 * Reads status fields out of a `0x61` payload.
 *
 * Every offset is bounds-checked: a firmware that sends a shorter payload yields
 * a partial status rather than an exception, because a half-known state is still
 * worth showing.
 */
object StatusParser {

    fun parse(message: SppMessage): BudsStatus? = when (message.id) {
        MessageIds.EXTENDED_STATUS, MessageIds.EXTENDED_STATUS_LEGACY -> parseExtended(message.payload)
        MessageIds.NOISE_CONTROL_CHANGED -> parseNoiseControlChanged(message.payload)
        else -> null
    }

    fun parseExtended(payload: ByteArray): BudsStatus {
        fun byteAt(index: Int): Int? =
            if (index < payload.size) payload[index].toInt() and 0xFF else null

        val placement = byteAt(6)

        return BudsStatus(
            leftBattery = byteAt(2),
            rightBattery = byteAt(3),
            caseBattery = byteAt(7),
            leftWorn = placement?.let { it and 0x01 != 0 },
            rightWorn = placement?.let { it and 0x02 != 0 },
            noiseMode = byteAt(12)?.let { NoiseMode.fromWire(it) },
            ambientVolume = byteAt(23),
            ancLevel = byteAt(24),
            conversationDetection = byteAt(26)?.let { it != 0 },
        )
    }

    fun parseNoiseControlChanged(payload: ByteArray): BudsStatus? {
        if (payload.isEmpty()) return null
        val mode = NoiseMode.fromWire(payload[0].toInt() and 0xFF) ?: return null
        return BudsStatus(noiseMode = mode)
    }
}
