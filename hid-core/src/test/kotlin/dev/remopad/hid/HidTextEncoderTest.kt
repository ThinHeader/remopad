package dev.remopad.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidTextEncoderTest {
    @Test
    fun latinTypesThenEnter() {
        val plan = HidTextEncoder.plan("Ab")
        assertFalse(plan.needsUnicodeHex)
        assertEquals(HidUsage.keyboardLetter('a'), plan.frames[0].usage)
        assertEquals(KeyboardReportEncoder.LEFT_SHIFT, plan.frames[0].modifiers)
        assertEquals(0, plan.frames[2].modifiers)
        assertEquals(HidUsage.keyboardLetter('b'), plan.frames[2].usage)
        assertEquals(HidUsage.KEYBOARD_ENTER, plan.frames.last { it.usage != null }.usage)
    }

    @Test
    fun chineseUsesAltHexAndStillEndsWithEnter() {
        val plan = HidTextEncoder.plan("中")
        assertTrue(plan.needsUnicodeHex)
        assertEquals(KeyboardReportEncoder.LEFT_ALT, plan.frames.first().modifiers)
        assertEquals(HidUsage.KEYBOARD_ENTER, plan.frames.last { it.usage != null }.usage)
    }
}
