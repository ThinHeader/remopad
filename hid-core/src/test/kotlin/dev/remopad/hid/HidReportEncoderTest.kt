package dev.remopad.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidReportEncoderTest {
    @Test
    fun arrowsAndOkUseTheKeyboardPage() {
        assertKey(HidKey.DPAD_UP, HidReportEncoder.KEYBOARD_REPORT_ID, byteArrayOf(0, 0, 0x52, 0, 0, 0, 0, 0))
        assertKey(HidKey.DPAD_DOWN, HidReportEncoder.KEYBOARD_REPORT_ID, byteArrayOf(0, 0, 0x51, 0, 0, 0, 0, 0))
        assertKey(HidKey.DPAD_LEFT, HidReportEncoder.KEYBOARD_REPORT_ID, byteArrayOf(0, 0, 0x50, 0, 0, 0, 0, 0))
        assertKey(HidKey.DPAD_RIGHT, HidReportEncoder.KEYBOARD_REPORT_ID, byteArrayOf(0, 0, 0x4F, 0, 0, 0, 0, 0))
        assertKey(HidKey.OK, HidReportEncoder.KEYBOARD_REPORT_ID, byteArrayOf(0, 0, 0x28, 0, 0, 0, 0, 0))
        assertKey(HidKey.DELETE, HidReportEncoder.KEYBOARD_REPORT_ID, byteArrayOf(0, 0, 0x2A, 0, 0, 0, 0, 0))
        assertKey(HidKey.ENTER, HidReportEncoder.KEYBOARD_REPORT_ID, byteArrayOf(0, 0, 0x28, 0, 0, 0, 0, 0))
        assertKey(HidKey.SPACE, HidReportEncoder.KEYBOARD_REPORT_ID, byteArrayOf(0, 0, 0x2C, 0, 0, 0, 0, 0))
    }

    @Test
    fun homeBackAndVolumeUseTheConsumerPageLittleEndian() {
        assertKey(HidKey.HOME, HidReportEncoder.CONSUMER_REPORT_ID, byteArrayOf(0x23, 0x02))
        assertKey(HidKey.BACK, HidReportEncoder.CONSUMER_REPORT_ID, byteArrayOf(0x24, 0x02))
        assertKey(HidKey.VOLUME_UP, HidReportEncoder.CONSUMER_REPORT_ID, byteArrayOf(0xE9.toByte(), 0x00))
        assertKey(HidKey.VOLUME_DOWN, HidReportEncoder.CONSUMER_REPORT_ID, byteArrayOf(0xEA.toByte(), 0x00))
        assertKey(HidKey.MENU, HidReportEncoder.CONSUMER_REPORT_ID, byteArrayOf(0x40, 0x00))
    }

    @Test
    fun powerSendsConsumerPower() {
        assertEquals(MappingConfidence.PUBLISHED, HidKey.POWER.confidence)
        assertKey(HidKey.POWER, HidReportEncoder.CONSUMER_REPORT_ID, byteArrayOf(0x30, 0x00))
    }

    @Test
    fun releaseIsAllZerosOnTheSameReportId() {
        HidKey.entries.filter { it.confidence != MappingConfidence.NOT_HID }.forEach { key ->
            val press = HidReportEncoder.reportFor(key, pressed = true)
            val release = HidReportEncoder.reportFor(key, pressed = false)
            assertEquals(press.id, release.id)
            assertTrue(release.data.all { it == 0.toByte() })
            assertFalse(press.data.all { it == 0.toByte() })
        }
    }

    @Test
    fun backCanBeSwitchedToKeyboardEscapeWithoutSendingBoth() {
        val escape = HidReportEncoder.reportFor(
            HidKey.BACK,
            pressed = true,
            back = BackKeyStrategy.KEYBOARD_ESCAPE,
        )
        assertEquals(HidReportEncoder.KEYBOARD_REPORT_ID, escape.id)
        assertEquals(0x29.toByte(), escape.data[2])
        assertEquals(HidKeyMap.DEFAULT_BACK, BackKeyStrategy.CONSUMER_AC_BACK)
    }

    @Test
    fun publishedKeysAreNotMarkedTbd() {
        val published = HidKey.entries.filter { it.confidence != MappingConfidence.NOT_HID }
        assertTrue(published.all { it.confidence == MappingConfidence.PUBLISHED })
    }

    @Test
    fun outOfRangeUsagesAreRejected() {
        assertThrows { HidReportEncoder.keyboardPress(0) }
        assertThrows { HidReportEncoder.keyboardPress(0x100) }
        assertThrows { HidReportEncoder.consumerPress(0) }
        assertThrows { HidReportEncoder.consumerPress(0x0400) }
    }

    private fun assertKey(key: HidKey, reportId: Int, data: ByteArray) {
        val report = HidReportEncoder.reportFor(key, pressed = true)
        assertEquals(reportId, report.id)
        assertTrue(report.data.contentEquals(data))
    }

    private fun assertThrows(body: () -> Unit) {
        try {
            body()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected IllegalArgumentException")
    }
}
