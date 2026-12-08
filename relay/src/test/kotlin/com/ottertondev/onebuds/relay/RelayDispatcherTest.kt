package com.ottertondev.onebuds.relay

import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import org.junit.Assert.assertEquals
import org.junit.Test

class RelayDispatcherTest {

    private class RecordingSink : BudsCommandSink {
        val calls = mutableListOf<String>()

        override fun setNoiseMode(mode: NoiseMode) { calls += "noise:$mode" }
        override fun setEqPreset(preset: EqPreset) { calls += "eq:$preset" }
        override fun setCustomEq(bands: List<Int>) { calls += "customEq:$bands" }
        override fun setAmbientVolume(level: Int) { calls += "ambient:$level" }
        override fun setAncLevel(level: Int) { calls += "anc:$level" }
        override fun setStereoBalance(value: Int) { calls += "balance:$value" }
        override fun setConversationDetection(enabled: Boolean) { calls += "conversation:$enabled" }
        override fun setOneEarbudNoiseControl(enabled: Boolean) { calls += "oneEarbud:$enabled" }
        override fun setAmbientDuringCalls(enabled: Boolean) { calls += "ambientCalls:$enabled" }
        override fun setInEarDetectionForCalls(enabled: Boolean) { calls += "inEarCalls:$enabled" }
        override fun findMyBuds(start: Boolean, ringWhileWorn: Boolean) { calls += "find:$start:$ringWhileWorn" }
        override fun mute(left: Boolean, right: Boolean) { calls += "mute:$left:$right" }
        override fun reconnect() { calls += "reconnect" }
        override fun disconnect() { calls += "disconnect" }
    }

    private val sink = RecordingSink()
    private val dispatcher = RelayDispatcher(sink)

    @Test
    fun `noise mode reaches the sink`() {
        dispatcher.dispatch(RelayCommand.SetNoiseMode(NoiseMode.ADAPTIVE))
        assertEquals(listOf("noise:ADAPTIVE"), sink.calls)
    }

    @Test
    fun `each command maps to exactly one sink call`() {
        dispatcher.dispatch(RelayCommand.SetEqPreset(EqPreset.CLEAR))
        dispatcher.dispatch(RelayCommand.SetAmbientVolume(2))
        dispatcher.dispatch(RelayCommand.Mute(left = true, right = false))

        assertEquals(
            listOf("eq:CLEAR", "ambient:2", "mute:true:false"),
            sink.calls,
        )
    }

    @Test
    fun `custom eq passes the band list through untouched`() {
        val bands = listOf(-10, -5, 0, 3, 6, 3, 0, -5, -10)
        dispatcher.dispatch(RelayCommand.SetCustomEq(bands))
        assertEquals("customEq:$bands", sink.calls.single())
    }

    @Test
    fun `find my buds carries the ring-while-worn flag`() {
        dispatcher.dispatch(RelayCommand.FindMyBuds(start = true, ringWhileWorn = true))
        assertEquals("find:true:true", sink.calls.single())
    }
}
