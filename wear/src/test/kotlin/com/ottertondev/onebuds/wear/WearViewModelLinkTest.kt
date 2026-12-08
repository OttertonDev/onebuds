package com.ottertondev.onebuds.wear

import com.ottertondev.onebuds.transport.BudsLink
import com.ottertondev.onebuds.transport.BudsLinkState
import com.ottertondev.onebuds.transport.LinkFailure
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.SppMessage
import com.ottertondev.onebuds.wear.ui.ConnectionIntent
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WearViewModelLinkTest {

    @Before
    fun installMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeBudsLink : BudsLink {
        val stateFlow = MutableStateFlow<BudsLinkState>(BudsLinkState.Idle)
        val statusFlow = MutableStateFlow<BudsStatus?>(null)
        val sent = mutableListOf<SppMessage>()
        var connectCalls = mutableListOf<String>()
        var disconnectCalls = 0

        override val state: StateFlow<BudsLinkState> = stateFlow
        override val status: StateFlow<BudsStatus?> = statusFlow
        override var address: String? = null

        override fun connect(address: String) {
            connectCalls += address
            this.address = address
        }

        override fun send(message: SppMessage) {
            sent += message
        }

        override fun disconnect() {
            disconnectCalls++
            stateFlow.value = BudsLinkState.Idle
        }

        fun emit(state: BudsLinkState) {
            stateFlow.value = state
        }
    }

    private fun buds() = DeviceRecord("AA:BB", "Kirati's Buds3 FE", lastUsedAtMillis = 1L)

    private fun viewModelWithBuds(link: BudsLink): WearViewModel {
        val buds = buds()
        val store = InMemoryDeviceStore(StoredDevices(devices = listOf(buds), activeAddress = buds.address))
        return WearViewModel(store = store, link = link)
    }

    @Test
    fun `a connected link shows the Connected screen`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect(bondedAddresses = setOf("AA:BB"))
        link.emit(BudsLinkState.Connected)

        val state = vm.model.value.toScreenState()
        assertTrue(state is ConnectionState.Connected)
        assertEquals("AA:BB", (state as ConnectionState.Connected).device.address)
    }

    @Test
    fun `connect hands the active address to the link`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect(bondedAddresses = setOf("AA:BB"))

        assertEquals(listOf("AA:BB"), link.connectCalls)
    }

    @Test
    fun `a refused socket becomes the CouldNotReachBuds failure`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect(bondedAddresses = setOf("AA:BB"))
        link.emit(BudsLinkState.Failed(LinkFailure.SocketRefused))

        val state = vm.model.value.toScreenState()
        assertTrue(state is ConnectionState.SavedFailed)
        assertEquals(
            FailureReason.CouldNotReachBuds,
            (state as ConnectionState.SavedFailed).reason,
        )
    }

    @Test
    fun `an unpaired device becomes the DeviceNoLongerPaired failure`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect()
        link.emit(BudsLinkState.Failed(LinkFailure.DeviceNotBonded))

        val state = vm.model.value.toScreenState() as ConnectionState.SavedFailed
        assertEquals(FailureReason.DeviceNoLongerPaired, state.reason)
    }

    @Test
    fun `a missing adapter reads as Bluetooth being off`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect()
        link.emit(BudsLinkState.Failed(LinkFailure.NoAdapter))

        val state = vm.model.value.toScreenState() as ConnectionState.SavedFailed
        assertEquals(FailureReason.BluetoothOff, state.reason)
    }

    @Test
    fun `disconnect closes the link and returns to the saved screen`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect()
        link.emit(BudsLinkState.Connected)
        vm.disconnect()

        assertEquals(1, link.disconnectCalls)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.SavedDisconnected)
    }

    @Test
    fun `a precondition failure never touches the link`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect(bondedAddresses = setOf("CC:DD"))

        assertEquals(emptyList<String>(), link.connectCalls)
        val state = vm.model.value.toScreenState() as ConnectionState.SavedFailed
        assertEquals(FailureReason.DeviceNoLongerPaired, state.reason)
    }

    @Test
    fun `the debug cycler walks every screen and then clears itself`() {
        val link = FakeBudsLink()
        val vm = WearViewModel(store = InMemoryDeviceStore(), link = link)

        // The empty model renders NewDisconnected; the first tap leaves it, so
        // every screen after that is reached by one more tap.
        val seen = mutableListOf<ConnectionState>()
        repeat(6) {
            vm.cycleDebugPreview()
            seen += vm.model.value.toScreenState()
        }

        assertTrue(seen[0] is ConnectionState.SavedDisconnected)
        assertTrue(seen[1] is ConnectionState.SavedConnecting)
        assertTrue(seen[2] is ConnectionState.SavedFailed)
        assertTrue(seen[3] is ConnectionState.ChangeDevice)
        assertTrue(seen[4] is ConnectionState.ChangeDeviceConnecting)
        assertTrue(seen[5] is ConnectionState.Connected)

        // The next tap clears the override and returns to the real model.
        vm.cycleDebugPreview()
        assertNull(vm.model.value.debugPreview)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.NewDisconnected)
    }

    @Test
    fun `an incoming link event clears a stale debug override`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)
        vm.cycleDebugPreview()

        link.emit(BudsLinkState.Connecting)

        assertNull(vm.model.value.debugPreview)
        assertEquals(ConnectionIntent.Connecting, vm.model.value.intent)
    }
}
