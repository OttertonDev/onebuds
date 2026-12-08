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
import com.ottertondev.onebuds.wear.ui.ConnectionIntent
import com.ottertondev.onebuds.wear.ui.ConnectionModel
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Owns the connection screen state and persists remembered devices.
 *
 * The buds RFCOMM link itself will live in `:transport`; until that module is
 * implemented, [connect] records the connecting intent after checking local
 * Bluetooth preconditions and paired-device status.
 */
class WearViewModel(
    private val store: DeviceStore = InMemoryDeviceStore(),
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _model = MutableStateFlow(loadInitialModel())
    val model: StateFlow<ConnectionModel> = _model.asStateFlow()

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
        _model.update { state ->
            val resolvedTarget = state.activeDevice ?: state.lastUsed
            if (resolvedTarget == null) {
                state.copy(intent = ConnectionIntent.Connecting)
            } else {
                val stamped = resolvedTarget.copy(lastUsedAtMillis = now)
                state.copy(
                    devices = state.devices.upsert(stamped),
                    activeDevice = stamped,
                    intent = ConnectionIntent.Connecting,
                )
            }
        }
        persist()
    }

    fun cancel() {
        _model.update { it.copy(intent = ConnectionIntent.Idle) }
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
        fun factory(context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WearViewModel(store = SharedPreferencesDeviceStore(context)) as T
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
