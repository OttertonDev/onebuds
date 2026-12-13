package com.ottertondev.onebuds.wear

import com.ottertondev.onebuds.wear.ui.ConnectionIntent
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WearViewModelTest {

    @Before
    fun installMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads remembered devices and active selection from store on init`() {
        val older = DeviceRecord("11:11", "Kirati's Buds FE", lastUsedAtMillis = 100L)
        val newer = DeviceRecord("22:22", "Kirati's Buds3 FE", lastUsedAtMillis = 500L)
        val store = InMemoryDeviceStore(
            StoredDevices(
                devices = listOf(older, newer),
                activeAddress = older.address,
            ),
        )

        val vm = WearViewModel(store = store)
        val screen = vm.model.value.toScreenState()

        assertEquals(ConnectionState.SavedDisconnected(older), screen)
    }

    @Test
    fun `syncPairedDevices merges newly bonded buds and updates names without losing history`() {
        val remembered = DeviceRecord(
            address = "11:11",
            name = "Old Buds Name",
            modelName = "Buds FE",
            lastUsedAtMillis = 100L,
        )
        val store = InMemoryDeviceStore(StoredDevices(devices = listOf(remembered)))
        val vm = WearViewModel(store = store)

        vm.syncPairedDevices(
            listOf(
                DeviceRecord("11:11", "Kirati's Buds FE"),
                DeviceRecord("22:22", "Kirati's Buds3 FE"),
            ),
        )

        val saved = store.load()
        assertEquals(2, saved.devices.size)
        val updatedFirst = saved.devices.first { it.address == "11:11" }
        assertEquals("Kirati's Buds FE", updatedFirst.name)
        assertEquals("Buds FE", updatedFirst.modelName)
        assertEquals(100L, updatedFirst.lastUsedAtMillis)
    }

    @Test
    fun `first run transitions from NewDisconnected to SavedDisconnected when buds are synced`() {
        val vm = WearViewModel(store = InMemoryDeviceStore())
        assertEquals(ConnectionState.NewDisconnected, vm.model.value.toScreenState())

        val buds = DeviceRecord("AA:BB", "Kirati's Buds3 FE")
        vm.syncPairedDevices(listOf(buds))

        assertEquals(ConnectionState.SavedDisconnected(buds), vm.model.value.toScreenState())
    }

    @Test
    fun `selectDevice stamps lastUsedAtMillis, closes picker, persists, and starts connecting`() {
        val store = InMemoryDeviceStore()
        var now = 1234L
        val vm = WearViewModel(store = store, clock = { now })
        val buds = DeviceRecord("AA:BB", "Kirati's Buds3 FE")

        vm.openDevicePicker()
        vm.selectDevice(buds)

        val model = vm.model.value
        assertEquals(false, model.pickerOpen)
        assertEquals(ConnectionIntent.Connecting, model.intent)
        assertEquals(1234L, model.activeDevice?.lastUsedAtMillis)
        assertEquals("AA:BB", store.load().activeAddress)
        assertEquals(1234L, store.load().devices.single().lastUsedAtMillis)
    }

    @Test
    fun `connect fails with DeviceNoLongerPaired when active device is missing from bonded set`() {
        val buds = DeviceRecord("AA:BB", "Kirati's Buds3 FE")
        val store = InMemoryDeviceStore(StoredDevices(devices = listOf(buds), activeAddress = buds.address))
        val vm = WearViewModel(store = store)

        vm.connect(bondedAddresses = setOf("CC:DD"))

        val state = vm.model.value.toScreenState()
        assertTrue(state is ConnectionState.SavedFailed)
        assertEquals(FailureReason.DeviceNoLongerPaired, (state as ConnectionState.SavedFailed).reason)
    }
}
