package dev.remopad.hid

/**
 * 4-byte mouse reports for [HidMode.TRACKPAD].
 *
 * Byte 0: button bits. [LEFT] is bit 0 (Button 1), [RIGHT] is bit 1
 * (Button 2), [MIDDLE] is bit 2 (Button 3).
 * Bytes 1–3: X, Y, and wheel, each clamped to −127…127. Positive Y is down,
 * matching the HID mouse axis. Positive wheel is away from the user.
 */
object MouseReportEncoder {
    const val REPORT_ID: Int = 0
    const val REPORT_LENGTH: Int = 4
    const val LEFT: Int = 0x01
    const val RIGHT: Int = 0x02
    const val MIDDLE: Int = 0x04

    fun report(buttons: Int, dx: Int, dy: Int, wheel: Int): HidReport {
        require(buttons in 0..0x07) { "Button mask out of range: $buttons" }
        return HidReport(
            REPORT_ID,
            byteArrayOf(
                (buttons and 0x07).toByte(),
                dx.coerceIn(-127, 127).toByte(),
                dy.coerceIn(-127, 127).toByte(),
                wheel.coerceIn(-127, 127).toByte(),
            ),
        )
    }

    fun release(): HidReport = report(0, 0, 0, 0)
}
