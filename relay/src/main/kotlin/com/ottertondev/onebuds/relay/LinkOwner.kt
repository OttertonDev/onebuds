package com.ottertondev.onebuds.relay

/** Which node is speaking. Derived from the Data Layer node id at the edge. */
enum class NodeId {
    Phone,
    Watch,
    Unknown,
}

/**
 * Who may hold the buds' single control link.
 *
 * The buds accept exactly one manager connection. Everything here exists to make
 * sure exactly one node believes it is the holder, and that the other one knows
 * it is not — because two holders is the failure where each opens the socket,
 * the buds accept one and kill the other, and both retry forever.
 */
enum class LinkOwner {
    /** The phone holds the link. The watch sends commands and must not connect. */
    Phone,

    /** The watch holds the link. The phone must not reconnect. */
    Watch,

    /** Nobody holds it. Anyone may take it. */
    Nobody,
}

/** Why a side asked for the link, and why it was refused. */
sealed interface LeaseError {
    /** The other node currently holds the link. */
    data object HeldByOtherNode : LeaseError

    /** A handover is in progress; the right answer is to wait. */
    data object HandoverInProgress : LeaseError

    /** The asking node is not a party to this pair. */
    data object UnknownNode : LeaseError
}

sealed interface LeaseGrant {
    data object Granted : LeaseGrant
    data class Refused(val error: LeaseError) : LeaseGrant
}
