package com.ottertondev.onebuds.transport

import com.ottertondev.onebuds.protocol.BudsRequests
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.SppDecoder
import com.ottertondev.onebuds.protocol.SppEncoder
import com.ottertondev.onebuds.protocol.SppMessage
import com.ottertondev.onebuds.protocol.StatusParser
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope

/**
 * The one place a buds socket is opened, read and written.
 *
 * Deliberately free of Android types: the socket is supplied by a
 * [BudsSocketFactory], so a JVM test can drive the whole read/write path with
 * in-memory streams. [mayOpen] is the lease gate from `:relay`, injected as a
 * predicate so no ad-hoc code path can open a socket the lease has not granted.
 *
 * One writer coroutine drains a channel so frames can never interleave on the
 * wire, while the reader coroutine (already on an IO dispatcher) blocks on the
 * socket and feeds an incremental [SppDecoder].
 */
class RfcommBudsLink(
    private val socketFactory: BudsSocketFactory?,
    private val mayOpen: () -> Boolean = { true },
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BudsLink {

    private val _state = MutableStateFlow<BudsLinkState>(BudsLinkState.Idle)
    override val state: StateFlow<BudsLinkState> = _state.asStateFlow()

    private val _status = MutableStateFlow<BudsStatus?>(null)
    override val status: StateFlow<BudsStatus?> = _status.asStateFlow()

    @Volatile
    override var address: String? = null
        private set

    /**
     * Bumped by every [connect] and [disconnect]. A pump only writes state when
     * its token is still current, so a cancelled attempt cannot resurrect a
     * stale screen after the user has moved on.
     */
    private val generation = AtomicInteger(0)

    private var job: Job? = null

    @Volatile
    private var channel: Channel<SppMessage>? = null

    @Volatile
    private var socket: BudsSocket? = null

    override fun connect(address: String) {
        this.address = address
        val token = supersede()
        _status.value = null
        _state.value = BudsLinkState.Connecting
        job = scope.launch(ioDispatcher) { pump(address, token) }
    }

    override fun send(message: SppMessage) {
        channel?.trySend(message)
    }

    override fun disconnect() {
        supersede()
        _state.value = BudsLinkState.Idle
    }

    /**
     * Invalidates the current attempt: cancels its pump, closes the channel and
     * the socket (which unblocks a reader stuck in a blocking read), and returns
     * the new generation token.
     */
    private fun supersede(): Int {
        val token = generation.incrementAndGet()
        job?.cancel()
        job = null
        channel?.close()
        channel = null
        closeSocket()
        return token
    }

    private suspend fun pump(address: String, token: Int) {
        if (!mayOpen()) {
            setState(token, BudsLinkState.Failed(LinkFailure.LeaseNotGranted))
            return
        }

        val factory = socketFactory
        if (factory == null) {
            // No Bluetooth adapter at all: a simulator, or a device with the radio missing.
            setState(token, BudsLinkState.Failed(LinkFailure.NoAdapter))
            return
        }

        val newSocket = try {
            factory.open(address)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (off: BluetoothOffException) {
            setState(token, BudsLinkState.Failed(LinkFailure.BluetoothOff))
            return
        } catch (notBonded: SecurityException) {
            setState(token, BudsLinkState.Failed(LinkFailure.DeviceNotBonded))
            return
        } catch (refused: IOException) {
            setState(token, BudsLinkState.Failed(LinkFailure.SocketRefused))
            return
        }

        // A newer connect/disconnect may have arrived while the socket was opening.
        if (token != generation.get()) {
            runCatching { newSocket.close() }
            return
        }

        socket = newSocket
        val outgoing = Channel<SppMessage>(Channel.BUFFERED)
        channel = outgoing
        setState(token, BudsLinkState.Connected)

        // Prime the first status so battery and mode arrive without a user action.
        outgoing.trySend(BudsRequests.getAllData())

        try {
            coroutineScope {
                val writer = launch { writeLoop(newSocket, outgoing) }
                readLoop(newSocket, token)
                writer.cancel()
            }
        } finally {
            outgoing.close()
            runCatching { newSocket.close() }
            if (socket === newSocket) socket = null
        }
    }

    private suspend fun readLoop(socket: BudsSocket, token: Int) {
        val input = socket.input
        val decoder = SppDecoder()
        val buffer = ByteArray(READ_BUFFER_SIZE)

        while (currentCoroutineContext().isActive) {
            val read = try {
                input.read(buffer)
            } catch (failed: IOException) {
                setState(token, BudsLinkState.Failed(LinkFailure.ReadError))
                return
            }

            if (read < 0) {
                setState(token, BudsLinkState.Failed(LinkFailure.SocketClosed))
                return
            }
            if (read == 0) continue

            decoder.feed(buffer, read)
            var message = decoder.next()
            while (message != null) {
                StatusParser.parse(message)?.let { parsed ->
                    _status.update { existing -> existing?.merge(parsed) ?: parsed }
                }
                message = decoder.next()
            }
        }
    }

    private suspend fun writeLoop(socket: BudsSocket, outgoing: Channel<SppMessage>) {
        val output = socket.output
        try {
            for (message in outgoing) {
                output.write(SppEncoder.encode(message))
                output.flush()
            }
        } catch (failed: IOException) {
            // The reader will see the same broken socket and report it once.
        }
    }

    private fun setState(token: Int, next: BudsLinkState) {
        if (token == generation.get()) _state.value = next
    }

    private fun closeSocket() {
        val open = socket
        socket = null
        if (open != null) runCatching { open.close() }
    }

    private companion object {
        const val READ_BUFFER_SIZE = 512
    }
}
