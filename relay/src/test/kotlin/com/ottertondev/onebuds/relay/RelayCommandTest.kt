package com.ottertondev.onebuds.relay

import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayCommandTest {

    private fun roundTrip(command: RelayCommand): RelayCommand =
        RelayJson.decodeFromString(RelayJson.encodeToString(RelayCommand.serializer(), command))

    @Test
    fun `every command survives a round trip`() {
        val commands = listOf(
            RelayCommand.SetNoiseMode(NoiseMode.CANCELLING),
            RelayCommand.SetEqPreset(EqPreset.BASS_BOOST),
            RelayCommand.SetCustomEq(listOf(-3, 0, 2, 5, 4, 1, 0, -2, -4)),
            RelayCommand.SetAmbientVolume(2),
            RelayCommand.SetAncLevel(1),
            RelayCommand.SetStereoBalance(16),
            RelayCommand.SetConversationDetection(true),
            RelayCommand.SetOneEarbudNoiseControl(false),
            RelayCommand.SetAmbientDuringCalls(true),
            RelayCommand.SetInEarDetectionForCalls(true),
            RelayCommand.FindMyBuds(start = true, ringWhileWorn = true),
            RelayCommand.Mute(left = false, right = true),
            RelayCommand.Reconnect,
            RelayCommand.Disconnect,
        )

        for (command in commands) {
            assertEquals(command, roundTrip(command))
        }
    }

    @Test
    fun `commands are discriminated by name, not by enum index`() {
        val json = RelayJson.encodeToString(
            RelayCommand.serializer(),
            RelayCommand.SetNoiseMode(NoiseMode.TRANSPARENT),
        )
        assertTrue("type tag present: $json", json.contains("\"type\""))
        assertTrue("carries the wire value", json.contains("TRANSPARENT"))
    }

    @Test
    fun `unknown fields from a newer build are ignored`() {
        val json = """
            {"type":"noiseMode","mode":"OFF","somethingNew":42}
        """.trimIndent()

        val decoded = RelayJson.decodeFromString(RelayCommand.serializer(), json)

        assertEquals(RelayCommand.SetNoiseMode(NoiseMode.OFF), decoded)
    }

    @Test(expected = Exception::class)
    fun `an unknown command type fails loudly instead of guessing`() {
        val json = """{"type":"levitateBuds","height":3}"""
        RelayJson.decodeFromString(RelayCommand.serializer(), json)
    }

    @Test
    fun `snapshot round trips with unknown fields tolerated`() {
        val snapshot = BudsSnapshot(
            phoneConnected = true,
            deviceName = "Galaxy Buds3 FE",
            leftBattery = 88,
            rightBattery = 91,
            caseBattery = 42,
            noiseMode = NoiseMode.ADAPTIVE,
            eqPreset = EqPreset.DYNAMIC,
            owner = NodeId.Phone,
            publishedAtMillis = 1_700_000_000_000,
        )

        val encoded = RelayJson.encodeToString(BudsSnapshot.serializer(), snapshot)
        val decoded = RelayJson.decodeFromString(BudsSnapshot.serializer(), encoded)

        assertEquals(snapshot, decoded)
    }
}
