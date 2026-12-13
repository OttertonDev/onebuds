package com.ottertondev.onebuds.wear.ui

internal fun batteryText(percent: Int?, isCase: Boolean = false): String {
    val value = percent
        ?.takeIf { it in 0..100 }
        ?.let { if (isCase) it.takeIf { value -> value > 0 } else it }
    return value?.let { "$it%" } ?: "--"
}