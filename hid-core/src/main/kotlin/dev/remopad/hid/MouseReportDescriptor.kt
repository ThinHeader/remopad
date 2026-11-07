package dev.remopad.hid

/**
 * Boot-style mouse descriptor for [HidMode.TRACKPAD].
 *
 * One application collection. Buttons are absolute bits on the Button page
 * (0x09), usages 1–3 (left, right, middle). X, Y, and Wheel are relative
 * Generic Desktop usages 0x30, 0x31, and 0x38, each a signed byte
 * (−127…127). There is no Report ID item, so [MouseReportEncoder.REPORT_ID]
 * is 0.
 *
 * This is the ordinary HID mouse a television, set-top box, or computer
 * already accepts. It is not a vendor trackpad protocol.
 */
object MouseReportDescriptor {
    val BYTES: ByteArray = bytes(
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x02, // Usage (Mouse)
        0xA1, 0x01, // Collection (Application)
        0x09, 0x01, //   Usage (Pointer)
        0xA1, 0x00, //   Collection (Physical)
        0x05, 0x09, //     Usage Page (Button)
        0x19, 0x01, //     Usage Minimum (Button 1)
        0x29, 0x03, //     Usage Maximum (Button 3)
        0x15, 0x00, //     Logical Minimum (0)
        0x25, 0x01, //     Logical Maximum (1)
        0x95, 0x03, //     Report Count (3)
        0x75, 0x01, //     Report Size (1)
        0x81, 0x02, //     Input (Data, Variable, Absolute)
        0x95, 0x01, //     Report Count (1)
        0x75, 0x05, //     Report Size (5)
        0x81, 0x01, //     Input (Constant) — pad to a byte
        0x05, 0x01, //     Usage Page (Generic Desktop)
        0x09, 0x30, //     Usage (X)
        0x09, 0x31, //     Usage (Y)
        0x09, 0x38, //     Usage (Wheel)
        0x15, 0x81, //     Logical Minimum (−127)
        0x25, 0x7F, //     Logical Maximum (127)
        0x75, 0x08, //     Report Size (8)
        0x95, 0x03, //     Report Count (3)
        0x81, 0x06, //     Input (Data, Variable, Relative)
        0xC0, //         End Collection
        0xC0, //       End Collection
    )

    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { index -> values[index].toByte() }

    init {
        check(BYTES.size <= HidReportDescriptor.MAX_SDP_BYTES)
    }
}
