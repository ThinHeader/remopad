package dev.remopad.hid

/**
 * Usage IDs from the public USB-IF HID Usage Tables.
 *
 * Source: HID Usage Tables, Document 1.22
 * (https://usb.org/sites/default/files/hut1_22.pdf).
 * - Keyboard/Keypad page 0x07, section 10
 * - Consumer page 0x0C, section 15
 *
 * These are standard usages for interoperability with a Bluetooth HID host.
 * They are not Xiaomi private codes. Nothing in this module sets a USB or
 * Bluetooth vendor id or product id; the Android HID API has no such field.
 */
object HidUsage {
    const val SOURCE: String =
        "USB HID Usage Tables 1.22, Keyboard/Keypad page 0x07 (section 10) " +
            "and Consumer page 0x0C (section 15)"

    const val PAGE_GENERIC_DESKTOP: Int = 0x01
    const val PAGE_KEYBOARD: Int = 0x07
    const val PAGE_LEDS: Int = 0x08
    const val PAGE_CONSUMER: Int = 0x0C

    /** Generic Desktop usage: Keyboard. Starts the keyboard application collection. */
    const val DESKTOP_KEYBOARD: Int = 0x06

    /** Consumer usage: Consumer Control. Starts the consumer application collection. */
    const val CONSUMER_CONTROL: Int = 0x01

    // Keyboard/Keypad page 0x07 (HUT 1.22 section 10).
    /** Keyboard Return (ENTER). Table row 0x28. */
    const val KEYBOARD_ENTER: Int = 0x28

    /** Keyboard ESCAPE. Table row 0x29. Alternate Back if a TV ignores AC Back. */
    const val KEYBOARD_ESCAPE: Int = 0x29

    /** Keyboard RightArrow. Table row 0x4F. */
    const val KEYBOARD_RIGHT: Int = 0x4F

    /** Keyboard LeftArrow. Table row 0x50. */
    const val KEYBOARD_LEFT: Int = 0x50

    /** Keyboard DownArrow. Table row 0x51. */
    const val KEYBOARD_DOWN: Int = 0x51

    /** Keyboard UpArrow. Table row 0x52. */
    const val KEYBOARD_UP: Int = 0x52

    /** Keyboard DELETE (Backspace). Table row 0x2A. */
    const val KEYBOARD_BACKSPACE: Int = 0x2A

    /** Keyboard Spacebar. Table row 0x2C. */
    const val KEYBOARD_SPACE: Int = 0x2C

    /** Keyboard Tab. Table row 0x2B. */
    const val KEYBOARD_TAB: Int = 0x2B

    /** Keyboard Caps Lock. Table row 0x39. The host toggles caps; this is not a local Shift latch. */
    const val KEYBOARD_CAPS_LOCK: Int = 0x39

    /** Keyboard ` and ~. Table row 0x35. */
    const val KEYBOARD_GRAVE: Int = 0x35

    /** Keyboard 1 and !. Table row 0x1E. 2–9 follow, then 0 at 0x27. */
    const val KEYBOARD_1: Int = 0x1E

    /** Keyboard 0 and ). Table row 0x27. */
    const val KEYBOARD_0: Int = 0x27

    /** Keyboard - and _. Table row 0x2D. */
    const val KEYBOARD_MINUS: Int = 0x2D

    /** Keyboard = and +. Table row 0x2E. */
    const val KEYBOARD_EQUAL: Int = 0x2E

    /** Keyboard [ and {. Table row 0x2F. */
    const val KEYBOARD_LEFT_BRACKET: Int = 0x2F

    /** Keyboard ] and }. Table row 0x30. */
    const val KEYBOARD_RIGHT_BRACKET: Int = 0x30

    /** Keyboard \\ and |. Table row 0x31. */
    const val KEYBOARD_BACKSLASH: Int = 0x31

    /** Keyboard ; and :. Table row 0x33. */
    const val KEYBOARD_SEMICOLON: Int = 0x33

    /** Keyboard ' and ". Table row 0x34. */
    const val KEYBOARD_APOSTROPHE: Int = 0x34

    /** Keyboard , and <. Table row 0x36. */
    const val KEYBOARD_COMMA: Int = 0x36

    /** Keyboard . and >. Table row 0x37. */
    const val KEYBOARD_PERIOD: Int = 0x37

    /** Keyboard / and ?. Table row 0x38. */
    const val KEYBOARD_SLASH: Int = 0x38

    /** Keyboard F1. Table row 0x3A. F2–F12 follow through 0x45. */
    const val KEYBOARD_F1: Int = 0x3A

    /** Keyboard F12. Table row 0x45. */
    const val KEYBOARD_F12: Int = 0x45

    /** Keyboard PrintScreen. Table row 0x46. */
    const val KEYBOARD_PRINT_SCREEN: Int = 0x46

    /** Keyboard Scroll Lock. Table row 0x47. */
    const val KEYBOARD_SCROLL_LOCK: Int = 0x47

    /** Keyboard Pause. Table row 0x48. */
    const val KEYBOARD_PAUSE: Int = 0x48

    /** Keyboard Insert. Table row 0x49. */
    const val KEYBOARD_INSERT: Int = 0x49

    /** Keyboard Home. Table row 0x4A. Not Consumer AC Home. */
    const val KEYBOARD_HOME: Int = 0x4A

    /** Keyboard PageUp. Table row 0x4B. */
    const val KEYBOARD_PAGE_UP: Int = 0x4B

    /** Keyboard Delete Forward. Table row 0x4C. Not Backspace. */
    const val KEYBOARD_DELETE: Int = 0x4C

    /** Keyboard End. Table row 0x4D. */
    const val KEYBOARD_END: Int = 0x4D

    /** Keyboard PageDown. Table row 0x4E. */
    const val KEYBOARD_PAGE_DOWN: Int = 0x4E

    /** Keyboard Application (the Menu key). Table row 0x65. */
    const val KEYBOARD_APPLICATION: Int = 0x65

    /** F1–F12. [index] is 1 through 12. */
    fun functionKey(index: Int): Int {
        require(index in 1..12) { "Function key out of range: $index" }
        return KEYBOARD_F1 + (index - 1)
    }

    /** Digit row 1–9 then 0. Not the keypad. */
    fun keyboardDigit(digit: Int): Int {
        require(digit in 0..9) { "Digit out of range: $digit" }
        return if (digit == 0) KEYBOARD_0 else KEYBOARD_1 + (digit - 1)
    }

    /**
     * Keyboard a and A. Table row 0x04. b/B through z/Z follow sequentially,
     * so z/Z is 0x1D. HID has one usage per letter; Shift is a modifier bit,
     * not a second usage.
     */
    const val KEYBOARD_A: Int = 0x04

    /** Keyboard z and Z. Table row 0x1D. */
    const val KEYBOARD_Z: Int = 0x1D

    /**
     * Usage for a Latin letter. [letter] may be upper or lower case; both map
     * to the same usage. Pair with the Left Shift modifier bit to ask the host
     * for a capital.
     */
    fun keyboardLetter(letter: Char): Int {
        val lower = letter.lowercaseChar()
        require(lower in 'a'..'z') { "Not a Latin letter: $letter" }
        return KEYBOARD_A + (lower.code - 'a'.code)
    }

    // Consumer page 0x0C (HUT 1.22 section 15).
    /**
     * Power, usage 0x30, control type OOC (on/off).
     * Declared so the stub button has a real usage. Whether a Xiaomi or Redmi
     * TV honors it is unconfirmed — see [dev.remopad.hid.MappingConfidence.TBD].
     */
    const val CONSUMER_POWER: Int = 0x0030

    /** Menu, usage 0x40. Not on the Phase 1 pad; the physical remote's Menu key is only mentioned in pairing help. */
    const val CONSUMER_MENU: Int = 0x0040

    /** Play/Pause, usage 0xCD. Not on the Phase 1 pad. */
    const val CONSUMER_PLAY_PAUSE: Int = 0x00CD

    /** Mute, usage 0xE2. Not on the Phase 1 pad. */
    const val CONSUMER_MUTE: Int = 0x00E2

    /** Volume Increment, usage 0xE9, control type RTC (retrigger while asserted). */
    const val CONSUMER_VOLUME_UP: Int = 0x00E9

    /** Volume Decrement, usage 0xEA, control type RTC. */
    const val CONSUMER_VOLUME_DOWN: Int = 0x00EA

    /** AC Home, usage 0x223. "Load the designated root of a hierarchical set of objects." */
    const val CONSUMER_AC_HOME: Int = 0x0223

    /** AC Back, usage 0x224. "Load the previous document." Default Back mapping. */
    const val CONSUMER_AC_BACK: Int = 0x0224
}
