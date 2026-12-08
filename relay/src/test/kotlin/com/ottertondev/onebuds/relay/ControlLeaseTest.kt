package com.ottertondev.onebuds.relay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlLeaseTest {

    private val handover = 8_000L
    private val heartbeat = 30_000L

    private fun lease() = ControlLease(handover, heartbeat)

    @Test
    fun `phone takes a free link`() {
        val lease = lease()
        assertEquals(LeaseGrant.Granted, lease.requestPhone(0))
        assertEquals(LinkOwner.Phone, lease.owner)
        assertTrue(lease.mayOpenSocket(NodeId.Phone))
        assertFalse(lease.mayOpenSocket(NodeId.Watch))
    }

    @Test
    fun `watch cannot take a link the reachable phone holds`() {
        val lease = lease()
        lease.requestPhone(0)

        val grant = lease.requestWatch(nowMillis = 1_000, phoneReachable = true)

        assertEquals(LeaseGrant.Refused(LeaseError.HeldByOtherNode), grant)
        assertFalse(lease.mayOpenSocket(NodeId.Watch))
        assertTrue("phone keeps the link", lease.mayOpenSocket(NodeId.Phone))
    }

    @Test
    fun `at most one node may open a socket at any point`() {
        val lease = lease()
        val checkpoints = mutableListOf<Pair<Long, Boolean>>()

        lease.requestPhone(0)
        checkpoints += 0L to true

        // Watch asks while phone is reachable: nothing changes.
        lease.requestWatch(1_000, phoneReachable = true)
        checkpoints += 1_000L to true

        // Phone releases: watch may now hold it.
        lease.onPhoneReleased(2_000)
        checkpoints += 2_000L to true

        // Watch hands back.
        lease.onWatchReleased(3_000)
        checkpoints += 3_000L to true

        for ((at, _) in checkpoints) {
            val holders = NodeId.entries.count { it != NodeId.Unknown && lease.mayOpenSocket(it) }
            assertTrue("at $at ms there must never be two holders", holders <= 1)
        }
    }

    @Test
    fun `unreachable phone leads to a handover request, not an immediate seizure`() {
        val lease = lease()
        lease.requestPhone(0)

        val grant = lease.requestWatch(nowMillis = 1_000, phoneReachable = false)

        assertEquals(LeaseGrant.Refused(LeaseError.HandoverInProgress), grant)
        assertEquals(LinkOwner.Phone, lease.owner)
        assertFalse("must not seize while the phone may still hold the socket", lease.mayOpenSocket(NodeId.Watch))
    }

    @Test
    fun `handover completes only after the timeout when the phone has gone quiet`() {
        val lease = lease()
        lease.requestPhone(0)
        lease.requestWatch(nowMillis = 1_000, phoneReachable = false)

        lease.onTick(nowMillis = 5_000)
        assertFalse("too early", lease.mayOpenSocket(NodeId.Watch))

        // Phone has not been heard from for longer than the heartbeat timeout.
        lease.onTick(nowMillis = 40_000)
        assertTrue("takeover is allowed now", lease.mayOpenSocket(NodeId.Watch))
        assertFalse(lease.mayOpenSocket(NodeId.Phone))
    }

    @Test
    fun `handover does not complete on timeout if the phone is still talking`() {
        val lease = lease()
        lease.requestPhone(0)
        lease.requestWatch(nowMillis = 1_000, phoneReachable = false)

        // Phone keeps its heartbeat fresh throughout.
        lease.onPhoneHeartbeat(20_000)
        lease.onTick(nowMillis = 30_000)

        assertEquals(LinkOwner.Phone, lease.owner)
        assertFalse(lease.mayOpenSocket(NodeId.Watch))
    }

    @Test
    fun `phone releasing lets the watch take over without waiting`() {
        val lease = lease()
        lease.requestPhone(0)
        lease.requestWatch(nowMillis = 1_000, phoneReachable = false)

        val grant = lease.onPhoneReleased(nowMillis = 1_500)

        assertEquals(LeaseGrant.Granted, grant)
        assertTrue(lease.mayOpenSocket(NodeId.Watch))
        assertFalse(lease.mayOpenSocket(NodeId.Phone))
    }

    @Test
    fun `watch hands back to the phone`() {
        val lease = lease()
        lease.requestPhone(0)
        lease.onPhoneReleased(1_000)
        assertTrue(lease.mayOpenSocket(NodeId.Watch))

        val grant = lease.onWatchReleased(nowMillis = 2_000)

        assertEquals(LeaseGrant.Granted, grant)
        assertTrue(lease.mayOpenSocket(NodeId.Phone))
        assertFalse(lease.mayOpenSocket(NodeId.Watch))
    }

    @Test
    fun `phone cannot take the link from the watch by asking`() {
        val lease = lease()
        lease.requestPhone(0)
        lease.onPhoneReleased(1_000)

        val grant = lease.requestPhone(nowMillis = 2_000)

        assertEquals(LeaseGrant.Refused(LeaseError.HeldByOtherNode), grant)
        assertTrue("the watch keeps it", lease.mayOpenSocket(NodeId.Watch))
    }

    @Test
    fun `a failed hand back keeps the watch holding the link`() {
        val lease = lease()
        lease.requestPhone(0)
        lease.onPhoneReleased(1_000)

        lease.releaseByWatch(nowMillis = 2_000)
        // The phone never answers.
        lease.onTick(nowMillis = 20_000)

        assertTrue("better the watch keeps it than nobody does", lease.mayOpenSocket(NodeId.Watch))
        assertEquals(null, lease.pending)
    }

    @Test
    fun `free link can be taken directly by either side`() {
        val lease = lease()
        assertEquals(LeaseGrant.Granted, lease.requestWatch(0, phoneReachable = false))
        assertTrue(lease.mayOpenSocket(NodeId.Watch))
    }

    @Test
    fun `unknown node may never open a socket`() {
        val lease = lease()
        lease.requestPhone(0)
        assertFalse(lease.mayOpenSocket(NodeId.Unknown))
    }

    @Test
    fun `snapshot owner follows the lease`() {
        val lease = lease()
        assertEquals(NodeId.Unknown, lease.toSnapshotOwner())

        lease.requestPhone(0)
        assertEquals(NodeId.Phone, lease.toSnapshotOwner())

        lease.onPhoneReleased(1_000)
        assertEquals(NodeId.Watch, lease.toSnapshotOwner())
    }
}
