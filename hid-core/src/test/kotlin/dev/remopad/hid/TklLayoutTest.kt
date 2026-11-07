package dev.remopad.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TklLayoutTest {
    @Test
    fun layoutIsAn87KeyTklWithoutANumpad() {
        val keys = TklLayout.keys()
        assertEquals(TklLayout.KEY_COUNT, keys.size)
        assertEquals(87, keys.size)
        assertTrue(keys.none { it.usage in KEYPAD_USAGES })
        assertEquals(12, keys.count { it.usage in HidUsage.KEYBOARD_F1..HidUsage.KEYBOARD_F12 })
        assertEquals(8, keys.count { it.isModifier })
        assertTrue(keys.any { it.usage == HidUsage.KEYBOARD_ESCAPE })
        assertTrue(keys.any { it.usage == HidUsage.KEYBOARD_APPLICATION })
        assertTrue(keys.none { it.spoken.contains("Num") })
    }

    @Test
    fun rowsLineUpWithTheNavCluster() {
        val rows = TklLayout.rows
        assertEquals(6, rows.size)
        assertClose(TklLayout.WIDTH_UNITS, widthOf(rows[0]))
        assertClose(TklLayout.WIDTH_UNITS, widthOf(rows[1]))
        assertClose(TklLayout.WIDTH_UNITS, widthOf(rows[2]))
        assertClose(TklLayout.WIDTH_UNITS, widthOf(rows[3]))
        assertClose(TklLayout.WIDTH_UNITS, widthOf(rows[4]))
        assertClose(TklLayout.WIDTH_UNITS, widthOf(rows[5]))
    }

    @Test
    fun heldShiftStaysWhenTheLetterReleases() {
        val held = KeyboardReportEncoder.report(
            KeyboardReportEncoder.LEFT_SHIFT or KeyboardReportEncoder.LEFT_CTRL,
            usage = null,
        )
        assertEquals(0x03.toByte(), held.data[0])
        assertEquals(0.toByte(), held.data[2])
        val withLetter = KeyboardReportEncoder.report(KeyboardReportEncoder.RIGHT_GUI, HidUsage.keyboardLetter('a'))
        assertEquals(KeyboardReportEncoder.RIGHT_GUI.toByte(), withLetter.data[0])
        assertEquals(0x04.toByte(), withLetter.data[2])
    }

    private fun widthOf(row: List<TklSlot>): Float = row.sumOf { slot ->
        when (slot) {
            is TklSlot.Gap -> slot.widthUnits.toDouble()
            is TklSlot.Key -> slot.key.widthUnits.toDouble()
        }
    }.toFloat()

    private fun assertClose(expected: Float, actual: Float) {
        assertTrue("expected $expected but was $actual", abs(expected - actual) < 0.01f)
    }

    private companion object {
        val KEYPAD_USAGES = 0x53..0x63
    }
}
