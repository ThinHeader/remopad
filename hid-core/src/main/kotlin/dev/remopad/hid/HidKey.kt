package dev.remopad.hid

enum class UsagePage {
    KEYBOARD,
    CONSUMER,
}

enum class MappingConfidence {
    /** Published in the HID Usage Tables and used here as the primary mapping. */
    PUBLISHED,

    /** The usage is published, but Xiaomi/Redmi TV behavior is unconfirmed. */
    TBD,

    /** On the pad for layout parity. Does not send a HID report. */
    NOT_HID,
}

/**
 * One logical remote key and the usage this lab sends for it.
 *
 * [usage] is the primary mapping. [HidKeyMap.resolve] may substitute another
 * published usage for Back. It never invents a vendor-specific usage.
 */
enum class HidKey(
    val page: UsagePage,
    val usage: Int,
    val confidence: MappingConfidence,
    val label: String,
    val spoken: String,
    val hutName: String,
) {
    DPAD_UP(
        UsagePage.KEYBOARD,
        HidUsage.KEYBOARD_UP,
        MappingConfidence.PUBLISHED,
        "↑",
        "Up",
        "Keyboard UpArrow",
    ),
    DPAD_DOWN(
        UsagePage.KEYBOARD,
        HidUsage.KEYBOARD_DOWN,
        MappingConfidence.PUBLISHED,
        "↓",
        "Down",
        "Keyboard DownArrow",
    ),
    DPAD_LEFT(
        UsagePage.KEYBOARD,
        HidUsage.KEYBOARD_LEFT,
        MappingConfidence.PUBLISHED,
        "←",
        "Left",
        "Keyboard LeftArrow",
    ),
    DPAD_RIGHT(
        UsagePage.KEYBOARD,
        HidUsage.KEYBOARD_RIGHT,
        MappingConfidence.PUBLISHED,
        "→",
        "Right",
        "Keyboard RightArrow",
    ),
    OK(
        UsagePage.KEYBOARD,
        HidUsage.KEYBOARD_ENTER,
        MappingConfidence.PUBLISHED,
        "OK",
        "OK",
        "Keyboard Return (ENTER)",
    ),
    BACK(
        UsagePage.CONSUMER,
        HidUsage.CONSUMER_AC_BACK,
        MappingConfidence.PUBLISHED,
        "返回",
        "Back",
        "AC Back",
    ),
    HOME(
        UsagePage.CONSUMER,
        HidUsage.CONSUMER_AC_HOME,
        MappingConfidence.PUBLISHED,
        "主页",
        "Home",
        "AC Home",
    ),
    MENU(
        UsagePage.CONSUMER,
        HidUsage.CONSUMER_MENU,
        MappingConfidence.PUBLISHED,
        "菜单",
        "Menu",
        "Menu",
    ),
    VOLUME_UP(
        UsagePage.CONSUMER,
        HidUsage.CONSUMER_VOLUME_UP,
        MappingConfidence.PUBLISHED,
        "＋",
        "Volume up",
        "Volume Increment",
    ),
    VOLUME_DOWN(
        UsagePage.CONSUMER,
        HidUsage.CONSUMER_VOLUME_DOWN,
        MappingConfidence.PUBLISHED,
        "－",
        "Volume down",
        "Volume Decrement",
    ),
    POWER(
        UsagePage.CONSUMER,
        HidUsage.CONSUMER_POWER,
        MappingConfidence.PUBLISHED,
        "电源",
        "Power",
        "Power",
    ),
    VOICE(
        UsagePage.CONSUMER,
        usage = 0,
        MappingConfidence.NOT_HID,
        "语音",
        "Voice",
        "not a HID usage",
    ),
    DELETE(
        UsagePage.KEYBOARD,
        HidUsage.KEYBOARD_BACKSPACE,
        MappingConfidence.PUBLISHED,
        "删除",
        "Delete",
        "Keyboard DELETE (Backspace)",
    ),
    ENTER(
        UsagePage.KEYBOARD,
        HidUsage.KEYBOARD_ENTER,
        MappingConfidence.PUBLISHED,
        "回车",
        "Enter",
        "Keyboard Return (ENTER)",
    ),
    SPACE(
        UsagePage.KEYBOARD,
        HidUsage.KEYBOARD_SPACE,
        MappingConfidence.PUBLISHED,
        "空格",
        "Space",
        "Keyboard Spacebar",
    ),
}

enum class BackKeyStrategy {
    /** Consumer AC Back, usage 0x0224. Default. */
    CONSUMER_AC_BACK,

    /**
     * Keyboard Escape, usage 0x29.
     * Switch to this if a set-top box ignores AC Back. Do not send both in
     * one tap: hosts that honor both would step back twice.
     */
    KEYBOARD_ESCAPE,
}

data class ResolvedUsage(
    val page: UsagePage,
    val usage: Int,
)

object HidKeyMap {
    /**
     * Product default for Back. Change this one assignment after a TV test
     * shows that AC Back is ignored. Keyboard Escape is the documented alternate.
     */
    val DEFAULT_BACK: BackKeyStrategy = BackKeyStrategy.CONSUMER_AC_BACK

    fun resolve(
        key: HidKey,
        back: BackKeyStrategy = DEFAULT_BACK,
    ): ResolvedUsage {
        if (key == HidKey.BACK && back == BackKeyStrategy.KEYBOARD_ESCAPE) {
            return ResolvedUsage(UsagePage.KEYBOARD, HidUsage.KEYBOARD_ESCAPE)
        }
        return ResolvedUsage(key.page, key.usage)
    }
}
