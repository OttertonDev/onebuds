package com.ottertondev.onebuds.wear.ui

import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.transport.NoiseControlStatus
import kotlinx.serialization.Serializable

/**
 * A pair of buds this watch has used before.
 *
 * [address] is the only stable identity: the Bluetooth name can be changed by the
 * owner and is not unique, and a model name is a guess until the buds tell us.
 */
@Serializable
data class DeviceRecord(
    val address: String,
    val name: String,
    val modelName: String? = null,
    val lastUsedAtMillis: Long = 0L,
    val hasConnected: Boolean = false,
)


/** Why the last attempt to reach the buds failed, in terms of what the user can do. */
enum class FailureReason {
    /** Bluetooth is switched off on the watch. */
    BluetoothOff,

    /** The watch has not been granted the nearby-devices permission. */
    PermissionMissing,

    /** Nothing paired in the watch's own Bluetooth settings. */
    NothingPaired,

    /** A device was remembered but is no longer paired, e.g. after a reset. */
    DeviceNoLongerPaired,

    /** Pairing exists but the buds refused or dropped the connection. */
    CouldNotReachBuds,

    /**
     * The link opened and was dropped immediately, which is how the buds evict
     * a second manager session. Another app on this device is holding them.
     */
    BudsInUse,
}

/**
 * The six screens the watch can show, in the words the design uses.
 *
 * Kept as a sealed hierarchy rather than an enum plus flags so that an impossible
 * combination (say, "failed" with no device) cannot be represented at all.
 */
sealed interface ConnectionState {

    /** 1. First run on this watch: nothing has ever been remembered. */
    data object NewDisconnected : ConnectionState

    /** 2. A device is remembered and is not currently connected. */
    data class SavedDisconnected(val device: DeviceRecord) : ConnectionState

    /** 3. A device is remembered and a connection attempt is in flight. */
    data class SavedConnecting(val device: DeviceRecord) : ConnectionState

    /** 4. A device is remembered and the attempt failed; the user is sent to settings. */
    data class SavedFailed(
        val device: DeviceRecord,
        val reason: FailureReason,
    ) : ConnectionState

    /** 5. Picking between every device this watch has used. */
    data class ChangeDevice(
        val devices: List<DeviceRecord>,
        val lastUsed: DeviceRecord?,
    ) : ConnectionState

    /** 6. Same list, with one device being connected to. */
    data class ChangeDeviceConnecting(
        val devices: List<DeviceRecord>,
        val connectingTo: DeviceRecord,
    ) : ConnectionState

    /**
     * 7. The link is open.
     *
     * A placeholder beyond the six designed screens: the Figma frames only cover
     * not-yet-connected, and without this the spinner would run forever on
     * success. Replaced by the real control screens.
     */
    data class Connected(val device: DeviceRecord) : ConnectionState
}

/** A transient notice raised when a noise mode is set while only one bud is worn. */
data class OneBudNotice(val shownAt: Long)

/** What the user or the system is currently asking for. */
sealed interface ConnectionIntent {
    data object Idle : ConnectionIntent
    data object Connecting : ConnectionIntent

    /** The link is open. A placeholder until the control screens land. */
    data object Connected : ConnectionIntent

    data class Failed(val reason: FailureReason) : ConnectionIntent
}

/**
 * Everything needed to choose a screen, kept separate from both the Bluetooth
 * layer and the UI so the decision can be tested on its own.
 */
data class ConnectionModel(
    val devices: List<DeviceRecord> = emptyList(),
    val activeDevice: DeviceRecord? = null,
    val intent: ConnectionIntent = ConnectionIntent.Idle,
    val pickerOpen: Boolean = false,
    /**
     * The buds' last reported state, merged from partial payloads. Null until
     * the buds answer, and while disconnected.
     */
    val status: BudsStatus? = null,
    /**
     * Confirmation state of the last noise-control request: pending until a
     * fresh status reports the requested mode.
     */
    val noiseControl: NoiseControlStatus = NoiseControlStatus.Idle,
    /** Locally selected preset; EQ is write-only and not reported back. */
    val eqPreset: EqPreset? = null,
    /** Persisted custom EQ gains in the confirmed 9-band order. */
    val customEqBands: List<Int> = ConfirmedCustomEqLayout.flat(),
    /**
     * Debug preview: when set, the screen is forced to this state regardless of
     * the real model. Used by the hidden clock-screen cycler; null in normal use.
     */
    val debugPreview: ConnectionState? = null,
    /**
     * Debug status for the hidden placement previews. Never a substitute for a
     * live frame outside the preview, and never persisted.
     */
    val debugStatus: BudsStatus? = null,
    /**
     * The one-bud ANC warning raised by the last noise-mode action. Cleared by
     * a live both-worn status, a confirmed mode, or the toast timer.
     */
    val oneBudNotice: OneBudNotice? = null,
) {

    /** Most recently used first, so the picker puts the likely choice on top. */
    val orderedDevices: List<DeviceRecord>
        get() = devices.sortedByDescending { it.lastUsedAtMillis }

    val lastUsed: DeviceRecord?
        get() = orderedDevices.firstOrNull()

    fun toScreenState(): ConnectionState {
        debugPreview?.let { return it }

        val connectingTo = activeDevice

        if (pickerOpen) {
            return when (intent) {
                is ConnectionIntent.Connecting -> connectingTo?.let {
                    ConnectionState.ChangeDeviceConnecting(orderedDevices, it)
                } ?: ConnectionState.ChangeDevice(orderedDevices, lastUsed)

                else -> ConnectionState.ChangeDevice(orderedDevices, lastUsed)
            }
        }

        val device = activeDevice ?: lastUsed
            ?: return ConnectionState.NewDisconnected

        return when (intent) {
            ConnectionIntent.Idle -> ConnectionState.SavedDisconnected(device)
            ConnectionIntent.Connecting -> ConnectionState.SavedConnecting(device)
            ConnectionIntent.Connected -> ConnectionState.Connected(device)
            is ConnectionIntent.Failed -> ConnectionState.SavedFailed(device, intent.reason)
        }
    }
}
