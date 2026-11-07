package dev.remopad.hid

enum class RegistrationLabel {
    NOT_REGISTERED,
    REGISTERING,
    REGISTERED,
}

/**
 * The one-line status the lab shows and speaks:
 * registration, whether a host is connected, and the last local send time.
 */
object StatusLine {
    fun format(
        registration: RegistrationLabel,
        connected: Boolean,
        latencyMs: Long?,
    ): String {
        val registrationWord = when (registration) {
            RegistrationLabel.NOT_REGISTERED -> "未注册"
            RegistrationLabel.REGISTERING -> "正在注册"
            RegistrationLabel.REGISTERED -> "已注册"
        }
        val connectionWord = if (connected) "HID 已连接" else "无主机"
        val latencyWord = if (latencyMs == null) "—" else "$latencyMs ms"
        return "$registrationWord · $connectionWord · $latencyWord"
    }
}
