package dev.remopad.lab.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import android.content.res.Configuration
import androidx.compose.ui.unit.sp
import dev.remopad.hid.HidMode
import dev.remopad.hid.MouseReportEncoder
import kotlin.math.abs

/**
 * Landscape mouse. One finger moves, two fingers scroll, a tap is left click.
 * The buttons are the explicit left and right HID buttons. The strip on the
 * right is a one-finger scroll wheel.
 */
@Composable
internal fun TrackpadScreen(
    state: dev.remopad.lab.hid.HidUiState,
    onMode: (HidMode) -> Unit,
    onScene: (dev.remopad.lab.hid.RemoteScene) -> Unit,
    onConnectClick: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onScroll: (Int) -> Unit,
    onButton: (Int, Boolean) -> Unit,
    onRefreshDiscoverable: () -> Unit,
    onReleaseRetry: () -> Unit,
    onVoiceDown: () -> Unit,
    onVoiceUp: () -> Unit,
    link: LinkCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RemoPadColors.background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        FloatingBar(
            state = state,
            onMode = onMode,
            onConnectClick = onConnectClick,
            onRefreshDiscoverable = onRefreshDiscoverable,
            onReleaseRetry = onReleaseRetry,
            onPickLink = link.onPickLink,
            onSpp = link.onSpp,
            onTcp = link.onTcp,
            onDropCompanion = link.onDropCompanion,
        )
        HoldToTalk(
            onDown = onVoiceDown,
            onUp = onVoiceUp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE) {
            Text("请横持手机", color = RemoPadColors.ok, fontSize = 11.sp)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TrackSurface(
                    onMove = onMove,
                    onScroll = onScroll,
                    onTap = {
                        onButton(MouseReportEncoder.LEFT, true)
                        onButton(MouseReportEncoder.LEFT, false)
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ClickKey("左键", MouseReportEncoder.LEFT, onButton, Modifier.weight(1f))
                    ClickKey("右键", MouseReportEncoder.RIGHT, onButton, Modifier.weight(1f))
                }
            }
            ScrollStrip(onScroll = onScroll, modifier = Modifier.width(36.dp).fillMaxSize())
        }
    }
}

@Composable
private fun TrackSurface(
    onMove: (Int, Int) -> Unit,
    onScroll: (Int) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSwipe = LocalModeSwipe.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(RemoPadColors.slab)
            .border(1.dp, RemoPadColors.line, RoundedCornerShape(16.dp))
            .pointerInput(onSwipe) {
                var accX = 0f
                var accY = 0f
                var accScroll = 0f
                val threshold = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var past = down.position
                    var scrollY = down.position.y
                    var travel = 0f
                    var totalX = 0f
                    var totalY = 0f
                    var paging = false
                    var twoFinger = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointers = event.changes.filter { it.pressed }
                        if (pointers.isEmpty()) break
                        if (!paging && pointers.size == 1) {
                            val dx = pointers[0].position.x - down.position.x
                            val dy = pointers[0].position.y - down.position.y
                            totalX = dx
                            totalY = dy
                            val delta = swipeDelta(totalX, totalY, threshold)
                            if (delta != null) {
                                paging = true
                                onSwipe(delta)
                            }
                        }
                        if (paging) break
                        if (pointers.size >= 2) {
                            twoFinger = true
                            val y = pointers.sumOf { it.position.y.toDouble() }.toFloat() / pointers.size
                            accScroll += y - scrollY
                            scrollY = y
                            val ticks = (accScroll / 28f).toInt()
                            if (ticks != 0) {
                                accScroll -= ticks * 28f
                                onScroll(-ticks)
                            }
                        } else if (!twoFinger) {
                            val point = pointers[0]
                            val dx = point.position.x - past.x
                            val dy = point.position.y - past.y
                            past = point.position
                            travel += abs(dx) + abs(dy)
                            accX += dx
                            accY += dy
                            val stepX = (accX / 1.8f).toInt()
                            val stepY = (accY / 1.8f).toInt()
                            if (stepX != 0 || stepY != 0) {
                                accX -= stepX * 1.8f
                                accY -= stepY * 1.8f
                                onMove(stepX, stepY)
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }
                    if (!twoFinger && travel < 12f) onTap()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
            FingerHint(count = 1, label = "单指移动")
            FingerHint(count = 2, label = "双指滚动")
        }
    }
}

@Composable
private fun FingerHint(count: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(count) {
                Box(
                    modifier = Modifier
                        .size(if (count == 1) 22.dp else 18.dp, if (count == 1) 28.dp else 24.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0x1FA8B6CC))
                        .border(2.dp, Color(0x8CA8B6CC), RoundedCornerShape(11.dp)),
                )
            }
        }
        Text(label, color = Color(0xFFA8B6CC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ScrollStrip(
    onScroll: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(RemoPadColors.key)
            .border(1.dp, RemoPadColors.line, RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                var acc = 0f
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var pastY = down.position.y
                    while (true) {
                        val event = awaitPointerEvent()
                        val point = event.changes.firstOrNull { it.pressed } ?: break
                        acc += point.position.y - pastY
                        pastY = point.position.y
                        val ticks = (acc / 22f).toInt()
                        if (ticks != 0) {
                            acc -= ticks * 22f
                            onScroll(-ticks)
                        }
                        point.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(vertical = 8.dp),
        ) {
            Text("▲", color = RemoPadColors.inkMuted, fontSize = 10.sp)
            Text("滚动", color = RemoPadColors.inkMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("▼", color = RemoPadColors.inkMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ClickKey(
    label: String,
    mask: Int,
    onButton: (Int, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    KeyCap(
        label = label,
        spoken = label,
        background = RemoPadColors.key,
        content = RemoPadColors.ink,
        onDown = { onButton(mask, true) },
        onUp = { onButton(mask, false) },
        modifier = modifier.height(40.dp),
        corner = 14.dp,
        labelSize = 14.sp,
    )
}
