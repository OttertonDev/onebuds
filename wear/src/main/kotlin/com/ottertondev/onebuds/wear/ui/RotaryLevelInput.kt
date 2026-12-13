package com.ottertondev.onebuds.wear.ui

import kotlin.math.abs

/**
 * Routes generic-motion ACTION_SCROLL events to the visible level screen.
 *
 * Compose only turns ACTION_SCROLL into RotaryScrollEvent when the event comes
 * from a rotary-encoder source. Some watches (Xiaomi Watch 2 Pro) report the
 * crown as generic motion instead, so the activity offers those deltas here.
 */
internal object RotaryLevelInput {
    @Volatile
    private var handler: ((Float) -> Boolean)? = null

    fun register(listener: ((Float) -> Boolean)?) {
        handler = listener
    }

    fun dispatch(scrollPixels: Float): Boolean = handler?.invoke(scrollPixels) ?: false
}

/**
 * Turns rotary travel into whole level steps.
 *
 * The level ring is deliberately less sensitive than a scroll wheel: [stepSize]
 * is the travel one step needs, and [jitterClamp] swallows the tiny
 * back-and-forth deltas a crown emits between detents. Leftover travel is kept,
 * so slow rotation still adds up instead of being discarded.
 */
internal class RotaryStepAccumulator(
    private val stepSize: Float,
    private val jitterClamp: Float = 0f,
) {
    private var accumulated = 0f

    /** Returns the signed number of whole steps crossed by this delta. */
    fun add(delta: Float): Int {
        if (stepSize <= 0f || abs(delta) < jitterClamp) return 0
        accumulated += delta
        var steps = 0
        while (accumulated >= stepSize) {
            accumulated -= stepSize
            steps++
        }
        while (accumulated <= -stepSize) {
            accumulated += stepSize
            steps--
        }
        return steps
    }

    fun reset() {
        accumulated = 0f
    }
}