package dev.remopad.lab.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object RemoPadColors {
    val background = Color(0xFF0B0D10)
    val slab = Color(0xFF141820)
    val key = Color(0xFF1C2433)
    val keyPressed = Color(0xFF243044)
    val ink = Color(0xFFE8EEF8)
    val inkMuted = Color(0xFF8B97AB)
    val ok = Color(0xFF3D8BFD)
    val okInk = Color(0xFFFFFFFF)
    val power = Color(0xFFFF6B6B)
    val good = Color(0xFF2DD4A8)
    val warn = Color(0xFFC9A227)
    val bad = Color(0xFFFF6B6B)
    val line = Color(0xFF2A3344)
    val voice = Color(0xFF7C5CFF)
    val voiceSurface = Color(0xFF2A2250)
}

private val scheme = darkColorScheme(
    primary = RemoPadColors.ok,
    onPrimary = RemoPadColors.okInk,
    secondary = RemoPadColors.key,
    onSecondary = RemoPadColors.ink,
    background = RemoPadColors.background,
    onBackground = RemoPadColors.ink,
    surface = RemoPadColors.slab,
    onSurface = RemoPadColors.ink,
    surfaceVariant = RemoPadColors.key,
    onSurfaceVariant = RemoPadColors.inkMuted,
    error = RemoPadColors.bad,
    onError = RemoPadColors.ink,
    outline = RemoPadColors.line,
)

@Composable
fun RemoPadTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
