package dev.remopad.lab.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import dev.remopad.hid.HidKey
import dev.remopad.hid.HidMode
import dev.remopad.hid.HidReport
import dev.remopad.hid.HidReportEncoder
import dev.remopad.hid.HidTextEncoder
import dev.remopad.hid.KeyboardReportEncoder
import dev.remopad.hid.LatencyProbe
import dev.remopad.hid.MouseReportEncoder
import dev.remopad.hid.RegistrationLabel
import dev.remopad.hid.StatusLine
import dev.remopad.hid.UsagePage
import dev.remopad.lab.BuildConfig
import dev.remopad.lab.LabPermissions
import dev.remopad.lab.companion.CompanionClient
import dev.remopad.lab.companion.CompanionPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the `BluetoothHidDevice` proxy for both lab profiles.
 *
 * Remote path (primary): `getProfileProxy(HID_DEVICE)` →
 * `registerApp(SUBCLASS2_REMOTE_CONTROL, keyboard + consumer descriptor)` →
 * `connect` → `sendReport` with id 1 (keyboard page) or id 2 (consumer page).
 *
 * Keyboard path: the same proxy, after an unregister, →
 * `registerApp(SUBCLASS1_KEYBOARD, keyboard-only descriptor)` →
 * `connect` → `sendReport` with id 0. A television, set-top box, or computer
 * pairs to that record the way it pairs any Bluetooth keyboard.
 *
 * Android keeps a single HID device registration. Switching modes
 * unregisters, then registers the other descriptor. The host caches the old
 * descriptor until it forgets the bond.
 *
 * QoS arguments are null. A custom L2CAP token rate can make `registerApp`
 * fail on some stacks, and the on-screen milliseconds measure the local
 * `sendReport` call, not a QoS hint.
 */
@SuppressLint("MissingPermission")
internal class HidRuntime(
    private val context: Context,
    private val onSnapshot: (HidUiState) -> Unit,
) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "remopad-hid")
    }
    private val main = Handler(Looper.getMainLooper())
    private val alive = AtomicBoolean(true)
    private val _state = MutableStateFlow(HidUiState())
    val state: StateFlow<HidUiState> = _state.asStateFlow()
    val session: HidSession = HidSession(this)

    private var userWantsRegistration = false
    private var desiredMode = HidMode.REMOTE
    private var registeredMode: HidMode? = null
    private var inflightMode: HidMode? = null
    private var registered = false
    private var registerInFlight = false
    private var reregisterAfterUnregister = false
    private var everRegistered = false
    private var dropRetryUsed = false
    private var proxyRequested = false
    private var pendingRegisterAfterRelease = false
    private var receiverRegistered = false
    private var modifierMask: Int = 0
    private var heldUsage: Int? = null
    private var mouseButtons: Int = 0
    private var lastLatencyUiNanos: Long = 0L
    private var savedAdapterName: String? = null
    private var reassertOnly = false
    private val restoreName = Runnable { execute { restoreAdapterName() } }
    private val radioFollowUp = Runnable { execute { refreshRadioFollowUp() } }
    private val releaseFallback = Runnable {
        execute {
            if (!pendingRegisterAfterRelease || !userWantsRegistration) return@execute
            pendingRegisterAfterRelease = false
            if (!registered && !registerInFlight) registerApp()
        }
    }
    private var hid: BluetoothHidDevice? = null
    private var hostDevice: BluetoothDevice? = null
    private val companion = CompanionClient(
        context = context,
        onPhase = { phase, detail ->
            execute {
                reduce {
                    it.copy(
                        companion = phase,
                        companionDetail = detail,
                        voiceStatus = if (phase == CompanionPhase.UP) detail else it.voiceStatus,
                    )
                }
            }
        },
        onVoiceText = { text -> execute { reduce { it.copy(transcript = text) } } },
        onVoiceStatus = { status -> execute { reduce { it.copy(voiceStatus = status) } } },
    )
    private var heldKeyboard: HidKey? = null
    private var heldConsumer: HidKey? = null

    private val profileTimeout = Runnable {
        execute {
            if (hid == null && userWantsRegistration) {
                reduce {
                    it.copy(
                        profile = ProfileAvailability.MISSING,
                        registration = RegistrationState.REJECTED,
                        notice = HidNotice.PROFILE_MISSING,
                    )
                }
            }
        }
    }

    private val adapterListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            execute {
                main.removeCallbacks(profileTimeout)
                proxyRequested = false
                hid = proxy as BluetoothHidDevice
                reduce { it.copy(profile = ProfileAvailability.AVAILABLE) }
                beginRegistration()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            execute {
                hid = null
                registered = false
                registeredMode = null
                proxyRequested = false
                clearLink()
                if (userWantsRegistration && alive.get()) {
                    ensureProxy()
                }
            }
        }
    }

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registeredNow: Boolean) {
            registered = registeredNow
            registerInFlight = false
            if (registeredNow) {
                registeredMode = inflightMode
                everRegistered = true
                dropRetryUsed = false
                if (userWantsRegistration && registeredMode != desiredMode) {
                    reregisterAfterUnregister = true
                    unregisterQuietly()
                    return
                }
                val hidName = HidIdentity.sdpName(desiredMode)
                val nowName = currentName()
                if (savedAdapterName == null && nowName != null && nowName != hidName) {
                    savedAdapterName = nowName
                }
                reassertOnly = false
                reduce {
                    it.copy(
                        registration = RegistrationState.REGISTERED,
                        hidServiceName = hidName,
                        phoneAdapterName = savedAdapterName ?: nowName,
                        inquiryName = nowName,
                        adapterNameOverridden = nowName == hidName,
                        renameBlocked = false,
                        discoverable = scanIsDiscoverable(),
                        discoverableAccepted = false,
                        awaitingDiscoverableConsent = true,
                        discoverableBlocked = false,
                        discoverablePrompt = it.discoverablePrompt + 1,
                        classicLinkOnly = false,
                        notice = if (it.notice == HidNotice.REGISTER_REJECTED || it.notice == HidNotice.REGISTER_DROPPED || it.notice == HidNotice.PROFILE_MISSING) {
                            HidNotice.NONE
                        } else {
                            it.notice
                        },
                    )
                }
                refreshBondedOnExecutor()
                adoptConnected()
                return
            }
            registeredMode = null
            clearLink()
            if (reregisterAfterUnregister && userWantsRegistration) {
                reregisterAfterUnregister = false
                registerApp()
                return
            }
            if (pendingRegisterAfterRelease && userWantsRegistration) {
                pendingRegisterAfterRelease = false
                main.removeCallbacks(releaseFallback)
                registerApp()
                return
            }
            if (userWantsRegistration && everRegistered && !dropRetryUsed) {
                dropRetryUsed = true
                registerApp()
                return
            }
            if (!userWantsRegistration) {
                reduce {
                    it.copy(registration = RegistrationState.IDLE, notice = HidNotice.NONE)
                }
                return
            }
            val notice = if (everRegistered) HidNotice.REGISTER_DROPPED else HidNotice.REGISTER_REJECTED
            reduce {
                it.copy(registration = RegistrationState.REJECTED, notice = notice)
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (!registered || !hidLinkUp(device)) {
                        if (hostDevice?.address == device.address) clearLink()
                        reduce {
                            it.copy(
                                connection = ConnectionState.DISCONNECTED,
                                hostName = device.displayName(),
                                hostAddress = device.address,
                                classicLinkOnly = true,
                                lastLatencyMs = null,
                                notice = HidNotice.CLASSIC_LINK_ONLY,
                            )
                        }
                        return
                    }
                    markHidHost(device)
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    reduce {
                        it.copy(
                            connection = ConnectionState.CONNECTING,
                            hostName = device.displayName(),
                            hostAddress = device.address,
                        )
                    }
                }
                BluetoothProfile.STATE_DISCONNECTING -> {
                    reduce { it.copy(connection = ConnectionState.DISCONNECTING) }
                }
                else -> {
                    if (hostDevice?.address == device.address) {
                        clearLink()
                        reduce {
                            it.copy(
                                connection = ConnectionState.DISCONNECTED,
                                hostName = null,
                                hostAddress = null,
                            )
                        }
                    }
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            val payload = when (registeredMode) {
                HidMode.KEYBOARD -> ByteArray(HidReportEncoder.KEYBOARD_REPORT_LENGTH)
                HidMode.TRACKPAD -> ByteArray(MouseReportEncoder.REPORT_LENGTH)
                else -> when (id.toInt() and 0xFF) {
                    HidReportEncoder.KEYBOARD_REPORT_ID -> ByteArray(HidReportEncoder.KEYBOARD_REPORT_LENGTH)
                    HidReportEncoder.CONSUMER_REPORT_ID -> ByteArray(HidReportEncoder.CONSUMER_REPORT_LENGTH)
                    else -> ByteArray(0)
                }
            }
            val clipped = if (bufferSize > 0 && payload.size > bufferSize) {
                payload.copyOf(bufferSize)
            } else {
                payload
            }
            try {
                hid?.replyReport(device, type, id, clipped)
            } catch (_: SecurityException) {
                Log.w(TAG, "replyReport denied")
            }
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "setReport type=$type id=$id bytes=${data.size}")
            }
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice) {
            if (hostDevice?.address == device.address) {
                clearLink()
                reduce {
                    it.copy(
                        connection = ConnectionState.DISCONNECTED,
                        hostName = null,
                        hostAddress = null,
                    )
                }
            }
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val on = intent.getIntExtra(
                        BluetoothAdapter.EXTRA_STATE,
                        BluetoothAdapter.STATE_OFF,
                    ) == BluetoothAdapter.STATE_ON
                    execute {
                        reduce { it.copy(bluetoothOn = on) }
                        if (!on) {
                            registered = false
                            registeredMode = null
                            clearLink()
                            reduce {
                                it.copy(
                                    registration = RegistrationState.IDLE,
                                    connection = ConnectionState.DISCONNECTED,
                                    hostName = null,
                                    hostAddress = null,
                                    notice = HidNotice.BLUETOOTH_OFF,
                                )
                            }
                        } else if (userWantsRegistration) {
                            ensureProxy()
                        }
                    }
                }
                BluetoothAdapter.ACTION_SCAN_MODE_CHANGED -> execute { refreshRadioFollowUp() }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> execute { refreshBondedOnExecutor() }
                BluetoothDevice.ACTION_ACL_CONNECTED -> deviceFrom(intent)?.let { noteAcl(it) }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> deviceFrom(intent)?.let { device ->
                    execute {
                        if (hostDevice?.address != device.address) {
                            reduce { it.copy(classicLinkOnly = false) }
                        }
                    }
                }
            }
        }
    }

    fun start() {
        if (!alive.get()) return
        userWantsRegistration = _state.value.link == LinkKind.HID
        registerReceiver()
        execute {
            val adapter = adapter()
            if (adapter == null) {
                reduce { it.copy(bluetoothOn = false, notice = HidNotice.NO_ADAPTER) }
                return@execute
            }
            val enabled = adapter.isEnabled
            reduce { it.copy(bluetoothOn = enabled, mode = desiredMode) }
            if (!enabled) {
                reduce { it.copy(notice = HidNotice.BLUETOOTH_OFF) }
                return@execute
            }
            if (!LabPermissions.hasRequired(context)) {
                reduce { it.copy(notice = HidNotice.PERMISSION_LOST) }
                return@execute
            }
            if (userWantsRegistration) ensureProxy()
        }
    }

    fun setLink(kind: LinkKind) {
        execute {
            if (kind == _state.value.link) return@execute
            if (kind == LinkKind.COMPANION) {
                userWantsRegistration = false
                pendingRegisterAfterRelease = false
                if (registered || hid != null) unregisterQuietly()
                registered = false
                registeredMode = null
                clearLink()
                reduce {
                    it.copy(
                        link = LinkKind.COMPANION,
                        registration = RegistrationState.IDLE,
                        connection = ConnectionState.DISCONNECTED,
                        classicLinkOnly = false,
                        companionDetail = "电脑模式。连接 RemoPad Helper，不注册 HID。",
                    )
                }
            } else {
                companion.close()
                userWantsRegistration = true
                reduce {
                    it.copy(
                        link = LinkKind.HID,
                        companion = CompanionPhase.IDLE,
                        companionDetail = "电视模式。正在注册 HID。",
                    )
                }
                if (hid == null) ensureProxy() else beginRegistration()
            }
        }
    }

    fun connectCompanionSpp(address: String) {
        setLink(LinkKind.COMPANION)
        companion.connectSpp(address)
    }

    fun connectCompanionTcp(host: String, port: Int) {
        setLink(LinkKind.COMPANION)
        companion.connectTcp(host, port)
    }

    fun disconnectCompanion() {
        companion.close()
    }

    fun companionVoice(down: Boolean) {
        if (_state.value.link != LinkKind.COMPANION) {
            execute {
                reduce { it.copy(voiceStatus = "语音在电脑上识别。请先选择「电脑」并连接助手。") }
            }
            return
        }
        if (down) companion.startVoice() else companion.stopVoice()
    }

    fun setMode(mode: HidMode) {
        execute {
            if (mode == desiredMode) return@execute
            releaseHeld()
            desiredMode = mode
            modifierMask = 0
            heldUsage = null
            mouseButtons = 0
            // The published record already contains keyboard, consumer, and
            // mouse reports. Switching the screen must not unregister, or
            // Windows will keep the old descriptor until the bond is deleted.
            reduce { it.copy(mode = mode, hidServiceName = HidIdentity.SDP_NAME) }
            if (_state.value.link == LinkKind.COMPANION && companion.phase == CompanionPhase.UP) {
                companion.sendMode(mode.name.lowercase())
            }
            if (!registered && hid != null && !registerInFlight && !pendingRegisterAfterRelease &&
                _state.value.link == LinkKind.HID
            ) {
                registerApp()
            }
        }
    }

    fun connect(address: String) {
        execute {
            val proxy = hid
            val adapter = adapter()
            if (proxy == null || !registered || adapter == null) {
                reduce { it.copy(notice = HidNotice.CONNECT_FAILED) }
                return@execute
            }
            val device = adapter.getRemoteDevice(address)
            reduce {
                it.copy(
                    connection = ConnectionState.CONNECTING,
                    hostName = device.displayName(),
                    hostAddress = device.address,
                )
            }
            val sent = try {
                proxy.connect(device)
            } catch (_: SecurityException) {
                false
            }
            if (!sent) {
                reduce {
                    it.copy(
                        connection = ConnectionState.DISCONNECTED,
                        notice = HidNotice.CONNECT_FAILED,
                    )
                }
            }
        }
    }

    fun disconnect() {
        execute {
            val proxy = hid
            val host = hostDevice
            if (proxy == null || host == null) return@execute
            releaseHeld()
            reduce { it.copy(connection = ConnectionState.DISCONNECTING) }
            try {
                proxy.disconnect(host)
            } catch (_: SecurityException) {
                reduce { it.copy(notice = HidNotice.PERMISSION_LOST) }
            }
        }
    }

    fun setScene(scene: RemoteScene) {
        execute { reduce { it.copy(scene = scene) } }
    }

    fun keyDown(key: HidKey) {
        if (routeCompanionKey(key, down = true)) return
        if (key.confidence == dev.remopad.hid.MappingConfidence.NOT_HID) {
            execute {
                if (key == HidKey.VOICE) {
                    reduce {
                        it.copy(
                            voiceStatus = "按住说话，松手结束。识别出的文字会显示在这里；HID 已连接后才会打到主机。",
                        )
                    }
                } else {
                    reduce { it.copy(notice = HidNotice.CUSTOM_UNMAPPED) }
                }
            }
            return
        }
        val start = SystemClock.elapsedRealtimeNanos()
        execute {
            if (desiredMode != HidMode.REMOTE) return@execute
            if (!ready(HidMode.REMOTE)) {
                if (registeredMode == HidMode.REMOTE) reduce { it.copy(notice = HidNotice.NO_HOST) }
                return@execute
            }
            val resolved = dev.remopad.hid.HidKeyMap.resolve(key)
            when (resolved.page) {
                UsagePage.KEYBOARD -> heldKeyboard = key
                UsagePage.CONSUMER -> heldConsumer = key
            }
            deliver(HidReportEncoder.reportFor(resolved, pressed = true), start, key.name)
        }
    }

    fun keyUp(key: HidKey) {
        if (routeCompanionKey(key, down = false)) return
        execute {
            if (desiredMode != HidMode.REMOTE || registeredMode != HidMode.REMOTE) return@execute
            val resolved = dev.remopad.hid.HidKeyMap.resolve(key)
            val held = when (resolved.page) {
                UsagePage.KEYBOARD -> heldKeyboard == key
                UsagePage.CONSUMER -> heldConsumer == key
            }
            if (!held) return@execute
            when (resolved.page) {
                UsagePage.KEYBOARD -> heldKeyboard = null
                UsagePage.CONSUMER -> heldConsumer = null
            }
            if (!ready(HidMode.REMOTE)) return@execute
            deliver(HidReportEncoder.reportFor(resolved, pressed = false), startNanos = null, debugName = key.name)
        }
    }

    fun keyboardDown(usage: Int, debugLabel: String) {
        if (routeCompanionUsage(usage, down = true)) return
        val start = SystemClock.elapsedRealtimeNanos()
        execute {
            if (desiredMode != HidMode.KEYBOARD) return@execute
            if (!ready(HidMode.KEYBOARD)) {
                if (registeredMode == HidMode.KEYBOARD) reduce { it.copy(notice = HidNotice.NO_HOST) }
                return@execute
            }
            heldUsage = usage
            deliver(keyboardHid(modifierMask, usage), start, debugLabel)
        }
    }

    fun keyboardUp(usage: Int, debugLabel: String) {
        if (routeCompanionUsage(usage, down = false)) return
        execute {
            if (desiredMode != HidMode.KEYBOARD || registeredMode != HidMode.KEYBOARD) return@execute
            if (heldUsage != usage) return@execute
            heldUsage = null
            if (!ready(HidMode.KEYBOARD)) return@execute
            deliver(keyboardHid(modifierMask, null), startNanos = null, debugName = debugLabel)
        }
    }

    fun modifierDown(mask: Int, debugLabel: String) {
        if (routeCompanionMod(mask, down = true)) return
        val start = SystemClock.elapsedRealtimeNanos()
        execute {
            if (desiredMode != HidMode.KEYBOARD) return@execute
            if (!ready(HidMode.KEYBOARD)) {
                if (registeredMode == HidMode.KEYBOARD) reduce { it.copy(notice = HidNotice.NO_HOST) }
                return@execute
            }
            modifierMask = modifierMask or mask
            deliver(keyboardHid(modifierMask, heldUsage), start, debugLabel)
        }
    }

    fun modifierUp(mask: Int, debugLabel: String) {
        if (routeCompanionMod(mask, down = false)) return
        execute {
            if (desiredMode != HidMode.KEYBOARD || registeredMode != HidMode.KEYBOARD) return@execute
            if (modifierMask and mask == 0) return@execute
            modifierMask = modifierMask and mask.inv()
            if (!ready(HidMode.KEYBOARD)) return@execute
            deliver(keyboardHid(modifierMask, heldUsage), startNanos = null, debugName = debugLabel)
        }
    }

    fun mouseMove(dx: Int, dy: Int) {
        if (routeCompanionMouse("move", dx, dy, "", 0)) return
        val start = SystemClock.elapsedRealtimeNanos()
        execute { sendMouse(dx, dy, 0, start, "move", throttle = true) }
    }

    fun mouseScroll(wheel: Int) {
        if (routeCompanionMouse("wheel", 0, 0, "", wheel)) return
        val start = SystemClock.elapsedRealtimeNanos()
        execute { sendMouse(0, 0, wheel, start, "scroll", throttle = true) }
    }

    fun mouseButton(mask: Int, down: Boolean) {
        if (routeCompanionMouse(if (down) "down" else "up", 0, 0, mouseButtonName(mask), 0)) return
        val start = SystemClock.elapsedRealtimeNanos()
        execute {
            if (desiredMode != HidMode.TRACKPAD) return@execute
            mouseButtons = if (down) mouseButtons or mask else mouseButtons and mask.inv()
            sendMouse(0, 0, 0, start, if (down) "click" else "release", throttle = false)
        }
    }

    private fun sendMouse(dx: Int, dy: Int, wheel: Int, startNanos: Long, debugName: String, throttle: Boolean) {
        if (desiredMode != HidMode.TRACKPAD) return
        if (!ready(HidMode.TRACKPAD)) {
            if (registeredMode == HidMode.TRACKPAD) reduce { it.copy(notice = HidNotice.NO_HOST) }
            return
        }
        var x = dx
        var y = dy
        var first = true
        do {
            val stepX = x.coerceIn(-127, 127)
            val stepY = y.coerceIn(-127, 127)
            x -= stepX
            y -= stepY
            deliver(
                mouseHid(mouseButtons, stepX, stepY, if (first) wheel else 0),
                if (first) startNanos else null,
                debugName,
                throttleUi = throttle,
            )
            first = false
        } while (x != 0 || y != 0)
    }

    fun releaseAndRetry() {
        execute {
            userWantsRegistration = true
            dropRetryUsed = false
            reregisterAfterUnregister = false
            clearLink()
            reduce {
                it.copy(
                    registration = RegistrationState.REGISTERING,
                    connection = ConnectionState.DISCONNECTED,
                    hostName = null,
                    hostAddress = null,
                    classicLinkOnly = false,
                    lastLatencyMs = null,
                    notice = HidNotice.NONE,
                    voiceStatus = "正在释放本应用占用的 HID，然后重新注册。",
                )
            }
            if (hid == null) {
                proxyRequested = false
                ensureProxy()
            } else {
                beginRegistration()
            }
        }
    }

    fun retryRegister() {
        execute {
            dropRetryUsed = false
            reregisterAfterUnregister = false
            userWantsRegistration = true
            if (!LabPermissions.hasRequired(context)) {
                reduce { it.copy(notice = HidNotice.PERMISSION_LOST) }
                return@execute
            }
            val adapter = adapter()
            if (adapter == null || !adapter.isEnabled) {
                reduce { it.copy(bluetoothOn = adapter?.isEnabled == true, notice = HidNotice.BLUETOOTH_OFF) }
                return@execute
            }
            if (hid == null) {
                proxyRequested = false
                ensureProxy()
            } else if (registered) {
                reregisterAfterUnregister = true
                unregisterQuietly()
            } else if (!registerInFlight) {
                registerApp()
            }
        }
    }

    fun typeText(text: String) {
        execute {
            val host = hostDevice
            val hidUp = host != null && registered && hidLinkUp(host)
            if (desiredMode == HidMode.TRACKPAD || !hidUp) {
                reduce {
                    it.copy(
                        transcript = text,
                        voiceStatus = if (desiredMode == HidMode.TRACKPAD) {
                            "已识别。触控板不能打字，请切到键盘或遥控，并在 HID 已连接后再发送。"
                        } else {
                            "已识别，等待 HID 再发送"
                        },
                        notice = if (desiredMode == HidMode.TRACKPAD) {
                            HidNotice.DICTATION_NEEDS_KEYBOARD
                        } else {
                            it.notice
                        },
                    )
                }
                return@execute
            }
            val plan = HidTextEncoder.plan(text)
            reduce {
                it.copy(
                    transcript = text,
                    voiceStatus = if (plan.needsUnicodeHex) {
                        "已识别。中文按 Alt+十六进制键码发送，主机需开启 Unicode 输入才会打出汉字。"
                    } else {
                        "已通过 HID 键盘发出"
                    },
                )
            }
            val remote = desiredMode == HidMode.REMOTE
            val start = SystemClock.elapsedRealtimeNanos()
            var first = true
            for (frame in plan.frames) {
                if (!ready(desiredMode)) break
                val data = ByteArray(8)
                data[0] = frame.modifiers.toByte()
                val usage = frame.usage
                if (usage != null) data[2] = usage.toByte()
                val report = if (remote) {
                    dev.remopad.hid.HidReport(HidReportEncoder.KEYBOARD_REPORT_ID, data)
                } else {
                    keyboardHid(frame.modifiers, frame.usage)
                }
                deliver(report, if (first) start else null, "dictation", throttleUi = !first)
                first = false
                try {
                    Thread.sleep(16)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    fun setVoiceStatus(status: String?) {
        execute { reduce { it.copy(voiceStatus = status) } }
    }

    fun requestDiscoverable() {
        execute {
            if (!registered) return@execute
            reassertOnly = false
            reduce {
                it.copy(
                    discoverablePrompt = it.discoverablePrompt + 1,
                    awaitingDiscoverableConsent = true,
                    discoverableBlocked = false,
                )
            }
        }
    }

    fun noteDiscoverableResult(seconds: Int) {
        execute {
            val hidName = HidIdentity.sdpName(desiredMode)
            if (seconds <= 0) {
                reassertOnly = false
                reduce {
                    it.copy(
                        awaitingDiscoverableConsent = false,
                        discoverableAccepted = false,
                        discoverable = scanIsDiscoverable(),
                        inquiryName = currentName() ?: it.inquiryName,
                        discoverableBlocked = false,
                    )
                }
                return@execute
            }
            if (savedAdapterName == null) {
                val nowName = currentName()
                if (nowName != null && nowName != hidName) savedAdapterName = nowName
            }
            var renameBlocked = _state.value.renameBlocked
            if (!reassertOnly) {
                val stuck = !publishInquiryName(hidName)
                renameBlocked = stuck || currentName() != hidName
            }
            val shown = currentName()
            if (shown == hidName) renameBlocked = false
            else if (shown != null) renameBlocked = true
            val disc = scanIsDiscoverable()
            val needReassert = !reassertOnly && disc != true
            reassertOnly = needReassert
            reduce {
                it.copy(
                    awaitingDiscoverableConsent = needReassert,
                    discoverableAccepted = true,
                    discoverable = disc,
                    inquiryName = shown ?: it.inquiryName,
                    phoneAdapterName = savedAdapterName ?: it.phoneAdapterName,
                    hidServiceName = hidName,
                    adapterNameOverridden = shown == hidName,
                    renameBlocked = renameBlocked,
                    discoverableBlocked = !needReassert && disc == false,
                    discoverablePrompt = if (needReassert) it.discoverablePrompt + 1 else it.discoverablePrompt,
                )
            }
            main.removeCallbacks(restoreName)
            main.postDelayed(restoreName, seconds * 1000L)
            main.removeCallbacks(radioFollowUp)
            main.postDelayed(radioFollowUp, 500L)
        }
    }

    fun refreshBonded() {
        execute { refreshBondedOnExecutor() }
    }

    fun shutdown() {
        if (!alive.compareAndSet(true, false)) return
        userWantsRegistration = false
        companion.close()
        main.removeCallbacks(profileTimeout)
        main.removeCallbacks(restoreName)
        main.removeCallbacks(radioFollowUp)
        main.removeCallbacks(releaseFallback)
        restoreAdapterName()
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(bluetoothReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered.
            }
            receiverRegistered = false
        }
        try {
            executor.submit {
                releaseHeld()
                unregisterQuietly()
                val proxy = hid
                val adapter = adapter()
                if (proxy != null && adapter != null) {
                    try {
                        adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
                    } catch (_: Exception) {
                        // The proxy may already be gone.
                    }
                }
                hid = null
                registered = false
            }.get(2, TimeUnit.SECONDS)
        } catch (_: Exception) {
            Log.w(TAG, "shutdown timed out")
        }
        executor.shutdown()
    }

    private fun ensureProxy() {
        if (hid != null) {
            if (!registered && !registerInFlight && !pendingRegisterAfterRelease) beginRegistration()
            refreshBondedOnExecutor()
            return
        }
        if (proxyRequested) return
        val adapter = adapter() ?: return
        proxyRequested = true
        reduce { it.copy(registration = RegistrationState.REGISTERING, profile = ProfileAvailability.UNKNOWN) }
        main.removeCallbacks(profileTimeout)
        main.postDelayed(profileTimeout, PROFILE_TIMEOUT_MS)
        val accepted = try {
            adapter.getProfileProxy(context, adapterListener, BluetoothProfile.HID_DEVICE)
        } catch (_: SecurityException) {
            false
        }
        if (!accepted) {
            proxyRequested = false
            main.removeCallbacks(profileTimeout)
            reduce {
                it.copy(
                    profile = ProfileAvailability.MISSING,
                    registration = RegistrationState.REJECTED,
                    notice = HidNotice.PROFILE_MISSING,
                )
            }
        }
    }

    private fun registerApp() {
        if (!userWantsRegistration || registered || registerInFlight) return
        val proxy = hid ?: return
        if (!LabPermissions.hasRequired(context)) {
            reduce { it.copy(notice = HidNotice.PERMISSION_LOST) }
            return
        }
        val mode = desiredMode
        inflightMode = mode
        registerInFlight = true
        reduce { it.copy(registration = RegistrationState.REGISTERING, mode = mode) }
        val settings = BluetoothHidDeviceAppSdpSettings(
            HidIdentity.sdpName(mode),
            HidIdentity.description(mode),
            HidIdentity.SDP_PROVIDER,
            HidIdentity.subclass(mode),
            HidIdentity.descriptor(mode),
        )
        val sent = try {
            proxy.registerApp(settings, null, null, executor, callback)
        } catch (_: SecurityException) {
            false
        }
        if (!sent) {
            registerInFlight = false
            inflightMode = null
            reduce {
                it.copy(
                    registration = RegistrationState.REJECTED,
                    notice = HidNotice.REGISTER_REJECTED,
                )
            }
        }
    }

    private fun unregisterQuietly() {
        try {
            hid?.unregisterApp()
        } catch (_: SecurityException) {
            Log.w(TAG, "unregister denied")
        }
    }

    private fun beginRegistration() {
        if (!userWantsRegistration) return
        pendingRegisterAfterRelease = true
        registered = false
        registerInFlight = false
        registeredMode = null
        unregisterQuietly()
        main.removeCallbacks(releaseFallback)
        main.postDelayed(releaseFallback, 800L)
    }

    private fun hidLinkUp(device: BluetoothDevice): Boolean {
        if (!registered) return false
        val proxy = hid ?: return false
        return try {
            proxy.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED
        } catch (_: SecurityException) {
            false
        }
    }

    private fun markHidHost(device: BluetoothDevice) {
        hostDevice = device
        heldKeyboard = null
        heldConsumer = null
        heldUsage = null
        modifierMask = 0
        reduce {
            it.copy(
                connection = ConnectionState.CONNECTED,
                hostName = device.displayName(),
                hostAddress = device.address,
                classicLinkOnly = false,
                notice = if (it.notice == HidNotice.NO_HOST || it.notice == HidNotice.CONNECT_FAILED || it.notice == HidNotice.CLASSIC_LINK_ONLY || it.notice == HidNotice.VOICE_LOCAL) {
                    HidNotice.NONE
                } else {
                    it.notice
                },
            )
        }
    }

    private fun adoptConnected() {
        if (!registered) return
        val proxy = hid ?: return
        val connected = try {
            proxy.connectedDevices
        } catch (_: SecurityException) {
            emptyList()
        }
        val host = connected.firstOrNull { hidLinkUp(it) } ?: return
        markHidHost(host)
    }

    private fun refreshBondedOnExecutor() {
        if (!LabPermissions.hasRequired(context)) return
        val adapter = adapter() ?: return
        val devices = try {
            adapter.bondedDevices.orEmpty()
                .map { HostDevice(it.displayName(), it.address) }
                .sortedBy { it.name.lowercase() }
        } catch (_: SecurityException) {
            emptyList()
        }
        reduce { it.copy(bonded = devices) }
    }

    private fun deliver(
        report: HidReport,
        startNanos: Long?,
        debugName: String,
        throttleUi: Boolean = false,
    ) {
        val proxy = hid ?: return
        val host = hostDevice ?: return
        val ok = try {
            proxy.sendReport(host, report.id, report.data)
        } catch (_: SecurityException) {
            false
        }
        val elapsed = startNanos?.let { LatencyProbe.elapsedMillis(it, SystemClock.elapsedRealtimeNanos()) }
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "send $debugName id=${report.id} ok=$ok ms=$elapsed")
        } else if (startNanos != null && !throttleUi) {
            Log.i(TAG, "sendReport id=${report.id} ok=$ok ms=$elapsed")
        }
        if (throttleUi && ok) {
            val now = SystemClock.elapsedRealtimeNanos()
            if (now - lastLatencyUiNanos < 80_000_000L) return
            lastLatencyUiNanos = now
        } else if (elapsed != null) {
            lastLatencyUiNanos = SystemClock.elapsedRealtimeNanos()
        }
        reduce {
            val latency = elapsed ?: it.lastLatencyMs
            val success = when {
                startNanos != null -> ok
                ok -> it.lastSendSucceeded
                else -> false
            }
            val notice = when {
                !ok -> HidNotice.SEND_FAILED
                it.notice == HidNotice.SEND_FAILED || it.notice == HidNotice.NO_HOST -> HidNotice.NONE
                else -> it.notice
            }
            it.copy(lastLatencyMs = latency, lastSendSucceeded = success, notice = notice)
        }
    }

    private fun releaseHeld() {
        val proxy = hid
        val host = hostDevice
        if (proxy != null && host != null && registered) {
            try {
                when (registeredMode) {
                    HidMode.KEYBOARD -> proxy.sendReport(
                        host,
                        HidReportEncoder.KEYBOARD_REPORT_ID,
                        KeyboardReportEncoder.release().data,
                    )
                    HidMode.TRACKPAD -> proxy.sendReport(
                        host,
                        dev.remopad.hid.CompositeReportDescriptor.MOUSE_REPORT_ID,
                        MouseReportEncoder.release().data,
                    )
                    HidMode.REMOTE -> {
                        if (heldKeyboard != null) {
                            proxy.sendReport(host, HidReportEncoder.KEYBOARD_REPORT_ID, HidReportEncoder.keyboardRelease())
                        }
                        if (heldConsumer != null) {
                            proxy.sendReport(host, HidReportEncoder.CONSUMER_REPORT_ID, HidReportEncoder.consumerRelease())
                        }
                    }
                    null -> Unit
                }
            } catch (_: SecurityException) {
                // The link is already gone.
            }
        }
        heldKeyboard = null
        heldConsumer = null
        heldUsage = null
        modifierMask = 0
        mouseButtons = 0
    }

    private fun routeCompanionKey(key: HidKey, down: Boolean): Boolean {
        if (_state.value.link != LinkKind.COMPANION) return false
        if (key == HidKey.VOICE) return false
        if (!companionUp()) return true
        companion.sendKey(companionCode(key), if (down) "down" else "up", 0)
        return true
    }

    private fun routeCompanionUsage(usage: Int, down: Boolean): Boolean {
        if (_state.value.link != LinkKind.COMPANION) return false
        if (!companionUp()) return true
        companion.sendKey("usage:$usage", if (down) "down" else "up", modifierMask)
        return true
    }

    private fun routeCompanionMod(mask: Int, down: Boolean): Boolean {
        if (_state.value.link != LinkKind.COMPANION) return false
        if (!companionUp()) return true
        val code = when (mask) {
            dev.remopad.hid.KeyboardReportEncoder.LEFT_SHIFT, dev.remopad.hid.KeyboardReportEncoder.RIGHT_SHIFT -> "shift"
            dev.remopad.hid.KeyboardReportEncoder.LEFT_CTRL, dev.remopad.hid.KeyboardReportEncoder.RIGHT_CTRL -> "ctrl"
            dev.remopad.hid.KeyboardReportEncoder.LEFT_ALT, dev.remopad.hid.KeyboardReportEncoder.RIGHT_ALT -> "alt"
            dev.remopad.hid.KeyboardReportEncoder.LEFT_GUI, dev.remopad.hid.KeyboardReportEncoder.RIGHT_GUI -> "win"
            else -> "mod:$mask"
        }
        if (down) modifierMask = modifierMask or mask else modifierMask = modifierMask and mask.inv()
        companion.sendKey(code, if (down) "down" else "up", modifierMask)
        return true
    }

    private fun routeCompanionMouse(action: String, dx: Int, dy: Int, btn: String, wheel: Int): Boolean {
        if (_state.value.link != LinkKind.COMPANION) return false
        if (!companionUp()) return true
        companion.sendMouse(action, dx, dy, btn, wheel)
        return true
    }

    private fun companionUp(): Boolean {
        if (companion.phase == CompanionPhase.UP) return true
        execute { reduce { it.copy(companionDetail = "未连接电脑助手") } }
        return false
    }

    private fun companionCode(key: HidKey): String = when (key) {
        HidKey.DPAD_UP -> "up"
        HidKey.DPAD_DOWN -> "down"
        HidKey.DPAD_LEFT -> "left"
        HidKey.DPAD_RIGHT -> "right"
        HidKey.OK, HidKey.ENTER -> "enter"
        HidKey.DELETE -> "backspace"
        HidKey.SPACE -> "space"
        HidKey.BACK -> "back"
        HidKey.HOME -> "home"
        HidKey.MENU -> "menu"
        HidKey.VOLUME_UP -> "volup"
        HidKey.VOLUME_DOWN -> "voldown"
        HidKey.POWER -> "power"
        else -> "usage:${key.usage}"
    }

    private fun mouseButtonName(mask: Int): String = when (mask) {
        dev.remopad.hid.MouseReportEncoder.RIGHT -> "right"
        dev.remopad.hid.MouseReportEncoder.MIDDLE -> "middle"
        else -> "left"
    }

    private fun keyboardHid(modifiers: Int, usage: Int?): HidReport {
        val raw = KeyboardReportEncoder.report(modifiers, usage)
        return HidReport(HidReportEncoder.KEYBOARD_REPORT_ID, raw.data)
    }

    private fun mouseHid(buttons: Int, dx: Int, dy: Int, wheel: Int): HidReport {
        val raw = MouseReportEncoder.report(buttons, dx, dy, wheel)
        return HidReport(dev.remopad.hid.CompositeReportDescriptor.MOUSE_REPORT_ID, raw.data)
    }

    private fun ready(mode: HidMode): Boolean {
        val host = hostDevice
        return registered &&
            registeredMode == mode &&
            hid != null &&
            host != null &&
            hidLinkUp(host) &&
            LabPermissions.hasRequired(context)
    }

    private fun clearLink() {
        hostDevice = null
        heldKeyboard = null
        heldConsumer = null
        heldUsage = null
        modifierMask = 0
        mouseButtons = 0
    }

    private fun adapter(): BluetoothAdapter? {
        val manager = context.getSystemService(BluetoothManager::class.java) ?: return null
        return manager.adapter
    }

    private fun BluetoothDevice.displayName(): String {
        return try {
            val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) this.alias else null
            alias?.takeIf { it.isNotBlank() }
                ?: name?.takeIf { it.isNotBlank() }
                ?: address
        } catch (_: SecurityException) {
            address
        }
    }

    private fun execute(block: () -> Unit) {
        if (!alive.get()) return
        executor.execute {
            if (!alive.get()) return@execute
            block()
        }
    }

    private fun publishInquiryName(hidName: String): Boolean {
        val radio = adapter() ?: return false
        if (currentName() == hidName) return true
        val accepted = try {
            radio.setName(hidName)
        } catch (_: SecurityException) {
            false
        }
        return accepted && currentName() == hidName
    }

    private fun restoreAdapterName() {
        val saved = savedAdapterName ?: return
        reassertOnly = false
        if (currentName() != saved) {
            try {
                adapter()?.setName(saved)
            } catch (_: SecurityException) {
                // The OEM blocked the rename. The card tells the user that.
            }
        }
        reduce {
            it.copy(
                inquiryName = currentName() ?: it.inquiryName,
                adapterNameOverridden = currentName() == HidIdentity.sdpName(desiredMode),
                discoverable = scanIsDiscoverable() ?: it.discoverable,
            )
        }
    }

    private fun refreshRadioFollowUp() {
        val shown = currentName()
        val disc = scanIsDiscoverable()
        val hidName = HidIdentity.sdpName(desiredMode)
        reduce {
            val renameBlocked = shown != null && shown != hidName && it.discoverableAccepted
            it.copy(
                inquiryName = shown ?: it.inquiryName,
                discoverable = disc ?: it.discoverable,
                renameBlocked = if (it.discoverableAccepted) renameBlocked else it.renameBlocked,
                adapterNameOverridden = shown == hidName,
                discoverableBlocked = if (reassertOnly) {
                    false
                } else {
                    it.discoverableAccepted && disc == false
                },
            )
        }
    }

    private fun currentName(): String? {
        return try {
            adapter()?.name?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        }
    }

    private fun scanIsDiscoverable(): Boolean? {
        return try {
            adapter()?.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE
        } catch (_: SecurityException) {
            null
        }
    }

    private fun noteAcl(device: BluetoothDevice) {
        main.postDelayed({
            execute {
                if (!registered) return@execute
                val hidUp = try {
                    hid?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED
                } catch (_: SecurityException) {
                    false
                }
                if (!hidUp) {
                    val wasHost = hostDevice?.address == device.address
                    if (wasHost) clearLink()
                    reduce {
                        it.copy(
                            classicLinkOnly = true,
                            connection = if (wasHost) ConnectionState.DISCONNECTED else it.connection,
                            lastLatencyMs = if (wasHost) null else it.lastLatencyMs,
                            notice = HidNotice.CLASSIC_LINK_ONLY,
                        )
                    }
                }
            }
        }, 2_000L)
    }

    private fun deviceFrom(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun reduce(block: (HidUiState) -> HidUiState) {
        _state.update { previous ->
            val next = block(previous)
            val label = when (next.registration) {
                RegistrationState.REGISTERED -> RegistrationLabel.REGISTERED
                RegistrationState.REGISTERING -> RegistrationLabel.REGISTERING
                else -> RegistrationLabel.NOT_REGISTERED
            }
            next.copy(
                statusLine = StatusLine.format(
                    label,
                    connected = next.connection == ConnectionState.CONNECTED,
                    latencyMs = next.lastLatencyMs,
                ),
            )
        }
        val snapshot = _state.value
        main.post {
            if (alive.get()) onSnapshot(snapshot)
        }
    }

    private fun registerReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(bluetoothReceiver, filter)
        }
        receiverRegistered = true
    }

    private companion object {
        const val TAG = "RemoPadHid"
        const val PROFILE_TIMEOUT_MS = 8_000L
    }
}

internal class HidSession(
    private val runtime: HidRuntime,
) {
    val state: StateFlow<HidUiState> = runtime.state

    fun setMode(mode: HidMode) = runtime.setMode(mode)

    fun setLink(kind: LinkKind) = runtime.setLink(kind)

    fun connectCompanionSpp(address: String) = runtime.connectCompanionSpp(address)

    fun connectCompanionTcp(host: String, port: Int) = runtime.connectCompanionTcp(host, port)

    fun disconnectCompanion() = runtime.disconnectCompanion()

    fun companionVoice(down: Boolean) = runtime.companionVoice(down)

    fun connect(address: String) = runtime.connect(address)

    fun disconnect() = runtime.disconnect()

    fun setScene(scene: RemoteScene) = runtime.setScene(scene)

    fun keyDown(key: HidKey) = runtime.keyDown(key)

    fun keyUp(key: HidKey) = runtime.keyUp(key)

    fun keyboardDown(usage: Int, debugLabel: String) = runtime.keyboardDown(usage, debugLabel)

    fun keyboardUp(usage: Int, debugLabel: String) = runtime.keyboardUp(usage, debugLabel)

    fun modifierDown(mask: Int, debugLabel: String) = runtime.modifierDown(mask, debugLabel)

    fun modifierUp(mask: Int, debugLabel: String) = runtime.modifierUp(mask, debugLabel)

    fun mouseMove(dx: Int, dy: Int) = runtime.mouseMove(dx, dy)

    fun mouseScroll(wheel: Int) = runtime.mouseScroll(wheel)

    fun mouseButton(mask: Int, down: Boolean) = runtime.mouseButton(mask, down)

    fun typeText(text: String) = runtime.typeText(text)

    fun setVoiceStatus(status: String?) = runtime.setVoiceStatus(status)

    fun requestDiscoverable() = runtime.requestDiscoverable()

    fun noteDiscoverableResult(seconds: Int) = runtime.noteDiscoverableResult(seconds)

    fun retryRegister() = runtime.retryRegister()

    fun releaseAndRetry() = runtime.releaseAndRetry()

    fun refreshBonded() = runtime.refreshBonded()
}
