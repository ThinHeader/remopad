package dev.remopad.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatencyAndStatusTest {
    @Test
    fun elapsedMillisTruncatesAndRejectsABackwardsClock() {
        assertEquals(12L, LatencyProbe.elapsedMillis(1_000_000L, 13_900_000L))
        assertEquals(0L, LatencyProbe.elapsedMillis(50L, 50L))
        assertEquals(0L, LatencyProbe.elapsedMillis(80L, 10L))
    }

    @Test
    fun budgetIsStrictlyUnderOneHundredMilliseconds() {
        assertTrue(LatencyProbe.withinBudget(0L))
        assertTrue(LatencyProbe.withinBudget(99L))
        assertFalse(LatencyProbe.withinBudget(100L))
        assertEquals(100L, LatencyProbe.LOCAL_SEND_BUDGET_MS)
    }

    @Test
    fun statusLineNamesRegistrationConnectionAndLatency() {
        assertEquals(
            "已注册 · HID 已连接 · 12 ms",
            StatusLine.format(RegistrationLabel.REGISTERED, connected = true, latencyMs = 12L),
        )
        assertEquals(
            "正在注册 · 无主机 · —",
            StatusLine.format(RegistrationLabel.REGISTERING, connected = false, latencyMs = null),
        )
        assertEquals(
            "未注册 · 无主机 · —",
            StatusLine.format(RegistrationLabel.NOT_REGISTERED, connected = false, latencyMs = null),
        )
    }
}
