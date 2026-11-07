package dev.remopad.hid

/**
 * One HID report descriptor for every RemoPad mode.
 *
 * Android's Bluetooth HID API can only publish a single SDP record at a
 * time. Switching records forces the host to forget the old descriptor.
 * Keyboard (report id 1), consumer control (report id 2), and mouse
 * (report id 3) therefore live in this one record, registered once as
 * "RemoPad". Changing the on-screen mode does not unregister.
 *
 * The keyboard and consumer collections are the remote descriptor.
 * The mouse collection matches [MouseReportDescriptor], plus report id 3.
 */
object CompositeReportDescriptor {
    const val MOUSE_REPORT_ID: Int = 3

    val BYTES: ByteArray = HidReportDescriptor.BYTES + mouseCollection()

    private fun mouseCollection(): ByteArray = byteArrayOf(
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x02, // Usage (Mouse)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), MOUSE_REPORT_ID.toByte(), // Report ID (3)
        0x09, 0x01, //   Usage (Pointer)
        0xA1.toByte(), 0x00, // Collection (Physical)
        0x05, 0x09, //     Usage Page (Button)
        0x19, 0x01, //     Usage Minimum (Button 1)
        0x29, 0x03, //     Usage Maximum (Button 3)
        0x15, 0x00, //     Logical Minimum (0)
        0x25, 0x01, //     Logical Maximum (1)
        0x95.toByte(), 0x03, // Report Count (3)
        0x75, 0x01, //     Report Size (1)
        0x81.toByte(), 0x02, // Input (Data, Variable, Absolute)
        0x95.toByte(), 0x01, // Report Count (1)
        0x75, 0x05, //     Report Size (5)
        0x81.toByte(), 0x01, // Input (Constant)
        0x05, 0x01, //     Usage Page (Generic Desktop)
        0x09, 0x30, //     Usage (X)
        0x09, 0x31, //     Usage (Y)
        0x09, 0x38, //     Usage (Wheel)
        0x15, 0x81.toByte(), // Logical Minimum (−127)
        0x25, 0x7F, //     Logical Maximum (127)
        0x75, 0x08, //     Report Size (8)
        0x95.toByte(), 0x03, // Report Count (3)
        0x81.toByte(), 0x06, // Input (Data, Variable, Relative)
        0xC0.toByte(),
        0xC0.toByte(),
    )

    init {
        check(BYTES.size <= HidReportDescriptor.MAX_SDP_BYTES) {
            "Composite HID descriptor is ${BYTES.size} bytes"
        }
    }
}
