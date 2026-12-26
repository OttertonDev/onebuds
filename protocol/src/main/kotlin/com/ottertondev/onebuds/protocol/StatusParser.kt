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
        val charging = extendedCharging(payload, placement)

        return BudsStatus(
            leftBattery = if (hasBatteryBlock) batteryAt(payload, 2) else null,
            rightBattery = if (hasBatteryBlock) batteryAt(payload, 3) else null,
            caseBattery = if (hasBatteryBlock && isInCase(placement)) {
                caseBatteryAt(payload, 7)
            } else {
                null
            },
            leftCharging = charging?.left,
            rightCharging = charging?.right,
            caseCharging = charging?.case,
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
        val charging = if (payload.size > 7) {
            chargingState(placement, byteAt(payload, 7) ?: 0)
        } else {
            null
        }

        return BudsStatus(
            leftBattery = if (hasBatteryBlock) batteryAt(payload, 1) else null,
            rightBattery = if (hasBatteryBlock) batteryAt(payload, 2) else null,
            caseBattery = if (hasBatteryBlock && isInCase(placement)) {
                caseBatteryAt(payload, 6)
            } else {
                null
            },
            leftCharging = charging?.left,
            rightCharging = charging?.right,
            caseCharging = charging?.case,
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

    private data class ChargingState(
        val left: Boolean,
        val right: Boolean,
        val case: Boolean,
    )

    /**
     * 0x61 charging follows BudBuddy's `BudsPacketParser.kt`: the byte offset
     * depends on the payload size (42 for 62 bytes, 43 for 44/64 bytes, 36 for
     * 37/41 bytes, and 43 as the fallback for payloads of at least 44 bytes).
     * A payload that has no charging byte leaves charging unknown.
     */
    private fun extendedCharging(payload: ByteArray, placement: Int?): ChargingState? {
        if (payload.size <= 7) return null
        val index = chargingIndexFor(payload.size) ?: return null
        if (payload.size <= index) return null
        return chargingState(placement, payload[index].toInt() and 0xFF)
    }

    internal fun chargingIndexFor(payloadSize: Int): Int? = when (payloadSize) {
        62 -> 42
        64, 44 -> 43
        41, 37 -> 36
        else -> if (payloadSize >= 44) 43 else null
    }

    private fun chargingState(placement: Int?, flags: Int): ChargingState {
        val leftInCase = inCase(placementState(placement, left = true))
        val rightInCase = inCase(placementState(placement, left = false))
        return ChargingState(
            left = leftInCase && ((flags and 0x10) == 0x10 || (flags and 0x01) == 0x01),
            right = rightInCase && ((flags and 0x04) == 0x04 || (flags and 0x02) == 0x02),
            case = (leftInCase || rightInCase) &&
                ((flags and 0x01) == 0x01 || (flags and 0x02) == 0x02),
        )
    }

    private fun inCase(state: Int?): Boolean =
        state == PLACEMENT_CASE || state == PLACEMENT_CLOSED_CASE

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
