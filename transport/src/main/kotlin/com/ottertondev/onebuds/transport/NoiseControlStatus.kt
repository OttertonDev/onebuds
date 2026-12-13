package com.ottertondev.onebuds.transport

import com.ottertondev.onebuds.protocol.NoiseMode

/**
 * The confirmation state of the last noise-control request.
 *
 * A write is not treated as applied until a fresh status frame reports the
 * requested mode. The UI can therefore distinguish "sent" from "confirmed".
 */
sealed interface NoiseControlStatus {

    /** No request is in flight. */
    data object Idle : NoiseControlStatus

    /** The request has been sent but no fresh status has confirmed it yet. */
    data class Pending(val mode: NoiseMode) : NoiseControlStatus

    /** A fresh `0x61`/`0x77` reported the requested mode. */
    data class Confirmed(val mode: NoiseMode) : NoiseControlStatus

    /** The retry budget was exhausted without a matching fresh status. */
    data class Unconfirmed(val mode: NoiseMode) : NoiseControlStatus
}