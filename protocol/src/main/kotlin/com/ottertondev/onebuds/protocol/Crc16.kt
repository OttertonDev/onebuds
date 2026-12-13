package com.ottertondev.onebuds.protocol

/**
 * CRC-16/XMODEM: init 0x0000, polynomial 0x1021, no input or output
 * reflection, no final xor.
 *
 * The zero init follows the direction of BudBuddy's `SppPacketEncoder`, which
 * also starts at 0x0000. BudBuddy's recurrence is bit-reflected; this file is
 * our own independent, non-reflected 0x1021 implementation.
 */
object Crc16 {

    private const val POLYNOMIAL = 0x1021
    private const val INITIAL = 0x0000

    fun compute(bytes: ByteArray, from: Int = 0, until: Int = bytes.size): Int {
        var crc = INITIAL
        for (i in from until until) {
            crc = crc xor ((bytes[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) {
                    ((crc shl 1) xor POLYNOMIAL) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc and 0xFFFF
    }
}
