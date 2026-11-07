package dev.remopad.hid

/**
 * Which HID profile the phone is publishing.
 *
 * Android allows one HID device registration at a time, and the report
 * descriptor is fixed until the app unregisters. The two modes are therefore
 * two registrations, not two devices at once.
 *
 * [REMOTE] is the primary profile for a Xiaomi or Redmi television.
 * [KEYBOARD] is a plain keyboard, and [TRACKPAD] is a plain mouse. Both are
 * for any host that already accepts that HID class: a television, a set-top
 * box, or a Windows or Mac computer.
 */
enum class HidMode {
    REMOTE,
    KEYBOARD,
    TRACKPAD,
}
