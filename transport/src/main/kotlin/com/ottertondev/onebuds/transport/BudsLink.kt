package com.ottertondev.onebuds.transport

import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.SppMessage
import kotlinx.coroutines.flow.StateFlow

/**
 * The buds link as the rest of the app sees it.
 *
 * An interface so the watch UI can be built and tested against a fake, and so
 * the only class that knows about `BluetoothSocket` stays in this module.
 */
interface BudsLink {

    /** What the socket is doing. */
    val state: StateFlow<BudsLinkState>

    /** The last known buds status, merged from partial payloads. Null until one arrives. */
    val status: StateFlow<BudsStatus?>

    /** The address of the last [connect], so a reconnect knows where to go. */
    val address: String?

    /**
     * Open a link to [address]. Safe to call while already connecting or
     * connected: the previous attempt is cancelled first.
     */
    fun connect(address: String)

    /** Send one request frame. Ignored when no socket is open. */
    fun send(message: SppMessage)

    /** Close the socket and go back to idle. */
    fun disconnect()
}
