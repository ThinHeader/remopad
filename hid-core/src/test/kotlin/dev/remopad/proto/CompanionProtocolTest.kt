package dev.remopad.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionProtocolTest {
    @Test
    fun roundTripKeyAndVoicePcm() {
        val key = CompanionProtocol.message(
            type = "key",
            id = "1",
            ts = 10L,
            extra = mapOf("action" to "down", "code" to "up", "mods" to 0),
        )
        val encoded = CompanionProtocol.encode(key)
        val buffer = FrameBuffer()
        val split = buffer.append(encoded.copyOf(3))
        assertTrue(split.isEmpty())
        val frames = buffer.append(encoded.copyOfRange(3, encoded.size))
        assertEquals(1, frames.size)
        val parsed = CompanionProtocol.parseFlat(frames[0])
        assertEquals("1", parsed["v"])
        assertEquals("key", parsed["t"])
        assertEquals("down", parsed["action"])
        assertEquals("up", parsed["code"])
        assertEquals("0", parsed["mods"])
    }

    @Test
    fun voiceChunkSurvivesQuotes() {
        val pcm = CompanionProtocol.message(
            type = "voice",
            id = "9",
            ts = 11L,
            extra = mapOf("phase" to "pcm", "rate" to 16000, "b64" to "abc+/=", "fmt" to "s16le"),
        )
        val frames = FrameBuffer().append(CompanionProtocol.encode(pcm))
        val parsed = CompanionProtocol.parseFlat(frames.single())
        assertEquals("pcm", parsed["phase"])
        assertEquals("abc+/=", parsed["b64"])
        assertEquals("16000", parsed["rate"])
    }
}
