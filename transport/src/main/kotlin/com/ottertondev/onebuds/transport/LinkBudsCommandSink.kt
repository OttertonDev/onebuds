package com.ottertondev.onebuds.transport

import com.ottertondev.onebuds.protocol.BudsRequests
import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.relay.BudsCommandSink

/**
 * The `:relay` command vocabulary, translated into request frames on a [BudsLink].
 *
 * Every method is a straight map to a [BudsRequests] builder, so the relay layer
 * can stay ignorant of byte layout and the byte layout can stay in `:protocol`.
 */
class LinkBudsCommandSink(private val link: BudsLink) : BudsCommandSink {

    override fun setNoiseMode(mode: NoiseMode) {
        link.send(BudsRequests.noiseControl(mode))
    }

    override fun setEqPreset(preset: EqPreset) {
        link.send(BudsRequests.eqPreset(preset))
    }

    override fun setCustomEq(bands: List<Int>) {
        link.send(BudsRequests.customEq(bands))
    }

    override fun setAmbientVolume(level: Int) {
        link.send(BudsRequests.ambientVolume(level))
    }

    override fun setAncLevel(level: Int) {
        link.send(BudsRequests.ancLevel(level))
    }

    override fun setStereoBalance(value: Int) {
        link.send(BudsRequests.stereoBalance(value))
    }

    override fun setConversationDetection(enabled: Boolean) {
        link.send(BudsRequests.conversationDetection(enabled))
    }

    override fun setOneEarbudNoiseControl(enabled: Boolean) {
        link.send(BudsRequests.oneEarbudNoiseControl(enabled))
    }

    override fun setAmbientDuringCalls(enabled: Boolean) {
        link.send(BudsRequests.ambientDuringCalls(enabled))
    }

    override fun setInEarDetectionForCalls(enabled: Boolean) {
        link.send(BudsRequests.inEarDetectionForCalls(enabled))
    }

    override fun findMyBuds(start: Boolean, ringWhileWorn: Boolean) {
        val message = if (start) {
            BudsRequests.findMyBudsStart(ringWhileWorn)
        } else {
            BudsRequests.findMyBudsStop()
        }
        link.send(message)
    }

    override fun mute(left: Boolean, right: Boolean) {
        link.send(BudsRequests.mute(left, right))
    }

    override fun reconnect() {
        link.address?.let(link::connect)
    }

    override fun disconnect() {
        link.disconnect()
    }
}
