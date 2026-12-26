package com.ottertondev.onebuds.wear

import android.content.Context
import androidx.core.content.edit
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persists the watch's remembered Galaxy Buds across process restarts.
 */
interface DeviceStore {
    fun load(): StoredDevices
    fun save(snapshot: StoredDevices)
}

@Serializable
data class StoredBudsState(
    val leftBattery: Int? = null,
    val rightBattery: Int? = null,
    val caseBattery: Int? = null,
    val noiseMode: Int? = null,
    val ancLevel: Int? = null,
    val ambientVolume: Int? = null,
)

@Serializable
data class StoredDevices(
    val devices: List<DeviceRecord> = emptyList(),
    val activeAddress: String? = null,
    val lastStatus: StoredBudsState? = null,
    val eqPresetWire: Int? = null,
    val customEqBands: List<Int> = emptyList(),
)

class InMemoryDeviceStore(initial: StoredDevices = StoredDevices()) : DeviceStore {
    private var current = initial
    override fun load(): StoredDevices = current
    override fun save(snapshot: StoredDevices) {
        current = snapshot
    }
}

class SharedPreferencesDeviceStore(context: Context) : DeviceStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): StoredDevices {
        val raw = prefs.getString(KEY_SNAPSHOT, null) ?: return StoredDevices()
        return runCatching { StoreJson.decodeFromString<StoredDevices>(raw) }
            .getOrDefault(StoredDevices())
    }

    override fun save(snapshot: StoredDevices) {
        val encoded = StoreJson.encodeToString(snapshot)
        prefs.edit { putString(KEY_SNAPSHOT, encoded) }
    }

    companion object {
        private const val PREFS_NAME = "onebuds_wear_devices"
        private const val KEY_SNAPSHOT = "snapshot"

        private val StoreJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
