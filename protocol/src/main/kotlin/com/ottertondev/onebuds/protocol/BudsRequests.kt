package com.ottertondev.onebuds.protocol

/**
 * Request builders, one per message id in `docs/PROTOCOL.md`.
 *
 * Kept in `:protocol` rather than `:transport` on purpose: payload layout is a
 * byte-level rule, and byte-level rules are testable on the JVM without a
 * socket or a device. The transport only has to frame and write what these
 * return.
 */
object BudsRequests {

    /** Number of bands in the custom equalizer table. */
    const val CUSTOM_EQ_BANDS = 9

    /** Ask the buds for a full status payload (id `0x26`). */
    fun getAllData(): SppMessage = SppMessage(MessageIds.GET_ALL_DATA, EMPTY)

    /** Noise control mode (id `0x78`). */
    fun noiseControl(mode: NoiseMode): SppMessage =
        SppMessage(MessageIds.NOISE_CONTROL, mode.toPayload())

    /** Equalizer preset (id `0x86`). */
    fun eqPreset(preset: EqPreset): SppMessage =
        SppMessage(MessageIds.EQUALIZER_PRESET, preset.toPayload())

    /**
     * Custom equalizer table (id `0x89`): a band count followed by that many
     * signed byte gains, in the order the buds expect them.
     */
    fun customEq(bands: List<Int>): SppMessage {
        require(bands.size == CUSTOM_EQ_BANDS) {
            "custom EQ needs $CUSTOM_EQ_BANDS bands, got ${bands.size}"
        }
        val payload = ByteArray(bands.size + 1)
        payload[0] = bands.size.toByte()
        bands.forEachIndexed { index, gain ->
            require(gain in Byte.MIN_VALUE..Byte.MAX_VALUE) { "EQ band gain out of range: $gain" }
            payload[index + 1] = gain.toByte()
        }
        return SppMessage(MessageIds.EQUALIZER_CUSTOM, payload)
    }

    /** Ambient volume level (id `0x84`). */
    fun ambientVolume(level: Int): SppMessage =
        SppMessage(MessageIds.AMBIENT_VOLUME, byteArrayOf(level.toByte()))

    /** Noise reduction / ANC level (id `0x83`). */
    fun ancLevel(level: Int): SppMessage =
        SppMessage(MessageIds.NOISE_REDUCTION_LEVEL, byteArrayOf(level.toByte()))

    /** Stereo balance (id `0x8F`), `0..32` with `16` as centre. */
    fun stereoBalance(value: Int): SppMessage {
        require(value in 0..32) { "stereo balance out of range: $value" }
        return SppMessage(MessageIds.HEARING_ENHANCEMENTS, byteArrayOf(value.toByte()))
    }

    /** Conversation detection toggle (id `0x8A`). */
    fun conversationDetection(enabled: Boolean): SppMessage =
        SppMessage(MessageIds.CONVERSATION_DETECTION, flag(enabled))

    /** Noise control while one earbud is in (id `0x6F`). */
    fun oneEarbudNoiseControl(enabled: Boolean): SppMessage =
        SppMessage(MessageIds.NOISE_CONTROL_WITH_ONE_EARBUD, flag(enabled))

    /** Ambient during calls / sidetone (id `0x8B`). */
    fun ambientDuringCalls(enabled: Boolean): SppMessage =
        SppMessage(MessageIds.SIDETONE, flag(enabled))

    /** In-ear detection for calls (id `0x6E`). */
    fun inEarDetectionForCalls(enabled: Boolean): SppMessage =
        SppMessage(MessageIds.IN_EAR_DETECTION_FOR_CALLS, flag(enabled))

    /**
     * Find My Buds, start (id `0xA6` when ringing while worn, else `0xA0`).
     * Both carry an empty payload.
     */
    fun findMyBudsStart(ringWhileWorn: Boolean = false): SppMessage =
        SppMessage(
            if (ringWhileWorn) MessageIds.FIND_MY_BUDS_START_WHILE_WORN
            else MessageIds.FIND_MY_BUDS_START,
            EMPTY,
        )

    /** Find My Buds, stop (id `0xA1`). */
    fun findMyBudsStop(): SppMessage = SppMessage(MessageIds.FIND_MY_BUDS_STOP, EMPTY)

    /** Mute one or both earbuds (id `0xA2`): two bytes, left then right. */
    fun mute(left: Boolean, right: Boolean): SppMessage =
        SppMessage(
            MessageIds.MUTE_EARBUD,
            byteArrayOf(if (left) 1 else 0, if (right) 1 else 0),
        )

    private fun flag(enabled: Boolean): ByteArray = byteArrayOf(if (enabled) 1 else 0)

    private val EMPTY = ByteArray(0)
}
