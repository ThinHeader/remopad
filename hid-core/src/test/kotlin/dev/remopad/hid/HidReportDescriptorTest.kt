package dev.remopad.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HidReportDescriptorTest {
    @Test
    fun descriptorFitsTheSdpLimitAndParsesAsTwoReports() {
        val bytes = HidReportDescriptor.BYTES
        assertTrue(bytes.size < HidReportDescriptor.MAX_SDP_BYTES)
        val parsed = parseHidDescriptor(bytes)
        assertEquals(2, parsed.applicationCollections)
        val keyboard = parsed.reports.getValue(1)
        val consumer = parsed.reports.getValue(2)
        assertEquals(64, keyboard.inputBits)
        assertEquals(8, keyboard.outputBits)
        assertEquals(HidUsage.PAGE_KEYBOARD, keyboard.usagePageAtLastInput)
        assertTrue(keyboard.logicalMaxAtLastInput >= HidUsage.KEYBOARD_UP)
        assertEquals(16, consumer.inputBits)
        assertEquals(0, consumer.outputBits)
        assertEquals(HidUsage.PAGE_CONSUMER, consumer.usagePageAtLastInput)
        assertEquals(HidReportEncoder.CONSUMER_USAGE_MAX, consumer.logicalMaxAtLastInput)
    }
}
