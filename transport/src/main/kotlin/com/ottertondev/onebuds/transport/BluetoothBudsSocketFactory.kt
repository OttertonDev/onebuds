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
) : BudsSocketFactory {

    override fun open(address: String): BudsSocket {
        if (!adapter.isEnabled) throw BluetoothOffException()

        val device = adapter.getRemoteDevice(address)

        // Discovery on a Wear device competes for the radio and can make the
        // first connect attempt fail outright.
        runCatching { adapter.cancelDiscovery() }

        val socket = try {
            device.createRfcommSocketToServiceRecord(BUDS_SERVICE_UUID).also { it.connect() }
        } catch (secureFailure: IOException) {
            device.createInsecureRfcommSocketToServiceRecord(BUDS_SERVICE_UUID).also { it.connect() }
        }

        return BluetoothBudsSocket(socket)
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
