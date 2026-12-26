package com.ottertondev.onebuds.wear.ui

import androidx.activity.BackEventCompat
import com.ottertondev.onebuds.protocol.NoiseMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudsScreenLogicTest {

    @Test
    fun noiseModeLabelsMatchTheFrames() {
        assertEquals("Off", noiseModeLabel(NoiseMode.OFF))
        assertEquals("Ambient sound", noiseModeLabel(NoiseMode.TRANSPARENT))
        assertEquals("Active Noise cancelling mode", noiseModeLabel(NoiseMode.CANCELLING))
        assertEquals("Adaptive", noiseModeLabel(NoiseMode.ADAPTIVE))
        assertEquals("Noise control", noiseModeLabel(null))
    }

    @Test
    fun levelFractionMapsTheRangeToZeroToOne() {
        assertEquals(0f, levelFraction(null, 0..4), 0.0001f)
        assertEquals(0f, levelFraction(0, 0..4), 0.0001f)
        assertEquals(0.75f, levelFraction(3, 0..4), 0.0001f)
        assertEquals(1f, levelFraction(4, 0..4), 0.0001f)
        assertEquals(1f, levelFraction(9, 0..4), 0.0001f)
        assertEquals(0.5f, levelFraction(1, 0..2), 0.0001f)
    }

    @Test
    fun tickZonesSplitNormalAndMaxRanges() {
        assertEquals(TickZone.CURRENT, tickZone(3, 3, 5))
        assertEquals(TickZone.PAST_MAX, tickZone(3, 4, 5))
        assertEquals(TickZone.PAST_NORMAL, tickZone(2, 4, 5))
        assertEquals(TickZone.FUTURE, tickZone(4, 3, 5))
        assertEquals(TickZone.PAST_MAX, tickZone(1, 2, 3))
        assertEquals(TickZone.PAST_NORMAL, tickZone(0, 1, 3))
    }

    @Test
    fun samsungIsTreatedAsABezelWatchAndOthersAsCrown() {
        assertEquals(WatchInputKind.BEZEL, watchInputKind("Samsung"))
        assertEquals(WatchInputKind.BEZEL, watchInputKind("samsung"))
        assertEquals(WatchInputKind.CROWN, watchInputKind("Xiaomi"))
        assertEquals(WatchInputKind.CROWN, watchInputKind("Google"))
    }

    @Test
    fun cardRingStartsAtTheTopAndSweepsAntiClockwise() {
        assertEquals(0f, cardRingAngleFraction(270f), 0.0001f)
        assertEquals(0.25f, cardRingAngleFraction(180f), 0.0001f)
        assertEquals(0.5f, cardRingAngleFraction(90f), 0.0001f)
        assertEquals(0.75f, cardRingAngleFraction(0f), 0.0001f)
        assertEquals(0.99722f, cardRingAngleFraction(271f), 0.0001f)
        assertEquals(0f, cardRingAngleFraction(-90f), 0.0001f)
    }

    @Test
    fun gaugeRingStartsBottomLeftAndSweepsClockwiseWithABottomGap() {
        assertEquals(0f, gaugeAngleFraction(GaugeRingStartDegrees), 0.0001f)
        assertEquals(0.25f, gaugeAngleFraction(GaugeRingStartDegrees + GaugeRingSweepDegrees * 0.25f), 0.0001f)
        assertEquals(0.5f, gaugeAngleFraction(GaugeRingStartDegrees + GaugeRingSweepDegrees * 0.5f), 0.0001f)
        assertEquals(0.75f, gaugeAngleFraction(GaugeRingStartDegrees + GaugeRingSweepDegrees * 0.75f), 0.0001f)
        assertEquals(1f, gaugeAngleFraction(25.2f), 0.0001f)
        assertEquals(1f, gaugeAngleFraction(60f), 0.0001f)
        assertEquals(0f, gaugeAngleFraction(90f), 0.0001f)
        assertEquals(0f, gaugeAngleFraction(120f), 0.0001f)
    }

    @Test
    fun cardRingLevelsFollowTheTopStartAntiClockwise() {
        assertEquals(0, levelForArcFraction(cardRingAngleFraction(270f), 0..4))
        assertEquals(1, levelForArcFraction(cardRingAngleFraction(180f), 0..4))
        assertEquals(2, levelForArcFraction(cardRingAngleFraction(90f), 0..4))
        assertEquals(3, levelForArcFraction(cardRingAngleFraction(0f), 0..4))
        assertEquals(4, levelForArcFraction(cardRingAngleFraction(271f), 0..4))
    }

    @Test
    fun gaugeLevelsFollowTheGaugeAngles() {
        assertEquals(0, levelForArcFraction(gaugeAngleFraction(GaugeRingStartDegrees), 0..4))
        assertEquals(1, levelForArcFraction(gaugeAngleFraction(GaugeRingStartDegrees + GaugeRingSweepDegrees * 0.25f), 0..4))
        assertEquals(2, levelForArcFraction(gaugeAngleFraction(GaugeRingStartDegrees + GaugeRingSweepDegrees * 0.5f), 0..4))
        assertEquals(3, levelForArcFraction(gaugeAngleFraction(GaugeRingStartDegrees + GaugeRingSweepDegrees * 0.75f), 0..4))
        assertEquals(4, levelForArcFraction(gaugeAngleFraction(25.2f), 0..4))
        assertEquals(4, levelForArcFraction(gaugeAngleFraction(60f), 0..4))
        assertEquals(0, levelForArcFraction(gaugeAngleFraction(120f), 0..4))
    }

    @Test
    fun orangeIsTheLastTwoStepsOnBothModes() {
        assertFalse(isMaxZone(0, 0..4))
        assertFalse(isMaxZone(1, 0..4))
        assertFalse(isMaxZone(2, 0..4))
        assertTrue(isMaxZone(3, 0..4))
        assertTrue(isMaxZone(4, 0..4))
        assertEquals(3, maxZoneStart(0..4))
        assertEquals(1, maxZoneStart(0..2))
        assertFalse(isMaxZone(null, 0..4))
    }

    @Test
    fun levelZeroShowsABlueDotAtEachRingStart() {
        assertEquals(270f, CardRingStartDegrees, 0.0001f)
        assertEquals(154.6f, GaugeRingStartDegrees, 0.0001f)
        assertEquals(3.6f, LevelZeroDotSweepDegrees, 0.0001f)
        assertEquals(0.01f, LevelZeroDotSweepDegrees / 360f, 0.0001f)
    }

    @Test
    fun levelForArcFractionSnapsToTheNearestStep() {
        assertEquals(0, levelForArcFraction(0f, 0..4))
        assertEquals(1, levelForArcFraction(0.24f, 0..4))
        assertEquals(2, levelForArcFraction(0.5f, 0..4))
        assertEquals(3, levelForArcFraction(0.76f, 0..4))
        assertEquals(4, levelForArcFraction(1f, 0..4))
        assertEquals(1, levelForArcFraction(0.5f, 0..2))
    }
    @Test
    fun sheetEasedClampsToZeroAndOne() {
        assertEquals(0f, sheetEased(-0.5f), 0.0001f)
        assertEquals(1f, sheetEased(1.5f), 0.0001f)
        assertEquals(0f, sheetEased(0f), 0.0001f)
        assertEquals(1f, sheetEased(1f), 0.0001f)
    }

    @Test
    fun sheetScaleAndAlphaShareTheEnterCurve() {
        assertEquals(SheetEnterScale, sheetLerp(SheetEnterScale, 1f, sheetEased(0f)), 0.0001f)
        assertEquals(1f, sheetLerp(SheetEnterScale, 1f, sheetEased(1f)), 0.0001f)
        assertEquals(0f, sheetLerp(0f, 1f, sheetEased(0f)), 0.0001f)
        assertEquals(1f, sheetLerp(0f, 1f, sheetEased(1f)), 0.0001f)
    }

    @Test
    fun rightEdgeBackProgressIsInvertedForLeftwardSheet() {
        assertEquals(0.25f, backProgress(BackEventCompat(0f, 0f, 0.75f, BackEventCompat.EDGE_RIGHT)), 0.0001f)
        assertEquals(0.75f, backProgress(BackEventCompat(0f, 0f, 0.75f, BackEventCompat.EDGE_LEFT)), 0.0001f)
        assertEquals(0.75f, backProgress(BackEventCompat(0f, 0f, 0.75f, BackEventCompat.EDGE_NONE)), 0.0001f)
    }

}