package com.ottertondev.onebuds.protocol

/**
 * Physical placement of one bud, decoded from its status nibble.
 *
 * [UNKNOWN] means the nibble was present but is not one of the documented
 * states; a missing placement byte leaves [BudsStatus.leftPlacement] and
 * [BudsStatus.rightPlacement] null. Neither case may be guessed into a state.
 */
enum class BudsPlacement {
    /** Nibble 0: the bud is not connected. */
    DISCONNECTED,

    /** Nibble 1: the bud is in the ear. */
    WEARING,

    /** Nibble 2: the bud is out of the case but not being worn. */
    IDLE,

    /** Nibble 3: the bud is in the open case. */
    CASE,

    /** Nibble 4: the bud is in the closed case. */
    CLOSED_CASE,

    /** Any other nibble. */
    UNKNOWN,
}