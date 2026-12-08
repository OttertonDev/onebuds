package com.ottertondev.onebuds.protocol

/** Equalizer presets, as carried in one payload byte. */
enum class EqPreset(val wire: Int, val label: String) {
    NORMAL(0x00, "Normal"),
    BASS_BOOST(0x01, "Bass boost"),
    SOFT(0x02, "Soft"),
    DYNAMIC(0x03, "Dynamic"),
    CLEAR(0x04, "Clear"),
    TREBLE_BOOST(0x05, "Treble boost"),
    ;

    fun toPayload(): ByteArray = byteArrayOf(wire.toByte())

    companion object {
        fun fromWire(byte: Int): EqPreset? = entries.firstOrNull { it.wire == byte }

        /** Preset index used when the user tunes the nine-band table instead. */
        const val CUSTOM_WIRE = 0x07
    }
}
