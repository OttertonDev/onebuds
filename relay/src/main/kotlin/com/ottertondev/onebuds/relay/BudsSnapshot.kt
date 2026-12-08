package com.ottertondev.onebuds.relay

import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import kotlinx.serialization.Serializable

/**
 * What the phone knows about the buds, as the watch needs to render it.
 *
 * Every field is nullable or sentinel-free on purpose: "the phone does not know
 * the battery" and "the battery is 0" are different things, and the watch shows
 * them differently.
 */
@Serializable
data class BudsSnapshot(
    val phoneConnected: Boolean = false,
    val phoneConnecting: Boolean = false,
    val deviceName: String? = null,
    val leftBattery: Int? = null,
    val rightBattery: Int? = null,
    val caseBattery: Int? = null,
    val leftWorn: Boolean? = null,
    val rightWorn: Boolean? = null,
    val noiseMode: NoiseMode? = null,
    val ambientVolume: Int? = null,
    val ancLevel: Int? = null,
    val eqPreset: EqPreset? = null,
    val stereoBalance: Int? = null,
    val conversationDetection: Boolean? = null,
    val oneEarbudNoiseControl: Boolean? = null,
    val ambientDuringCalls: Boolean? = null,
    val inEarDetectionForCalls: Boolean? = null,
    /** Node id of whoever the phone believes holds the link. */
    val owner: NodeId = NodeId.Unknown,
    /** Phone clock, millis. Lets the watch judge staleness without synced clocks. */
    val publishedAtMillis: Long = 0L,
)
