package dev.remopad.lab.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.res.Configuration
import androidx.compose.ui.unit.sp
import dev.remopad.hid.HidMode
import dev.remopad.hid.TklKey
import dev.remopad.hid.TklLayout
import dev.remopad.hid.TklSlot
import dev.remopad.lab.hid.HidUiState

/**
 * Landscape keyboard page. The activity locks sensor landscape while
 * [HidMode.KEYBOARD] is selected. The board is an 87-key TKL scaled to the
 * remaining width and height.
 */
@Composable
internal fun KeyboardScreen(
    state: HidUiState,
    onMode: (HidMode) -> Unit,
    onScene: (dev.remopad.lab.hid.RemoteScene) -> Unit,
    onConnectClick: () -> Unit,
    onUsageDown: (Int, String) -> Unit,
    onUsageUp: (Int, String) -> Unit,
    onModifierDown: (Int, String) -> Unit,
    onModifierUp: (Int, String) -> Unit,
    onVoiceDown: () -> Unit,
    onVoiceUp: () -> Unit,
    onRefreshDiscoverable: () -> Unit,
    onReleaseRetry: () -> Unit,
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
        TklBoard(
            onUsageDown = onUsageDown,
            onUsageUp = onUsageUp,
            onModifierDown = onModifierDown,
            onModifierUp = onModifierUp,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
    }
}

@Composable
private fun TklBoard(
    onUsageDown: (Int, String) -> Unit,
    onUsageUp: (Int, String) -> Unit,
    onModifierDown: (Int, String) -> Unit,
    onModifierUp: (Int, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        TklLayout.rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                row.forEach { slot ->
                    val units = when (slot) {
                        is TklSlot.Gap -> slot.widthUnits
                        is TklSlot.Key -> slot.key.widthUnits
                    }
                    Box(
                        modifier = Modifier
                            .weight(units)
                            .fillMaxHeight()
                            .padding(1.dp),
                    ) {
                        if (slot is TklSlot.Key) {
                            TklCap(
                                key = slot.key,
                                onUsageDown = onUsageDown,
                                onUsageUp = onUsageUp,
                                onModifierDown = onModifierDown,
                                onModifierUp = onModifierUp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TklCap(
    key: TklKey,
    onUsageDown: (Int, String) -> Unit,
    onUsageUp: (Int, String) -> Unit,
    onModifierDown: (Int, String) -> Unit,
    onModifierUp: (Int, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSwipe = LocalModeSwipe.current
    BoxWithConstraints(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
            .background(if (key.isModifier) RemoPadColors.slab else RemoPadColors.key)
            .border(1.dp, RemoPadColors.line, androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
            .pointerInput(key.spoken, onSwipe) {
                val threshold = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (key.isModifier) onModifierDown(key.modifierMask, key.spoken)
                    else onUsageDown(key.usage, key.spoken)
                    val origin = down.position
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            val delta = swipeDelta(
                                change.position.x - origin.x,
                                change.position.y - origin.y,
                                threshold,
                            )
                            if (delta != null) {
                                onSwipe(delta)
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        if (key.isModifier) onModifierUp(key.modifierMask, key.spoken)
                        else onUsageUp(key.usage, key.spoken)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val px = minOf(maxWidth.value, maxHeight.value)
        Text(
            text = key.legend.ifEmpty { " " },
            color = RemoPadColors.ink,
            fontSize = (px * 0.42f).coerceIn(8f, 14f).sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
