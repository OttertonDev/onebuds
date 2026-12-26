package com.ottertondev.onebuds.wear.ui

import kotlin.math.roundToInt

/**
 * Custom equalizer band layout.
 *
 * BudBuddy's `CustomEqualizer` defines one 9-band table (63 Hz to 16 kHz) with
 * gains -10..+10, and the repo notes record the same 9-band layout for Buds3
 * FE. There is no per-model band layout in the evidence, so every confirmed
 * custom-EQ model uses this layout and the assumption is recorded in the
 * report.
 */
data class CustomEqLayout(
    val labels: List<String>,
    val minGain: Int,
    val maxGain: Int,
) {
    val bandCount: Int get() = labels.size

    fun clamp(gain: Int): Int = gain.coerceIn(minGain, maxGain)

    fun normalize(bands: List<Int>?): List<Int> =
        bands?.takeIf { it.size == bandCount }?.map(::clamp) ?: flat()

    fun flat(): List<Int> = List(bandCount) { 0 }
}

internal val ConfirmedCustomEqLayout = CustomEqLayout(
    labels = listOf("63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"),
    minGain = -10,
    maxGain = 10,
)

/** Band gain for a vertical touch position: top is max, bottom is min. */
internal fun gainForHeight(layout: CustomEqLayout, y: Float, height: Float): Int {
    if (height <= 0f) return layout.clamp(0)
    val t = (y / height).coerceIn(0f, 1f)
    val span = (layout.maxGain - layout.minGain).toFloat()
    return layout.clamp((layout.maxGain - t * span).roundToInt())
}

/** Vertical fraction (0 top .. 1 bottom) for a gain. */
internal fun fractionForGain(layout: CustomEqLayout, gain: Int): Float {
    val span = (layout.maxGain - layout.minGain).coerceAtLeast(1)
    return (layout.maxGain - layout.clamp(gain)).toFloat() / span
}
