package jukebox.music

import jukebox.music.ui.components.hiResArtUrl
import jukebox.music.ui.components.ytimgFallbackUrl
import jukebox.music.ui.screens.artUrls
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Album-art URL order for the full player (Echo's order).
 *
 * Worth a test because the failure is silent: the wrong order does not crash, it just
 * shows a soft picture. The soft art was the queue's ~544px InnerTube thumbnail
 * stretched to a full-width box, so the hi-res variant has to lead — square
 * Google art at `=w1200-h1200` first, then the ytimg ladder
 * maxres -> hq720 -> stored URL, so tracks with no maxres still land on a
 * sharp-enough frame instead of a letter tile.
 */
class ArtUrlsTest {

    @Test
    fun `a youtube song leads with the hi-res thumbnail`() {
        val urls = artUrls("abc123", "https://lh3.googleusercontent.com/xyz=w544-h544")
        assertEquals("https://lh3.googleusercontent.com/xyz=w1200-h1200", urls.first())
        assertEquals("https://i.ytimg.com/vi/abc123/maxresdefault.jpg", urls[1])
    }

    @Test
    fun `a track with no maxres still gets the api thumbnail instead of a letter tile`() {
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/abc123/maxresdefault.jpg",
                "https://i.ytimg.com/vi/abc123/hq720.jpg",
                "https://x/w544"
            ),
            artUrls("abc123", "https://x/w544")
        )
    }

    @Test
    fun `hiResArtUrl asks ytimg for maxres and googleusercontent for 1200`() {
        assertEquals(
            "https://i.ytimg.com/vi/abc123/maxresdefault.jpg",
            hiResArtUrl("https://i.ytimg.com/vi/abc123/mqdefault.jpg")
        )
        assertEquals(
            "https://lh3.googleusercontent.com/xyz=w1200-h1200",
            hiResArtUrl("https://lh3.googleusercontent.com/xyz=w544-h544")
        )
        assertEquals("https://example.com/a.jpg", hiResArtUrl("https://example.com/a.jpg"))
        assertEquals(null, hiResArtUrl(null))
        assertEquals(null, hiResArtUrl(""))
    }

    @Test
    fun `ytimg fallback walks maxres to hq720 to hqdefault`() {
        assertEquals(
            "https://i.ytimg.com/vi/abc123/hq720.jpg",
            ytimgFallbackUrl("https://i.ytimg.com/vi/abc123/maxresdefault.jpg")
        )
        assertEquals(
            "https://i.ytimg.com/vi/abc123/hqdefault.jpg",
            ytimgFallbackUrl("https://i.ytimg.com/vi/abc123/hq720.jpg")
        )
        assertEquals(null, ytimgFallbackUrl("https://i.ytimg.com/vi/abc123/hqdefault.jpg"))
        assertEquals(null, ytimgFallbackUrl("https://lh3.googleusercontent.com/xyz=w1200-h1200"))
    }

    @Test
    fun `a local song never asks ytimg, its media store uri is all the art there is`() {
        assertEquals(
            listOf("content://media/external/audio/albumart/9"),
            artUrls("local:content://media/audio/media/9", "content://media/external/audio/albumart/9")
        )
    }

    @Test
    fun `a local song with no stored art falls back to its own track uri`() {
        assertEquals(
            listOf("content://media/audio/media/9"),
            artUrls("local:content://media/audio/media/9", null)
        )
        assertEquals(
            listOf("content://media/audio/media/9"),
            artUrls("local:content://media/audio/media/9", "")
        )
    }

    @Test
    fun `a stored albumart zero is replaced by the track uri`() {
        assertEquals(
            listOf("content://media/audio/media/9"),
            artUrls(
                "local:content://media/audio/media/9",
                "content://media/external/audio/albumart/0"
            )
        )
    }

    @Test
    fun `nothing playing asks for no image at all`() {
        assertEquals(emptyList<String>(), artUrls("", "https://x/w544"))
    }
}