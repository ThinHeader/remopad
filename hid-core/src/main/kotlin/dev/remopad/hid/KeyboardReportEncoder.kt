package dev.remopad.hid

/**
 * 8-byte keyboard reports for [HidMode.KEYBOARD].
 *
 * The modifier byte follows the descriptor's first field, usages 0xE0–0xE7:
 * bit 0 Left Control, bit 1 Left Shift (0xE1), bit 2 Left Alt, bit 3 Left GUI,
 * then the right-side equivalents. Letters do not have a separate capital
 * usage; the host applies Shift. An 87-key board holds those bits while the
 * finger is down. Caps Lock is its own usage, not a modifier bit.
 *
 * Report id is [REPORT_ID] because [KeyboardReportDescriptor] has no Report
 * ID item. Remote mode uses different ids on a different descriptor.
 */
object KeyboardReportEncoder {
    const val REPORT_ID: Int = 0

    /** Modifier byte bits. Usages 0xE0–0xE7 in the descriptor, not key-array slots. */
    const val LEFT_CTRL: Int = 0x01
    const val LEFT_SHIFT: Int = 0x02
    const val LEFT_ALT: Int = 0x04
    const val LEFT_GUI: Int = 0x08
    const val RIGHT_CTRL: Int = 0x10
    const val RIGHT_SHIFT: Int = 0x20
    const val RIGHT_ALT: Int = 0x40
    const val RIGHT_GUI: Int = 0x80

    /**
     * One keyboard report. [modifiers] is the bitmask above. [usage] is the
     * single non-modifier key, or null when only modifiers are held.
     * Releasing a letter while Shift is still down keeps the modifier bit.
     */
    fun report(modifiers: Int, usage: Int?): HidReport {
        require(modifiers in 0..0xFF) { "Modifier mask out of range: $modifiers" }
        if (usage != null) require(usage in 1..0xFF) { "Keyboard usage out of range: $usage" }
        val data = ByteArray(HidReportEncoder.KEYBOARD_REPORT_LENGTH)
        data[0] = modifiers.toByte()
        if (usage != null) data[2] = usage.toByte()
        return HidReport(REPORT_ID, data)
    }

    fun press(usage: Int, shift: Boolean): HidReport {
        return report(if (shift) LEFT_SHIFT else 0, usage)
    }

    fun release(): HidReport = report(0, null)
}
