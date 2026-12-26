package com.ottertondev.onebuds.wear.ui

import com.ottertondev.onebuds.protocol.BudsPlacement
import com.ottertondev.onebuds.protocol.BudsStatus

/** How one bud's battery gauge is drawn for the current placement. */
internal enum class BudVisibility {
    /** Worn, out of the case, in the open case, disconnected or unknown: draw normally. */
    NORMAL,

    /** In the closed case: do not draw the bud at all. */
    HIDDEN,
}

internal enum class BatteryGaugeSide { LEFT, RIGHT, CASE }

internal data class BatteryGaugeSpec(
    val side: BatteryGaugeSide,
    val percent: Int?,
    val usesCaseIcon: Boolean,
    val charging: Boolean = false,
)

internal data class PlacementPresentation(
    val left: BudVisibility,
    val right: BudVisibility,
    val showCaseBattery: Boolean,
    val asleep: Boolean,
    val oneBudWorn: Boolean,
    val bothWorn: Boolean,
)/**
 * Turns the parsed placement nibbles into the watch's display rules:
 *
 * - a bud in the closed case is hidden entirely;
 * - a bud in the open case keeps its left/right bud icon at full opacity;
 * - worn, idle (out) and disconnected buds are normal;
 * - the case battery is only shown while the case is open or a bud is inside;
 * - both buds in the closed case is the asleep state, not the full controller;
 * - missing or unknown placement shows everything and never guesses.
 */
internal fun placementPresentation(status: BudsStatus?): PlacementPresentation {
    val leftPlacement = status?.leftPlacement
    val rightPlacement = status?.rightPlacement
    val asleep = leftPlacement == BudsPlacement.CLOSED_CASE &&
        rightPlacement == BudsPlacement.CLOSED_CASE
    val known = leftPlacement.isKnown() && rightPlacement.isKnown()

    return PlacementPresentation(
        left = visibilityOf(leftPlacement),
        right = visibilityOf(rightPlacement),
        showCaseBattery = !asleep &&
            (!known || leftPlacement.insideCase() || rightPlacement.insideCase()),
        asleep = asleep,
        oneBudWorn = known &&
            ((leftPlacement == BudsPlacement.WEARING) != (rightPlacement == BudsPlacement.WEARING)),
        bothWorn = leftPlacement == BudsPlacement.WEARING &&
            rightPlacement == BudsPlacement.WEARING,
    )
}
/** The exact gauges the battery row draws, in L / R / case order. */
internal fun batteryGauges(status: BudsStatus?): List<BatteryGaugeSpec> {
    val presentation = placementPresentation(status)
    val gauges = mutableListOf<BatteryGaugeSpec>()
    if (presentation.left != BudVisibility.HIDDEN) {
        gauges += BatteryGaugeSpec(
            side = BatteryGaugeSide.LEFT,
            percent = status?.leftBattery,
            usesCaseIcon = false,
            charging = status?.leftCharging == true,
        )
    }
    if (presentation.right != BudVisibility.HIDDEN) {
        gauges += BatteryGaugeSpec(
            side = BatteryGaugeSide.RIGHT,
            percent = status?.rightBattery,
            usesCaseIcon = false,
            charging = status?.rightCharging == true,
        )
    }
    if (presentation.showCaseBattery) {
        gauges += BatteryGaugeSpec(
            side = BatteryGaugeSide.CASE,
            percent = status?.caseBattery,
            usesCaseIcon = true,
            charging = status?.caseCharging == true,
        )
    }
    return gauges
}
private fun visibilityOf(placement: BudsPlacement?): BudVisibility = when (placement) {
    BudsPlacement.CLOSED_CASE -> BudVisibility.HIDDEN
    else -> BudVisibility.NORMAL
}

private fun BudsPlacement?.isKnown(): Boolean = this != null && this != BudsPlacement.UNKNOWN

private fun BudsPlacement?.insideCase(): Boolean =
    this == BudsPlacement.CASE || this == BudsPlacement.CLOSED_CASE
