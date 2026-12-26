package com.ottertondev.onebuds.wear.ui

import com.ottertondev.onebuds.protocol.NoiseMode

/**
 * What one buds model can actually be asked to do.
 *
 * A null level range means the model does not expose that level control at all,
 * so the UI must hide it. These are capability facts, not wire values: the
 * step-to-byte mapping still has to be verified per firmware.
 */
data class BudsCapabilities(
    val supportsAdaptive: Boolean,
    val supportsConversationDetection: Boolean,
    val supportsCustomEqualizer: Boolean,
    val supportsEqPresets: Boolean,
    val ancLevels: IntRange?,
    val ambientLevels: IntRange?,
    val customEqLayout: CustomEqLayout? = null,
) {
    /** Confirmed custom EQ band layout, or null when the editor must be hidden. */
    val customEqEditor: CustomEqLayout?
        get() = customEqLayout?.takeIf { supportsCustomEqualizer }

    /** Mode pills to render, in the order the controller shows them. */
    val noiseModes: List<NoiseMode> = buildList {
        add(NoiseMode.OFF)
        add(NoiseMode.TRANSPARENT)
        add(NoiseMode.CANCELLING)
        if (supportsAdaptive) add(NoiseMode.ADAPTIVE)
    }
}
/**
 * Per-model capability table.
 *
 * Buds3 FE is the one model calibrated against the stock app: both level
 * sliders expose five steps and are treated as `0..4`. Regular Buds FE is
 * intentionally pill-only. The remaining values follow the conservative
 * BudBuddy table as direction and are not hardware-verified here.
 *
 * Confirmed custom EQ support is limited to Buds3 FE, Buds3 Pro and Buds4 Pro;
 * the confirmed 9-band 63 Hz..16 kHz layout (-10..+10) comes from BudBuddy's
 * single global table. Buds3/Buds4 base rows are not in the confirmed set, so
 * their editor stays hidden.
 *
 * Unknown is deliberately more conservative than BudBuddy's unknown row:
 * no Adaptive, no conversation detection, no custom EQ and no level sliders.
 */
enum class BudsModel(val capabilities: BudsCapabilities) {
    BUDS3_FE(BudsCapabilities(false, false, true, true, 0..4, 0..4, ConfirmedCustomEqLayout)),
    BUDS_FE(BudsCapabilities(false, false, false, false, null, null)),
    BUDS3_PRO(BudsCapabilities(true, true, true, true, 0..4, 0..2, ConfirmedCustomEqLayout)),
    BUDS4_PRO(BudsCapabilities(true, true, true, true, 0..4, 0..4, ConfirmedCustomEqLayout)),
    BUDS2_PRO(BudsCapabilities(false, true, false, true, null, 0..2)),
    BUDS2(BudsCapabilities(false, false, false, true, null, 0..2)),
    BUDS3(BudsCapabilities(false, false, false, true, null, null)),
    BUDS4(BudsCapabilities(false, false, false, true, null, null)),
    UNKNOWN(BudsCapabilities(false, false, false, false, null, null)),
    ;
    companion object {
        /**
         * The watch has no model report from the buds yet, so this uses the
         * Bluetooth name. A name that does not identify the model falls back to
         * the conservative [UNKNOWN] row.
         */
        fun from(record: DeviceRecord): BudsModel {
            val label = "${record.modelName.orEmpty()} ${record.name}".lowercase()
            return when {
                label.contains("buds3 fe") || label.contains("buds 3 fe") -> BUDS3_FE
                label.contains("buds fe") || label.contains("budsfe") -> BUDS_FE
                label.contains("buds3 pro") || label.contains("buds 3 pro") -> BUDS3_PRO
                label.contains("buds4 pro") || label.contains("buds 4 pro") -> BUDS4_PRO
                label.contains("buds2 pro") || label.contains("buds 2 pro") -> BUDS2_PRO
                label.contains("buds2") || label.contains("buds 2") -> BUDS2
                label.contains("buds3") || label.contains("buds 3") -> BUDS3
                label.contains("buds4") || label.contains("buds 4") -> BUDS4
                else -> UNKNOWN
            }
        }
    }
}