package com.ottertondev.onebuds.protocol

/** Message ids, as documented in `docs/PROTOCOL.md`. */
object MessageIds {

    // Requests
    const val GET_ALL_DATA = 0x26
    const val EQUALIZER_PRESET = 0x86
    const val EQUALIZER_CUSTOM = 0x89
    const val NOISE_CONTROL = 0x78
    const val AMBIENT_VOLUME = 0x84
    const val NOISE_REDUCTION_LEVEL = 0x83
    const val HEARING_ENHANCEMENTS = 0x8F
    const val PAUSE_ON_ONE_BUD_REMOVED = 0x6C
    const val IN_EAR_DETECTION_FOR_CALLS = 0x6E
    const val NOISE_CONTROL_WITH_ONE_EARBUD = 0x6F
    const val SIDETONE = 0x8B
    const val CONVERSATION_DETECTION = 0x8A
    const val FIND_MY_BUDS_START = 0xA0
    const val FIND_MY_BUDS_START_WHILE_WORN = 0xA6
    const val FIND_MY_BUDS_STOP = 0xA1
    const val MUTE_EARBUD = 0xA2

    // Responses
    const val EXTENDED_STATUS_LEGACY = 0x60
    const val EXTENDED_STATUS = 0x61
    const val NOISE_CONTROL_CHANGED = 0x77
    const val SPATIAL_QUATERNION = 0xC2
    const val SPATIAL_CONTROL_ACK = 0xC3
}
