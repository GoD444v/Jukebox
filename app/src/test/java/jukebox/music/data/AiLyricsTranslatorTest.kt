package jukebox.music.data

import jukebox.music.data.lyrics.AiLyricsTranslator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pins the chat-reply parsing: AI providers wrap JSON arrays in prose and
 * code fences, and a count mismatch must reject (caller falls back per-line)
 * rather than misalign translations onto the wrong lines.
 */
class AiLyricsTranslatorTest {

    @Test
    fun `plain json array parses`() {
        assertEquals(
            listOf("Hallo", "Welt"),
            AiLyricsTranslator.parseChatContent("[\"Hallo\", \"Welt\"]", 2)
        )
    }

    @Test
    fun `fenced reply parses`() {
        assertEquals(
            listOf("Hallo"),
            AiLyricsTranslator.parseChatContent("```json\n[\"Hallo\"]\n```", 1)
        )
    }

    @Test
    fun `prose around the array is tolerated`() {
        assertEquals(
            listOf("Hallo", "Welt"),
            AiLyricsTranslator.parseChatContent("Here is the result: [\"Hallo\", \"Welt\"] done.", 2)
        )
    }

    @Test
    fun `count mismatch is rejected`() {
        assertNull(AiLyricsTranslator.parseChatContent("[\"only one\"]", 2))
    }

    @Test
    fun `non json is rejected`() {
        assertNull(AiLyricsTranslator.parseChatContent("Hallo Welt", 2))
    }
}
