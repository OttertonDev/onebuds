package com.ottertondev.onebuds.protocol

/** A partial or complete view of the buds, as parsed from a status payload. */
data class BudsStatus(
    val leftBattery: Int? = null,
    val rightBattery: Int? = null,
    val caseBattery: Int? = null,
    val leftCharging: Boolean? = null,
    val rightCharging: Boolean? = null,
    val caseCharging: Boolean? = null,
    val leftWorn: Boolean? = null,
    val rightWorn: Boolean? = null,
    val leftPlacement: BudsPlacement? = null,
    val rightPlacement: BudsPlacement? = null,
    val noiseMode: NoiseMode? = null,
    val ambientVolume: Int? = null,
    val ancLevel: Int? = null,
    val conversationDetection: Boolean? = null,
) {
    /**
     * Merges a partial update over this status. Battery and mode fields keep
     * known values when the update does not carry them; charging is live state
     * and is always taken from the update, so an absent or stale charging byte
     * clears the glyph instead of keeping an old true.
     */
    fun merge(other: BudsStatus): BudsStatus = BudsStatus(
        leftBattery = other.leftBattery ?: leftBattery,
        rightBattery = other.rightBattery ?: rightBattery,
        caseBattery = other.caseBattery ?: caseBattery,
        leftCharging = other.leftCharging,
        rightCharging = other.rightCharging,
        caseCharging = other.caseCharging,
        leftWorn = other.leftWorn ?: leftWorn,
        rightWorn = other.rightWorn ?: rightWorn,
        leftPlacement = other.leftPlacement ?: leftPlacement,
        rightPlacement = other.rightPlacement ?: rightPlacement,
        noiseMode = other.noiseMode ?: noiseMode,
        ambientVolume = other.ambientVolume ?: ambientVolume,
        ancLevel = other.ancLevel ?: ancLevel,
        conversationDetection = other.conversationDetection ?: conversationDetection,
    )
}
