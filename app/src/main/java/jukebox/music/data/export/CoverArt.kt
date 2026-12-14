package jukebox.music.data.export

import jukebox.music.data.download.SongCodec
import jukebox.music.data.models.SearchResult
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The cover image for an exported file.
 *
 * Both exporters embed art, not just tags: Android's file pickers and car stereos
 * draw an album cover from the file itself, and a downloaded Jukebox song otherwise
 * arrived in Music/Jukebox as a nameless grey square. The URL is derived from the
 * video id when a result arrived without one, so the same fallback that fills the
 * Downloaded playlist also fills the exported file.
 *
 * Fetching is best-effort. A cover is decoration; an export must not fail because
 * YouTube's thumbnail host was unreachable, so [fetch] returns null and the caller
 * writes the file without art.
 */
internal object CoverArt {

    /** Artwork bytes plus the one format bit the ID3 APIC frame and MP4 `covr` need. */
    class Image(val bytes: ByteArray, val png: Boolean)

    private const val MAX_BYTES = 3 * 1024 * 1024

    fun fetch(song: SearchResult): Image? {
        val url = SongCodec.artworkOf(song.videoId, song.thumbnailUrl)
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        val bytes = runCatching { download(url) }.getOrNull() ?: return null
        if (bytes.size < 12) return null
        return when {
            // JPEG SOI + APP0/APP1 marker.
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> Image(bytes, png = false)
            // PNG signature.
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> Image(bytes, png = true)
            // A WebP or an HTML error page cannot go into an APIC frame or covr
            // without lying about its MIME type, and players show a broken image.
            else -> null
        }
    }

    private fun download(url: String): ByteArray? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Jukebox/2.1")
            setRequestProperty("Accept", "image/jpeg,image/png,image/*;q=0.8")
        }
        try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { input ->
                val out = ByteArrayOutputStream(64 * 1024)
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size() + read > MAX_BYTES) return null
                    out.write(buffer, 0, read)
                }
                return out.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }
}
