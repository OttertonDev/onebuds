package com.ottertondev.onebuds.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectPolicyTest {

    @Test
    fun `backoff doubles from one second and is capped at thirty`() {
        val policy = ReconnectPolicy()

        assertEquals(1_000L, policy.nextDelayMillis())
        assertEquals(2_000L, policy.nextDelayMillis())
        assertEquals(4_000L, policy.nextDelayMillis())
        assertEquals(8_000L, policy.nextDelayMillis())
        assertEquals(16_000L, policy.nextDelayMillis())
        assertEquals(30_000L, policy.nextDelayMillis())
        assertEquals(30_000L, policy.nextDelayMillis())
    }

    @Test
    fun `reset restarts the schedule from the base delay`() {
        val policy = ReconnectPolicy()
        repeat(4) { policy.nextDelayMillis() }

        policy.reset()

        assertEquals(0, policy.consecutiveFailures)
        assertEquals(1_000L, policy.nextDelayMillis())
    }

    @Test
    fun `failures that retrying cannot fix are not retried`() {
        val policy = ReconnectPolicy()

        assertFalse(policy.shouldRetry(LinkFailure.DeviceNotBonded))
        assertFalse(policy.shouldRetry(LinkFailure.BluetoothOff))
        assertFalse(policy.shouldRetry(LinkFailure.NoAdapter))
        assertFalse(policy.shouldRetry(LinkFailure.LeaseNotGranted))
        assertFalse(policy.shouldRetry(LinkFailure.Occupied))
    }

    @Test
    fun `transport-level failures are worth retrying`() {
        val policy = ReconnectPolicy()

        assertTrue(policy.shouldRetry(LinkFailure.SocketRefused))
        assertTrue(policy.shouldRetry(LinkFailure.SocketClosed))
        assertTrue(policy.shouldRetry(LinkFailure.ReadError))
    }

    @Test
    fun `consecutive failures count up until reset`() {
        val policy = ReconnectPolicy()
        policy.nextDelayMillis()
        policy.nextDelayMillis()

        assertEquals(2, policy.consecutiveFailures)
    }
}
