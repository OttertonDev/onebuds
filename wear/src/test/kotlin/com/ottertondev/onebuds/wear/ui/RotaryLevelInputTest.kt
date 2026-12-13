package com.ottertondev.onebuds.wear.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RotaryLevelInputTest {

    @Test
    fun oneStepNeedsTheDoubledTravel() {
        val accumulator = RotaryStepAccumulator(stepSize = 80f, jitterClamp = 0.5f)
        assertEquals(0, accumulator.add(40f))
        assertEquals(0, accumulator.add(39f))
        assertEquals(1, accumulator.add(1f))
    }

    @Test
    fun jitterBelowTheClampIsIgnored() {
        val accumulator = RotaryStepAccumulator(stepSize = 80f, jitterClamp = 2f)
        assertEquals(0, accumulator.add(1.9f))
        assertEquals(0, accumulator.add(-1.9f))
        assertEquals(0, accumulator.add(1.9f))
    }

    @Test
    fun reversalKeepsLeftoverTravel() {
        val accumulator = RotaryStepAccumulator(stepSize = 80f)
        assertEquals(0, accumulator.add(60f))
        assertEquals(0, accumulator.add(-120f))
        assertEquals(-1, accumulator.add(-20f))
    }

    @Test
    fun resetDropsLeftoverTravel() {
        val accumulator = RotaryStepAccumulator(stepSize = 80f)
        assertEquals(0, accumulator.add(60f))
        accumulator.reset()
        assertEquals(0, accumulator.add(60f))
    }
}