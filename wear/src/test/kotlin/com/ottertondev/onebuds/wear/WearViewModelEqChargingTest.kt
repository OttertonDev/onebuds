package com.ottertondev.onebuds.wear

import com.ottertondev.onebuds.protocol.BudsPlacement
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.MessageIds
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.protocol.SppMessage
import com.ottertondev.onebuds.transport.BudsLink
import com.ottertondev.onebuds.transport.BudsLinkState
import com.ottertondev.onebuds.transport.NoiseControlStatus
import com.ottertondev.onebuds.wear.ui.ConfirmedCustomEqLayout
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.DeviceRecord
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
class WearViewModelEqChargingTest {

    @Before
    fun installMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeLink : BudsLink {
        val stateFlow = MutableStateFlow<BudsLinkState>(BudsLinkState.Idle)
        val statusFlow = MutableStateFlow<BudsStatus?>(null)
        val noiseControlFlow = MutableStateFlow<NoiseControlStatus>(NoiseControlStatus.Idle)
        val sent = mutableListOf<SppMessage>()
        val connectCalls = mutableListOf<String>()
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
        }

        override fun disconnect() {
            disconnectCalls++
            stateFlow.value = BudsLinkState.Idle
        }

        fun emit(state: BudsLinkState) {
            stateFlow.value = state
        }
    }

    private fun record(name: String) =
        DeviceRecord("AA:BB", name, lastUsedAtMillis = 1L)

    private fun storeFor(name: String) = InMemoryDeviceStore(
        StoredDevices(devices = listOf(record(name)), activeAddress = "AA:BB"),
    )

    private fun open(link: FakeLink, vm: WearViewModel) {
        vm.connect(bondedAddresses = setOf("AA:BB"))
        link.emit(BudsLinkState.Connected)
        link.statusFlow.value = BudsStatus(noiseMode = NoiseMode.OFF)
    }
    private fun viewModel(link: FakeLink, name: String = "Buds3 FE"): WearViewModel =
        WearViewModel(store = storeFor(name), link = link)

    @Test
    fun `custom eq band change saves the custom preset and sends the table then byte 7`() {
        val link = FakeLink()
        val store = storeFor("Kirati's Buds3 FE")
        val vm = WearViewModel(store = store, link = link)
        open(link, vm)
        val before = link.sent.size
        val bands = listOf(3, -2, 0, 1, 5, 0, -4, 2, 6)

        vm.setCustomEqBands(bands)

        assertEquals(EqPreset.CUSTOM, vm.model.value.eqPreset)
        assertEquals(bands, vm.model.value.customEqBands)
        val sent = link.sent.drop(before)
        assertEquals(
            listOf(MessageIds.EQUALIZER_CUSTOM, MessageIds.EQUALIZER_PRESET),
            sent.map { it.id },
        )
        assertEquals(9, sent[0].payload[0].toInt())
        assertEquals(bands, sent[0].payload.drop(1).map { it.toInt() })
        assertEquals(7, sent[1].payload[0].toInt())
        assertEquals(7, store.load().eqPresetWire)
        assertEquals(bands, store.load().customEqBands)
    }

    @Test
    fun `custom eq clamps bands and restores across a new view model`() {
        val link = FakeLink()
        val store = storeFor("Kirati's Buds3 FE")
        val vm = WearViewModel(store = store, link = link)
        open(link, vm)

        vm.setCustomEqBands(listOf(99, -99, 0, 0, 0, 0, 0, 0, 0))

        val expected = listOf(10, -10, 0, 0, 0, 0, 0, 0, 0)
        assertEquals(expected, vm.model.value.customEqBands)
        val restored = WearViewModel(store = store, link = FakeLink())
        assertEquals(expected, restored.model.value.customEqBands)
        assertEquals(EqPreset.CUSTOM, restored.model.value.eqPreset)
    }
    @Test
    fun `custom eq is ignored on models without the confirmed editor`() {
        listOf("Kirati's Buds FE", "Galaxy Buds", "Buds3", "Buds4").forEach { name ->
            val link = FakeLink()
            val vm = WearViewModel(store = storeFor(name), link = link)
            open(link, vm)
            val before = link.sent.size

            vm.setCustomEqBands(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9))
            vm.setEqPreset(EqPreset.CUSTOM)

            assertEquals(name, before, link.sent.size)
            assertNull(name, vm.model.value.eqPreset)
            assertEquals(name, ConfirmedCustomEqLayout.flat(), vm.model.value.customEqBands)
        }
    }

    @Test
    fun `selecting the custom preset sends the saved bands then byte 7`() {
        val link = FakeLink()
        val vm = WearViewModel(store = storeFor("Buds3 Pro"), link = link)
        open(link, vm)
        val bands = listOf(4, 0, -2, 1, 3, 0, 0, 5, 2)
        vm.setCustomEqBands(bands)
        vm.setEqPreset(EqPreset.NORMAL)
        val before = link.sent.size

        vm.setEqPreset(EqPreset.CUSTOM)

        val sent = link.sent.drop(before)
        assertEquals(
            listOf(MessageIds.EQUALIZER_CUSTOM, MessageIds.EQUALIZER_PRESET),
            sent.map { it.id },
        )
        assertEquals(bands, sent[0].payload.drop(1).map { it.toInt() })
        assertEquals(EqPreset.CUSTOM.wire, sent[1].payload[0].toInt())
    }
    @Test
    fun `custom eq after disconnect reconnects and flushes the table and preset`() {
        val link = FakeLink()
        val vm = WearViewModel(store = storeFor("Buds3 FE"), link = link)
        open(link, vm)
        vm.disconnect()
        val connectsBefore = link.connectCalls.size
        val sentBefore = link.sent.size
        val bands = listOf(1, 0, 0, 0, 0, 0, 0, 0, -3)

        vm.setCustomEqBands(bands)

        assertEquals(connectsBefore + 1, link.connectCalls.size)
        assertEquals(sentBefore, link.sent.size)
        assertTrue(vm.model.value.toScreenState() is ConnectionState.Connected)

        link.emit(BudsLinkState.Connected)

        val sent = link.sent.drop(sentBefore)
        assertEquals(
            listOf(MessageIds.EQUALIZER_CUSTOM, MessageIds.EQUALIZER_PRESET),
            sent.map { it.id },
        )
        assertEquals(bands, sent[0].payload.drop(1).map { it.toInt() })
        assertEquals(7, sent[1].payload[0].toInt())
    }
    @Test
    fun `live charging is exposed per component and cleared on disconnect`() {
        val link = FakeLink()
        val vm = WearViewModel(store = storeFor("Buds3 FE"), link = link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.CASE,
            leftCharging = true,
            rightCharging = false,
            caseCharging = true,
        )

        assertEquals(true, vm.model.value.status?.leftCharging)
        assertEquals(false, vm.model.value.status?.rightCharging)
        assertEquals(true, vm.model.value.status?.caseCharging)

        vm.disconnect()

        assertNull(vm.model.value.status?.leftCharging)
        assertNull(vm.model.value.status?.rightCharging)
        assertNull(vm.model.value.status?.caseCharging)
    }

    @Test
    fun `an absent charging byte in a fresh status hides charging`() {
        val link = FakeLink()
        val vm = WearViewModel(store = storeFor("Buds3 FE"), link = link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(
            leftCharging = true,
            rightCharging = true,
            caseCharging = true,
        )
        assertEquals(true, vm.model.value.status?.leftCharging)

        link.statusFlow.value = BudsStatus(noiseMode = NoiseMode.CANCELLING)

        assertNull(vm.model.value.status?.leftCharging)
        assertNull(vm.model.value.status?.rightCharging)
        assertNull(vm.model.value.status?.caseCharging)
    }
    @Test
    fun `a restored snapshot never revives charging`() {
        val link = FakeLink()
        val store = storeFor("Buds3 FE")
        val vm = WearViewModel(store = store, link = link)
        open(link, vm)
        link.statusFlow.value = BudsStatus(
            leftBattery = 82,
            leftCharging = true,
            rightCharging = true,
            caseCharging = true,
            noiseMode = NoiseMode.OFF,
        )
        assertEquals(true, vm.model.value.status?.leftCharging)

        val restored = WearViewModel(store = store, link = FakeLink())

        assertNull(restored.model.value.status?.leftCharging)
        assertNull(restored.model.value.status?.rightCharging)
        assertNull(restored.model.value.status?.caseCharging)
        assertTrue(restored.model.value.toScreenState() is ConnectionState.SavedDisconnected)
    }

    @Test
    fun `a status emitted while not connected never exposes charging`() {
        val link = FakeLink()
        val vm = WearViewModel(store = storeFor("Buds3 FE"), link = link)

        link.statusFlow.value = BudsStatus(
            leftCharging = true,
            rightCharging = true,
            caseCharging = true,
        )

        assertNull(vm.model.value.status?.leftCharging)
        assertNull(vm.model.value.status?.rightCharging)
        assertNull(vm.model.value.status?.caseCharging)
    }

    @Test
    fun `custom bands clamp to the confirmed gain range`() {
        val link = FakeLink()
        val vm = viewModel(link)
        open(link, vm)

        vm.setCustomEqBands(listOf(25, -25, 0, 0, 0, 0, 0, 0, 0))

        assertEquals(10, vm.model.value.customEqBands[0])
        assertEquals(-10, vm.model.value.customEqBands[1])
        val sent = link.sent.last { it.id == MessageIds.EQUALIZER_CUSTOM }
        assertEquals(10, sent.payloadByte(1))
        assertEquals(-10, sent.payload[2].toInt())
    }

    @Test
    fun `custom eq is ignored on models without it`() {
        val link = FakeLink()
        val vm = viewModel(link, name = "Kirati's Buds FE")
        open(link, vm)
        val before = link.sent.size

        vm.setCustomEqBands(listOf(1, 1, 1, 1, 1, 1, 1, 1, 1))

        assertEquals(before, link.sent.size)
        assertEquals(List(9) { 0 }, vm.model.value.customEqBands)
        assertNull(vm.model.value.eqPreset)
    }

    @Test
    fun `selecting the custom preset sends the table then preset byte 7`() {
        val link = FakeLink()
        val vm = viewModel(link)
        open(link, vm)
        val before = link.sent.size

        vm.setEqPreset(EqPreset.CUSTOM)

        val added = link.sent.drop(before)
        assertEquals(2, added.size)
        assertEquals(MessageIds.EQUALIZER_CUSTOM, added[0].id)
        assertEquals(MessageIds.EQUALIZER_PRESET, added[1].id)
        assertEquals(7, added[1].payloadByte(0))
    }
}
