package com.ottertondev.onebuds.wear.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionStateTest {

    private fun device(address: String, name: String = "Galaxy Buds", usedAt: Long = 0) =
        DeviceRecord(address = address, name = name, lastUsedAtMillis = usedAt)

    @Test
    fun `state 1 - nothing remembered is the new screen`() {
        val state = ConnectionModel().toScreenState()
        assertEquals(ConnectionState.NewDisconnected, state)
    }

    @Test
    fun `state 2 - remembered and idle`() {
        val buds = device("AA:BB:CC:DD:EE:FF")
        val state = ConnectionModel(devices = listOf(buds), activeDevice = buds).toScreenState()

        assertEquals(ConnectionState.SavedDisconnected(buds), state)
    }

    @Test
    fun `state 3 - remembered and connecting`() {
        val buds = device("AA:BB:CC:DD:EE:FF")
        val state = ConnectionModel(
            devices = listOf(buds),
            activeDevice = buds,
            intent = ConnectionIntent.Connecting,
        ).toScreenState()

        assertEquals(ConnectionState.SavedConnecting(buds), state)
    }

    @Test
    fun `state 4 - remembered and failed carries the reason`() {
        val buds = device("AA:BB:CC:DD:EE:FF")
        val state = ConnectionModel(
            devices = listOf(buds),
            activeDevice = buds,
            intent = ConnectionIntent.Failed(FailureReason.BluetoothOff),
        ).toScreenState()

        assertEquals(ConnectionState.SavedFailed(buds, FailureReason.BluetoothOff), state)
    }

    @Test
    fun `state 5 - picker lists every device with the last used known`() {
        val older = device("11:11", usedAt = 100)
        val newer = device("22:22", usedAt = 900)
        val state = ConnectionModel(
            devices = listOf(older, newer),
            activeDevice = older,
            pickerOpen = true,
        ).toScreenState()

        val picker = state as ConnectionState.ChangeDevice
        assertEquals(listOf(newer, older), picker.devices)
        assertEquals("last used is the most recent, not the active one", newer, picker.lastUsed)
    }

    @Test
    fun `state 6 - picker during a connection names the target`() {
        val target = device("22:22", usedAt = 900)
        val other = device("11:11", usedAt = 100)
        val state = ConnectionModel(
            devices = listOf(target, other),
            activeDevice = target,
            intent = ConnectionIntent.Connecting,
            pickerOpen = true,
        ).toScreenState()

        val picker = state as ConnectionState.ChangeDeviceConnecting
        assertEquals(target, picker.connectingTo)
        assertEquals(2, picker.devices.size)
    }

    @Test
    fun `a failure while the picker is open falls back to the plain picker`() {
        val buds = device("AA:BB")
        val state = ConnectionModel(
            devices = listOf(buds),
            activeDevice = buds,
            intent = ConnectionIntent.Failed(FailureReason.CouldNotReachBuds),
            pickerOpen = true,
        ).toScreenState()

        assertTrue(state is ConnectionState.ChangeDevice)
    }

    @Test
    fun `a remembered device with no active selection still shows its saved screen`() {
        val buds = device("AA:BB", usedAt = 500)
        val state = ConnectionModel(devices = listOf(buds)).toScreenState()

        assertEquals(ConnectionState.SavedDisconnected(buds), state)
    }

    @Test
    fun `an empty picker is not the new screen - the user opened it deliberately`() {
        val state = ConnectionModel(pickerOpen = true).toScreenState()
        assertEquals(ConnectionState.ChangeDevice(emptyList(), null), state)
    }

    @Test
    fun `devices are ordered by use even when unsorted input is given`() {
        val model = ConnectionModel(
            devices = listOf(
                device("a", usedAt = 5),
                device("b", usedAt = 50),
                device("c", usedAt = 20),
            ),
        )
        assertEquals(listOf("b", "c", "a"), model.orderedDevices.map { it.address })
    }

    @Test
    fun `every one of the six screens is reachable`() {
        val buds = device("AA:BB", usedAt = 1)
        val states = listOf(
            ConnectionModel().toScreenState(),
            ConnectionModel(devices = listOf(buds), activeDevice = buds).toScreenState(),
            ConnectionModel(devices = listOf(buds), activeDevice = buds, intent = ConnectionIntent.Connecting).toScreenState(),
            ConnectionModel(
                devices = listOf(buds),
                activeDevice = buds,
                intent = ConnectionIntent.Failed(FailureReason.NothingPaired),
            ).toScreenState(),
            ConnectionModel(devices = listOf(buds), pickerOpen = true).toScreenState(),
            ConnectionModel(
                devices = listOf(buds),
                activeDevice = buds,
                intent = ConnectionIntent.Connecting,
                pickerOpen = true,
            ).toScreenState(),
        )

        assertTrue(states[0] is ConnectionState.NewDisconnected)
        assertTrue(states[1] is ConnectionState.SavedDisconnected)
        assertTrue(states[2] is ConnectionState.SavedConnecting)
        assertTrue(states[3] is ConnectionState.SavedFailed)
        assertTrue(states[4] is ConnectionState.ChangeDevice)
        assertTrue(states[5] is ConnectionState.ChangeDeviceConnecting)
    }
}
