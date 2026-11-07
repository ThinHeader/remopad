package dev.remopad.hid

import org.junit.Assert.assertTrue
import org.junit.Test

class CompositeReportDescriptorTest {
    @Test
    fun oneRecordHoldsKeyboardConsumerAndMouse() {
        val bytes = CompositeReportDescriptor.BYTES
        assertTrue(bytes.size < HidReportDescriptor.MAX_SDP_BYTES)
        assertTrue(contains(bytes, 0x85, 0x01))
        assertTrue(contains(bytes, 0x85, 0x02))
        assertTrue(contains(bytes, 0x85, CompositeReportDescriptor.MOUSE_REPORT_ID))
        assertTrue(bytes.size > HidReportDescriptor.BYTES.size)
    }

    private fun contains(bytes: ByteArray, a: Int, b: Int): Boolean {
        for (index in 0 until bytes.size - 1) {
            if (bytes[index] == a.toByte() && bytes[index + 1] == b.toByte()) return true
        }
        return false
    }
}
