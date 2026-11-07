package dev.remopad.hid

internal class ParsedDescriptor(
    val applicationCollections: Int,
    val reports: Map<Int, ReportShape>,
)

internal class ReportShape(
    var inputBits: Int = 0,
    var outputBits: Int = 0,
    var usagePageAtLastInput: Int = 0,
    var logicalMaxAtLastInput: Int = 0,
)

/**
 * Walks HID 1.11 short items. Long items are rejected. Test oracle only.
 */
internal fun parseHidDescriptor(descriptor: ByteArray): ParsedDescriptor {
    var index = 0
    var usagePage = 0
    var reportId = 0
    var reportSize = 0
    var reportCount = 0
    var logicalMax = 0
    var depth = 0
    var applications = 0
    val reports = linkedMapOf<Int, ReportShape>()

    while (index < descriptor.size) {
        val prefix = descriptor[index].toInt() and 0xFF
        index += 1
        if (prefix == 0xFE) error("long item is not used in this descriptor")
        val size = when (val sizeCode = prefix and 0x03) {
            0 -> 0
            1 -> 1
            2 -> 2
            3 -> 4
            else -> error("size $sizeCode")
        }
        if (index + size > descriptor.size) error("truncated item at $index")
        var value = 0
        for (byteIndex in 0 until size) {
            value = value or ((descriptor[index + byteIndex].toInt() and 0xFF) shl (8 * byteIndex))
        }
        index += size
        val type = (prefix shr 2) and 0x03
        val tag = (prefix shr 4) and 0x0F
        when (type) {
            1 -> when (tag) {
                0 -> usagePage = value
                2 -> logicalMax = value
                7 -> reportSize = value
                8 -> reportId = value
                9 -> reportCount = value
            }
            0 -> when (tag) {
                0xA -> {
                    depth += 1
                    if (depth == 1 && value == 0x01) applications += 1
                }
                0xC -> depth -= 1
                0x8 -> {
                    val shape = reports.getOrPut(reportId) { ReportShape() }
                    shape.inputBits += reportSize * reportCount
                    shape.usagePageAtLastInput = usagePage
                    shape.logicalMaxAtLastInput = logicalMax
                }
                0x9 -> {
                    val shape = reports.getOrPut(reportId) { ReportShape() }
                    shape.outputBits += reportSize * reportCount
                }
            }
        }
    }
    check(depth == 0) { "unbalanced collection" }
    return ParsedDescriptor(applications, reports)
}
