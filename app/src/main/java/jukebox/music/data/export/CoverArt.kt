package jukebox.music.data.export

import jukebox.music.data.models.SearchResult
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The cover image for an exported file.
 *
 * Both exporters embed art, not just tags: Android's file pickers and car stereos
 * draw an album cover from the file itself, and a downloaded Jukebox song otherwise
 * arrived in Music/Jukebox as a nameless grey square.
 *
 * A YouTube id is its own thumbnail address, so the URL is never trusted on its
 * own: the row's stored URL is tried first, then the id-derived sizes. Search
 * results sometimes carry a protocol-relative `//lh3…` URL, sometimes only a
 * 60px `=w60-h60` one, and a few carry none at all — every one of those wrote a
 * file with no cover until the fallbacks below existed.
 *
 * Fetching is best-effort. A cover is decoration; an export must not fail because
 * YouTube's thumbnail host was unreachable, so [fetch] returns null and the
 * caller writes the file without art.
 */
internal object CoverArt {

    /** Artwork bytes plus the one format bit the ID3 APIC frame and MP4 `covr` need. */
    class Image(val bytes: ByteArray, val png: Boolean)

    private const val MAX_BYTES = 3 * 1024 * 1024

    fun fetch(song: SearchResult): Image? {
        for (url in candidates(song)) {
            val bytes = runCatching { download(url) }.getOrNull() ?: continue
            classify(bytes)?.let { return it }
        }
        runCatching {
            android.util.Log.w("JukeboxExport", "No usable cover for ${song.videoId}")
        }
        return null
    }

    /** Candidate URLs, best first, without duplicates. Internal so a test can pin them. */
    internal fun candidates(song: SearchResult): List<String> {
        val out = LinkedHashSet<String>()
        val id = song.videoId
        // A local file's id is "local:<path>" and has no thumbnail host.
        if (!id.startsWith("local:") && id.length == 11) {
            // maxres is the sharpest cover and 404s for older uploads, so the
            // known-available sizes follow it rather than replacing it. It goes
            // FIRST: playlist rows routinely hand back a 60–120px lh3 thumbnail,
            // and taking that just because it answered first embedded a cover so
            // small that players drew it as a smudge. The row URL stays as a
            // last resort for hosts that are not YouTube.
            out.add("https://i.ytimg.com/vi/$id/maxresdefault.jpg")
            out.add("https://i.ytimg.com/vi/$id/hqdefault.jpg")
            out.add("https://i.ytimg.com/vi/$id/mqdefault.jpg")
            normalize(song.thumbnailUrl)?.let(out::add)
        } else {
            normalize(song.thumbnailUrl)?.let(out::add)
        }
        return out.toList()
    }

    /**
     * `//host/path` and `http://host/path` both appear in YouTube payloads and
     * neither opens directly; everything else is passed through untouched, size
     * suffix included.
     */
    private fun normalize(raw: String): String? {
        val url = raw.trim()
        if (url.isEmpty()) return null
        val absolute = when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://") -> "https://" + url.removePrefix("http://")
            else -> url
        }
        return absolute.takeIf { it.startsWith("https://") }
    }

    /** Internal so a test can pin which responses become real art and which are dropped. */
    internal fun classify(bytes: ByteArray): Image? {
        if (bytes.size < 12) return null
        return when {
            // JPEG SOI + APP0/APP1 marker.
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> Image(bytes, png = false)
            // PNG signature.
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> Image(bytes, png = true)
            // WebP is what YouTube's CDN returns for some size suffixes and for
            // clients that accept it. Neither an APIC frame nor an m4a `covr`
            // entry can declare it honestly, so it is re-encoded rather than
            // dropped.
            isWebp(bytes) -> transcode(bytes)
            else -> null
        }
    }

    private fun isWebp(bytes: ByteArray): Boolean =
        bytes.size > 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()

    /** Decodes anything Android understands and writes it back as JPEG. */
    private fun transcode(bytes: ByteArray): Image? = runCatching {
        val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: return null
        val out = ByteArrayOutputStream(64 * 1024)
        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
        bitmap.recycle()
        out.toByteArray().takeIf { it.size > 12 }?.let { Image(it, png = false) }
    }.getOrNull()

    private fun download(url: String): ByteArray? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Jukebox/2.1")
            // No `image/*`: Google reads it as permission to answer with WebP,
            // which is one more format the tags would have to lie about. Asking
            // for jpeg/png only gets the JPEG bytes the CDN already stores.
            setRequestProperty("Accept", "image/jpeg,image/png")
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
