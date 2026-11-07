package dev.remopad.hid

/**
 * Report descriptor for a remote with two top-level application collections.
 *
 * Written against the HID short-item format (Device Class Definition for HID
 * 1.11, section 6.2.2) and the usage pages in [HidUsage.SOURCE]. This is an
 * original layout, not a copy of another remote project.
 *
 * Report ID 1 — Keyboard (usage page 0x07), 8-byte input, boot-compatible
 * field order because that is what the items describe:
 *   modifier (8 bits), reserved constant (8 bits), six usage slots (8 bits each).
 *   A 1-byte LED output is included so a host can SET_REPORT caps-lock style
 *   output without a malformed descriptor. RemoPad ignores that output.
 *
 * Report ID 2 — Consumer Control (usage page 0x0C), one 16-bit array slot.
 *   Logical and usage maximum are 0x03FF, which covers Volume Increment
 *   (0x00E9), Volume Decrement (0x00EA), AC Home (0x0223), AC Back (0x0224),
 *   and Power (0x0030). A press sends the usage id, little-endian. A release
 *   sends 0. An array (instead of a bitmap) keeps 16-bit usages such as
 *   AC Home addressable without a bit assigned per usage.
 *
 * If a television ignores the array form, the next experiment is a bitmap
 * consumer collection. Do that as a descriptor change plus a matching encoder
 * change, then re-test. Do not claim either layout is Xiaomi-specific.
 *
 * Android rejects an SDP descriptor larger than 2048 bytes. This one is far
 * smaller; [BYTES] is checked in unit tests.
 *
 * Remote mode registers this descriptor. Keyboard mode registers
 * [KeyboardReportDescriptor] instead: one keyboard collection, no consumer
 * page, so a television, set-top box, or computer sees an ordinary keyboard.
 */
object HidReportDescriptor {
    const val MAX_SDP_BYTES: Int = 2048

    val BYTES: ByteArray = bytes(
        // ---- Report ID 1: Keyboard ----
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x06, // Usage (Keyboard)
        0xA1, 0x01, // Collection (Application)
        0x85, 0x01, //   Report ID (1)
        0x05, 0x07, //   Usage Page (Keyboard)
        0x19, 0xE0, //   Usage Minimum (224, Left Control)
        0x29, 0xE7, //   Usage Maximum (231, Right GUI)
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
        0x81, 0x00, //   Input (Data, Array) — six key slots
        0x05, 0x08, //   Usage Page (LEDs)
        0x19, 0x01, //   Usage Minimum (Num Lock)
        0x29, 0x05, //   Usage Maximum (Kana)
        0x95, 0x05, //   Report Count (5)
        0x75, 0x01, //   Report Size (1)
        0x91, 0x02, //   Output (Data, Variable, Absolute)
        0x95, 0x01, //   Report Count (1)
        0x75, 0x03, //   Report Size (3)
        0x91, 0x01, //   Output (Constant) — LED padding
        0xC0, // End Collection

        // ---- Report ID 2: Consumer Control ----
        0x05, 0x0C, // Usage Page (Consumer)
        0x09, 0x01, // Usage (Consumer Control)
        0xA1, 0x01, // Collection (Application)
        0x85, 0x02, //   Report ID (2)
        0x15, 0x00, //   Logical Minimum (0)
        0x26, 0xFF, 0x03, // Logical Maximum (0x03FF)
        0x19, 0x00, //   Usage Minimum (0)
        0x2A, 0xFF, 0x03, // Usage Maximum (0x03FF)
        0x75, 0x10, //   Report Size (16)
        0x95, 0x01, //   Report Count (1)
        0x81, 0x00, //   Input (Data, Array)
        0xC0, // End Collection
    )

    init {
        check(BYTES.size <= MAX_SDP_BYTES) {
            "HID report descriptor is ${BYTES.size} bytes; the platform limit is $MAX_SDP_BYTES"
        }
    }

    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { index -> values[index].toByte() }
}
