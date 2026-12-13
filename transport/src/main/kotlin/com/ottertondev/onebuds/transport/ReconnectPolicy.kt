package com.ottertondev.onebuds.transport

/**
 * How long to wait before trying the buds again, and when not to bother.
 *
 * Pure and clock-free so the schedule is testable without sleeping. The caller
 * asks for [nextDelayMillis] on each failure and [reset]s on a successful
 * connection.
 */
class ReconnectPolicy(
    private val baseDelayMillis: Long = DEFAULT_BASE_DELAY_MILLIS,
    private val maxDelayMillis: Long = DEFAULT_MAX_DELAY_MILLIS,
) {

    private var attempts: Int = 0

    /** Number of consecutive failures since the last [reset]. */
    val consecutiveFailures: Int
        get() = attempts

    /**
     * Some failures will never fix themselves by retrying: an unpaired device or
     * a radio that is switched off just burns battery and hides the real problem
     * from the user. Retrying those is worse than surfacing them.
     */
    fun shouldRetry(failure: LinkFailure): Boolean = when (failure) {
        LinkFailure.DeviceNotBonded,
        LinkFailure.BluetoothOff,
        LinkFailure.NoAdapter,
        LinkFailure.LeaseNotGranted,
        // Another manager holds the channel. Retrying hides the cause and
        // flaps against the other app; tell the user instead.
        LinkFailure.Occupied,
        -> false

        LinkFailure.SocketRefused,
        LinkFailure.SocketClosed,
        LinkFailure.ReadError,
        -> true
    }

    /** The delay for the next attempt, growing exponentially up to the cap. */
    fun nextDelayMillis(): Long {
        val exponent = attempts.coerceAtMost(MAX_EXPONENT)
        val delay = baseDelayMillis shl exponent
        attempts++
        return delay.coerceAtMost(maxDelayMillis)
    }

    /** Called after a successful connection so the next failure starts small again. */
    fun reset() {
        attempts = 0
    }

    companion object {
        const val DEFAULT_BASE_DELAY_MILLIS = 1_000L
        const val DEFAULT_MAX_DELAY_MILLIS = 30_000L

        /** 1s << 5 is 32s, just past the cap; stop shifting there. */
        private const val MAX_EXPONENT = 5
    }
}
