package jukebox.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pins the URI parsing the artwork resolver depends on. The extraction itself
 * needs a device (MediaMetadataRetriever), but a wrong parse here silently
 * ships letter tiles: `albumart/0` read as a real album, or a track id read
 * from the wrong segment.
 */
class LocalArtExtractorTest {

    @Test
    fun `media id comes from the track uri`() {
        assertEquals(
            123L,
            LocalArtExtractor.mediaIdOf("content://media/external/audio/media/123")
        )
    }

    @Test
    fun `a non numeric tail has no media id`() {
        assertNull(LocalArtExtractor.mediaIdOf("content://media/external/audio/media/abc"))
        assertNull(LocalArtExtractor.mediaIdOf(""))
        assertNull(LocalArtExtractor.mediaIdOf("file:///storage/emulated/0/Music/a.mp3"))
    }

    @Test
    fun `album id only counts inside an albumart uri`() {
        assertEquals(
            42L,
            LocalArtExtractor.albumIdOf("content://media/external/audio/albumart/42")
        )
        // 0 is the "no album" sentinel, not an album.
        assertNull(LocalArtExtractor.albumIdOf("content://media/external/audio/albumart/0"))
        // A track uri carries no album id even though it ends in a number.
        assertNull(LocalArtExtractor.albumIdOf("content://media/external/audio/media/42"))
        assertNull(LocalArtExtractor.albumIdOf(""))
    }

    @Test
    fun `cache names key on track and modification time`() {
        assertEquals("7_99_v2.jpg", LocalArtExtractor.artFileName(7L, 99L))
        assertEquals("7_99_v2.none", LocalArtExtractor.noneFileName(7L, 99L))
    }
}
