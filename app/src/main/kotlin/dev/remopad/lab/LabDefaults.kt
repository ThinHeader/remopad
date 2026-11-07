package dev.remopad.lab

/**
 * Assumptions for this lab. An exact television, box, or handset model is
 * not required to build, install, or pair.
 *
 * Change [REMOTE_HOST_NOTE] when a set's Bluetooth screen uses different
 * words. Change SDP names in [dev.remopad.lab.hid.HidIdentity]. Leave both
 * free of trademarks unless a pairing experiment specifically needs a label.
 */
object LabDefaults {
    /** Family under test. Not a certification claim. */
    const val HOST_FAMILY: String = "Xiaomi / Redmi television or set-top box"

    /** Exact model was not provided. Pairing does not wait on it. */
    const val HOST_MODEL: String = "TBD"

    /** Handset floor. minSdk is 28. Any mainstream phone with the HID Device profile. */
    const val TEST_PHONE: String = "Android 9 or newer mainstream handset"

    /** Transport for this lab. Infrared is not implemented. */
    const val TRANSPORT: String = "Bluetooth HID only"

    const val INFRARED: String = "out of scope"

    /**
     * Extra line on the Remote pairing card. This is UX guidance for the
     * common Xiaomi/Redmi remote, not a requirement that the set be a
     * particular model. The television's own menu wins when it differs.
     */
    const val REMOTE_HOST_NOTE: String =
        "Exact model is not required. On many Xiaomi and Redmi remotes, hold Home and Menu together for about 5 seconds to open pairing. Follow the on-screen steps if they differ."

    /**
     * Extra line on the Keyboard pairing card. Keyboard mode is a standard
     * HID keyboard for a television, a set-top box, or a Windows or Mac
     * computer. It does not depend on a Xiaomi model.
     */
    const val KEYBOARD_HOST_NOTE: String =
        "No specific host model is required. Pair it the way that host pairs any Bluetooth keyboard."
}
