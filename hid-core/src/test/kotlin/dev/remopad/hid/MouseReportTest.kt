package dev.remopad.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MouseReportTest {
    @Test
    fun buttonsAndAxesPackIntoFourBytes() {
        val left = MouseReportEncoder.report(MouseReportEncoder.LEFT, 10, -4, 0)
        assertEquals(0, left.id)
        assertEquals(4, left.data.size)
        assertEquals(0x01.toByte(), left.data[0])
        assertEquals(10.toByte(), left.data[1])
        assertEquals((-4).toByte(), left.data[2])
        assertEquals(0.toByte(), left.data[3])

        val both = MouseReportEncoder.report(MouseReportEncoder.LEFT or MouseReportEncoder.RIGHT, 0, 0, 3)
        assertEquals(0x03.toByte(), both.data[0])
        assertEquals(3.toByte(), both.data[3])
    }

    @Test
    fun motionIsClampedToASignedByte() {
        val report = MouseReportEncoder.report(0, 400, -400, 200)
        assertEquals(127.toByte(), report.data[1])
        assertEquals((-127).toByte(), report.data[2])
        assertEquals(127.toByte(), report.data[3])
        assertTrue(MouseReportEncoder.release().data.all { it == 0.toByte() })
    }

    @Test
    fun descriptorIsARelativeMouse() {
        val parsed = parseHidDescriptor(MouseReportDescriptor.BYTES)
        assertEquals(1, parsed.applicationCollections)
        val mouse = parsed.reports.getValue(0)
        assertEquals(32, mouse.inputBits)
        assertEquals(127, mouse.logicalMaxAtLastInput)
        assertEquals(HidUsage.PAGE_GENERIC_DESKTOP, mouse.usagePageAtLastInput)
    }
}
