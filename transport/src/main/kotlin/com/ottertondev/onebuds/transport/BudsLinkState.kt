package com.ottertondev.onebuds.transport

/**
 * Where the link is right now.
 *
 * Transport-level and deliberately independent of the screens' `FailureReason`:
 * this says what the socket did, and the presentation layer decides what to tell
 * the user about it.
 */
sealed interface BudsLinkState {

    /** No socket, and nobody has asked for one. */
    data object Idle : BudsLinkState

    /** A socket is being opened. */
    data object Connecting : BudsLinkState

    /** The socket is open and the buds are answering. */
    data object Connected : BudsLinkState

    /** The last attempt ended badly. */
    data class Failed(val reason: LinkFailure) : BudsLinkState
}

/** Why a connection attempt did not end in a live socket. */
enum class LinkFailure {
    /** The device has no Bluetooth adapter. */
    NoAdapter,

    /** Bluetooth is switched off. */
    BluetoothOff,

    /** The target is not bonded, so an RFCOMM socket cannot be opened to it. */
    DeviceNotBonded,

    /** The ownership lease did not grant this node the link, so no socket was opened. */
    LeaseNotGranted,

    /** The socket could not be opened; the buds refused or were out of range. */
    SocketRefused,

    /**
     * The socket opened and the buds dropped it almost immediately.
     *
     * This matches the documented behaviour of a second manager session: the
     * buds accept the link and then close it at once because another holder
     * already owns the control channel.
     */
    Occupied,

    /** The socket was open and then the other end closed it. */
    SocketClosed,

    /** Reading from an open socket threw. */
    ReadError,
}
