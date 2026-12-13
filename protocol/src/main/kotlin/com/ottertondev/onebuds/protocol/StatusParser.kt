package com.ottertondev.onebuds.protocol

/**
 * Reads status fields out of a status payload.
 *
 * Battery and placement offsets are cross-checked against BudBuddy's
 * `BudsPacketParser.kt` (BenEgeDeniz/BudBuddy, GPLv3; see the app's upstream
 * attribution). `0x60` carries its battery block at offsets 1/2/6 with
 * placement at 5 when the payload is longer than 6 bytes; `0x61` carries it at
 * 2/3/7 with placement at 6 when the payload is longer than 7 bytes.
 *
 * Placement is packed as nibbles: high nibble left, low nibble right, with
 * `0` disconnected, `1` wearing, `2` idle, `3` in case and `4` closed case.
 * Any other nibble is unknown. Case battery is only reported while one of those
 * nibbles says a bud is in the case.
 */
object StatusParser {

    private const val PLACEMENT_DISCONNECTED = 0
    private const val PLACEMENT_WEARING = 1
    private const val PLACEMENT_IDLE = 2
    private const val PLACEMENT_CASE = 3
    private const val PLACEMENT_CLOSED_CASE = 4

    fun parse(message: SppMessage): BudsStatus? = when (message.id) {
        MessageIds.EXTENDED_STATUS -> parseExtended(message.payload)
        MessageIds.EXTENDED_STATUS_LEGACY -> parseLegacyExtended(message.payload)
        MessageIds.NOISE_CONTROL_CHANGED -> parseNoiseControlChanged(message.payload)
        else -> null
    }

    fun parseExtended(payload: ByteArray): BudsStatus {
        val hasBatteryBlock = payload.size > 7
        val placement = if (hasBatteryBlock) byteAt(payload, 6) else null

        return BudsStatus(
            leftBattery = if (hasBatteryBlock) batteryAt(payload, 2) else null,
            rightBattery = if (hasBatteryBlock) batteryAt(payload, 3) else null,
            caseBattery = if (hasBatteryBlock && isInCase(placement)) {
                caseBatteryAt(payload, 7)
            } else {
                null
            },
            leftWorn = wornAt(placement, left = true),
            rightWorn = wornAt(placement, left = false),
            leftPlacement = placementAt(placement, left = true),
            rightPlacement = placementAt(placement, left = false),
            noiseMode = byteAt(payload, 12)?.let { NoiseMode.fromWire(it) },
            ambientVolume = byteAt(payload, 23),
            ancLevel = byteAt(payload, 24),
            conversationDetection = byteAt(payload, 26)?.let { it != 0 },
        )
    }

    fun parseLegacyExtended(payload: ByteArray): BudsStatus {
        val hasBatteryBlock = payload.size > 6
        val placement = if (hasBatteryBlock) byteAt(payload, 5) else null

        return BudsStatus(
            leftBattery = if (hasBatteryBlock) batteryAt(payload, 1) else null,
            rightBattery = if (hasBatteryBlock) batteryAt(payload, 2) else null,
            caseBattery = if (hasBatteryBlock && isInCase(placement)) {
                caseBatteryAt(payload, 6)
            } else {
                null
            },
            leftWorn = wornAt(placement, left = true),
            rightWorn = wornAt(placement, left = false),
            leftPlacement = placementAt(placement, left = true),
            rightPlacement = placementAt(placement, left = false),
        )
    }

    fun parseNoiseControlChanged(payload: ByteArray): BudsStatus? {
        val mode = byteAt(payload, 0)?.let { NoiseMode.fromWire(it) } ?: return null
        return BudsStatus(noiseMode = mode)
    }

    private fun placementState(placement: Int?, left: Boolean): Int? =
        placement?.let { if (left) (it and 0xF0) shr 4 else it and 0x0F }

    private fun placementAt(placement: Int?, left: Boolean): BudsPlacement? =
        when (placementState(placement, left)) {
            null -> null
            PLACEMENT_DISCONNECTED -> BudsPlacement.DISCONNECTED
            PLACEMENT_WEARING -> BudsPlacement.WEARING
            PLACEMENT_IDLE -> BudsPlacement.IDLE
            PLACEMENT_CASE -> BudsPlacement.CASE
            PLACEMENT_CLOSED_CASE -> BudsPlacement.CLOSED_CASE
            else -> BudsPlacement.UNKNOWN
        }

    private fun wornAt(placement: Int?, left: Boolean): Boolean? =
        when (placementState(placement, left)) {
            null -> null
            PLACEMENT_WEARING -> true
            PLACEMENT_DISCONNECTED, PLACEMENT_IDLE, PLACEMENT_CASE, PLACEMENT_CLOSED_CASE -> false
            else -> null
        }

    private fun isInCase(placement: Int?): Boolean {
        val left = placementState(placement, left = true)
        val right = placementState(placement, left = false)
        return left == PLACEMENT_CASE || left == PLACEMENT_CLOSED_CASE ||
            right == PLACEMENT_CASE || right == PLACEMENT_CLOSED_CASE
    }

    private fun byteAt(payload: ByteArray, index: Int): Int? =
        if (index < payload.size) payload[index].toInt() and 0xFF else null

    private fun batteryAt(payload: ByteArray, index: Int): Int? =
        byteAt(payload, index)?.takeIf { it in 0..100 }

    private fun caseBatteryAt(payload: ByteArray, index: Int): Int? =
        batteryAt(payload, index)?.takeIf { it > 0 }
}
