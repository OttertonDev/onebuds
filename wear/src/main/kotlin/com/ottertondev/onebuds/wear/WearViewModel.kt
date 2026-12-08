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
import com.ottertondev.onebuds.wear.ui.ConnectionIntent
import com.ottertondev.onebuds.wear.ui.ConnectionModel
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Owns the connection screen state.
 *
 * This first cut deliberately contains **no Bluetooth work**: it models the six
 * screens and the transitions between them, and reports what it would need from
 * the transport layer. The buds link lands in `:transport` next, at which point
 * [connect] starts calling into it instead of pretending to.
 */
class WearViewModel : ViewModel() {

    private val _model = MutableStateFlow(ConnectionModel())
    val model: StateFlow<ConnectionModel> = _model.asStateFlow()

    /** Address of the device the user last chose on this watch, if any. */
    private var rememberedAddress: String? = null

    fun rememberDevice(record: DeviceRecord) {
        rememberedAddress = record.address
        _model.update { current ->
            current.copy(
                devices = current.devices.upsert(record),
                activeDevice = record,
            )
        }
    }

    fun openDevicePicker() {
        _model.update { it.copy(pickerOpen = true) }
    }

    fun closeDevicePicker() {
        _model.update { it.copy(pickerOpen = false) }
    }

    /**
     * Placeholder until `:transport` exists. Records the intent so the connecting
     * screen can be seen and tested, then leaves the transition to the real link.
     */
    fun connect() {
        _model.update { it.copy(intent = ConnectionIntent.Connecting) }
    }

    fun cancel() {
        _model.update { it.copy(intent = ConnectionIntent.Idle) }
    }

    fun reportFailure(reason: FailureReason) {
        _model.update { it.copy(intent = ConnectionIntent.Failed(reason)) }
    }

    fun selectDevice(record: DeviceRecord) {
        _model.update {
            it.copy(
                activeDevice = record,
                pickerOpen = false,
                intent = ConnectionIntent.Connecting,
            )
        }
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
