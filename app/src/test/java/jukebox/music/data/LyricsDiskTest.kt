package jukebox.music.data

import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricWord
import jukebox.music.data.models.LyricsResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Pins the on-disk lyrics round-trip: lyrics saved at download time must come
 * back intact on a later cold start, or an offline downloaded song falls back
 * to the "connect to internet" message this cache exists to prevent.
 */
class LyricsDiskTest {

    private val dir: File = Files.createTempDirectory("lyrics-disk-test").toFile()

    private fun repo() = LyricsRepository(cacheDirProvider = { dir })

    @Test
    fun `synced lyrics with words survive the disk round trip`() {
        val original = LyricsResponse(
            lines = listOf(
                LyricLine(
                    timeMs = 1_000,
                    text = "Hello world",
                    words = listOf(
                        // spaceAfter=false: a syllable fragment that must join
                        // the next word ("gold"+"en"), not split it.
                        LyricWord("Hello", 1_000, 1_400, spaceAfter = false),
                        LyricWord("world", 1_450, 1_900)
                    ),
                    translation = "Bonjour le monde",
                    romanized = "annyeong"
                ),
                LyricLine(timeMs = 2_500, text = "Second line")
            ),
            plainText = "Hello world\nSecond line",
            provider = "LRCLIB"
        )
        repo().saveToDisk("Some Song", "Some Artist", original)
        assertEquals(original, repo().loadFromDisk("Some Song", "Some Artist"))
    }

    @Test
    fun `lookup is case and whitespace insensitive like the memory cache`() {
        val original = LyricsResponse(listOf(LyricLine(500, "La")), "La")
        repo().saveToDisk("  My Song ", "THE BAND", original)
        assertEquals(original, repo().loadFromDisk("my song", "the band"))
    }

    @Test
    fun `a song never saved has no disk lyrics`() {
        assertNull(repo().loadFromDisk("Never Saved", "Nobody"))
    }

    @Test
    fun `empty lyrics are not written`() {
        repo().saveToDisk("Empty", "Nobody", LyricsResponse(emptyList(), ""))
        assertNull(repo().loadFromDisk("Empty", "Nobody"))
    }
}
