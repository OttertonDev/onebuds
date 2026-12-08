package com.ottertondev.onebuds.protocol

/**
 * CRC-16/CCITT-FALSE: init 0xFFFF, polynomial 0x1021, no input or output
 * reflection, no final xor.
 */
object Crc16 {

    private const val POLYNOMIAL = 0x1021
    private const val INITIAL = 0xFFFF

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
