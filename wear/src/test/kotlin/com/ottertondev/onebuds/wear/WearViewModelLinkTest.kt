package com.ottertondev.onebuds.wear

import com.ottertondev.onebuds.transport.BudsLink
import com.ottertondev.onebuds.transport.BudsLinkState
import com.ottertondev.onebuds.transport.LinkFailure
import com.ottertondev.onebuds.transport.NoiseControlStatus
import com.ottertondev.onebuds.protocol.BudsPlacement
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.MessageIds
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.protocol.SppMessage
import com.ottertondev.onebuds.wear.ui.ConnectionIntent
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
        val noiseControlFlow = MutableStateFlow<NoiseControlStatus>(NoiseControlStatus.Idle)
        val sent = mutableListOf<SppMessage>()
        var connectCalls = mutableListOf<String>()
        var disconnectCalls = 0

        override val state: StateFlow<BudsLinkState> = stateFlow
        override val status: StateFlow<BudsStatus?> = statusFlow
        override val noiseControl: StateFlow<NoiseControlStatus> = noiseControlFlow
        override var lastSentNoiseMode: NoiseMode? = null
        override var address: String? = null

        override fun connect(address: String) {
            connectCalls += address
            this.address = address
        }

        override fun send(message: SppMessage) {
            sent += message
            if (message.id == MessageIds.NOISE_CONTROL && message.payload.isNotEmpty()) {
                lastSentNoiseMode = NoiseMode.fromWire(message.payload[0].toInt() and 0xFF)
            }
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

    private fun viewModelWithBuds(
        link: BudsLink,
        connectTimeoutMillis: Long = 15_000L,
    ): WearViewModel {
        val buds = buds()
        val store = InMemoryDeviceStore(StoredDevices(devices = listOf(buds), activeAddress = buds.address))
        return WearViewModel(store = store, link = link, connectTimeoutMillis = connectTimeoutMillis)
    }

    private fun open(link: FakeBudsLink, vm: WearViewModel, address: String = "AA:BB") {
        vm.connect(bondedAddresses = setOf(address))
        link.emit(BudsLinkState.Connected)
        link.statusFlow.value = BudsStatus(noiseMode = NoiseMode.OFF)
    }
    private fun proViewModel(link: FakeBudsLink): WearViewModel {
        val pro = DeviceRecord("AA:BB", "Kirati's Buds3 Pro")
        return WearViewModel(
            store = InMemoryDeviceStore(
                StoredDevices(devices = listOf(pro), activeAddress = pro.address),
            ),
            link = link,
        )
    }

    private fun commandReconnectsAfterDisconnect(
        link: FakeBudsLink,
        vm: WearViewModel,
        expectedId: Int,
        command: (WearViewModel) -> Unit,
    ): SppMessage {
        open(link, vm)
        vm.disconnect()
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)

        val connectsBefore = link.connectCalls.size
        val sentBefore = link.sent.size

        command(vm)

        assertEquals(connectsBefore + 1, link.connectCalls.size)
        assertEquals(sentBefore, link.sent.size)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)

        link.emit(BudsLinkState.Connected)

        val sent = link.sent.last()
        assertEquals(expectedId, sent.id)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)
        return sent
    }

    @Test
    fun `a live status reveals the Connected screen`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect(bondedAddresses = setOf("AA:BB"))
        link.emit(BudsLinkState.Connected)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.SavedConnecting)

        link.statusFlow.value = BudsStatus(leftBattery = 82, noiseMode = NoiseMode.OFF)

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
    fun `an occupied socket keeps the controller and reconnects on the next control`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(leftBattery = 82, noiseMode = NoiseMode.OFF)

        link.emit(BudsLinkState.Failed(LinkFailure.Occupied))

        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)
        val sentBefore = link.sent.size

        vm.setNoiseMode(NoiseMode.CANCELLING)

        assertEquals("AA:BB", link.connectCalls.last())
        assertEquals(sentBefore, link.sent.size)
        assertEquals(NoiseMode.CANCELLING, vm.model.value.status?.noiseMode)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)

        link.emit(BudsLinkState.Connected)

        assertEquals(MessageIds.NOISE_CONTROL, link.sent.last().id)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)
    }

    @Test
    fun `failures after a successful connection keep the controller`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)
        open(link, vm)

        listOf(
            LinkFailure.SocketClosed,
            LinkFailure.SocketRefused,
            LinkFailure.ReadError,
            LinkFailure.Occupied,
        ).forEach { failure ->
            link.emit(BudsLinkState.Failed(failure))
            assertTrue(
                "after $failure",
                vm.model.value.toScreenState() is ConnectionState.Connected,
            )
        }

        vm.reportFailure(FailureReason.BluetoothOff)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)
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
    fun `status reported by the link is exposed on the model`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect(bondedAddresses = setOf("AA:BB"))
        link.statusFlow.value = BudsStatus(
            leftBattery = 82,
            rightBattery = 79,
            caseBattery = 64,
            noiseMode = NoiseMode.CANCELLING,
        )

        val status = vm.model.value.status
        assertEquals(82, status?.leftBattery)
        assertEquals(79, status?.rightBattery)
        assertEquals(64, status?.caseBattery)
        assertEquals(NoiseMode.CANCELLING, status?.noiseMode)
    }

    @Test
    fun `setNoiseMode updates the selected mode immediately`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)
        open(link, vm)

        vm.setNoiseMode(NoiseMode.CANCELLING)

        val sent = link.sent.last()
        assertEquals(MessageIds.NOISE_CONTROL, sent.id)
        assertEquals(NoiseMode.CANCELLING.wire, sent.payloadByte(0))
        assertEquals(NoiseMode.CANCELLING, vm.model.value.status?.noiseMode)
        assertEquals(
            NoiseControlStatus.Pending(NoiseMode.CANCELLING),
            vm.model.value.noiseControl,
        )

        link.noiseControlFlow.value = NoiseControlStatus.Confirmed(NoiseMode.CANCELLING)
        assertEquals(
            NoiseControlStatus.Confirmed(NoiseMode.CANCELLING),
            vm.model.value.noiseControl,
        )
    }

    @Test
    fun `an unconfirmed noise mode is tracked in the background`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)
        open(link, vm)

        vm.setNoiseMode(NoiseMode.CANCELLING)
        link.noiseControlFlow.value = NoiseControlStatus.Unconfirmed(NoiseMode.CANCELLING)

        assertEquals(
            NoiseControlStatus.Unconfirmed(NoiseMode.CANCELLING),
            vm.model.value.noiseControl,
        )
    }

    @Test
    fun `setConversationDetection sends the request and reflects it at once`() {
        val link = FakeBudsLink()
        val pro = DeviceRecord("AA:BB", "Kirati's Buds3 Pro")
        val vm = WearViewModel(
            store = InMemoryDeviceStore(
                StoredDevices(devices = listOf(pro), activeAddress = pro.address),
            ),
            link = link,
        )

        open(link, vm)
        vm.setConversationDetection(true)

        val sent = link.sent.last()
        assertEquals(MessageIds.CONVERSATION_DETECTION, sent.id)
        assertEquals(1, sent.payloadByte(0))
        assertEquals(true, vm.model.value.status?.conversationDetection)
    }

    @Test
    fun `setAncLevel sends the level and reflects it at once`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        open(link, vm)
        vm.setAncLevel(3)

        val sent = link.sent.last()
        assertEquals(MessageIds.NOISE_REDUCTION_LEVEL, sent.id)
        assertEquals(3, sent.payloadByte(0))
        assertEquals(3, vm.model.value.status?.ancLevel)
    }

    @Test
    fun `setAmbientVolume clamps to the five-step range`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        open(link, vm)
        vm.setAmbientVolume(9)

        val sent = link.sent.last()
        assertEquals(MessageIds.AMBIENT_VOLUME, sent.id)
        assertEquals(4, sent.payloadByte(0))
        assertEquals(4, vm.model.value.status?.ambientVolume)
    }

    @Test
    fun `a stale status cannot move the pending noise mode`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)

        open(link, vm)
        vm.setNoiseMode(NoiseMode.CANCELLING)
        link.statusFlow.value = BudsStatus(noiseMode = NoiseMode.TRANSPARENT)

        assertEquals(NoiseMode.CANCELLING, vm.model.value.status?.noiseMode)
        assertEquals(NoiseControlStatus.Pending(NoiseMode.CANCELLING), vm.model.value.noiseControl)

        link.noiseControlFlow.value = NoiseControlStatus.Confirmed(NoiseMode.CANCELLING)
        assertEquals(NoiseMode.CANCELLING, vm.model.value.status?.noiseMode)
    }

    @Test
    fun `switching devices drops the previous device status`() {
        val link = FakeBudsLink()
        val first = DeviceRecord("AA:BB", "Kirati's Buds3 FE", hasConnected = true)
        val second = DeviceRecord("CC:DD", "Kirati's Buds3 Pro", hasConnected = true)
        val vm = WearViewModel(
            store = InMemoryDeviceStore(
                StoredDevices(devices = listOf(first, second), activeAddress = first.address),
            ),
            link = link,
        )

        open(link, vm)
        link.statusFlow.value = BudsStatus(leftBattery = 57, noiseMode = NoiseMode.CANCELLING)
        vm.setEqPreset(EqPreset.BASS_BOOST)
        assertEquals(57, vm.model.value.status?.leftBattery)
        assertEquals(EqPreset.BASS_BOOST, vm.model.value.eqPreset)

        vm.selectDevice(second)

        assertNull(vm.model.value.status)
        assertNull(vm.model.value.eqPreset)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.SavedConnecting)
    }

    @Test
    fun `disconnect after a successful connection keeps the controller`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        open(link, vm)
        vm.disconnect()

        assertEquals(1, link.disconnectCalls)
        assertEquals(BudsLinkState.Idle, link.state.value)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)
    }
    @Test
    fun `noise mode after disconnect reconnects and flushes the command`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)

        val sent = commandReconnectsAfterDisconnect(link, vm, MessageIds.NOISE_CONTROL) {
            it.setNoiseMode(NoiseMode.CANCELLING)
        }

        assertEquals(NoiseMode.CANCELLING.wire, sent.payloadByte(0))
    }

    @Test
    fun `ANC level after disconnect reconnects and flushes the command`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)

        val sent = commandReconnectsAfterDisconnect(link, vm, MessageIds.NOISE_REDUCTION_LEVEL) {
            it.setAncLevel(3)
        }

        assertEquals(3, sent.payloadByte(0))
    }

    @Test
    fun `ambient volume after disconnect reconnects and flushes the command`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)

        val sent = commandReconnectsAfterDisconnect(link, vm, MessageIds.AMBIENT_VOLUME) {
            it.setAmbientVolume(2)
        }

        assertEquals(2, sent.payloadByte(0))
    }

    @Test
    fun `EQ preset after disconnect reconnects and flushes the command`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)

        val sent = commandReconnectsAfterDisconnect(link, vm, MessageIds.EQUALIZER_PRESET) {
            it.setEqPreset(EqPreset.CUSTOM)
        }

        assertEquals(EqPreset.CUSTOM.wire, sent.payloadByte(0))
    }

    @Test
    fun `conversation detection after disconnect reconnects and flushes the command`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)

        val sent = commandReconnectsAfterDisconnect(link, vm, MessageIds.CONVERSATION_DETECTION) {
            it.setConversationDetection(true)
        }

        assertEquals(1, sent.payloadByte(0))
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
    fun `a one-bud placement still sends the mode and raises the notice`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.IDLE,
        )
        val before = link.sent.size

        vm.setNoiseMode(NoiseMode.CANCELLING)

        assertEquals(before + 1, link.sent.size)
        assertEquals(MessageIds.NOISE_CONTROL, link.sent.last().id)
        assertEquals(NoiseMode.CANCELLING.wire, link.sent.last().payloadByte(0))
        assertEquals(
            NoiseControlStatus.Pending(NoiseMode.CANCELLING),
            vm.model.value.noiseControl,
        )
        assertNotNull(vm.model.value.oneBudNotice)
    }

    @Test
    fun `the notice is not raised when the second placement is unknown`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.UNKNOWN,
        )

        vm.setNoiseMode(NoiseMode.CANCELLING)

        assertNull(vm.model.value.oneBudNotice)
    }

    @Test
    fun `turning noise control off does not raise the notice`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.IDLE,
        )

        vm.setNoiseMode(NoiseMode.OFF)

        assertNull(vm.model.value.oneBudNotice)
    }

    @Test
    fun `the notice clears when a live status shows both buds worn`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.IDLE,
        )
        vm.setNoiseMode(NoiseMode.CANCELLING)
        assertNotNull(vm.model.value.oneBudNotice)

        link.statusFlow.value = BudsStatus(
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.WEARING,
        )

        assertNull(vm.model.value.oneBudNotice)
    }

    @Test
    fun `the notice clears when the mode is confirmed`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.IDLE,
        )
        vm.setNoiseMode(NoiseMode.CANCELLING)
        assertNotNull(vm.model.value.oneBudNotice)

        link.noiseControlFlow.value = NoiseControlStatus.Confirmed(NoiseMode.CANCELLING)

        assertNull(vm.model.value.oneBudNotice)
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
        assertNull(vm.model.value.debugStatus)

        vm.cycleDebugPreview()
        assertEquals(BudsPlacement.WEARING, vm.model.value.debugStatus?.leftPlacement)
        assertEquals(BudsPlacement.IDLE, vm.model.value.debugStatus?.rightPlacement)

        vm.cycleDebugPreview()
        assertEquals(BudsPlacement.CASE, vm.model.value.debugStatus?.leftPlacement)
        assertEquals(BudsPlacement.IDLE, vm.model.value.debugStatus?.rightPlacement)

        vm.cycleDebugPreview()
        assertEquals(BudsPlacement.CLOSED_CASE, vm.model.value.debugStatus?.leftPlacement)
        assertEquals(BudsPlacement.IDLE, vm.model.value.debugStatus?.rightPlacement)

        vm.cycleDebugPreview()
        assertEquals(BudsPlacement.CLOSED_CASE, vm.model.value.debugStatus?.leftPlacement)
        assertEquals(BudsPlacement.CLOSED_CASE, vm.model.value.debugStatus?.rightPlacement)

        vm.cycleDebugPreview()
        assertEquals(BudsPlacement.CASE, vm.model.value.debugStatus?.leftPlacement)
        assertEquals(BudsPlacement.CASE, vm.model.value.debugStatus?.rightPlacement)
        assertEquals(false, vm.model.value.debugStatus?.leftCharging)
        assertEquals(true, vm.model.value.debugStatus?.rightCharging)
        assertEquals(true, vm.model.value.debugStatus?.caseCharging)

        vm.cycleDebugPreview()
        assertEquals(BudsPlacement.CASE, vm.model.value.debugStatus?.leftPlacement)
        assertEquals(false, vm.model.value.debugStatus?.rightCharging)
        assertEquals(false, vm.model.value.debugStatus?.caseCharging)

        // The next tap clears both overrides and returns to the real model.
        vm.cycleDebugPreview()
        assertNull(vm.model.value.debugPreview)
        assertNull(vm.model.value.debugStatus)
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

    @Test
    fun `regular buds fe ignores level and unsupported commands`() {
        val link = FakeBudsLink()
        val fe = DeviceRecord("CC:DD", "Kirati's Buds FE")
        val vm = WearViewModel(
            store = InMemoryDeviceStore(
                StoredDevices(devices = listOf(fe), activeAddress = fe.address),
            ),
            link = link,
        )

        open(link, vm, "CC:DD")
        val before = link.sent.size

        vm.setAncLevel(3)
        vm.setAmbientVolume(3)
        vm.setConversationDetection(true)
        vm.setEqPreset(EqPreset.BASS_BOOST)
        vm.setNoiseMode(NoiseMode.ADAPTIVE)

        assertEquals(before, link.sent.size)
        assertNull(vm.model.value.eqPreset)
        assertEquals(NoiseControlStatus.Idle, vm.model.value.noiseControl)

        vm.setNoiseMode(NoiseMode.CANCELLING)
        assertEquals(MessageIds.NOISE_CONTROL, link.sent.last().id)
    }

    @Test
    fun `last state and EQ preset restore across a new view model`() {
        val link = FakeBudsLink()
        val store = InMemoryDeviceStore(
            StoredDevices(devices = listOf(buds()), activeAddress = "AA:BB"),
        )
        val vm = WearViewModel(store = store, link = link)
        open(link, vm)

        link.statusFlow.value = BudsStatus(
            leftBattery = 82,
            rightBattery = 79,
            caseBattery = 64,
            noiseMode = NoiseMode.CANCELLING,
            ancLevel = 2,
            ambientVolume = 3,
        )
        vm.setEqPreset(EqPreset.CUSTOM)

        val saved = store.load()
        assertEquals(82, saved.lastStatus?.leftBattery)
        assertEquals(79, saved.lastStatus?.rightBattery)
        assertEquals(64, saved.lastStatus?.caseBattery)
        assertEquals(NoiseMode.CANCELLING.wire, saved.lastStatus?.noiseMode)
        assertEquals(2, saved.lastStatus?.ancLevel)
        assertEquals(3, saved.lastStatus?.ambientVolume)
        assertEquals(EqPreset.CUSTOM.wire, saved.eqPresetWire)

        val restored = WearViewModel(store = store, link = FakeBudsLink())
        val model = restored.model.value
        assertEquals(82, model.status?.leftBattery)
        assertEquals(79, model.status?.rightBattery)
        assertEquals(64, model.status?.caseBattery)
        assertEquals(NoiseMode.CANCELLING, model.status?.noiseMode)
        assertEquals(2, model.status?.ancLevel)
        assertEquals(3, model.status?.ambientVolume)
        assertEquals(EqPreset.CUSTOM, model.eqPreset)
        assertEquals("AA:BB", model.activeDevice?.address)
        assertTrue(model.toScreenState() is ConnectionState.SavedDisconnected)
    }
    @Test
    fun `setEqPreset sends the preset and updates the local selection`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        open(link, vm)
        vm.setEqPreset(EqPreset.CUSTOM)

        val sent = link.sent.last()
        assertEquals(MessageIds.EQUALIZER_PRESET, sent.id)
        assertEquals(7, sent.payloadByte(0))
        assertEquals(EqPreset.CUSTOM, vm.model.value.eqPreset)
    }

    @Test
    fun `a saved snapshot alone does not reveal the controller`() {
        val saved = buds().copy(hasConnected = true)
        val store = InMemoryDeviceStore(
            StoredDevices(
                devices = listOf(saved),
                activeAddress = saved.address,
                lastStatus = StoredBudsState(
                    leftBattery = 57,
                    noiseMode = NoiseMode.CANCELLING.wire,
                ),
            ),
        )
        val vm = WearViewModel(store = store, link = FakeBudsLink())

        assertTrue(vm.model.value.toScreenState() is ConnectionState.SavedDisconnected)
        assertEquals(57, vm.model.value.status?.leftBattery)
        assertEquals(NoiseMode.CANCELLING, vm.model.value.status?.noiseMode)
    }

    @Test
    fun `a failure before the first live status shows Try Again`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)

        vm.connect(bondedAddresses = setOf("AA:BB"))
        link.emit(BudsLinkState.Connected)
        link.emit(BudsLinkState.Failed(LinkFailure.SocketClosed))

        val state = vm.model.value.toScreenState()
        assertTrue(state is ConnectionState.SavedFailed)
        assertEquals(
            FailureReason.CouldNotReachBuds,
            (state as ConnectionState.SavedFailed).reason,
        )
    }

    @Test
    fun `a silent socket times out to Try Again`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link, connectTimeoutMillis = 1_000L)

        vm.connect(bondedAddresses = setOf("AA:BB"))
        link.emit(BudsLinkState.Connected)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.SavedConnecting)

        advanceTimeBy(1_001L)
        runCurrent()

        val state = vm.model.value.toScreenState()
        assertTrue(state is ConnectionState.SavedFailed)
        assertEquals(
            FailureReason.CouldNotReachBuds,
            (state as ConnectionState.SavedFailed).reason,
        )
        assertEquals(1, link.disconnectCalls)
    }

    @Test
    fun `Off Ambient and ANC all dispatch the noise control frame`() {
        listOf(NoiseMode.OFF, NoiseMode.TRANSPARENT, NoiseMode.CANCELLING).forEach { mode ->
            val link = FakeBudsLink()
            val vm = proViewModel(link)
            open(link, vm)
            val before = link.sent.size

            vm.setNoiseMode(mode)

            assertEquals(before + 1, link.sent.size)
            val sent = link.sent.last()
            assertEquals(MessageIds.NOISE_CONTROL, sent.id)
            assertEquals(1, sent.payload.size)
            assertEquals(mode.wire, sent.payloadByte(0))
        }
    }

    @Test
    fun `a mode tap is queued before a following level command`() {
        val link = FakeBudsLink()
        val vm = proViewModel(link)
        open(link, vm)
        val before = link.sent.size

        vm.setNoiseMode(NoiseMode.CANCELLING)
        vm.setAncLevel(3)

        val ids = link.sent.drop(before).map { it.id }
        assertEquals(
            listOf(MessageIds.NOISE_CONTROL, MessageIds.NOISE_REDUCTION_LEVEL),
            ids,
        )
        assertEquals(NoiseMode.CANCELLING.wire, link.sent[before].payloadByte(0))
        assertEquals(3, link.sent[before + 1].payloadByte(0))
    }

    @Test
    fun `an ANC tap after a stale saved mode still dispatches`() {
        val saved = buds().copy(hasConnected = true)
        val store = InMemoryDeviceStore(
            StoredDevices(
                devices = listOf(saved),
                activeAddress = saved.address,
                lastStatus = StoredBudsState(noiseMode = NoiseMode.CANCELLING.wire),
            ),
        )
        val link = FakeBudsLink()
        val vm = WearViewModel(store = store, link = link)

        assertTrue(vm.model.value.toScreenState() is ConnectionState.SavedDisconnected)
        vm.connect(bondedAddresses = setOf("AA:BB"))
        link.emit(BudsLinkState.Connected)
        link.statusFlow.value = BudsStatus(noiseMode = NoiseMode.OFF)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)

        val before = link.sent.size
        vm.setNoiseMode(NoiseMode.CANCELLING)

        assertEquals(before + 1, link.sent.size)
        assertEquals(NoiseMode.CANCELLING.wire, link.sent.last().payloadByte(0))
    }

    @Test
    fun `repeated noise modes are deduped by the last sent request`() {
        val link = FakeBudsLink()
        val vm = viewModelWithBuds(link)
        open(link, vm)
        val before = link.sent.size

        vm.setNoiseMode(NoiseMode.CANCELLING)
        vm.setNoiseMode(NoiseMode.CANCELLING)
        assertEquals(before + 1, link.sent.size)
        assertEquals(1, link.sent.count { it.id == MessageIds.NOISE_CONTROL })

        link.noiseControlFlow.value = NoiseControlStatus.Confirmed(NoiseMode.CANCELLING)
        vm.setNoiseMode(NoiseMode.CANCELLING)
        assertEquals(1, link.sent.count { it.id == MessageIds.NOISE_CONTROL })

        link.noiseControlFlow.value = NoiseControlStatus.Unconfirmed(NoiseMode.CANCELLING)
        vm.setNoiseMode(NoiseMode.CANCELLING)
        assertEquals(1, link.sent.count { it.id == MessageIds.NOISE_CONTROL })

        vm.setNoiseMode(NoiseMode.OFF)
        assertEquals(2, link.sent.count { it.id == MessageIds.NOISE_CONTROL })

        vm.setNoiseMode(NoiseMode.CANCELLING)
        assertEquals(3, link.sent.count { it.id == MessageIds.NOISE_CONTROL })
    }}
