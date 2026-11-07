package dev.remopad.lab.hid

import dev.remopad.hid.HidMode
import dev.remopad.hid.RegistrationLabel
import dev.remopad.lab.companion.CompanionPhase

enum class ProfileAvailability {
    UNKNOWN,
    AVAILABLE,
    MISSING,
}

enum class RegistrationState {
    IDLE,
    REGISTERING,
    REGISTERED,
    REJECTED,
}

enum class LinkKind {
    COMPANION,
    HID,
}

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
}

enum class HidNotice {
    NONE,
    BLUETOOTH_OFF,
    NO_ADAPTER,
    PROFILE_MISSING,
    REGISTER_REJECTED,
    REGISTER_DROPPED,
    NO_HOST,
    SEND_FAILED,
    PERMISSION_LOST,
    CONNECT_FAILED,
    VOICE_LOCAL,
    CUSTOM_UNMAPPED,
    CLASSIC_LINK_ONLY,
    DICTATION_NEEDS_KEYBOARD,
}

/** Scene chips on the remote. This lab still sends one standard HID map. */
enum class RemoteScene(val label: String) {
    TV("电视"),
    DOUYIN("抖音"),
    AI("AI"),
}

data class HostDevice(
    val name: String,
    val address: String,
)

data class HidUiState(
    val link: LinkKind = LinkKind.COMPANION,
    val companion: CompanionPhase = CompanionPhase.IDLE,
    val companionDetail: String? = null,
    val mode: HidMode = HidMode.REMOTE,
    val bluetoothOn: Boolean = false,
    val profile: ProfileAvailability = ProfileAvailability.UNKNOWN,
    val registration: RegistrationState = RegistrationState.IDLE,
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val hostName: String? = null,
    val hostAddress: String? = null,
    val bonded: List<HostDevice> = emptyList(),
    val lastLatencyMs: Long? = null,
    val lastSendSucceeded: Boolean? = null,
    val notice: HidNotice = HidNotice.NONE,
    val scene: RemoteScene = RemoteScene.TV,
    val classicLinkOnly: Boolean = false,
    val discoverablePrompt: Int = 0,
    val phoneAdapterName: String? = null,
    val inquiryName: String? = null,
    val hidServiceName: String = HidIdentity.REMOTE_SDP_NAME,
    val adapterNameOverridden: Boolean = false,
    val renameBlocked: Boolean = false,
    val discoverable: Boolean? = null,
    val discoverableAccepted: Boolean = false,
    val awaitingDiscoverableConsent: Boolean = false,
    val discoverableBlocked: Boolean = false,
    val transcript: String? = null,
    val voiceStatus: String? = null,
    val statusLine: String = dev.remopad.hid.StatusLine.format(
        RegistrationLabel.NOT_REGISTERED,
        connected = false,
        latencyMs = null,
    ),
)
