package com.ottertondev.onebuds.transport

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import java.io.IOException
import java.util.UUID

/**
 * The buds' dedicated manager/control RFCOMM record, per `docs/PROTOCOL.md`.
 *
 * This is deliberately not the generic SPP UUID: the control channel is a
 * separate service record, and connecting to SPP reaches the wrong thing.
 */
val BUDS_SERVICE_UUID: UUID = UUID.fromString("2e73a4ad-332d-41fc-90e2-16bef06523f2")

/** How long a single RFCOMM `connect()` may block before it is abandoned. */
const val DEFAULT_CONNECT_TIMEOUT_MILLIS = 10_000L

/**
 * Opens a real RFCOMM socket to a bonded Galaxy Buds device.
 *
 * Tries the secure record first, then falls back once to the insecure record.
 * That fallback is a plausible recovery when pairing material is stale — it is
 * **not confirmed on hardware**; record the result in `docs/DEVICES.md` when it
 * is tested.
 */
class BluetoothBudsSocketFactory(
    private val adapter: BluetoothAdapter,
    private val connectTimeoutMillis: Long = DEFAULT_CONNECT_TIMEOUT_MILLIS,
) : BudsSocketFactory {

    override fun open(address: String): BudsSocket {
        if (!adapter.isEnabled) throw BluetoothOffException()

        val device = adapter.getRemoteDevice(address)

        // Discovery on a Wear device competes for the radio and can make the
        // first connect attempt fail outright.
        runCatching { adapter.cancelDiscovery() }

        return try {
            BluetoothBudsSocket(connect(device.createRfcommSocketToServiceRecord(BUDS_SERVICE_UUID)))
        } catch (secureFailure: IOException) {
            BluetoothBudsSocket(connect(device.createInsecureRfcommSocketToServiceRecord(BUDS_SERVICE_UUID)))
        }
    }

    /**
     * `BluetoothSocket.connect()` has no timeout of its own and blocks until the
     * stack gives up — which, against a manager channel the buds are not
     * answering, can be well over a minute. Racing it against a deadline and
     * closing the socket on expiry (which unblocks the call) turns that into a
     * prompt, reportable failure.
     */
    private fun connect(socket: BluetoothSocket): BluetoothSocket {
        val failure = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)

        val worker = Thread({
            try {
                socket.connect()
            } catch (failed: Throwable) {
                failure.set(failed)
            }
        }, "onebuds-rfcomm-connect")

        worker.isDaemon = true
        worker.start()
        worker.join(connectTimeoutMillis)

        if (worker.isAlive) {
            runCatching { socket.close() }
            worker.join(CLOSE_UNBLOCK_MILLIS)
            throw IOException("RFCOMM connect timed out after ${connectTimeoutMillis}ms")
        }

        failure.get()?.let { failed ->
            runCatching { socket.close() }
            throw (failed as? IOException) ?: IOException(failed)
        }

        return socket
    }

    private companion object {
        const val CLOSE_UNBLOCK_MILLIS = 500L
    }
}

private class BluetoothBudsSocket(
    private val socket: BluetoothSocket,
) : BudsSocket {
    override val input = socket.inputStream
    override val output = socket.outputStream
    override fun close() {
        runCatching { socket.close() }
    }
}

/**
 * The radio is off. Its own exception type so the link can tell "switch Bluetooth
 * on" apart from "the buds refused", which retrying would never fix.
 */
class BluetoothOffException : IOException("Bluetooth is switched off")

