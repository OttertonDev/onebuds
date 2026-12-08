package com.ottertondev.onebuds.relay

/**
 * What the transport does when the relay tells it to act. Kept as an interface so
 * the relay can be tested against a fake and so the Android socket code stays in
 * one module.
 */
interface BudsCommandSink {
    fun setNoiseMode(mode: com.ottertondev.onebuds.protocol.NoiseMode)
    fun setEqPreset(preset: com.ottertondev.onebuds.protocol.EqPreset)
    fun setCustomEq(bands: List<Int>)
    fun setAmbientVolume(level: Int)
    fun setAncLevel(level: Int)
    fun setStereoBalance(value: Int)
    fun setConversationDetection(enabled: Boolean)
    fun setOneEarbudNoiseControl(enabled: Boolean)
    fun setAmbientDuringCalls(enabled: Boolean)
    fun setInEarDetectionForCalls(enabled: Boolean)
    fun findMyBuds(start: Boolean, ringWhileWorn: Boolean)
    fun mute(left: Boolean, right: Boolean)

    /** Ask the transport to (re)establish the link, subject to the lease. */
    fun reconnect()

    /** Close the link and release it. */
    fun disconnect()
}

/**
 * Turns a [RelayCommand] into calls on a [BudsCommandSink].
 *
 * Every command is also gated on the lease: a command arriving from the watch
 * while the watch does not own the link is just a relayed instruction and is
 * applied through the phone, so ownership is checked by the caller (the phone
 * applies commands whether it holds the link or not — it *is* the link).
 */
class RelayDispatcher(private val sink: BudsCommandSink) {

    fun dispatch(command: RelayCommand) {
        when (command) {
            is RelayCommand.SetNoiseMode -> sink.setNoiseMode(command.mode)
            is RelayCommand.SetEqPreset -> sink.setEqPreset(command.preset)
            is RelayCommand.SetCustomEq -> sink.setCustomEq(command.bands)
            is RelayCommand.SetAmbientVolume -> sink.setAmbientVolume(command.level)
            is RelayCommand.SetAncLevel -> sink.setAncLevel(command.level)
            is RelayCommand.SetStereoBalance -> sink.setStereoBalance(command.value)
            is RelayCommand.SetConversationDetection -> sink.setConversationDetection(command.enabled)
            is RelayCommand.SetOneEarbudNoiseControl -> sink.setOneEarbudNoiseControl(command.enabled)
            is RelayCommand.SetAmbientDuringCalls -> sink.setAmbientDuringCalls(command.enabled)
            is RelayCommand.SetInEarDetectionForCalls -> sink.setInEarDetectionForCalls(command.enabled)
            is RelayCommand.FindMyBuds -> sink.findMyBuds(command.start, command.ringWhileWorn)
            is RelayCommand.Mute -> sink.mute(command.left, command.right)
            RelayCommand.Reconnect -> sink.reconnect()
            RelayCommand.Disconnect -> sink.disconnect()
        }
    }
}
