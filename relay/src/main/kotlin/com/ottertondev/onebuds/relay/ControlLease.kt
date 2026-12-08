package com.ottertondev.onebuds.relay

/**
 * The rules for the single buds connection, as a pure state machine.
 *
 * Deliberately holds no timers and no Android objects: the caller supplies
 * [nowMillis] and drives [onTick], which makes every deadline testable without
 * sleeping.
 *
 * Two properties this must never break:
 *
 *  1. **At most one holder.** [mayOpenSocket] is the only question worth asking,
 *     and it answers true for at most one node.
 *  2. **No silent seizure.** A node may only open the socket when the machine
 *     says the link is free *and* it was granted. A dropped heartbeat alone is
 *     not enough — the phone may simply be in Doze, still holding the link.
 */
class ControlLease(
    private val handoverTimeoutMillis: Long = DEFAULT_HANDOVER_TIMEOUT_MILLIS,
    private val heartbeatTimeoutMillis: Long = DEFAULT_HEARTBEAT_TIMEOUT_MILLIS,
) {

    var owner: LinkOwner = LinkOwner.Nobody
        private set

    /** Set while a handover is waiting for the current holder to let go. */
    var pending: LinkOwner? = null
        private set

    private var pendingSinceMillis: Long = 0L
    private var lastPhoneHeartbeatMillis: Long = 0L

    /**
     * Whether the phone's heartbeat is stale. Only meaningful while the phone
     * owns the link; a stale heartbeat is evidence, not permission.
     */
    fun phoneLooksGone(nowMillis: Long): Boolean =
        owner == LinkOwner.Phone && nowMillis - lastPhoneHeartbeatMillis > heartbeatTimeoutMillis

    fun onPhoneHeartbeat(nowMillis: Long) {
        lastPhoneHeartbeatMillis = nowMillis
    }

    /**
     * The phone asking for the link, or reporting that it already has it.
     * Granted when the link is free or already the phone's.
     */
    fun requestPhone(nowMillis: Long): LeaseGrant {
        onPhoneHeartbeat(nowMillis)
        return when (owner) {
            LinkOwner.Phone -> LeaseGrant.Granted
            LinkOwner.Nobody -> {
                setOwner(LinkOwner.Phone)
                LeaseGrant.Granted
            }
            LinkOwner.Watch -> LeaseGrant.Refused(LeaseError.HeldByOtherNode)
        }
    }

    /**
     * The watch asking for the link, which it may only have when the phone has
     * genuinely let go. Asking while the phone holds it starts a handover
     * request rather than refusing outright, so the watch's request can reach
     * the phone through the relay and the phone can close its socket.
     */
    fun requestWatch(nowMillis: Long, phoneReachable: Boolean): LeaseGrant = when {
        owner == LinkOwner.Watch -> LeaseGrant.Granted

        owner == LinkOwner.Phone && phoneReachable ->
            LeaseGrant.Refused(LeaseError.HeldByOtherNode)

        owner == LinkOwner.Phone -> {
            // The phone cannot be asked, so the takeover waits out the handover
            // timeout instead of claiming the link on the spot.
            beginHandover(
                LinkOwner.Watch,
                nowMillis,
            )
        }

        pending == LinkOwner.Watch -> LeaseGrant.Refused(LeaseError.HandoverInProgress)

        owner == LinkOwner.Nobody -> {
            setOwner(LinkOwner.Watch)
            LeaseGrant.Granted
        }

        else -> LeaseGrant.Refused(LeaseError.HandoverInProgress)
    }

    /**
     * The phone acknowledging that it closed its socket. This is the only cheap
     * way the watch may take the link early; otherwise it waits for the handover
     * timeout, which covers a phone that died mid-handover.
     */
    fun onPhoneReleased(nowMillis: Long): LeaseGrant {
        if (owner == LinkOwner.Watch) return LeaseGrant.Granted
        if (owner != LinkOwner.Phone) return LeaseGrant.Refused(LeaseError.HandoverInProgress)
        setOwner(LinkOwner.Watch)
        pending = null
        return LeaseGrant.Granted
    }

    /** The phone taking the link back, once the watch has confirmed it closed. */
    fun onWatchReleased(nowMillis: Long): LeaseGrant {
        if (owner == LinkOwner.Phone) return LeaseGrant.Granted
        if (owner != LinkOwner.Watch) return LeaseGrant.Refused(LeaseError.HandoverInProgress)
        setOwner(LinkOwner.Phone)
        onPhoneHeartbeat(nowMillis)
        pending = null
        return LeaseGrant.Granted
    }

    /** The watch asking the phone to take the link back, e.g. when it is put on charge. */
    fun releaseByWatch(nowMillis: Long) {
        if (owner != LinkOwner.Watch) return
        beginHandover(LinkOwner.Phone, nowMillis)
    }

    /**
     * Advance deadlines. A handover that never completes reverts to the last
     * known owner rather than leaving both sides waiting forever.
     */
    fun onTick(nowMillis: Long) {
        val target = pending ?: return
        if (nowMillis - pendingSinceMillis < handoverTimeoutMillis) return

        // The deadline passed. If the target was the watch and the phone has
        // gone quiet, the watch is entitled to the link; otherwise the handover
        // failed and the previous owner keeps it.
        if (target == LinkOwner.Watch && phoneLooksGone(nowMillis)) {
            setOwner(LinkOwner.Watch)
        } else if (target == LinkOwner.Phone && owner == LinkOwner.Watch) {
            // The watch asked to hand back but the phone never showed up. Keep
            // the watch holding it rather than leaving the buds unreachable.
            pending = null
            return
        }
        pending = null
    }

    /**
     * True while a socket can legitimately be open from [node]'s side. This is
     * the single question the transport layer should ask before connecting.
     */
    fun mayOpenSocket(node: NodeId): Boolean =
        when (node) {
            NodeId.Phone -> owner == LinkOwner.Phone
            NodeId.Watch -> owner == LinkOwner.Watch
            NodeId.Unknown -> false
        }

    /** The state pushed to the other node so both agree who owns the link. */
    fun toSnapshotOwner(): NodeId = when (owner) {
        LinkOwner.Phone -> NodeId.Phone
        LinkOwner.Watch -> NodeId.Watch
        LinkOwner.Nobody -> NodeId.Unknown
    }

    private fun beginHandover(target: LinkOwner, nowMillis: Long): LeaseGrant {
        if (pending == target) return LeaseGrant.Refused(LeaseError.HandoverInProgress)
        pending = target
        pendingSinceMillis = nowMillis
        return LeaseGrant.Refused(LeaseError.HandoverInProgress)
    }

    private fun setOwner(next: LinkOwner) {
        owner = next
        pending = null
    }

    companion object {
        /** How long a handover may sit unfinished before it is resolved. */
        const val DEFAULT_HANDOVER_TIMEOUT_MILLIS = 8_000L

        /** How long the phone may go quiet before the watch may distrust it. */
        const val DEFAULT_HEARTBEAT_TIMEOUT_MILLIS = 30_000L
    }
}
