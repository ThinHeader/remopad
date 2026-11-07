package dev.remopad.lab.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import dev.remopad.hid.HidKey
import dev.remopad.hid.HidMode
import dev.remopad.lab.LabPermissions
import dev.remopad.lab.MicAccess
import dev.remopad.lab.R

class RemoteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            RemoPadTheme {
                val model: RemoteViewModel = viewModel()
                LabApp(model)
            }
        }
    }
}

@Composable
private fun LabApp(model: RemoteViewModel) {
    val activity = LocalContext.current as ComponentActivity
    var asked by rememberSaveable { mutableStateOf(false) }
    var listenAfterGrant by remember { mutableStateOf(false) }
    val audioPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val session = model.session
        val allowed = granted || MicAccess.allowed(activity)
        if (allowed && listenAfterGrant) {
            listenAfterGrant = false
            session?.companionVoice(true)
        } else if (!allowed) {
            listenAfterGrant = false
            session?.setVoiceStatus("没有麦克风权限。打开系统设置 → 应用 → RemoPad → 麦克风，允许后再按住说话。")
        } else {
            session?.setVoiceStatus("麦克风已允许。按住说话，松手后由电脑识别。")
        }
    }
    var discoverableNote by rememberSaveable { mutableStateOf<String?>(null) }
    var resumeTick by remember { mutableIntStateOf(0) }
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        asked = true
        if (LabPermissions.hasRequired(activity)) model.ensureBound()
    }
    val discoverableResult = androidx.compose.runtime.remember { DiscoverableSink() }
    val discoverableLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        discoverableResult.onResult(result.resultCode)
        discoverableNote = if (result.resultCode > 0) {
            activity.getString(R.string.discoverable_on, result.resultCode)
        } else {
            activity.getString(R.string.discoverable_cancelled)
        }
    }
    val enableBluetoothLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick += 1
                if (LabPermissions.hasRequired(activity)) {
                    model.ensureBound()
                    model.refresh()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val granted = remember(resumeTick, asked) { LabPermissions.hasRequired(activity) }
    LaunchedEffect(granted) {
        if (granted) model.ensureBound()
    }
    Scaffold(containerColor = RemoPadColors.background) { padding ->
        if (!granted) {
            PermissionGate(
                asked = asked,
                onGrant = { permissionLauncher.launch(LabPermissions.requestSet()) },
                onSettings = {
                    activity.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", activity.packageName, null)
                        },
                    )
                },
                modifier = Modifier
                    .padding(padding)
                    .safeDrawingPadding(),
            )
            return@Scaffold
        }
        val session = model.session
        if (session == null) {
            Waiting(Modifier.padding(padding).safeDrawingPadding())
            return@Scaffold
        }
        val state by session.state.collectAsStateWithLifecycle()
        discoverableResult.onResult = { seconds -> session.noteDiscoverableResult(seconds) }
        LaunchedEffect(resumeTick, state.voiceStatus) {
            if (MicAccess.allowed(activity) && state.voiceStatus?.startsWith("没有麦克风权限") == true) {
                session.setVoiceStatus("麦克风已允许。按住说话，松手结束。")
            }
        }
        var seenDiscoverable by remember { mutableIntStateOf(0) }
        LaunchedEffect(state.discoverablePrompt) {
            if (state.discoverablePrompt > seenDiscoverable) {
                seenDiscoverable = state.discoverablePrompt
                val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                    putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, DISCOVERABLE_SECONDS)
                }
                discoverableLauncher.launch(intent)
            }
        }
        val voiceDown = {
            if (!MicAccess.allowed(activity)) {
                listenAfterGrant = true
                session.setVoiceStatus("正在请求麦克风权限…")
                audioPermission.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                session.companionVoice(true)
            }
        }
        val voiceUp = { session.companionVoice(false) }
        val linkCallbacks = LinkCallbacks(
            onPickLink = session::setLink,
            onSpp = session::connectCompanionSpp,
            onTcp = session::connectCompanionTcp,
            onDropCompanion = session::disconnectCompanion,
        )
        LaunchedEffect(state.mode) {
            activity.requestedOrientation = if (state.mode == HidMode.REMOTE) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
        val modes = listOf(HidMode.REMOTE, HidMode.KEYBOARD, HidMode.TRACKPAD)
        val pagerState = rememberPagerState(
            initialPage = modes.indexOf(state.mode).coerceAtLeast(0),
        ) { modes.size }
        val scope = rememberCoroutineScope()
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect { page ->
                val target = modes[page]
                if (target != session.state.value.mode) session.setMode(target)
            }
        }
        LaunchedEffect(state.mode) {
            val page = modes.indexOf(state.mode)
            if (page >= 0 && pagerState.currentPage != page && !pagerState.isScrollInProgress) {
                pagerState.scrollToPage(page)
            }
        }
        val discoverable = { session.requestDiscoverable() }
        val connectClick = {
            when {
                !state.bluetoothOn -> {
                    @Suppress("DEPRECATION")
                    enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                }
                state.connection == dev.remopad.lab.hid.ConnectionState.CONNECTED -> session.disconnect()
                state.bonded.isNotEmpty() -> session.connect(state.bonded.first().address)
                state.registration == dev.remopad.lab.hid.RegistrationState.REGISTERED -> discoverable()
            }
        }
        CompositionLocalProvider(
            LocalModeSwipe provides { delta ->
                val next = (pagerState.currentPage + delta).coerceIn(0, modes.lastIndex)
                if (next != pagerState.currentPage) {
                    scope.launch { pagerState.animateScrollToPage(next) }
                }
            },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) { page ->
                when (modes[page]) {
                    HidMode.TRACKPAD -> TrackpadScreen(
                        state = state,
                        onMode = session::setMode,
                        onScene = session::setScene,
                        onConnectClick = connectClick,
                        onMove = session::mouseMove,
                        onScroll = session::mouseScroll,
                        onButton = session::mouseButton,
                        onRefreshDiscoverable = discoverable,
                        onReleaseRetry = session::releaseAndRetry,
                        onVoiceDown = voiceDown,
                        onVoiceUp = voiceUp,
                        link = linkCallbacks,
                        modifier = Modifier.fillMaxSize(),
                    )
                    HidMode.KEYBOARD -> KeyboardScreen(
                        state = state,
                        onMode = session::setMode,
                        onScene = session::setScene,
                        onConnectClick = connectClick,
                        onUsageDown = session::keyboardDown,
                        onUsageUp = session::keyboardUp,
                        onModifierDown = session::modifierDown,
                        onModifierUp = session::modifierUp,
                        onVoiceDown = voiceDown,
                        onVoiceUp = voiceUp,
                        onRefreshDiscoverable = discoverable,
                        onReleaseRetry = session::releaseAndRetry,
                        link = linkCallbacks,
                        modifier = Modifier.fillMaxSize(),
                    )
                    HidMode.REMOTE -> LabScreen(
                        modifier = Modifier.fillMaxSize(),
                        state = state,
                        notificationsGranted = LabPermissions.hasNotifications(activity),
                        scanGranted = LabPermissions.hasScan(activity),
                        discoverableNote = discoverableNote,
                        onMode = session::setMode,
                        onDiscoverable = discoverable,
                        onEnableBluetooth = {
                            @Suppress("DEPRECATION")
                            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        },
                        onConnect = session::connect,
                        onDisconnect = session::disconnect,
                        onKeyDown = { key ->
                            if (key == HidKey.VOICE) voiceDown() else session.keyDown(key)
                        },
                        onKeyUp = { key ->
                            if (key == HidKey.VOICE) voiceUp() else session.keyUp(key)
                        },
                        onScene = session::setScene,
                        onRetry = session::releaseAndRetry,
                        link = linkCallbacks,
                        onStop = {
                            activity.startService(
                                Intent(activity, dev.remopad.lab.hid.HidForegroundService::class.java)
                                    .setAction(dev.remopad.lab.hid.HidForegroundService.ACTION_STOP),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionGate(
    asked: Boolean,
    onGrant: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RemoPadColors.background)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.gate_title),
            color = RemoPadColors.ink,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(R.string.gate_body),
            color = RemoPadColors.inkMuted,
            fontSize = 15.sp,
            lineHeight = 22.sp,
        )
        Bullet(stringResource(R.string.perm_connect))
        Bullet(stringResource(R.string.perm_advertise))
        Bullet(stringResource(R.string.perm_scan))
        Bullet(stringResource(R.string.perm_notifications))
        Spacer(Modifier.height(8.dp))
        Button(onClick = onGrant) { Text(stringResource(R.string.gate_grant)) }
        if (asked) {
            Text(
                text = stringResource(R.string.gate_denied),
                color = RemoPadColors.bad,
                fontSize = 14.sp,
            )
            TextButton(onClick = onSettings) { Text(stringResource(R.string.gate_settings)) }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Text(text = text, color = RemoPadColors.ink, fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
private fun Waiting(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RemoPadColors.background),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = RemoPadColors.ok)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.waiting_service), color = RemoPadColors.inkMuted)
    }
}

private const val DISCOVERABLE_SECONDS = 300

internal class LinkCallbacks(
    val onPickLink: (dev.remopad.lab.hid.LinkKind) -> Unit,
    val onSpp: (String) -> Unit,
    val onTcp: (String, Int) -> Unit,
    val onDropCompanion: () -> Unit,
)

private class DiscoverableSink {
    var onResult: (Int) -> Unit = {}
}
