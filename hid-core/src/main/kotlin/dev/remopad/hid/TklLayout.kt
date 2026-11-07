package dev.remopad.hid

/**
 * ANSI 87-key tenkeyless keyboard: the main block, Esc, the function row,
 * and the navigation cluster. No numeric keypad (usages 0x53–0x63 are absent).
 *
 * Widths are in key units. The function row and the rows that include the
 * nav cluster are [WIDTH_UNITS] wide so a landscape board can scale one unit
 * from the available width. The home row (Caps through Enter) is the 15-unit
 * main block only, which matches a physical TKL.
 *
 * Modifier keys set bits in the report's first byte. Every other key is one
 * Keyboard/Keypad usage from [HidUsage].
 */
object TklLayout {
    const val KEY_COUNT: Int = 87
    const val WIDTH_UNITS: Float = 18.5f
    const val MAIN_UNITS: Float = 15f
    private const val NAV_GAP: Float = 0.5f

    val rows: List<List<TklSlot>> = listOf(
        functionRow(),
        numberRow(),
        qRow(),
        aRow(),
        zRow(),
        bottomRow(),
    )

    fun keys(): List<TklKey> = rows.flatMap { row ->
        row.mapNotNull { slot -> (slot as? TklSlot.Key)?.key }
    }

    private fun functionRow(): List<TklSlot> = buildList {
        add(key("Esc", "Escape", 1f, HidUsage.KEYBOARD_ESCAPE))
        add(gap(1f))
        addAll((1..4).map { functionKey(it) })
        add(gap(NAV_GAP))
        addAll((5..8).map { functionKey(it) })
        add(gap(NAV_GAP))
        addAll((9..12).map { functionKey(it) })
        add(gap(NAV_GAP))
        add(key("PrtSc", "Print Screen", 1f, HidUsage.KEYBOARD_PRINT_SCREEN))
        add(key("ScrLk", "Scroll Lock", 1f, HidUsage.KEYBOARD_SCROLL_LOCK))
        add(key("Pause", "Pause", 1f, HidUsage.KEYBOARD_PAUSE))
    }

    private fun numberRow(): List<TklSlot> = buildList {
        add(key("`", "Grave", 1f, HidUsage.KEYBOARD_GRAVE))
        addAll((1..9).map { digit(it) })
        add(digit(0))
        add(key("-", "Minus", 1f, HidUsage.KEYBOARD_MINUS))
        add(key("=", "Equal", 1f, HidUsage.KEYBOARD_EQUAL))
        add(key("Bksp", "Backspace", 2f, HidUsage.KEYBOARD_BACKSPACE))
        add(gap(NAV_GAP))
        add(key("Ins", "Insert", 1f, HidUsage.KEYBOARD_INSERT))
        add(key("Home", "Home", 1f, HidUsage.KEYBOARD_HOME))
        add(key("PgUp", "Page Up", 1f, HidUsage.KEYBOARD_PAGE_UP))
    }

    private fun qRow(): List<TklSlot> = buildList {
        add(key("Tab", "Tab", 1.5f, HidUsage.KEYBOARD_TAB))
        addAll("qwertyuiop".map { letter(it) })
        add(key("[", "Left bracket", 1f, HidUsage.KEYBOARD_LEFT_BRACKET))
        add(key("]", "Right bracket", 1f, HidUsage.KEYBOARD_RIGHT_BRACKET))
        add(key("\\", "Backslash", 1.5f, HidUsage.KEYBOARD_BACKSLASH))
        add(gap(NAV_GAP))
        add(key("Del", "Delete", 1f, HidUsage.KEYBOARD_DELETE))
        add(key("End", "End", 1f, HidUsage.KEYBOARD_END))
        add(key("PgDn", "Page Down", 1f, HidUsage.KEYBOARD_PAGE_DOWN))
    }

    private fun aRow(): List<TklSlot> = buildList {
        add(key("Caps", "Caps Lock", 1.75f, HidUsage.KEYBOARD_CAPS_LOCK))
        addAll("asdfghjkl".map { letter(it) })
        add(key(";", "Semicolon", 1f, HidUsage.KEYBOARD_SEMICOLON))
        add(key("'", "Apostrophe", 1f, HidUsage.KEYBOARD_APOSTROPHE))
        add(key("Enter", "Enter", 2.25f, HidUsage.KEYBOARD_ENTER))
        add(gap(WIDTH_UNITS - MAIN_UNITS))
    }

    private fun zRow(): List<TklSlot> = buildList {
        add(modifier("Shift", "Left Shift", 2.25f, KeyboardReportEncoder.LEFT_SHIFT))
        addAll("zxcvbnm".map { letter(it) })
        add(key(",", "Comma", 1f, HidUsage.KEYBOARD_COMMA))
        add(key(".", "Period", 1f, HidUsage.KEYBOARD_PERIOD))
        add(key("/", "Slash", 1f, HidUsage.KEYBOARD_SLASH))
        add(modifier("Shift", "Right Shift", 2.75f, KeyboardReportEncoder.RIGHT_SHIFT))
        add(gap(NAV_GAP))
        add(gap(1f))
        add(key("↑", "Up", 1f, HidUsage.KEYBOARD_UP))
        add(gap(1f))
    }

    private fun bottomRow(): List<TklSlot> = buildList {
        add(modifier("Ctrl", "Left Control", 1.25f, KeyboardReportEncoder.LEFT_CTRL))
        add(modifier("Win", "Left GUI", 1.25f, KeyboardReportEncoder.LEFT_GUI))
        add(modifier("Alt", "Left Alt", 1.25f, KeyboardReportEncoder.LEFT_ALT))
        add(key("", "Space", 6.25f, HidUsage.KEYBOARD_SPACE))
        add(modifier("Alt", "Right Alt", 1.25f, KeyboardReportEncoder.RIGHT_ALT))
        add(modifier("Win", "Right GUI", 1.25f, KeyboardReportEncoder.RIGHT_GUI))
        add(key("Menu", "Menu", 1.25f, HidUsage.KEYBOARD_APPLICATION))
        add(modifier("Ctrl", "Right Control", 1.25f, KeyboardReportEncoder.RIGHT_CTRL))
        add(gap(NAV_GAP))
        add(key("←", "Left", 1f, HidUsage.KEYBOARD_LEFT))
        add(key("↓", "Down", 1f, HidUsage.KEYBOARD_DOWN))
        add(key("→", "Right", 1f, HidUsage.KEYBOARD_RIGHT))
    }

    private fun functionKey(index: Int) = key("F$index", "F$index", 1f, HidUsage.functionKey(index))

    private fun digit(value: Int) = key(value.toString(), value.toString(), 1f, HidUsage.keyboardDigit(value))

    private fun letter(ch: Char) = key(
        ch.uppercaseChar().toString(),
        ch.uppercaseChar().toString(),
        1f,
        HidUsage.keyboardLetter(ch),
    )

    private fun key(legend: String, spoken: String, width: Float, usage: Int) =
        TklSlot.Key(TklKey(legend, spoken, width, usage = usage))

    private fun modifier(legend: String, spoken: String, width: Float, mask: Int) =
        TklSlot.Key(TklKey(legend, spoken, width, modifierMask = mask))

    private fun gap(width: Float) = TklSlot.Gap(width)
}

sealed class TklSlot {
    data class Key(val key: TklKey) : TklSlot()
    data class Gap(val widthUnits: Float) : TklSlot()
}

data class TklKey(
    val legend: String,
    val spoken: String,
    val widthUnits: Float,
    val usage: Int = 0,
    val modifierMask: Int = 0,
) {
    val isModifier: Boolean get() = modifierMask != 0
}
