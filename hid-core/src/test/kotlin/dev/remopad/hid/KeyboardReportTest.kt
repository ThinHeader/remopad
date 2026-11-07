package dev.remopad.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardReportTest {
    @Test
    fun lettersAreSequentialFromA() {
        assertEquals(0x04, HidUsage.keyboardLetter('a'))
        assertEquals(0x04, HidUsage.keyboardLetter('A'))
        assertEquals(0x1D, HidUsage.keyboardLetter('z'))
        assertEquals(HidUsage.KEYBOARD_Z, HidUsage.keyboardLetter('Z'))
        ('b'..'y').forEach { letter ->
            val usage = HidUsage.keyboardLetter(letter)
            assertTrue(usage in 0x05..0x1C)
        }
    }

    @Test
    fun shiftIsAModifierBitNotADifferentUsage() {
        val plain = KeyboardReportEncoder.press(HidUsage.keyboardLetter('a'), shift = false)
        val capital = KeyboardReportEncoder.press(HidUsage.keyboardLetter('A'), shift = true)
        assertEquals(KeyboardReportEncoder.REPORT_ID, plain.id)
        assertEquals(0.toByte(), plain.data[0])
        assertEquals(0x04.toByte(), plain.data[2])
        assertEquals(KeyboardReportEncoder.LEFT_SHIFT.toByte(), capital.data[0])
        assertEquals(0x04.toByte(), capital.data[2])
    }

    @Test
    fun editingKeysAndArrowsUseTheKeyboardPage() {
        assertUsage(HidUsage.KEYBOARD_ENTER, 0x28)
        assertUsage(HidUsage.KEYBOARD_BACKSPACE, 0x2A)
        assertUsage(HidUsage.KEYBOARD_SPACE, 0x2C)
        assertUsage(HidUsage.KEYBOARD_LEFT, 0x50)
        assertUsage(HidUsage.KEYBOARD_DOWN, 0x51)
        assertUsage(HidUsage.KEYBOARD_UP, 0x52)
        assertUsage(HidUsage.KEYBOARD_RIGHT, 0x4F)
    }

    @Test
    fun releaseClearsModifierAndSlots() {
        val release = KeyboardReportEncoder.release()
        assertEquals(0, release.id)
        assertTrue(release.data.all { it == 0.toByte() })
        assertEquals(8, release.data.size)
    }

    @Test
    fun descriptorIsOneKeyboardCollectionWithoutAReportId() {
        val bytes = KeyboardReportDescriptor.BYTES
        assertTrue(bytes.size < HidReportDescriptor.MAX_SDP_BYTES)
        assertFalse(bytes.contentEquals(HidReportDescriptor.BYTES))
        val parsed = parseHidDescriptor(bytes)
        assertEquals(1, parsed.applicationCollections)
        assertEquals(setOf(0), parsed.reports.keys)
        val keyboard = parsed.reports.getValue(0)
        assertEquals(64, keyboard.inputBits)
        assertEquals(8, keyboard.outputBits)
        assertEquals(HidUsage.PAGE_KEYBOARD, keyboard.usagePageAtLastInput)
        assertTrue(keyboard.logicalMaxAtLastInput >= HidUsage.KEYBOARD_UP)
        assertTrue(keyboard.logicalMaxAtLastInput >= HidUsage.KEYBOARD_BACKSPACE)
    }

    private fun assertUsage(usage: Int, expected: Int) {
        assertEquals(expected, usage)
        val report = KeyboardReportEncoder.press(usage, shift = false)
        assertEquals(expected.toByte(), report.data[2])
        assertEquals(0.toByte(), report.data[0])
    }
}
