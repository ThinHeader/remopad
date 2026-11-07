package dev.remopad.lab.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import android.content.res.Configuration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.remopad.hid.HidKey
import dev.remopad.hid.HidMode
import dev.remopad.hid.LatencyProbe
import dev.remopad.lab.LabDefaults
import dev.remopad.lab.R
import dev.remopad.lab.hid.ConnectionState
import dev.remopad.lab.hid.HidIdentity
import dev.remopad.lab.hid.OemBluetooth
import dev.remopad.lab.hid.HidNotice
import dev.remopad.lab.hid.HidUiState
import dev.remopad.lab.hid.RegistrationState

@Composable
internal fun LabScreen(
    state: HidUiState,
    notificationsGranted: Boolean,
    scanGranted: Boolean,
    discoverableNote: String?,
    onMode: (HidMode) -> Unit,
    onDiscoverable: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onKeyDown: (HidKey) -> Unit,
    onKeyUp: (HidKey) -> Unit,
    onScene: (dev.remopad.lab.hid.RemoteScene) -> Unit,
    onRetry: () -> Unit,
    onStop: () -> Unit,
    link: LinkCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FloatingBar(
            state = state,
            onMode = onMode,
            onConnectClick = {
                when {
                    !state.bluetoothOn -> onEnableBluetooth()
                    state.connection == ConnectionState.CONNECTED -> onDisconnect()
                    state.bonded.isNotEmpty() -> onConnect(state.bonded.first().address)
                    state.registration == RegistrationState.REGISTERED -> onDiscoverable()
                }
            },
            onRefreshDiscoverable = onDiscoverable,
            onReleaseRetry = onRetry,
            onPickLink = link.onPickLink,
            onSpp = link.onSpp,
            onTcp = link.onTcp,
            onDropCompanion = link.onDropCompanion,
        )
        if (!notificationsGranted) {
            Banner(stringResource(R.string.banner_notifications), RemoPadColors.warn)
        }
        if (!scanGranted) {
            Banner(stringResource(R.string.banner_scan), RemoPadColors.warn)
        }
        if (discoverableNote != null) {
            Text(discoverableNote, color = RemoPadColors.inkMuted, fontSize = 12.sp)
        }
        NoticeBanner(state)
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            RemotePad(onDown = onKeyDown, onUp = onKeyUp)
        }
        Text(
            text = "场景芯片切换整套映射 · 按键走标准 HID",
            color = RemoPadColors.inkMuted,
            fontSize = 11.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = onStop) { Text(stringResource(R.string.btn_stop)) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Header(state: HidUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.wordmark),
            color = RemoPadColors.ink,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.5.sp,
        )
        Text(
            text = stringResource(R.string.wordmark_sub),
            color = RemoPadColors.inkMuted,
            fontSize = 13.sp,
        )
        if (state.registration == RegistrationState.REGISTERING) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(2.dp),
                color = RemoPadColors.ok,
                trackColor = RemoPadColors.line,
            )
        }
        StatusStrip(state)
        val latencyNote = state.lastLatencyMs?.let { ms ->
            if (!LatencyProbe.withinBudget(ms)) stringResource(R.string.latency_over) else null
        }
        Text(
            text = latencyNote ?: stringResource(R.string.latency_caption),
            color = RemoPadColors.inkMuted,
            fontSize = 12.sp,
        )
        val visible = HidIdentity.sdpName(state.mode)
        Text(
            text = stringResource(R.string.visible_as, visible),
            color = RemoPadColors.inkMuted,
            fontSize = 12.sp,
        )
    }
}

@Composable
internal fun ModeSwitch(
    selected: HidMode,
    onSelect: (HidMode) -> Unit,
    compact: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .then(if (compact) Modifier.width(276.dp) else Modifier.fillMaxWidth())
                .clip(RoundedCornerShape(14.dp))
                .background(RemoPadColors.slab)
                .padding(4.dp),
        ) {
            ModeChip(
                label = stringResource(R.string.mode_remote),
                selected = selected == HidMode.REMOTE,
                onClick = { onSelect(HidMode.REMOTE) },
                modifier = Modifier.weight(1f),
            )
            ModeChip(
                label = stringResource(R.string.mode_keyboard),
                selected = selected == HidMode.KEYBOARD,
                onClick = { onSelect(HidMode.KEYBOARD) },
                modifier = Modifier.weight(1f),
            )
            ModeChip(
                label = stringResource(R.string.mode_trackpad),
                selected = selected == HidMode.TRACKPAD,
                onClick = { onSelect(HidMode.TRACKPAD) },
                modifier = Modifier.weight(1f),
            )
        }
        if (!compact) {
            Text(
                text = stringResource(R.string.mode_hint),
                color = RemoPadColors.inkMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val background = if (selected) RemoPadColors.ok else RemoPadColors.slab
    val content = if (selected) RemoPadColors.okInk else RemoPadColors.inkMuted
    TextButton(onClick = onClick, modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(background)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = content, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun FloatingBar(
    state: HidUiState,
    onMode: (HidMode) -> Unit,
    onConnectClick: () -> Unit,
    onRefreshDiscoverable: () -> Unit,
    onReleaseRetry: () -> Unit,
    onVoiceDown: (() -> Unit)? = null,
    onVoiceUp: (() -> Unit)? = null,
    onPickLink: (dev.remopad.lab.hid.LinkKind) -> Unit = {},
    onSpp: (String) -> Unit = {},
    onTcp: (String, Int) -> Unit = { _, _ -> },
    onDropCompanion: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("remopad", android.content.Context.MODE_PRIVATE)
    }
    var showTip by remember { mutableStateOf(!prefs.getBoolean("composite_pair_tip", false)) }
    var details by remember { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val collapseKey = if (landscape) "chrome_collapsed_land" else "chrome_collapsed_port"
    var collapsed by remember(collapseKey) {
        mutableStateOf(prefs.getBoolean(collapseKey, landscape))
    }
    fun setCollapsed(value: Boolean) {
        collapsed = value
        prefs.edit().putBoolean(collapseKey, value).apply()
    }
    val hidUp = state.link == dev.remopad.lab.hid.LinkKind.HID &&
        state.connection == ConnectionState.CONNECTED &&
        state.registration == RegistrationState.REGISTERED
    val companionUp = state.link == dev.remopad.lab.hid.LinkKind.COMPANION &&
        state.companion == dev.remopad.lab.companion.CompanionPhase.UP
    val rejected = state.registration == RegistrationState.REJECTED ||
        state.notice == HidNotice.REGISTER_REJECTED ||
        state.profile == dev.remopad.lab.hid.ProfileAvailability.MISSING
    val status = when {
        state.link == dev.remopad.lab.hid.LinkKind.COMPANION && companionUp -> "电脑已连接"
        state.link == dev.remopad.lab.hid.LinkKind.COMPANION &&
            state.companion == dev.remopad.lab.companion.CompanionPhase.CONNECTING -> "正在连接电脑"
        state.link == dev.remopad.lab.hid.LinkKind.COMPANION -> "未连接电脑"
        !state.bluetoothOn -> "蓝牙已关闭"
        hidUp -> "HID 已连接"
        state.classicLinkOnly -> "手机蓝牙已连，HID 未激活"
        state.registration == RegistrationState.REGISTERED -> "HID 已注册"
        state.registration == RegistrationState.REGISTERING -> "正在注册"
        rejected -> "注册失败"
        else -> "未注册"
    }
    val dot = when {
        hidUp || companionUp -> RemoPadColors.good
        state.classicLinkOnly || state.bluetoothOn -> RemoPadColors.warn
        else -> RemoPadColors.inkMuted
    }
    val modeLabel = when (state.mode) {
        HidMode.REMOTE -> "遥控"
        HidMode.KEYBOARD -> "键盘"
        HidMode.TRACKPAD -> "触控板"
    }
    if (collapsed) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(RemoPadColors.slab)
                .clickable { setCollapsed(false) }
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(modeLabel, color = RemoPadColors.ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dot),
            )
            Text("▾", color = RemoPadColors.inkMuted, fontSize = 12.sp)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .width(168.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(RemoPadColors.slab)
                    .padding(2.dp),
            ) {
                listOf(
                    HidMode.REMOTE to "遥控",
                    HidMode.KEYBOARD to "键盘",
                    HidMode.TRACKPAD to "触控板",
                ).forEach { (mode, label) ->
                    val selected = state.mode == mode
                    Text(
                        label,
                        color = if (selected) RemoPadColors.okInk else RemoPadColors.inkMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) RemoPadColors.ok else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { onMode(mode) }
                            .padding(vertical = 4.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dot),
            )
            Text(
                status,
                color = RemoPadColors.ink,
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (hidUp && state.lastSendSucceeded == true && state.lastLatencyMs != null) {
                Text("${state.lastLatencyMs} ms", color = RemoPadColors.good, fontSize = 11.sp)
            }
            val action = when {
                !state.bluetoothOn -> "蓝牙"
                hidUp -> "断开"
                state.registration == RegistrationState.REGISTERED -> "发现"
                else -> "详情"
            }
            Text(
                action,
                color = if (hidUp) RemoPadColors.good else RemoPadColors.ok,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (action == "详情") details = !details else onConnectClick()
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
            if (onVoiceDown != null && onVoiceUp != null) {
                Text(
                    "按住说话",
                    color = RemoPadColors.ok,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown()
                                onVoiceDown()
                                try {
                                    waitForUpOrCancellation()
                                } finally {
                                    onVoiceUp()
                                }
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
            Text(
                if (details) "收起详情" else "详情",
                color = RemoPadColors.inkMuted,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable { details = !details }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Text(
                "▴",
                color = RemoPadColors.ink,
                fontSize = 14.sp,
                modifier = Modifier
                    .clickable { setCollapsed(true) }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        state.voiceStatus?.let { text ->
            Text(text, color = RemoPadColors.warn, fontSize = 11.sp, maxLines = 3)
        }
        state.transcript?.let { text ->
            Text("识别：$text", color = RemoPadColors.ink, fontSize = 11.sp, maxLines = 2)
        }
        if (showTip) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "若这台电脑是用旧版 RemoPad 配对的，请在 Windows 里删除一次，再添加「RemoPad」。之后切换遥控、键盘、触控板不用再删。系统不能在保持连接时更换 HID 描述符，所以这一版三种报告写在同一份里。",
                    color = RemoPadColors.inkMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                )
                Text(
                    "知道了",
                    color = RemoPadColors.ok,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clickable {
                            prefs.edit().putBoolean("composite_pair_tip", true).apply()
                            showTip = false
                        }
                        .padding(6.dp),
                )
            }
        }
        CompanionPanel(
            state = state,
            onPickLink = onPickLink,
            onSpp = onSpp,
            onTcp = onTcp,
            onDropCompanion = onDropCompanion,
        )
        if (details || rejected) {
            if (rejected) {
                TextButton(onClick = onReleaseRetry) { Text(stringResource(R.string.btn_retry)) }
                Text(stringResource(R.string.release_hint), color = RemoPadColors.warn, fontSize = 11.sp)
            }
            if (state.registration == RegistrationState.REGISTERED && !hidUp) {
                DiscoverabilityCard(state, compact = true, onRefresh = onRefreshDiscoverable)
            }
        }
    }
}

@Composable
private fun CompanionPanel(
    state: HidUiState,
    onPickLink: (dev.remopad.lab.hid.LinkKind) -> Unit,
    onSpp: (String) -> Unit,
    onTcp: (String, Int) -> Unit,
    onDropCompanion: () -> Unit,
) {
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf(dev.remopad.proto.CompanionProtocol.TCP_PORT.toString()) }
    val companion = state.link == dev.remopad.lab.hid.LinkKind.COMPANION
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "电脑",
                color = if (companion) RemoPadColors.okInk else RemoPadColors.inkMuted,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (companion) RemoPadColors.ok else RemoPadColors.slab)
                    .clickable { onPickLink(dev.remopad.lab.hid.LinkKind.COMPANION) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(
                "电视",
                color = if (!companion) RemoPadColors.okInk else RemoPadColors.inkMuted,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (!companion) RemoPadColors.ok else RemoPadColors.slab)
                    .clickable { onPickLink(dev.remopad.lab.hid.LinkKind.HID) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        state.companionDetail?.let { Text(it, color = RemoPadColors.inkMuted, fontSize = 11.sp, maxLines = 3) }
        if (!companion) return
        Text("点已配对的电脑名称，用蓝牙 SPP 连接 RemoPad Helper。", color = RemoPadColors.inkMuted, fontSize = 11.sp)
        state.bonded.forEach { device ->
            Text(
                device.name,
                color = RemoPadColors.ink,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSpp(device.address) }
                    .padding(vertical = 4.dp),
            )
        }
        if (state.bonded.isEmpty()) {
            Text("还没有已配对的蓝牙设备。请先在系统蓝牙里配对本机和电脑。", color = RemoPadColors.warn, fontSize = 11.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicTextField(
                value = host,
                onValueChange = { host = it },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = RemoPadColors.ink, fontSize = 12.sp),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RemoPadColors.slab)
                    .padding(8.dp),
                decorationBox = { inner ->
                    if (host.isEmpty()) Text("电脑 IP", color = RemoPadColors.inkMuted, fontSize = 12.sp)
                    inner()
                },
            )
            androidx.compose.foundation.text.BasicTextField(
                value = port,
                onValueChange = { port = it.filter { ch -> ch.isDigit() }.take(5) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = RemoPadColors.ink, fontSize = 12.sp),
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RemoPadColors.slab)
                    .padding(8.dp),
            )
            Text(
                "局域网",
                color = RemoPadColors.ok,
                fontSize = 12.sp,
                modifier = Modifier.clickable {
                    val parsed = port.toIntOrNull() ?: dev.remopad.proto.CompanionProtocol.TCP_PORT
                    if (host.isNotBlank()) onTcp(host.trim(), parsed)
                },
            )
        }
        Text("二维码连接稍后提供。蓝牙失败时，让手机和电脑在同一 Wi-Fi，填写助手显示的 IP。", color = RemoPadColors.inkMuted, fontSize = 10.sp)
        if (state.companion == dev.remopad.lab.companion.CompanionPhase.UP) {
            Text(
                "断开电脑",
                color = RemoPadColors.warn,
                fontSize = 12.sp,
                modifier = Modifier.clickable(onClick = onDropCompanion).padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun ShellHeader(
    state: HidUiState,
    compact: Boolean,
    showScenes: Boolean = !compact,
    onMode: (HidMode) -> Unit,
    onScene: (dev.remopad.lab.hid.RemoteScene) -> Unit,
    onConnectClick: () -> Unit,
    onRefreshDiscoverable: () -> Unit,
    onReleaseRetry: () -> Unit,
) {
    val hidUp = state.connection == ConnectionState.CONNECTED &&
        state.registration == RegistrationState.REGISTERED
    val connectLabel = when {
        !state.bluetoothOn -> "打开蓝牙"
        hidUp -> "断开 HID"
        state.classicLinkOnly -> "只连了手机蓝牙"
        state.bonded.isNotEmpty() -> "连接主机"
        else -> "让主机发现本机"
    }
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Remo",
                color = RemoPadColors.ink,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 15.sp else 18.sp,
            )
            Text(
                "Pad",
                color = RemoPadColors.ok,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 15.sp else 18.sp,
            )
            Box(Modifier.weight(1f))
            ModeSwitch(selected = state.mode, compact = true, onSelect = onMode)
        }
        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusStrip(state, compact = true, modifier = Modifier.weight(1f))
                ConnectButton(
                    label = connectLabel,
                    connected = hidUp,
                    compact = true,
                    onClick = onConnectClick,
                )
            }
        } else {
            StatusStrip(state, compact = false)
            ConnectButton(
                label = connectLabel,
                connected = hidUp,
                compact = false,
                onClick = onConnectClick,
            )
        }
        if (showScenes) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dev.remopad.lab.hid.RemoteScene.entries.forEach { item ->
                    SceneChip(
                        label = item.label,
                        selected = item == state.scene,
                        onClick = { onScene(item) },
                    )
                }
            }
        }
        if (state.registration == RegistrationState.REJECTED ||
            state.notice == HidNotice.REGISTER_REJECTED ||
            state.notice == HidNotice.REGISTER_DROPPED ||
            state.profile == dev.remopad.lab.hid.ProfileAvailability.MISSING
        ) {
            TextButton(onClick = onReleaseRetry) { Text(stringResource(R.string.btn_retry)) }
            Text(
                stringResource(R.string.release_hint),
                color = RemoPadColors.warn,
                fontSize = 12.sp,
            )
        }
        if (state.registration == RegistrationState.REGISTERED &&
            (state.connection != ConnectionState.CONNECTED || state.classicLinkOnly)
        ) {
            DiscoverabilityCard(state, compact = compact, onRefresh = onRefreshDiscoverable)
        } else if (state.connection != ConnectionState.CONNECTED && state.registration != RegistrationState.REJECTED) {
            Text(
                "注册成功后系统会问是否可被发现。必须点允许，Windows 才会搜到这台手机。",
                color = RemoPadColors.inkMuted,
                fontSize = 11.sp,
            )
        }
        state.transcript?.let { text ->
            Text("识别：$text", color = RemoPadColors.ink, fontSize = 12.sp, maxLines = 3)
        }
        state.voiceStatus?.let { text ->
            Text(text, color = RemoPadColors.warn, fontSize = 11.sp, maxLines = 5)
        }
    }
}

@Composable
private fun DiscoverabilityCard(
    state: HidUiState,
    compact: Boolean,
    onRefresh: () -> Unit,
) {
    val service = state.hidServiceName.ifBlank { HidIdentity.sdpName(state.mode) }
    val shown = state.inquiryName ?: state.phoneAdapterName ?: "（读不到蓝牙名）"
    val matches = shown == service
    val scanLine = when {
        state.awaitingDiscoverableConsent -> "系统对话框必须点「允许」。不点的话 Windows 什么都搜不到。"
        state.discoverable == true -> "当前可被发现。现在去 Windows 添加设备。"
        state.discoverable == false && state.discoverableAccepted -> "当前未可发现。再点「刷新可发现」并允许。"
        state.discoverable == null -> "读不到扫描模式。Android 12+ 需要「附近设备」权限才能确认是否可被发现。"
        else -> "请点「刷新可发现」，并在系统对话框里点允许。"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RemoPadColors.slab)
            .border(
                1.dp,
                if (state.discoverableBlocked || state.renameBlocked) RemoPadColors.bad.copy(alpha = 0.7f) else RemoPadColors.line,
                RoundedCornerShape(12.dp),
            )
            .padding(if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
    ) {
        Text("Windows「添加设备」会显示", color = RemoPadColors.inkMuted, fontSize = 11.sp)
        Text(
            "「$shown」",
            color = if (matches) RemoPadColors.good else RemoPadColors.warn,
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 16.sp else 20.sp,
        )
        Text(
            if (matches) {
                "这就是 HID 名「$service」。搜的这几分钟里本机必须保持可被发现。"
            } else {
                "不是服务名「$service」。添加设备看的是蓝牙适配器名，不看 SDP 名。"
            },
            color = RemoPadColors.ink,
            fontSize = 12.sp,
        )
        Text(scanLine, color = if (state.discoverable == true) RemoPadColors.good else RemoPadColors.warn, fontSize = 12.sp)
        if (state.discoverableBlocked) {
            Text(
                "已经点了允许，扫描模式仍不是可被发现。HyperOS 会拦截第三方的可发现请求，Windows 这时搜不到这台手机。再点一次并允许。若多次之后仍是未可发现，这台蓝牙栈不会对外广播。",
                color = RemoPadColors.bad,
                fontSize = 12.sp,
            )
        }
        Text(
            "若列表里只有手机名，或一项都没有：先点「刷新可发现」并允许。仍然只有手机名时，就配对那一项，而且当时这里必须是「HID 已注册」。配完看是否变成「HID 已连接」。已经配对过的手机不会出现在添加设备里，先在 Windows 里删除。",
            color = RemoPadColors.ink,
            fontSize = 12.sp,
        )
        if (OemBluetooth.isXiaomiFamily() && (state.renameBlocked || state.discoverableBlocked)) {
            Text(
                "这台是小米 / Redmi / HyperOS。改蓝牙名经常失败，或一改名就把可发现关掉。HID 已注册说明配置文件还在；不少其它小米机型会把 HID Device 整个拿掉，那种会注册失败，而不是已注册却搜不到 RemoPad。",
                color = RemoPadColors.bad,
                fontSize = 12.sp,
            )
        }
        TextButton(onClick = onRefresh) { Text("刷新可发现") }
    }
}

@Composable
private fun PairingWizard(state: HidUiState, compact: Boolean) {
    var open by remember(compact, state.classicLinkOnly) {
        mutableStateOf(!compact || state.classicLinkOnly)
    }
    val expected = state.hidServiceName.ifBlank { HidIdentity.sdpName(state.mode) }
    val phone = state.phoneAdapterName ?: "手机原来的蓝牙名"
    if (compact && !open) {
        Text(
            "先在主机删除「$phone」，再添加「$expected」",
            color = if (state.classicLinkOnly) RemoPadColors.bad else RemoPadColors.warn,
            fontSize = 11.sp,
            maxLines = 1,
            modifier = Modifier.clickable { open = true },
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RemoPadColors.slab)
            .padding(if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("配对成输入设备", color = RemoPadColors.ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text("1. 在 Windows 或电视上删除已经配对的手机（例如「$phone」）。那是手机本身，不是键盘或鼠标。", color = RemoPadColors.inkMuted, fontSize = 12.sp)
        Text("2. 在这里选好模式，等到状态变成「HID 已注册」，并允许「可被发现」。", color = RemoPadColors.inkMuted, fontSize = 12.sp)
        Text("3. 主机上优先选「$expected」。若只有「$phone」，在本机仍是 HID 已注册时配对那一项，然后看是否变成 HID 已连接。", color = RemoPadColors.ink, fontSize = 12.sp)
        Text(
            if (state.adapterNameOverridden) {
                "可被发现的大约两分钟里，广播名会暂时改成「$expected」。"
            } else {
                "这台手机可能不允许应用改蓝牙名。列表里仍会显示手机原名时，也必须先删掉旧配对，在 HID 已注册之后重新添加。"
            },
            color = RemoPadColors.warn,
            fontSize = 12.sp,
        )
        if (compact) {
            Text("收起", color = RemoPadColors.ok, fontSize = 11.sp, modifier = Modifier.clickable { open = false })
        }
    }
}

@Composable
private fun PairingCard(
    mode: HidMode,
    discoverableEnabled: Boolean,
    discoverableNote: String?,
    onDiscoverable: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(RemoPadColors.slab)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(
                if (mode == HidMode.REMOTE) R.string.pairing_remote_title else R.string.pairing_keyboard_title,
            ),
            color = RemoPadColors.ink,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(
                if (mode == HidMode.REMOTE) R.string.pairing_remote_body else R.string.pairing_keyboard_body,
            ),
            color = RemoPadColors.inkMuted,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        val hostNote = if (mode == HidMode.REMOTE) {
            LabDefaults.REMOTE_HOST_NOTE
        } else {
            LabDefaults.KEYBOARD_HOST_NOTE
        }
        if (hostNote.isNotBlank()) {
            Text(
                text = hostNote,
                color = RemoPadColors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
        TextButton(onClick = onDiscoverable, enabled = discoverableEnabled) {
            Text(stringResource(R.string.btn_discoverable))
        }
        if (!discoverableEnabled) {
            Text(
                text = stringResource(R.string.discoverable_needs_registration),
                color = RemoPadColors.inkMuted,
                fontSize = 12.sp,
            )
        }
        if (discoverableNote != null) {
            Text(text = discoverableNote, color = RemoPadColors.ink, fontSize = 13.sp)
        }
    }
}

@Composable
private fun DeviceList(
    state: HidUiState,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.devices_title),
            color = RemoPadColors.ink,
            fontWeight = FontWeight.SemiBold,
        )
        if (state.bonded.isEmpty()) {
            Text(
                text = stringResource(R.string.devices_empty),
                color = RemoPadColors.inkMuted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            return
        }
        Text(
            text = stringResource(R.string.devices_hint),
            color = RemoPadColors.inkMuted,
            fontSize = 12.sp,
        )
        state.bonded.forEach { device ->
            val connected = state.connection == ConnectionState.CONNECTED &&
                state.hostAddress == device.address
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(RemoPadColors.slab)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(device.name, color = RemoPadColors.ink, fontWeight = FontWeight.Medium)
                    Text(
                        device.address,
                        color = RemoPadColors.inkMuted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (connected) {
                    TextButton(onClick = onDisconnect) {
                        Text(stringResource(R.string.btn_disconnect))
                    }
                } else {
                    TextButton(
                        onClick = { onConnect(device.address) },
                        enabled = state.registration == RegistrationState.REGISTERED,
                    ) {
                        Text(stringResource(R.string.btn_connect))
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeBanner(state: HidUiState) {
    val text = when (state.notice) {
        HidNotice.NONE -> when {
            state.registration == RegistrationState.REGISTERING -> stringResource(R.string.detail_registering)
            state.connection == ConnectionState.CONNECTED && state.hostName != null ->
                stringResource(R.string.detail_connected, state.hostName)
            state.connection == ConnectionState.CONNECTING -> stringResource(R.string.detail_connecting)
            state.registration == RegistrationState.REGISTERED -> stringResource(R.string.detail_waiting_host)
            else -> null
        }
        HidNotice.BLUETOOTH_OFF -> stringResource(R.string.detail_bt_off)
        HidNotice.NO_ADAPTER -> stringResource(R.string.detail_no_adapter)
        HidNotice.PROFILE_MISSING -> stringResource(R.string.detail_profile_missing)
        HidNotice.REGISTER_REJECTED -> stringResource(R.string.detail_register_rejected)
        HidNotice.REGISTER_DROPPED -> stringResource(R.string.detail_register_dropped)
        HidNotice.NO_HOST -> stringResource(R.string.detail_no_host)
        HidNotice.SEND_FAILED -> stringResource(R.string.detail_send_failed)
        HidNotice.PERMISSION_LOST -> stringResource(R.string.detail_permission)
        HidNotice.CONNECT_FAILED -> stringResource(R.string.detail_connect_failed)
        HidNotice.VOICE_LOCAL -> stringResource(R.string.detail_voice)
        HidNotice.CUSTOM_UNMAPPED -> stringResource(R.string.detail_custom)
        HidNotice.CLASSIC_LINK_ONLY -> stringResource(R.string.detail_classic_only, state.hidServiceName, state.phoneAdapterName ?: "手机原名")
        HidNotice.DICTATION_NEEDS_KEYBOARD -> stringResource(R.string.detail_dictation_mode)
    } ?: return
    val tone = when (state.notice) {
        HidNotice.NONE, HidNotice.BLUETOOTH_OFF, HidNotice.VOICE_LOCAL, HidNotice.CUSTOM_UNMAPPED, HidNotice.DICTATION_NEEDS_KEYBOARD -> RemoPadColors.warn
        else -> if (state.notice == HidNotice.NONE) RemoPadColors.inkMuted else RemoPadColors.bad
    }
    val color = if (state.notice == HidNotice.NONE && state.connection == ConnectionState.CONNECTED) {
        RemoPadColors.good
    } else {
        tone
    }
    Banner(text, color)
}

@Composable
private fun ConnectButton(
    label: String,
    connected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .then(if (compact) Modifier else Modifier.fillMaxWidth())
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A2030))
            .border(
                1.dp,
                if (connected) RemoPadColors.good.copy(alpha = 0.4f) else RemoPadColors.line,
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 12.dp else 0.dp, vertical = if (compact) 4.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (connected) RemoPadColors.good else RemoPadColors.ink,
            fontSize = if (compact) 12.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun StatusStrip(
    state: HidUiState,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val hidUp = state.connection == ConnectionState.CONNECTED &&
        state.registration == RegistrationState.REGISTERED &&
        state.bluetoothOn
    val label = when {
        !state.bluetoothOn -> "蓝牙已关闭"
        hidUp -> "HID 已连接"
        state.classicLinkOnly -> "手机蓝牙已连上，HID 未激活"
        state.registration == RegistrationState.REGISTERED -> "HID 已注册，等待主机"
        state.registration == RegistrationState.REGISTERING -> "正在注册 HID"
        state.registration == RegistrationState.REJECTED -> "HID 注册失败"
        else -> "HID 未注册"
    }
    val latency = if (hidUp && state.lastSendSucceeded == true && state.lastLatencyMs != null) {
        "${state.lastLatencyMs} ms"
    } else {
        "—"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RemoPadColors.slab)
            .border(1.dp, RemoPadColors.line, RoundedCornerShape(12.dp))
            .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = if (compact) 4.dp else 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            hidUp -> RemoPadColors.good
                            state.classicLinkOnly -> RemoPadColors.warn
                            else -> RemoPadColors.inkMuted
                        },
                    ),
            )
            Text(label, color = RemoPadColors.ink, fontSize = 12.sp)
        }
        Row {
            Text("延迟 ", color = RemoPadColors.inkMuted, fontSize = 12.sp)
            Text(
                latency,
                color = if (hidUp) RemoPadColors.good else RemoPadColors.inkMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun Banner(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        color = color,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RemoPadColors.slab)
            .padding(12.dp),
    )
}
