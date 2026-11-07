package dev.remopad.hid

/**
 * Turns recognized text into keyboard reports.
 *
 * Latin letters, digits, and common punctuation become Usage Page 0x07 key
 * taps on the US keyboard positions already in [HidUsage]. Anything else
 * (including Chinese) is sent as a Windows Alt+hex sequence: hold Left Alt,
 * keypad '+', then the code point in hex, then release Alt. That types the
 * character only if the host has Unicode hex entry enabled; the app still
 * shows the recognized string either way.
 */
object HidTextEncoder {
    data class Frame(val modifiers: Int, val usage: Int?)

    data class Plan(
        val frames: List<Frame>,
        val needsUnicodeHex: Boolean,
    )

    fun plan(text: String): Plan {
        val frames = mutableListOf<Frame>()
        var unicode = false
        text.take(80).forEach { ch ->
            val tap = latin(ch)
            if (tap != null) {
                frames += Frame(tap.first, tap.second)
                frames += Frame(0, null)
            } else if (ch != '\r') {
                unicode = true
                frames += unicodeHex(ch.code)
            }
        }
        frames += Frame(0, HidUsage.KEYBOARD_ENTER)
        frames += Frame(0, null)
        return Plan(frames, unicode)
    }

    private fun latin(ch: Char): Pair<Int, Int>? {
        if (ch in 'a'..'z') return 0 to HidUsage.keyboardLetter(ch)
        if (ch in 'A'..'Z') return KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardLetter(ch)
        if (ch in '0'..'9') return 0 to HidUsage.keyboardDigit(ch.digitToInt())
        return when (ch) {
            ' ' -> 0 to HidUsage.KEYBOARD_SPACE
            '\n' -> 0 to HidUsage.KEYBOARD_ENTER
            '\t' -> 0 to HidUsage.KEYBOARD_TAB
            '-' -> 0 to HidUsage.KEYBOARD_MINUS
            '_' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_MINUS
            '=' -> 0 to HidUsage.KEYBOARD_EQUAL
            '+' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_EQUAL
            '[' -> 0 to HidUsage.KEYBOARD_LEFT_BRACKET
            '{' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_LEFT_BRACKET
            ']' -> 0 to HidUsage.KEYBOARD_RIGHT_BRACKET
            '}' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_RIGHT_BRACKET
            '\\' -> 0 to HidUsage.KEYBOARD_BACKSLASH
            '|' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_BACKSLASH
            ';' -> 0 to HidUsage.KEYBOARD_SEMICOLON
            ':' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_SEMICOLON
            '\'' -> 0 to HidUsage.KEYBOARD_APOSTROPHE
            '"' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_APOSTROPHE
            ',' -> 0 to HidUsage.KEYBOARD_COMMA
            '<' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_COMMA
            '.' -> 0 to HidUsage.KEYBOARD_PERIOD
            '>' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_PERIOD
            '/' -> 0 to HidUsage.KEYBOARD_SLASH
            '?' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_SLASH
            '`' -> 0 to HidUsage.KEYBOARD_GRAVE
            '~' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.KEYBOARD_GRAVE
            '!' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(1)
            '@' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(2)
            '#' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(3)
            '$' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(4)
            '%' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(5)
            '^' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(6)
            '&' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(7)
            '*' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(8)
            '(' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(9)
            ')' -> KeyboardReportEncoder.LEFT_SHIFT to HidUsage.keyboardDigit(0)
            else -> null
        }
    }

    private fun unicodeHex(codePoint: Int): List<Frame> {
        val hex = codePoint.toString(16)
        val frames = mutableListOf<Frame>()
        val alt = KeyboardReportEncoder.LEFT_ALT
        frames += Frame(alt, null)
        frames += Frame(alt, NUMPAD_PLUS)
        frames += Frame(alt, null)
        hex.forEach { digit ->
            frames += Frame(alt, hexUsage(digit))
            frames += Frame(alt, null)
        }
        frames += Frame(0, null)
        return frames
    }

    private fun hexUsage(digit: Char): Int = when (digit) {
        '0' -> 0x62
        in '1'..'9' -> 0x59 + (digit - '1')
        in 'a'..'f' -> HidUsage.keyboardLetter(digit)
        else -> HidUsage.KEYBOARD_SPACE
    }

    private const val NUMPAD_PLUS: Int = 0x57
}
