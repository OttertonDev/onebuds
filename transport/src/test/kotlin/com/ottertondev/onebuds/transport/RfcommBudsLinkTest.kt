package com.ottertondev.onebuds.transport

import com.ottertondev.onebuds.protocol.BudsRequests
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.protocol.SppDecoder
import com.ottertondev.onebuds.protocol.SppEncoder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RfcommBudsLinkTest {

    /** An input whose reads block until the test feeds bytes, so the reader can idle. */
    private class FeedableInput : InputStream() {
        private val queue = ArrayDeque<Byte>()
        private var closed = false

        @Synchronized
        fun push(bytes: ByteArray) {
            bytes.forEach(queue::addLast)
            (this as Object).notifyAll()
        }

        @Synchronized
        override fun read(): Int {
            while (queue.isEmpty() && !closed) (this as Object).wait(50)
            return if (queue.isEmpty()) -1 else queue.removeFirst().toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val first = read()
            if (first < 0) return -1
            b[off] = first.toByte()
            var count = 1
            while (count < len) {
                val next = readOrNull() ?: break
                b[off + count] = next.toByte()
                count++
            }
            return count
        }

        @Synchronized
        private fun readOrNull(): Int? =
            if (queue.isEmpty()) null else queue.removeFirst().toInt() and 0xFF

        @Synchronized
        fun closeInput() {
            closed = true
            (this as Object).notifyAll()
        }
    }

    private class FakeSocket(
        override val input: InputStream,
        override val output: OutputStream,
        val closed: AtomicBoolean = AtomicBoolean(false),
    ) : BudsSocket {
        override fun close() {
            closed.set(true)
            if (input is FeedableInput) input.closeInput()
        }
    }

    private fun statusPayload(
        leftBattery: Int,
        rightBattery: Int,
        caseBattery: Int = 0,
        placement: Int = 0,
        noiseMode: Int = 0,
    ): ByteArray {
        val payload = ByteArray(27)
        payload[2] = leftBattery.toByte()
        payload[3] = rightBattery.toByte()
        payload[6] = placement.toByte()
        payload[7] = caseBattery.toByte()
        payload[12] = noiseMode.toByte()
        return payload
    }

    @Test
    fun `connect opens a socket, primes get-all-data, and parses an incoming status`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)

        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = CoroutineScope(Dispatchers.IO),
        )

        link.connect("AA:BB:CC:DD:EE:FF")

        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }

        // The link primes the first status itself.
        withTimeout(2_000) {
            while (written.size() == 0) delay(10)
        }
        val decoder = SppDecoder()
        decoder.feed(written.toByteArray())
        assertEquals(BudsRequests.getAllData(), decoder.next())

        // A status frame from the buds merges into the published status.
        val frame = SppEncoder.encode(0x61, statusPayload(leftBattery = 57, rightBattery = 22, placement = 0x01))
        input.push(frame)

        val status = withTimeout(2_000) {
            link.status.first { it?.leftBattery == 57 }
        }
        assertEquals(57, status?.leftBattery)
        assertEquals(22, status?.rightBattery)
        assertEquals(true, status?.leftWorn)
        assertEquals(false, status?.rightWorn)

        link.disconnect()
        assertTrue(socket.closed.get())
    }

    @Test
    fun `send writes an encoded frame to the socket`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)

        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = CoroutineScope(Dispatchers.IO),
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }

        // Drain the priming get-all-data so the assertion sees only our frame.
        withTimeout(2_000) {
            while (written.size() == 0) delay(10)
        }
        val primingSize = written.size()

        link.send(BudsRequests.noiseControl(NoiseMode.TRANSPARENT))
        withTimeout(2_000) {
            while (written.size() == primingSize) delay(10)
        }

        val decoder = SppDecoder()
        decoder.feed(written.toByteArray().copyOfRange(primingSize, written.size()))
        val sent = decoder.next()
        assertEquals(0x78, sent?.id)
        assertEquals(0x02, sent?.payloadByte(0))
    }

    @Test
    fun `a closed socket reports SocketClosed`() = runBlocking<Unit> {
        val input = FeedableInput()
        val socket = FakeSocket(input, ByteArrayOutputStream())
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = CoroutineScope(Dispatchers.IO),
        )

        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }

        input.closeInput()

        withTimeout(2_000) {
            link.state.first { it == BudsLinkState.Failed(LinkFailure.SocketClosed) }
        }
    }

    @Test
    fun `a refused socket factory reports SocketRefused`() = runBlocking<Unit> {
        val link = RfcommBudsLink(
            socketFactory = { throw IOException("connection refused") },
            scope = CoroutineScope(Dispatchers.IO),
        )

        link.connect("AA:BB")

        withTimeout(2_000) {
            link.state.first { it == BudsLinkState.Failed(LinkFailure.SocketRefused) }
        }
    }

    @Test
    fun `a security exception reports DeviceNotBonded`() = runBlocking<Unit> {
        val link = RfcommBudsLink(
            socketFactory = { throw SecurityException("not bonded") },
            scope = CoroutineScope(Dispatchers.IO),
        )

        link.connect("AA:BB")

        withTimeout(2_000) {
            link.state.first { it == BudsLinkState.Failed(LinkFailure.DeviceNotBonded) }
        }
    }

    @Test
    fun `a withheld lease refuses to open a socket at all`() = runBlocking<Unit> {
        val opened = AtomicBoolean(false)
        val link = RfcommBudsLink(
            socketFactory = {
                opened.set(true)
                throw IOException("should not be reached")
            },
            mayOpen = { false },
            scope = CoroutineScope(Dispatchers.IO),
        )

        link.connect("AA:BB")

        withTimeout(2_000) {
            link.state.first { it == BudsLinkState.Failed(LinkFailure.LeaseNotGranted) }
        }
        assertEquals(false, opened.get())
    }
}
