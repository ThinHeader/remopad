package dev.remopad.lab.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.res.painterResource
import dev.remopad.lab.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.remopad.hid.HidKey
import dev.remopad.hid.MappingConfidence
import dev.remopad.lab.hid.RemoteScene

@Composable
internal fun RemotePad(
    onDown: (HidKey) -> Unit,
    onUp: (HidKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularDpad(onDown, onUp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                RemoteButton(HidKey.BACK, label = "返回", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
                RemoteButton(HidKey.HOME, label = "主页", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
                RemoteButton(HidKey.MENU, label = "菜单", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                RemoteButton(HidKey.VOLUME_DOWN, label = "音量 −", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
                RemoteButton(HidKey.POWER, label = "电源", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
                RemoteButton(HidKey.VOLUME_UP, label = "音量 +", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                RemoteButton(HidKey.DELETE, label = "删除", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
                RemoteButton(HidKey.ENTER, label = "回车", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
                RemoteButton(HidKey.SPACE, label = "空格", modifier = Modifier.weight(1f), onDown = onDown, onUp = onUp)
            }
        }
        HoldToTalk(
            onDown = { onDown(HidKey.VOICE) },
            onUp = { onUp(HidKey.VOICE) },
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp),
        )
    }
}

@Composable
internal fun SceneChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (selected) RemoPadColors.ok.copy(alpha = 0.18f) else Color(0xFF222A3A)
    val content = if (selected) Color(0xFFCFE2FF) else RemoPadColors.inkMuted
    val border = if (selected) RemoPadColors.ok else RemoPadColors.line
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(background)
            .border(1.dp, border, RoundedCornerShape(99.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(label, color = content, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
}

@Composable
private fun CircularDpad(
    onDown: (HidKey) -> Unit,
    onUp: (HidKey) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(220.dp)
            .clip(CircleShape)
            .background(RemoPadColors.slab)
            .border(1.dp, RemoPadColors.line, CircleShape),
    ) {
        DpadArm("▲", HidKey.DPAD_UP, Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(64.dp, 52.dp), onDown, onUp)
        DpadArm("▼", HidKey.DPAD_DOWN, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(64.dp, 52.dp), onDown, onUp)
        DpadArm("◀", HidKey.DPAD_LEFT, Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(52.dp, 64.dp), onDown, onUp)
        DpadArm("▶", HidKey.DPAD_RIGHT, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(52.dp, 64.dp), onDown, onUp)
        KeyCap(
            label = "OK",
            spoken = "OK",
            background = RemoPadColors.key,
            content = RemoPadColors.ink,
            onDown = { onDown(HidKey.OK) },
            onUp = { onUp(HidKey.OK) },
            modifier = Modifier.align(Alignment.Center).size(78.dp),
            corner = 39.dp,
        )
    }
}

@Composable
private fun DpadArm(
    label: String,
    key: HidKey,
    modifier: Modifier,
    onDown: (HidKey) -> Unit,
    onUp: (HidKey) -> Unit,
) {
    KeyCap(
        label = label,
        spoken = key.spoken,
        background = Color.Transparent,
        content = RemoPadColors.ink,
        onDown = { onDown(key) },
        onUp = { onUp(key) },
        modifier = modifier,
        corner = 8.dp,
    )
}

@Composable
private fun RemoteButton(
    key: HidKey,
    label: String,
    modifier: Modifier,
    onDown: (HidKey) -> Unit,
    onUp: (HidKey) -> Unit,
    dashed: Boolean = false,
) {
    val background = RemoPadColors.key
    val content = if (key == HidKey.POWER) RemoPadColors.power else RemoPadColors.ink
    KeyCap(
        label = label,
        spoken = key.spoken,
        badge = if (key.confidence == MappingConfidence.TBD) "TBD" else null,
        background = background,
        content = content,
        onDown = { onDown(key) },
        onUp = { onUp(key) },
        modifier = modifier.height(48.dp),
        outlined = key == HidKey.POWER || dashed,
        corner = 14.dp,
        labelSize = 13.sp,
    )
}

@Composable
internal fun KeyCap(
    label: String,
    spoken: String,
    background: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    onDown: () -> Unit,
    onUp: () -> Unit,
    modifier: Modifier,
    badge: String? = null,
    outlined: Boolean = false,
    corner: Dp = 16.dp,
    labelSize: androidx.compose.ui.unit.TextUnit = if (label.length > 3) 11.sp else 16.sp,
) {
    var pressed by remember { mutableStateOf(false) }
    val onSwipe = LocalModeSwipe.current
    val fill = if (pressed) RemoPadColors.keyPressed else background
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(fill)
            .then(
                if (outlined) {
                    Modifier.border(1.5.dp, RemoPadColors.power, RoundedCornerShape(corner))
                } else {
                    Modifier
                },
            )
            .semantics {
                role = Role.Button
                contentDescription = spoken
                onClick {
                    onDown()
                    onUp()
                    true
                }
            }
            .pointerInput(spoken, onSwipe) {
                val threshold = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pressed = true
                    onDown()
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
                        pressed = false
                        onUp()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                color = content,
                fontSize = labelSize,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            if (badge != null) {
                Text(
                    text = badge,
                    color = RemoPadColors.power,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
internal fun HoldToTalk(
    onDown: () -> Unit,
    onUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val onSwipe = LocalModeSwipe.current
    val shape = RoundedCornerShape(12.dp)
    val ink = if (pressed) Color.White else Color(0xFFCBB8FF)
    Column(
        modifier = modifier
            .size(width = 52.dp, height = 44.dp)
            .clip(shape)
            .background(if (pressed) RemoPadColors.voice else RemoPadColors.voiceSurface)
            .semantics {
                role = Role.Button
                contentDescription = "按住说话"
                onClick {
                    onDown()
                    onUp()
                    true
                }
            }
            .pointerInput(onSwipe) {
                val threshold = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pressed = true
                    onDown()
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
                        pressed = false
                        onUp()
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_mic),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = "说话",
            color = ink,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
