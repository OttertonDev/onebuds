package com.ottertondev.onebuds.transport

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * One open RFCOMM socket, reduced to the three things the link needs.
 *
 * Exists so [RfcommBudsLink] never mentions an Android type and can be driven
 * in a JVM test with in-memory streams.
 */
interface BudsSocket {
    val input: InputStream
    val output: OutputStream
    fun close()
}

/**
 * Opens a socket to a bonded device. The Android implementation lives in
 * [BluetoothBudsSocketFactory]; tests supply their own.
 */
fun interface BudsSocketFactory {
    @Throws(IOException::class, SecurityException::class)
    fun open(address: String): BudsSocket
}
