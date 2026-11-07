package dev.remopad.lab.ui

import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.abs

/** Positive delta moves toward the trackpad; negative toward the remote. */
internal val LocalModeSwipe = staticCompositionLocalOf<(Int) -> Unit> { {} }

internal fun swipeDelta(totalX: Float, totalY: Float, thresholdPx: Float): Int? {
    if (abs(totalX) < thresholdPx) return null
    if (abs(totalX) < abs(totalY) * 1.5f) return null
    return if (totalX < 0f) 1 else -1
}
