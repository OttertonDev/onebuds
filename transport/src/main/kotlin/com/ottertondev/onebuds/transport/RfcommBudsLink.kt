package com.ottertondev.onebuds.transport

import com.ottertondev.onebuds.protocol.BudsRequests
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.SppDecoder
import com.ottertondev.onebuds.protocol.SppEncoder
import com.ottertondev.onebuds.protocol.MessageIds
import com.ottertondev.onebuds.protocol.NoiseMode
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
import kotlinx.coroutines.delay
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
    private val clock: () -> Long = System::currentTimeMillis,
    private val noiseRetryDelayMillis: Long = 3_000L,
    private val noiseAttempts: Int = 5,
    private val noiseConfirmGuardMillis: Long = 1_500L,
    private val hardwareWriteDelayMillis: Long = 250L,
    private val statusPollIntervalMillis: Long = 15_000L,
    private val log: (String) -> Unit = {},
) : BudsLink {

    private data class Outgoing(
        val message: SppMessage,
        val noiseGeneration: Int? = null,
        val noiseAttempt: Int? = null,
    )

    /**
     * When the current socket reached [BudsLinkState.Connected]. A drop inside
     * [OCCUPIED_WINDOW_MILLIS] is treated as another manager session evicting
     * us, because a healthy link does not close the instant it opens.
     */
    @Volatile
    private var connectedAtMillis = 0L

    private val _state = MutableStateFlow<BudsLinkState>(BudsLinkState.Idle)
    override val state: StateFlow<BudsLinkState> = _state.asStateFlow()

    private val _status = MutableStateFlow<BudsStatus?>(null)
    override val status: StateFlow<BudsStatus?> = _status.asStateFlow()

    private val _noiseControl = MutableStateFlow<NoiseControlStatus>(NoiseControlStatus.Idle)
    override val noiseControl: StateFlow<NoiseControlStatus> = _noiseControl.asStateFlow()

    private val noiseGeneration = AtomicInteger(0)
    private var noiseJob: Job? = null

    /**
     * The last mode accepted by [send], adopted from a status when the buds
     * changed mode externally. Null again after every connect/disconnect.
     */
    @Volatile
    override var lastSentNoiseMode: NoiseMode? = null
        private set

    /** The latest noise mode reported by a `0x61`/`0x77` frame. */
    @Volatile
    var lastConfirmedNoiseMode: NoiseMode? = null
        private set

    /**
     * When the current noise request was accepted. This is the reference point
     * for the stale-status guard, matching BudBuddy's `lastNcSendTimestamp`.
     */
    @Volatile
    var lastNoiseSentAtMillis: Long = 0L
        private set

    /** The mode and time of the most recent actual `0x78` socket write. */
    @Volatile
    private var lastNoiseWrittenMode: NoiseMode? = null
    @Volatile
    private var lastNoiseWrittenAtMillis = 0L

    /** When the most recent noise-mode status frame was parsed. */
    @Volatile
    private var lastNoiseConfirmAtMillis = 0L

    /**
     * `0x83`/`0x84` writes that arrived while a `0x78` request was in flight.
     * They are replayed only after the mode is confirmed or the retries end, so
     * a level change can neither cancel nor overtake a mode retry.
     */
    private val deferredLevels = mutableListOf<Outgoing>()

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
    private var channel: Channel<Outgoing>? = null

    @Volatile
    private var socket: BudsSocket? = null

    override fun connect(address: String) {
        this.address = address
        val token = supersede()
        connectedAtMillis = 0L
        _status.value = null
        _state.value = BudsLinkState.Connecting
        job = scope.launch(ioDispatcher) { pump(address, token) }
    }

    override fun send(message: SppMessage) {
        if (message.id == MessageIds.NOISE_CONTROL && message.payload.isNotEmpty()) {
            val mode = NoiseMode.fromWire(message.payload[0].toInt() and 0xFF) ?: return
            requestNoiseControl(mode)
            return
        }

        if (message.id == MessageIds.NOISE_REDUCTION_LEVEL || message.id == MessageIds.AMBIENT_VOLUME) {
            if (deferLevelWhileNoisePending(Outgoing(message))) return
        }

        channel?.trySend(Outgoing(message))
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
        noiseGeneration.incrementAndGet()
        noiseJob?.cancel()
        noiseJob = null
        lastSentNoiseMode = null
        lastConfirmedNoiseMode = null
        lastNoiseSentAtMillis = 0L
        lastNoiseWrittenMode = null
        lastNoiseWrittenAtMillis = 0L
        lastNoiseConfirmAtMillis = 0L
        _noiseControl.value = NoiseControlStatus.Idle
        synchronized(this) { deferredLevels.clear() }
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
        val outgoing = Channel<Outgoing>(Channel.BUFFERED)
        channel = outgoing
        connectedAtMillis = clock()
        setState(token, BudsLinkState.Connected)

        // Prime the first status so battery and mode arrive without a user action.
        outgoing.trySend(Outgoing(BudsRequests.getAllData()))

        try {
            coroutineScope {
                val writer = launch { writeLoop(newSocket, outgoing) }
                val poller = launch {
                    while (isActive) {
                        delay(statusPollIntervalMillis)
                        outgoing.trySend(Outgoing(BudsRequests.getAllData()))
                    }
                }
                readLoop(newSocket, token)
                writer.cancel()
                poller.cancel()
            }
        } finally {
            outgoing.close()
            runCatching { newSocket.close() }
            if (socket === newSocket) socket = null
            if (token == generation.get()) {
                noiseJob?.cancel()
                noiseJob = null
                _noiseControl.value = NoiseControlStatus.Idle
                synchronized(this) { deferredLevels.clear() }
            }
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
                setState(token, BudsLinkState.Failed(dropFailure(LinkFailure.ReadError)))
                return
            }

            if (read < 0) {
                setState(token, BudsLinkState.Failed(dropFailure(LinkFailure.SocketClosed)))
                return
            }
            if (read == 0) continue

            decoder.feed(buffer, read)
            var message = decoder.next()
            while (message != null) {
                StatusParser.parse(message)?.let { parsed ->
                    val effective = guardNoiseStatus(parsed)
                    _status.update { existing -> existing?.merge(effective) ?: effective }
                }
                message = decoder.next()
            }
        }
    }

    private suspend fun writeLoop(socket: BudsSocket, outgoing: Channel<Outgoing>) {
        val output = socket.output
        try {
            for (item in outgoing) {
                val itemGeneration = item.noiseGeneration
                if (itemGeneration != null && itemGeneration != noiseGeneration.get()) {
                    continue
                }

                output.write(SppEncoder.encode(item.message))
                output.flush()

                if (item.message.id == MessageIds.NOISE_CONTROL && item.message.payload.isNotEmpty()) {
                    val mode = NoiseMode.fromWire(item.message.payload[0].toInt() and 0xFF)
                    val writtenAt = clock()
                    lastNoiseWrittenMode = mode
                    lastNoiseWrittenAtMillis = writtenAt
                    log(
                        "[ANC] wrote mode=$mode attempt=${item.noiseAttempt ?: "?"}/$noiseAttempts " +
                            "at=$writtenAt generation=$itemGeneration",
                    )
                }

                delay(hardwareWriteDelayMillis)
            }
        } catch (failed: IOException) {
            // The reader will see the same broken socket and report it once.
        }
    }

    /**
     * Send one noise-control request and retry it until a fresh status reports
     * the mode after the ANC chime has finished.
     *
     * This deliberately mirrors BudBuddy's `BudsController.sendNoiseControl`:
     * at most [noiseAttempts] `0x78` writes spaced [noiseRetryDelayMillis]
     * apart, one request per mode, and a confirmation read only *after* the
     * chime window. Confirming on the first matching status inside the window
     * is what let a stale "ANC" echo stop the retries before the buds had
     * actually switched.
     */
    private fun requestNoiseControl(mode: NoiseMode) {
        if (mode == lastSentNoiseMode) {
            log("[ANC] mode=$mode deduped by last sent at=${clock()}")
            if (_noiseControl.value !is NoiseControlStatus.Pending) {
                _noiseControl.value = if (lastConfirmedNoiseMode == mode) {
                    NoiseControlStatus.Confirmed(mode)
                } else {
                    NoiseControlStatus.Idle
                }
            }
            return
        }

        val outgoing = channel
        val requestedAt = clock()
        val generationToken = noiseGeneration.incrementAndGet()
        noiseJob?.cancel()

        lastSentNoiseMode = mode
        lastConfirmedNoiseMode = null
        lastNoiseSentAtMillis = requestedAt
        lastNoiseWrittenMode = null
        lastNoiseWrittenAtMillis = 0L
        lastNoiseConfirmAtMillis = 0L

        if (outgoing == null) {
            _noiseControl.value = NoiseControlStatus.Unconfirmed(mode)
            log("[ANC] mode=$mode unconfirmed (no socket) at=$requestedAt")
            return
        }

        _noiseControl.value = NoiseControlStatus.Pending(mode)
        log("[ANC] mode=$mode send attempt=1/$noiseAttempts at=$requestedAt")
        // The first mode frame goes onto the single writer queue synchronously
        // so a level command issued right after the tap cannot overtake it.
        val queued = outgoing.trySend(
            Outgoing(BudsRequests.noiseControl(mode), generationToken, noiseAttempt = 1),
        ).isSuccess
        if (!queued) {
            _noiseControl.value = NoiseControlStatus.Unconfirmed(mode)
            log("[ANC] mode=$mode unconfirmed (queue rejected) at=${clock()}")
            return
        }
        outgoing.trySend(Outgoing(BudsRequests.getAllData()))

        noiseJob = scope.launch {
            for (attempt in 1..noiseAttempts) {
                if (generationToken != noiseGeneration.get()) return@launch

                // BudBuddy waits a full 3 s for the ANC chime before judging
                // the result. Checking earlier trusts an echo from the state
                // the buds have not left yet.
                delay(noiseRetryDelayMillis)

                if (generationToken != noiseGeneration.get()) return@launch

                val now = clock()
                val confirmed = lastConfirmedNoiseMode == mode &&
                    lastNoiseWrittenMode == mode &&
                    lastNoiseConfirmAtMillis >= lastNoiseWrittenAtMillis &&
                    lastNoiseWrittenAtMillis >= requestedAt
                if (confirmed) {
                    log(
                        "[ANC] mode=$mode confirmed attempt=$attempt/$noiseAttempts at=$now " +
                            "sentAt=$requestedAt wroteAt=$lastNoiseWrittenAtMillis " +
                            "confirmAt=$lastNoiseConfirmAtMillis",
                    )
                    finishNoiseRequest(NoiseControlStatus.Confirmed(mode), generationToken)
                    return@launch
                }
                if (lastSentNoiseMode != mode) {
                    log(
                        "[ANC] mode=$mode abandoned attempt=$attempt/$noiseAttempts at=$now " +
                            "reported=$lastSentNoiseMode sinceSend=${now - requestedAt}ms",
                    )
                    finishNoiseRequest(NoiseControlStatus.Idle, generationToken)
                    return@launch
                }

                if (attempt == noiseAttempts) {
                    log(
                        "[ANC] mode=$mode unconfirmed attempt=$attempt/$noiseAttempts at=$now " +
                            "sentAt=$requestedAt sinceSend=${now - requestedAt}ms",
                    )
                    finishNoiseRequest(NoiseControlStatus.Unconfirmed(mode), generationToken)
                    return@launch
                }

                val next = attempt + 1
                log(
                    "[ANC] mode=$mode send attempt=$next/$noiseAttempts at=$now " +
                        "sinceSend=${now - requestedAt}ms",
                )
                outgoing.trySend(
                    Outgoing(BudsRequests.noiseControl(mode), generationToken, noiseAttempt = next),
                )
                outgoing.trySend(Outgoing(BudsRequests.getAllData()))
            }
        }
    }

    /**
     * BudBuddy's `confirmNcMode`: a mode reported within
     * [noiseConfirmGuardMillis] of the request is an echo of the state the buds
     * are still leaving. It is recorded for diagnostics but must not move the
     * displayed mode or the dedupe key. A revert after the guard is a real
     * external change (buds touch controls) and wins.
     */
    private fun guardNoiseStatus(parsed: BudsStatus): BudsStatus {
        val mode = parsed.noiseMode ?: return parsed
        val now = clock()
        lastConfirmedNoiseMode = mode
        lastNoiseConfirmAtMillis = now

        val sent = lastSentNoiseMode
        if (sent == null) {
            lastSentNoiseMode = mode
            log("[ANC] status mode=$mode adopted (no request) at=$now")
            return parsed
        }
        if (mode == sent) {
            log("[ANC] status mode=$mode matches sent at=$now")
            return parsed
        }

        val sinceSend = now - lastNoiseSentAtMillis
        if (sinceSend in 0..noiseConfirmGuardMillis) {
            log("[ANC] ignored stale status mode=$mode at=$now sinceSend=${sinceSend}ms keep=$sent")
            return parsed.copy(noiseMode = null)
        }

        log("[ANC] status mode=$mode adopted at=$now sinceSend=${sinceSend}ms replaced=$sent")
        lastSentNoiseMode = mode
        if (_noiseControl.value is NoiseControlStatus.Pending) {
            finishNoiseRequest(NoiseControlStatus.Idle)
        }
        return parsed
    }

    @Synchronized
    private fun deferLevelWhileNoisePending(item: Outgoing): Boolean {
        if (_noiseControl.value !is NoiseControlStatus.Pending) return false
        deferredLevels += item
        log(
            "[ANC] deferred level id=0x${item.message.id.toString(16)} while mode=$lastSentNoiseMode " +
                "at=${clock()}",
        )
        return true
    }

    @Synchronized
    private fun finishNoiseRequest(status: NoiseControlStatus, generationToken: Int? = null) {
        if (generationToken != null && generationToken != noiseGeneration.get()) return
        _noiseControl.value = status
        if (status is NoiseControlStatus.Pending || deferredLevels.isEmpty()) return
        val levels = deferredLevels.toList()
        deferredLevels.clear()
        val outgoing = channel
        levels.forEach { outgoing?.trySend(it) }
        log("[ANC] flushed ${levels.size} deferred level frame(s) after $status at=${clock()}")
    }

    /**
     * A link that dies inside [OCCUPIED_WINDOW_MILLIS] of connecting is the
     * signature of another manager session, not an ordinary disconnect. A
     * user-requested disconnect cannot reach here: it bumps the generation, so
     * [setState] drops the report.
     */
    private fun dropFailure(base: LinkFailure): LinkFailure =
        if (clock() - connectedAtMillis <= OCCUPIED_WINDOW_MILLIS) {
            LinkFailure.Occupied
        } else {
            base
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

        /**
         * How soon after connecting a drop still counts as an eviction. A
         * healthy link stays up; another manager session closes it at once.
         */
        const val OCCUPIED_WINDOW_MILLIS = 2_000L
    }
}