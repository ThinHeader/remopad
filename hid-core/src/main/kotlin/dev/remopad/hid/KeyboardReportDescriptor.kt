package dev.remopad.hid

/**
 * Keyboard-only report descriptor for [HidMode.KEYBOARD].
 *
 * One application collection, usage page 0x07 (Keyboard/Keypad), 8-byte
 * input in the order the items describe: modifier, reserved, six key slots.
 * There is no Report ID item. [KeyboardReportEncoder.REPORT_ID] is 0, which
 * is what `BluetoothHidDevice.sendReport` expects when the descriptor does
 * not declare an id. A 1-byte LED output is included so a host can send
 * Num Lock / Caps Lock output without a malformed descriptor. The app ignores
 * that output.
 *
 * This is the ordinary HID keyboard a television, set-top box, or desktop
 * already knows how to open. It does not include the consumer-control
 * collection used by remote mode, and it does not use a vendor usage page.
 *
 * Logical maximum 255 covers letters (0x04–0x1D), Enter (0x28), Backspace
 * (0x2A), Space (0x2C), and the arrow keys (0x4F–0x52).
 */
object KeyboardReportDescriptor {
    val BYTES: ByteArray = bytes(
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x06, // Usage (Keyboard)
        0xA1, 0x01, // Collection (Application)
        0x05, 0x07, //   Usage Page (Keyboard)
        0x19, 0xE0, //   Usage Minimum (Left Control)
        0x29, 0xE7, //   Usage Maximum (Right GUI)
        0x15, 0x00, //   Logical Minimum (0)
        0x25, 0x01, //   Logical Maximum (1)
        0x75, 0x01, //   Report Size (1)
        0x95, 0x08, //   Report Count (8)
        0x81, 0x02, //   Input (Data, Variable, Absolute) — modifier byte
        0x95, 0x01, //   Report Count (1)
        0x75, 0x08, //   Report Size (8)
        0x81, 0x01, //   Input (Constant) — reserved byte
        0x95, 0x06, //   Report Count (6)
        0x75, 0x08, //   Report Size (8)
        0x15, 0x00, //   Logical Minimum (0)
        0x26, 0xFF, 0x00, // Logical Maximum (255)
        0x05, 0x07, //   Usage Page (Keyboard)
        0x19, 0x00, //   Usage Minimum (0)
        0x2A, 0xFF, 0x00, // Usage Maximum (255)
        0x81, 0x00, //   Input (Data, Array)
        0x05, 0x08, //   Usage Page (LEDs)
        0x19, 0x01, //   Usage Minimum (Num Lock)
        0x29, 0x05, //   Usage Maximum (Kana)
        0x95, 0x05, //   Report Count (5)
        0x75, 0x01, //   Report Size (1)
        0x91, 0x02, //   Output (Data, Variable, Absolute)
        0x95, 0x01, //   Report Count (1)
        0x75, 0x03, //   Report Size (3)
        0x91, 0x01, //   Output (Constant)
        0xC0, // End Collection
    )

    init {
        check(BYTES.size <= HidReportDescriptor.MAX_SDP_BYTES) {
            "Keyboard descriptor is ${BYTES.size} bytes"
        }
    }

    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { index -> values[index].toByte() }
}
