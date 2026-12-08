package com.ottertondev.onebuds.relay

import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A request from the watch to the phone.
 *
 * Serialized by class name so that a node with an older build, handed a command
 * it does not know, fails to parse cleanly instead of guessing at an enum index
 * and applying the wrong setting.
 */
@Serializable
sealed interface RelayCommand {

    @Serializable
    @SerialName("noiseMode")
    data class SetNoiseMode(val mode: NoiseMode) : RelayCommand

    @Serializable
    @SerialName("eqPreset")
    data class SetEqPreset(val preset: EqPreset) : RelayCommand

    /** Nine signed band gains, in the order the buds expect them. */
    @Serializable
    @SerialName("customEq")
    data class SetCustomEq(val bands: List<Int>) : RelayCommand

    @Serializable
    @SerialName("ambientVolume")
    data class SetAmbientVolume(val level: Int) : RelayCommand

    @Serializable
    @SerialName("ancLevel")
    data class SetAncLevel(val level: Int) : RelayCommand

    /** 0..32, 16 is centre. */
    @Serializable
    @SerialName("stereoBalance")
    data class SetStereoBalance(val value: Int) : RelayCommand

    @Serializable
    @SerialName("conversationDetection")
    data class SetConversationDetection(val enabled: Boolean) : RelayCommand

    @Serializable
    @SerialName("oneEarbudNoiseControl")
    data class SetOneEarbudNoiseControl(val enabled: Boolean) : RelayCommand

    @Serializable
    @SerialName("ambientDuringCalls")
    data class SetAmbientDuringCalls(val enabled: Boolean) : RelayCommand

    @Serializable
    @SerialName("inEarCalls")
    data class SetInEarDetectionForCalls(val enabled: Boolean) : RelayCommand

    @Serializable
    @SerialName("findMyBuds")
    data class FindMyBuds(val start: Boolean, val ringWhileWorn: Boolean = false) : RelayCommand

    @Serializable
    @SerialName("mute")
    data class Mute(val left: Boolean, val right: Boolean) : RelayCommand

    @Serializable
    @SerialName("reconnect")
    data object Reconnect : RelayCommand

    @Serializable
    @SerialName("disconnect")
    data object Disconnect : RelayCommand
}
