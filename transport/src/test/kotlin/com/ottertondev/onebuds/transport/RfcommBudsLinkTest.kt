package com.ottertondev.onebuds.transport

import com.ottertondev.onebuds.protocol.BudsRequests
import com.ottertondev.onebuds.protocol.MessageIds
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.protocol.SppDecoder
import com.ottertondev.onebuds.protocol.SppEncoder
import com.ottertondev.onebuds.protocol.SppMessage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    /** Output that blocks the writer until the test releases it. */
    private class BlockingOutput : OutputStream() {
        private val started = CountDownLatch(1)
        private val release = CountDownLatch(1)
        val bytes = ByteArrayOutputStream()

        override fun write(b: Int) {
            block()
            bytes.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            block()
            bytes.write(b, off, len)
        }

        private fun block() {
            started.countDown()
            release.await()
        }

        fun awaitStarted() {
            assertTrue("writer did not start", started.await(2, TimeUnit.SECONDS))
        }

        fun releaseWrite() {
            release.countDown()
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

    private fun decodeFrames(bytes: ByteArray): List<SppMessage> {
        val decoder = SppDecoder()
        decoder.feed(bytes)
        val frames = mutableListOf<SppMessage>()
        var message = decoder.next()
        while (message != null) {
            frames += message
            message = decoder.next()
        }
        return frames
    }

    private suspend fun awaitNoiseWrites(
        written: ByteArrayOutputStream,
        count: Int,
    ): List<SppMessage> = withTimeout(2_000) {
        var noise: List<SppMessage>
        do {
            noise = decodeFrames(written.toByteArray())
                .filter { it.id == MessageIds.NOISE_CONTROL }
            if (noise.size < count) delay(10)
        } while (noise.size < count)
        noise
    }

    private suspend fun awaitNoiseMode(
        written: ByteArrayOutputStream,
        mode: NoiseMode,
    ): List<SppMessage> = withTimeout(2_000) {
        var noise: List<SppMessage>
        do {
            noise = decodeFrames(written.toByteArray())
                .filter { it.id == MessageIds.NOISE_CONTROL }
            if (noise.none { it.payloadByte(0) == mode.wire }) delay(10)
        } while (noise.none { it.payloadByte(0) == mode.wire })
        noise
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
        val frame = SppEncoder.encode(0x61, statusPayload(leftBattery = 57, rightBattery = 22, placement = 0x10))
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
        link.disconnect()
    }

    @Test
    fun `a socket dropped immediately reports Occupied`() = runBlocking<Unit> {
        val input = FeedableInput()
        val socket = FakeSocket(input, ByteArrayOutputStream())
        var now = 1_000L
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = CoroutineScope(Dispatchers.IO),
            clock = { now },
        )

        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }

        // The buds accept, then close at once: the signature of a second manager.
        input.closeInput()

        withTimeout(2_000) {
            link.state.first { it == BudsLinkState.Failed(LinkFailure.Occupied) }
        }
    }

    @Test
    fun `a socket closed after a healthy spell reports SocketClosed`() = runBlocking<Unit> {
        val input = FeedableInput()
        val socket = FakeSocket(input, ByteArrayOutputStream())
        var now = 1_000L
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = CoroutineScope(Dispatchers.IO),
            clock = { now },
        )

        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }

        // Well past the eviction window: this is an ordinary drop, not a takeover.
        now += 10_000L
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

    @Test
    fun `a noise write is pending until fresh status confirms`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val logLines = java.util.concurrent.CopyOnWriteArrayList<String>()
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            clock = { 1_000L },
            noiseRetryDelayMillis = 200L,
            hardwareWriteDelayMillis = 10L,
            statusPollIntervalMillis = 10_000L,
            log = { line -> logLines += line },
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        assertEquals(NoiseControlStatus.Pending(NoiseMode.CANCELLING), link.noiseControl.value)
        awaitNoiseWrites(written, 1)
        input.push(SppEncoder.encode(0x61, statusPayload(leftBattery = 50, rightBattery = 50, noiseMode = 1)))

        withTimeout(2_000) {
            link.noiseControl.first { it == NoiseControlStatus.Confirmed(NoiseMode.CANCELLING) }
        }
        assertEquals(NoiseMode.CANCELLING, link.lastSentNoiseMode)
        assertEquals(NoiseMode.CANCELLING, link.lastConfirmedNoiseMode)
        assertEquals(1_000L, link.lastNoiseSentAtMillis)
        delay(300)
        assertEquals(1, decodeFrames(written.toByteArray()).count { it.id == MessageIds.NOISE_CONTROL })
        assertTrue(logLines.any { it.contains("[ANC] mode=CANCELLING confirmed attempt=1/5") })
        assertTrue(logLines.any { it.contains("confirmAt=1000") })
        link.disconnect()
        scope.cancel()
    }

    @Test
    fun `retries stop as soon as fresh status confirms`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            noiseRetryDelayMillis = 150L,
            hardwareWriteDelayMillis = 10L,
            statusPollIntervalMillis = 10_000L,
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        awaitNoiseWrites(written, 1)
        awaitNoiseWrites(written, 2)
        input.push(SppEncoder.encode(0x61, statusPayload(leftBattery = 50, rightBattery = 50, noiseMode = 1)))

        withTimeout(2_000) {
            link.noiseControl.first { it == NoiseControlStatus.Confirmed(NoiseMode.CANCELLING) }
        }
        val countAtConfirm = decodeFrames(written.toByteArray())
            .count { it.id == MessageIds.NOISE_CONTROL }
        delay(400)
        val countAfter = decodeFrames(written.toByteArray())
            .count { it.id == MessageIds.NOISE_CONTROL }
        assertEquals(countAtConfirm, countAfter)
        link.disconnect()
        scope.cancel()
    }

    @Test
    fun `obsolete queued noise writes are skipped`() = runBlocking<Unit> {
        val input = FeedableInput()
        val output = BlockingOutput()
        val socket = FakeSocket(input, output)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            noiseRetryDelayMillis = 1_000L,
            hardwareWriteDelayMillis = 10L,
            statusPollIntervalMillis = 10_000L,
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        output.awaitStarted()

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        delay(50)
        link.send(BudsRequests.noiseControl(NoiseMode.TRANSPARENT))
        output.releaseWrite()

        val frames = awaitNoiseMode(output.bytes, NoiseMode.TRANSPARENT)
        assertTrue(frames.any { it.payloadByte(0) == NoiseMode.TRANSPARENT.wire })
        assertEquals(0, frames.count { it.payloadByte(0) == NoiseMode.CANCELLING.wire })
        link.disconnect()
        scope.cancel()
    }

    @Test
    fun `a noise write with no confirmation becomes unconfirmed`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            noiseRetryDelayMillis = 50L,
            noiseAttempts = 2,
            hardwareWriteDelayMillis = 5L,
            statusPollIntervalMillis = 10_000L,
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        withTimeout(2_000) {
            link.noiseControl.first { it == NoiseControlStatus.Unconfirmed(NoiseMode.CANCELLING) }
        }
        assertEquals(2, decodeFrames(written.toByteArray()).count { it.id == MessageIds.NOISE_CONTROL })
        link.disconnect()
        scope.cancel()
    }

    @Test
    fun `Off Ambient and ANC each write one 0x78 frame`() = runBlocking<Unit> {
        listOf(NoiseMode.OFF, NoiseMode.TRANSPARENT, NoiseMode.CANCELLING).forEach { mode ->
            val input = FeedableInput()
            val written = ByteArrayOutputStream()
            val socket = FakeSocket(input, written)
            val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            val link = RfcommBudsLink(
                socketFactory = { socket },
                scope = scope,
                noiseRetryDelayMillis = 5_000L,
                hardwareWriteDelayMillis = 5L,
                statusPollIntervalMillis = 10_000L,
            )
            link.connect("AA:BB")
            withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
            withTimeout(2_000) { while (written.size() == 0) delay(10) }

            link.send(BudsRequests.noiseControl(mode))

            val frames = awaitNoiseMode(written, mode)
            val noise = frames.filter { it.id == MessageIds.NOISE_CONTROL }
            assertEquals(1, noise.size)
            assertEquals(1, noise.single().payload.size)
            assertEquals(mode.wire, noise.single().payloadByte(0))
            link.disconnect()
            scope.cancel()
        }
    }

    @Test
    fun `a noise mode frame reaches the socket before a following level frame`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            noiseRetryDelayMillis = 100L,
            noiseAttempts = 2,
            hardwareWriteDelayMillis = 5L,
            statusPollIntervalMillis = 10_000L,
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        link.send(BudsRequests.ancLevel(4))

        awaitNoiseWrites(written, 1)
        delay(40)
        assertEquals(
            0,
            decodeFrames(written.toByteArray()).count { it.id == MessageIds.NOISE_REDUCTION_LEVEL },
        )

        input.push(SppEncoder.encode(0x61, statusPayload(leftBattery = 50, rightBattery = 50, noiseMode = 1)))
        withTimeout(2_000) {
            link.noiseControl.first { it == NoiseControlStatus.Confirmed(NoiseMode.CANCELLING) }
        }

        val frames = withTimeout(2_000) {
            var decoded: List<SppMessage>
            do {
                decoded = decodeFrames(written.toByteArray())
                if (decoded.none { it.id == MessageIds.NOISE_REDUCTION_LEVEL }) delay(10)
            } while (decoded.none { it.id == MessageIds.NOISE_REDUCTION_LEVEL })
            decoded
        }
        val noiseIndex = frames.indexOfFirst { it.id == MessageIds.NOISE_CONTROL }
        val levelIndex = frames.indexOfFirst { it.id == MessageIds.NOISE_REDUCTION_LEVEL }
        assertTrue(noiseIndex in 0 until levelIndex)
        assertEquals(NoiseMode.CANCELLING.wire, frames[noiseIndex].payloadByte(0))
        assertEquals(4, frames[levelIndex].payloadByte(0))
        link.disconnect()
        scope.cancel()
    }

    @Test
    fun `retries follow the chime schedule five times then stop`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val logLines = java.util.concurrent.CopyOnWriteArrayList<String>()
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            noiseRetryDelayMillis = 100L,
            noiseAttempts = 5,
            hardwareWriteDelayMillis = 5L,
            statusPollIntervalMillis = 10_000L,
            log = { line -> logLines += line },
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        withTimeout(5_000) {
            link.noiseControl.first { it == NoiseControlStatus.Unconfirmed(NoiseMode.CANCELLING) }
        }

        val noise = decodeFrames(written.toByteArray()).filter { it.id == MessageIds.NOISE_CONTROL }
        assertEquals(5, noise.size)
        assertTrue(noise.all { it.payload.size == 1 && it.payloadByte(0) == NoiseMode.CANCELLING.wire })

        val writeLines = logLines.filter { it.contains("[ANC] wrote mode=CANCELLING") }
        assertEquals(5, writeLines.size)
        val writeTimes = writeLines.map { Regex("at=(\\d+)").find(it)!!.groupValues[1].toLong() }
        writeTimes.zipWithNext().forEach { (first, second) ->
            assertTrue("retry gap ${second - first}ms", second - first >= 90L)
        }
        assertTrue(logLines.any { it.contains("send attempt=1/5") })
        assertTrue(logLines.any { it.contains("send attempt=5/5") })
        assertTrue(logLines.any { it.contains("unconfirmed attempt=5/5") })
        link.disconnect()
        scope.cancel()
    }
    @Test
    fun `a repeated mode is deduped by the last sent mode`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            noiseRetryDelayMillis = 1_000L,
            hardwareWriteDelayMillis = 5L,
            statusPollIntervalMillis = 10_000L,
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        awaitNoiseWrites(written, 1)
        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        delay(150)

        val noise = decodeFrames(written.toByteArray()).filter { it.id == MessageIds.NOISE_CONTROL }
        assertEquals(1, noise.size)
        assertEquals(NoiseMode.CANCELLING, link.lastSentNoiseMode)
        link.disconnect()
        scope.cancel()
    }
    @Test
    fun `a stale matching status inside the chime does not confirm`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            noiseRetryDelayMillis = 300L,
            noiseAttempts = 2,
            hardwareWriteDelayMillis = 5L,
            statusPollIntervalMillis = 10_000L,
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        awaitNoiseWrites(written, 1)

        input.push(SppEncoder.encode(0x61, statusPayload(leftBattery = 50, rightBattery = 50, noiseMode = 1)))
        delay(30)
        input.push(SppEncoder.encode(0x61, statusPayload(leftBattery = 51, rightBattery = 51, noiseMode = 0)))

        withTimeout(2_000) {
            while (decodeFrames(written.toByteArray()).count { it.id == MessageIds.NOISE_CONTROL } < 2) {
                delay(10)
            }
        }
        assertTrue(link.noiseControl.value is NoiseControlStatus.Pending)
        assertEquals(NoiseMode.OFF, link.lastConfirmedNoiseMode)
        link.disconnect()
        scope.cancel()
    }
    @Test
    fun `a status revert inside the confirm guard is ignored`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        var now = 10_000L
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            clock = { now },
            noiseRetryDelayMillis = 5_000L,
            hardwareWriteDelayMillis = 5L,
            statusPollIntervalMillis = 10_000L,
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        awaitNoiseWrites(written, 1)

        input.push(SppEncoder.encode(0x61, statusPayload(leftBattery = 50, rightBattery = 50, noiseMode = 0)))
        withTimeout(2_000) { link.status.first { it?.leftBattery == 50 } }
        assertNull(link.status.value?.noiseMode)
        assertEquals(NoiseMode.OFF, link.lastConfirmedNoiseMode)

        now += 1_600L
        input.push(SppEncoder.encode(0x61, statusPayload(leftBattery = 51, rightBattery = 51, noiseMode = 0)))
        withTimeout(2_000) { link.status.first { it?.leftBattery == 51 } }
        assertEquals(NoiseMode.OFF, link.status.value?.noiseMode)
        assertEquals(NoiseMode.OFF, link.lastSentNoiseMode)
        assertEquals(NoiseControlStatus.Idle, link.noiseControl.value)
        link.disconnect()
        scope.cancel()
    }
    @Test
    fun `level frames wait for the mode retries and never cancel them`() = runBlocking<Unit> {
        val input = FeedableInput()
        val written = ByteArrayOutputStream()
        val socket = FakeSocket(input, written)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val link = RfcommBudsLink(
            socketFactory = { socket },
            scope = scope,
            noiseRetryDelayMillis = 80L,
            noiseAttempts = 3,
            hardwareWriteDelayMillis = 5L,
            statusPollIntervalMillis = 10_000L,
        )
        link.connect("AA:BB")
        withTimeout(2_000) { link.state.first { it == BudsLinkState.Connected } }
        withTimeout(2_000) { while (written.size() == 0) delay(10) }

        link.send(BudsRequests.noiseControl(NoiseMode.CANCELLING))
        link.send(BudsRequests.ancLevel(4))
        link.send(BudsRequests.ambientVolume(2))
        withTimeout(5_000) {
            link.noiseControl.first { it == NoiseControlStatus.Unconfirmed(NoiseMode.CANCELLING) }
        }
        delay(80)

        val frames = decodeFrames(written.toByteArray())
        assertEquals(3, frames.count { it.id == MessageIds.NOISE_CONTROL })
        assertEquals(1, frames.count { it.id == MessageIds.NOISE_REDUCTION_LEVEL })
        assertEquals(1, frames.count { it.id == MessageIds.AMBIENT_VOLUME })
        val lastMode = frames.indexOfLast { it.id == MessageIds.NOISE_CONTROL }
        assertTrue(frames.indexOfFirst { it.id == MessageIds.NOISE_REDUCTION_LEVEL } > lastMode)
        assertTrue(frames.indexOfFirst { it.id == MessageIds.AMBIENT_VOLUME } > lastMode)
        assertEquals(NoiseMode.CANCELLING, link.lastSentNoiseMode)
        link.disconnect()
        scope.cancel()
    }}
