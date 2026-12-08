package com.ottertondev.onebuds.wear

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ottertondev.onebuds.transport.BudsLink
import com.ottertondev.onebuds.transport.BudsLinkState
import com.ottertondev.onebuds.transport.LinkFailure
import com.ottertondev.onebuds.wear.ui.ConnectionIntent
import com.ottertondev.onebuds.wear.ui.ConnectionModel
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns the connection screen state, persists remembered devices, and reports
 * what the buds link in `:transport` is doing.
 */
class WearViewModel(
    private val store: DeviceStore = InMemoryDeviceStore(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val link: BudsLink? = null,
    linkSource: Flow<BudsLink?>? = null,
) : ViewModel() {

    private val _model = MutableStateFlow(loadInitialModel())
    val model: StateFlow<ConnectionModel> = _model.asStateFlow()

    /**
     * The link currently in use. A fixed [link] wins; otherwise this follows
     * [linkSource] so a ViewModel created before the service published its link
     * picks it up instead of staying linkless forever.
     */
    @Volatile
    private var activeLink: BudsLink? = link

    init {
        if (link != null) {
            observe(link)
        } else if (linkSource != null) {
            viewModelScope.launch {
                linkSource.collect { published ->
                    if (published != null && published !== activeLink) {
                        activeLink = published
                        observe(published)
                    }
                }
            }
        }
    }

    private fun observe(source: BudsLink) {
        viewModelScope.launch {
            source.state.collect { linkState -> applyLinkState(linkState) }
        }
    }

    /**
     * Mirrors the transport's state onto the screen intent. The transport speaks
     * in socket outcomes; this is where they become what the user is told.
     */
    private fun applyLinkState(linkState: BudsLinkState) {
        val intent = when (linkState) {
            BudsLinkState.Idle -> return
            BudsLinkState.Connecting -> ConnectionIntent.Connecting
            BudsLinkState.Connected -> ConnectionIntent.Connected
            is BudsLinkState.Failed -> ConnectionIntent.Failed(linkState.reason.toFailureReason())
        }
        _model.update { it.copy(intent = intent, debugPreview = null) }
    }

    private fun LinkFailure.toFailureReason(): FailureReason = when (this) {
        LinkFailure.DeviceNotBonded -> FailureReason.DeviceNoLongerPaired
        LinkFailure.BluetoothOff, LinkFailure.NoAdapter -> FailureReason.BluetoothOff
        LinkFailure.LeaseNotGranted,
        LinkFailure.SocketRefused,
        LinkFailure.SocketClosed,
        LinkFailure.ReadError,
        -> FailureReason.CouldNotReachBuds
    }

    private fun loadInitialModel(): ConnectionModel {
        val saved = store.load()
        val active = saved.activeAddress?.let { addr ->
            saved.devices.firstOrNull { it.address == addr }
        } ?: saved.devices.maxByOrNull { it.lastUsedAtMillis }

        return ConnectionModel(
            devices = saved.devices,
            activeDevice = active,
        )
    }

    /**
     * Merges currently bonded Galaxy Buds into the remembered list so first-run
     * watches pick up already-paired buds (and watches returning from Bluetooth
     * settings notice newly paired ones) without losing history.
     */
    fun syncPairedDevices(bonded: List<DeviceRecord>) {
        if (bonded.isEmpty()) return
        _model.update { current ->
            var merged = current.devices
            for (record in bonded) {
                val existing = merged.firstOrNull { it.address == record.address }
                val updated = if (existing != null) {
                    existing.copy(
                        name = record.name,
                        modelName = existing.modelName ?: record.modelName,
                    )
                } else {
                    record
                }
                merged = merged.upsert(updated)
            }

            val refreshedActive = current.activeDevice?.let { active ->
                merged.firstOrNull { it.address == active.address } ?: active
            } ?: merged.maxByOrNull { it.lastUsedAtMillis }

            current.copy(
                devices = merged,
                activeDevice = refreshedActive,
            )
        }
        persist()
    }

    fun rememberDevice(record: DeviceRecord) {
        _model.update { current ->
            current.copy(
                devices = current.devices.upsert(record),
                activeDevice = record,
            )
        }
        persist()
    }

    fun openDevicePicker() {
        _model.update { it.copy(pickerOpen = true) }
    }

    fun closeDevicePicker() {
        _model.update { it.copy(pickerOpen = false) }
    }

    /**
     * Starts a connection attempt for the active device. If [bondedAddresses] is
     * provided and the device is no longer bonded in the OS, fails immediately
     * with [FailureReason.NothingPaired] or [FailureReason.DeviceNoLongerPaired].
     */
    fun connect(bondedAddresses: Set<String>? = null) {
        val current = _model.value
        val target = current.activeDevice ?: current.lastUsed

        if (bondedAddresses != null) {
            when {
                target != null && target.address !in bondedAddresses -> {
                    reportFailure(FailureReason.DeviceNoLongerPaired)
                    return
                }
                target == null && bondedAddresses.isEmpty() -> {
                    reportFailure(FailureReason.NothingPaired)
                    return
                }
            }
        }

        val now = clock()
        var targetAddress: String? = null
        _model.update { state ->
            val resolvedTarget = state.activeDevice ?: state.lastUsed
            if (resolvedTarget == null) {
                state.copy(intent = ConnectionIntent.Connecting)
            } else {
                val stamped = resolvedTarget.copy(lastUsedAtMillis = now)
                targetAddress = stamped.address
                state.copy(
                    devices = state.devices.upsert(stamped),
                    activeDevice = stamped,
                    intent = ConnectionIntent.Connecting,
                )
            }
        }
        persist()

        // Nothing would drive the screen back out of Connecting if the link
        // never reaches us, so say so instead of spinning forever.
        val resolvedLink = activeLink
        if (resolvedLink == null) {
            reportFailure(FailureReason.CouldNotReachBuds)
            return
        }
        targetAddress?.let(resolvedLink::connect)
    }

    fun cancel() {
        activeLink?.disconnect()
        _model.update { it.copy(intent = ConnectionIntent.Idle) }
    }

    /** Leave the link open. The link publishes `Idle`, which resets the intent. */
    fun disconnect() {
        activeLink?.disconnect()
        _model.update { it.copy(intent = ConnectionIntent.Idle) }
    }

    /**
     * Hidden debug affordance: each tap of the clock area advances to the next
     * screen, starting from whatever is showing right now, so the first tap
     * always changes something. After the last screen it clears the override and
     * returns to the real model.
     */
    fun cycleDebugPreview() {
        val sample = _model.value.activeDevice
            ?: _model.value.lastUsed
            ?: DeviceRecord(address = "00:00:00:00:00:00", name = "Kirati's Buds3 FE")

        _model.update { current ->
            val shown = current.toScreenState()
            val next = when (shown) {
                is ConnectionState.NewDisconnected -> ConnectionState.SavedDisconnected(sample)
                is ConnectionState.SavedDisconnected -> ConnectionState.SavedConnecting(sample)
                is ConnectionState.SavedConnecting ->
                    ConnectionState.SavedFailed(sample, FailureReason.CouldNotReachBuds)
                is ConnectionState.SavedFailed -> ConnectionState.ChangeDevice(listOf(sample), sample)
                is ConnectionState.ChangeDevice -> ConnectionState.ChangeDeviceConnecting(listOf(sample), sample)
                is ConnectionState.ChangeDeviceConnecting -> ConnectionState.Connected(sample)
                is ConnectionState.Connected -> null
            }
            current.copy(debugPreview = next)
        }
    }

    fun reportFailure(reason: FailureReason) {
        _model.update { it.copy(intent = ConnectionIntent.Failed(reason)) }
    }

    fun selectDevice(record: DeviceRecord) {
        val stamped = record.copy(lastUsedAtMillis = clock())
        _model.update {
            it.copy(
                devices = it.devices.upsert(stamped),
                activeDevice = stamped,
                pickerOpen = false,
                intent = ConnectionIntent.Connecting,
            )
        }
        persist()
    }

    private fun persist() {
        val state = _model.value
        store.save(
            StoredDevices(
                devices = state.devices,
                activeAddress = state.activeDevice?.address,
            ),
        )
    }

    private fun List<DeviceRecord>.upsert(record: DeviceRecord): List<DeviceRecord> {
        val index = indexOfFirst { it.address == record.address }
        return if (index >= 0) {
            toMutableList().also { it[index] = record }
        } else {
            this + record
        }
    }

    companion object {
        fun factory(
            context: Context,
            link: BudsLink? = null,
            linkSource: Flow<BudsLink?>? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WearViewModel(
                        store = SharedPreferencesDeviceStore(context),
                        link = link,
                        linkSource = linkSource,
                    ) as T
            }

        fun bluetoothSettingsIntent(context: Context): Intent =
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        @SuppressLint("MissingPermission")
        fun hasNearbyPermission(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

        fun hasBluetoothAdapter(context: Context): Boolean =
            runCatching {
                context.getSystemService(BluetoothManager::class.java)?.adapter != null
            }.getOrDefault(false)

        @SuppressLint("MissingPermission")
        fun isBluetoothEnabled(context: Context): Boolean =
            runCatching {
                context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
            }.getOrDefault(false)

        /**
         * Which failure to report before even attempting a connection, if any.
         * Returns null when it is worth trying.
         */
        fun preconditionFailure(context: Context): FailureReason? = when {
            !hasBluetoothAdapter(context) -> FailureReason.NothingPaired
            !isBluetoothEnabled(context) -> FailureReason.BluetoothOff
            !hasNearbyPermission(context) -> FailureReason.PermissionMissing
            else -> null
        }

        @SuppressLint("MissingPermission")
        fun pairedDevices(context: Context): List<DeviceRecord> {
            if (!hasNearbyPermission(context)) return emptyList()
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
            return runCatching {
                adapter.bondedDevices
                    .orEmpty()
                    .filter { isLikelyBuds(it.name) }
                    .map { DeviceRecord(address = it.address, name = it.name ?: "Galaxy Buds") }
            }.getOrDefault(emptyList())
        }

        /** Buds are the only thing this app manages, so the picker stays honest. */
        private fun isLikelyBuds(name: String?): Boolean {
            val n = name ?: return false
            return n.contains("buds", ignoreCase = true) ||
                n.contains("galaxy buds", ignoreCase = true)
        }
    }
}
