package dev.remopad.hid

/**
 * Local send-path clock math.
 *
 * The figure on screen is the time from the finger-down timestamp to
 * `sendReport` returning on the phone. It is not airtime and not the
 * television's frame delay. Glass-to-glass still needs a camera.
 */
object LatencyProbe {
    /** Pass line for the local path. A reading of 100 ms is over. */
    const val LOCAL_SEND_BUDGET_MS: Long = 100L

    fun elapsedMillis(startNanos: Long, endNanos: Long): Long {
        val delta = endNanos - startNanos
        if (delta <= 0L) return 0L
        return delta / 1_000_000L
    }

    fun withinBudget(elapsedMs: Long): Boolean = elapsedMs < LOCAL_SEND_BUDGET_MS
}
