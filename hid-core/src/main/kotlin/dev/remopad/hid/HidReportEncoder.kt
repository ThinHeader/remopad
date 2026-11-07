package dev.remopad.hid

/**
 * Builds the payload passed to `BluetoothHidDevice.sendReport`.
 *
 * The report id is a separate argument of sendReport. [HidReport.data] does
 * not include it. A press is a non-zero report. A release is the same report
 * id with every byte zero. Volume usages are retrigger controls: the host is
 * expected to repeat while the press report stays asserted, so this encoder
 * does not synthesize extra repeats.
 */
object HidReportEncoder {
    const val KEYBOARD_REPORT_ID: Int = 1
    const val CONSUMER_REPORT_ID: Int = 2
    const val KEYBOARD_REPORT_LENGTH: Int = 8
    const val CONSUMER_REPORT_LENGTH: Int = 2

    /** Largest consumer usage the descriptor can express (0x03FF). */
    const val CONSUMER_USAGE_MAX: Int = 0x03FF

    fun reportFor(
        key: HidKey,
        pressed: Boolean,
        back: BackKeyStrategy = HidKeyMap.DEFAULT_BACK,
    ): HidReport = reportFor(HidKeyMap.resolve(key, back), pressed)

    fun reportFor(resolved: ResolvedUsage, pressed: Boolean): HidReport {
        return when (resolved.page) {
            UsagePage.KEYBOARD -> HidReport(
                id = KEYBOARD_REPORT_ID,
                data = if (pressed) keyboardPress(resolved.usage) else keyboardRelease(),
            )
            UsagePage.CONSUMER -> HidReport(
                id = CONSUMER_REPORT_ID,
                data = if (pressed) consumerPress(resolved.usage) else consumerRelease(),
            )
        }
    }

    /**
     * Boot-order keyboard input: modifiers, reserved, then the usage in the
     * first of six slots. Modifiers stay 0; arrow and Enter keys are not
     * modifiers.
     */
    fun keyboardPress(usage: Int): ByteArray {
        require(usage in 1..0xFF) { "Keyboard usage out of range: $usage" }
        val data = keyboardRelease()
        data[2] = usage.toByte()
        return data
    }

    fun keyboardRelease(): ByteArray = ByteArray(KEYBOARD_REPORT_LENGTH)

    /** One consumer usage, little-endian, matching the 16-bit array field. */
    fun consumerPress(usage: Int): ByteArray {
        require(usage in 1..CONSUMER_USAGE_MAX) { "Consumer usage out of range: $usage" }
        return byteArrayOf(
            (usage and 0xFF).toByte(),
            ((usage ushr 8) and 0xFF).toByte(),
        )
    }

    fun consumerRelease(): ByteArray = ByteArray(CONSUMER_REPORT_LENGTH)
}

data class HidReport(
    val id: Int,
    val data: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HidReport) return false
        return id == other.id && data.contentEquals(other.data)
    }

    override fun hashCode(): Int = 31 * id + data.contentHashCode()
}
