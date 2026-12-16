package jukebox.music.data.export

import jukebox.music.data.models.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the thumbnail URLs an export will try.
 *
 * Every case here is a shape YouTube actually returned at some point: a
 * protocol-relative `//lh3…` host, a plain `http://` URL, a row with no URL at
 * all, and a local file. The first three used to produce an exported file with
 * no cover, because the only URL tried was the one on the row.
 */
class CoverArtTest {

    private fun song(videoId: String, thumbnailUrl: String = "") = SearchResult(
        videoId = videoId,
        title = "Title",
        artist = "Artist",
        thumbnailUrl = thumbnailUrl
    )

    @Test
    fun `protocol relative thumbnail becomes an https candidate`() {
        val urls = CoverArt.candidates(song("dQw4w9WgXcQ", "//lh3.googleusercontent.com/abc=w60"))
        // The stored row URL is a 60px copy; it stays as a fallback but must not
        // win over the full-size still.
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg", urls.first())
        assertTrue(urls.contains("https://lh3.googleusercontent.com/abc=w60"))
        assertTrue(urls.all { it.startsWith("https://") })
    }

    @Test
    fun `plain http thumbnail is upgraded rather than dropped`() {
        val urls = CoverArt.candidates(song("dQw4w9WgXcQ", "http://i.ytimg.com/vi/dQw4w9WgXcQ/hq.jpg"))
        assertTrue(urls.contains("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq.jpg"))
    }

    @Test
    fun `a row without a thumbnail still gets id derived sizes`() {
        val urls = CoverArt.candidates(song("dQw4w9WgXcQ"))
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg"
            ),
            urls
        )
    }

    @Test
    fun `the sharpest derived url is tried before the stored one`() {
        val urls = CoverArt.candidates(song("dQw4w9WgXcQ", "https://lh3.googleusercontent.com/x=w544"))
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg", urls.first())
        assertEquals("https://lh3.googleusercontent.com/x=w544", urls.last())
        assertEquals(4, urls.size)
        // No duplicate when the stored URL is already one of the derived sizes.
        val dupes = CoverArt.candidates(
            song("dQw4w9WgXcQ", "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg")
        )
        assertEquals(dupes.distinct().size, dupes.size)
    }

    @Test
    fun `a local file never asks youtube for art`() {
        val urls = CoverArt.candidates(song("local:/storage/emulated/0/Music/a.mp3"))
        assertTrue(urls.isEmpty())
        assertFalse(urls.any { it.contains("ytimg") })
    }

    @Test
    fun `jpeg bytes are accepted as jpeg`() {
        val image = CoverArt.classify(jpeg)
        assertFalse(image == null)
        assertFalse(image!!.png)
    }

    @Test
    fun `png bytes are accepted as png`() {
        val image = CoverArt.classify(png)
        assertFalse(image == null)
        assertTrue(image!!.png)
    }

    @Test
    fun `an html error page is rejected instead of being written as art`() {
        val html = "<!doctype html><html><body>404</body></html>".toByteArray()
        assertEquals(null, CoverArt.classify(html))
    }

    @Test
    fun `an empty or truncated response is rejected`() {
        assertEquals(null, CoverArt.classify(ByteArray(0)))
        assertEquals(null, CoverArt.classify(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
    }

    private val jpeg = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
        0x00, 0x10, 'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(),
        0x00, 0x01, 0x00, 0x00, 0x00, 0x00
    )

    private val png = byteArrayOf(
        0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(),
        0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    )
}
