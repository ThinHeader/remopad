package dev.remopad.proto

import java.nio.charset.StandardCharsets

/**
 * Length-prefixed JSON frames shared by the phone and the desktop helper.
 *
 * ```
 * [u32 big-endian byte length][utf-8 JSON object]
 * ```
 *
 * Every object has `v`, `t`, `id`, and `ts`. Voice PCM is base64 inside the
 * JSON (`phase` = start | pcm | stop). 16 kHz mono signed 16-bit little-endian.
 * A later revision may add a binary frame; this MVP stays on JSON.
 */
object CompanionProtocol {
    const val VERSION: Int = 1
    const val TCP_PORT: Int = 47321
    const val SPP_UUID: String = "00001101-0000-1000-8000-00805F9B34FB"
    const val MAX_BODY_BYTES: Int = 1_000_000

    fun encode(fields: Map<String, Any?>): ByteArray {
        val json = buildJson(fields).toByteArray(StandardCharsets.UTF_8)
        require(json.size <= MAX_BODY_BYTES) { "Frame is ${json.size} bytes" }
        val out = ByteArray(4 + json.size)
        val n = json.size
        out[0] = (n ushr 24).toByte()
        out[1] = (n ushr 16).toByte()
        out[2] = (n ushr 8).toByte()
        out[3] = n.toByte()
        json.copyInto(out, destinationOffset = 4)
        return out
    }

    fun message(
        type: String,
        id: String,
        ts: Long,
        extra: Map<String, Any?> = emptyMap(),
    ): Map<String, Any?> {
        val fields = LinkedHashMap<String, Any?>()
        fields["v"] = VERSION
        fields["t"] = type
        fields["id"] = id
        fields["ts"] = ts
        extra.forEach { (key, value) -> fields[key] = value }
        return fields
    }

    fun buildJson(fields: Map<String, Any?>): String {
        val body = fields.entries.joinToString(",") { (key, value) ->
            "${quote(key)}:${jsonValue(value)}"
        }
        return "{$body}"
    }

    fun parseFlat(json: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var i = json.indexOf('{')
        if (i < 0) return out
        i += 1
        while (i < json.length) {
            while (i < json.length && json[i].isWhitespace()) i++
            if (i >= json.length || json[i] == '}') break
            if (json[i] != '"') break
            val key = readString(json, i)
            i = key.second
            while (i < json.length && (json[i].isWhitespace() || json[i] == ':')) i++
            if (i >= json.length) break
            val value: Pair<String, Int> = if (json[i] == '"') {
                readString(json, i)
            } else {
                val start = i
                while (i < json.length && json[i] != ',' && json[i] != '}') i++
                json.substring(start, i).trim() to i
            }
            out[key.first] = value.first
            i = value.second
            while (i < json.length && json[i].isWhitespace()) i++
            if (i < json.length && json[i] == ',') i++
        }
        return out
    }

    private fun jsonValue(value: Any?): String = when (value) {
        null -> "null"
        is Boolean -> if (value) "true" else "false"
        is Int, is Long -> value.toString()
        is Number -> value.toString()
        else -> quote(value.toString())
    }

    private fun quote(text: String): String {
        val escaped = buildString(text.length + 8) {
            append('"')
            text.forEach { ch ->
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
            append('"')
        }
        return escaped
    }

    private fun readString(json: String, openQuote: Int): Pair<String, Int> {
        val out = StringBuilder()
        var i = openQuote + 1
        while (i < json.length) {
            val ch = json[i]
            if (ch == '\\' && i + 1 < json.length) {
                when (val esc = json[i + 1]) {
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    else -> out.append(esc)
                }
                i += 2
                continue
            }
            if (ch == '"') return out.toString() to (i + 1)
            out.append(ch)
            i++
        }
        return out.toString() to i
    }
}

/** Pulls complete JSON bodies out of a TCP or RFCOMM byte stream. */
class FrameBuffer {
    private var buf = ByteArray(0)

    fun append(chunk: ByteArray): List<String> {
        if (chunk.isEmpty()) return emptyList()
        buf += chunk
        val frames = mutableListOf<String>()
        while (buf.size >= 4) {
            val length = ((buf[0].toInt() and 0xFF) shl 24) or
                ((buf[1].toInt() and 0xFF) shl 16) or
                ((buf[2].toInt() and 0xFF) shl 8) or
                (buf[3].toInt() and 0xFF)
            if (length < 2 || length > CompanionProtocol.MAX_BODY_BYTES) {
                buf = ByteArray(0)
                throw IllegalArgumentException("Bad frame length $length")
            }
            if (buf.size < 4 + length) break
            frames += buf.copyOfRange(4, 4 + length).toString(StandardCharsets.UTF_8)
            buf = buf.copyOfRange(4 + length, buf.size)
        }
        return frames
    }
}
