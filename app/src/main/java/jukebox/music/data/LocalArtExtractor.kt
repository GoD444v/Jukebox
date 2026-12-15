package jukebox.music.data

import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import jukebox.music.data.db.entities.LocalSong
import java.io.File

/**
 * Turns a local file's artwork into a plain JPEG in the cache, once.
 *
 * Local rows arrive pointing at MediaStore URIs — `.../audio/albumart/<albumId>`
 * when the file carries an album tag, or the track's own
 * `.../audio/media/<id>` when it does not. Neither is an image a loader can
 * decode directly on modern Android, which is why the Local list, the mini
 * player and the full player all fell back to the title letter even though the
 * files carried covers. Echo gets away with the albumart URI alone because its
 * exports are written with an album tag, so MediaStore always has a real album
 * row (and a generated thumbnail) for them. Jukebox's MP3/m4a exports carry
 * title, artist and cover but no album, so plenty of rows end up with no album
 * row to lean on.
 *
 * Rather than depending on a Coil fetcher winning over the stock content
 * fetcher, the picture is resolved here, on the IO dispatcher, in per-song
 * order — the track's own thumbnail, then its embedded APIC/covr picture, then
 * the album's — scaled down and written to `cacheDir/localart/`. The row then
 * points at a regular file every loader can open. Files with genuinely no
 * picture get a `.none` marker so the lookup is not repeated on every read,
 * and their thumbnail is blanked (the row renders its letter).
 */
object LocalArtExtractor {

    private const val DIR = "localart"
    // 1280px, not 512: the full player draws this cover ~340dp wide (≈1000px at
    // xxxhdpi), and a 512px JPEG upscaled to that reads soft — the "low quality
    // thumbnail" report. 1280 matches the largest still YouTube serves, so the
    // extraction never throws detail away that the file actually carried.
    private const val MAX_SIZE = 1280

    fun resolve(context: android.content.Context, song: LocalSong): LocalSong {
        val mediaId = mediaIdOf(song.filePath) ?: return song
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        val art = File(dir, artFileName(mediaId, song.dateModified))
        if (art.isFile() && art.length() > 0L) {
            return song.copy(thumbnailUri = Uri.fromFile(art).toString())
        }
        val none = File(dir, noneFileName(mediaId, song.dateModified))
        if (none.isFile()) {
            return if (song.thumbnailUri.startsWith("file:")) song
            else song.copy(thumbnailUri = "")
        }

        val trackUri = runCatching { Uri.parse(song.filePath) }.getOrNull() ?: return song
        var bitmap = thumbnail(context, trackUri) ?: embedded(context, trackUri)
        if (bitmap == null) {
            val albumId = albumIdOf(song.thumbnailUri)
            if (albumId != null) {
                val albumUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId
                )
                bitmap = thumbnail(context, albumUri) ?: embeddedInAlbum(context, albumId)
            }
        }
        if (bitmap == null) {
            runCatching { none.createNewFile() }
            return song.copy(thumbnailUri = "")
        }
        val saved = saveJpeg(bitmap, art)
        bitmap.recycle()
        return if (saved) song.copy(thumbnailUri = Uri.fromFile(art).toString())
        else song.copy(thumbnailUri = "")
    }

    /** MediaStore thumbnail for an album or track URI (API 29+). */
    private fun thumbnail(context: android.content.Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            context.contentResolver.loadThumbnail(uri, Size(MAX_SIZE, MAX_SIZE), null)
        }.getOrNull()
    }

    /** The APIC/covr picture embedded in the file itself. */
    private fun embedded(context: android.content.Context, uri: Uri): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    /** Any track in the album carries the album's picture, even when MediaStore never made a thumbnail. */
    private fun embeddedInAlbum(context: android.content.Context, albumId: Long): Bitmap? =
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.ALBUM_ID} = ?",
                arrayOf(albumId.toString()),
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val trackId = cursor.getLong(0)
                embedded(
                    context,
                    ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, trackId
                    )
                )
            }
        }.getOrNull()

    private fun saveJpeg(source: Bitmap, dest: File): Boolean = runCatching {
        val scaled = scaleDown(source)
        val tmp = File(dest.parentFile, dest.name + ".tmp")
        tmp.outputStream().use { out ->
            val ok = scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            if (!ok) return@use
        }
        if (scaled !== source) scaled.recycle()
        tmp.renameTo(dest) && dest.length() > 0L
    }.getOrElse { false }

    private fun scaleDown(source: Bitmap): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= MAX_SIZE) return source
        val factor = MAX_SIZE.toFloat() / longest
        val w = (source.width * factor).toInt().coerceAtLeast(1)
        val h = (source.height * factor).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    /** The numeric MediaStore id at the end of a track content URI, or null for anything else. */
    internal fun mediaIdOf(filePath: String): Long? =
        filePath.substringAfterLast('/').toLongOrNull()

    /** The album id in an `albumart/<id>` URI, or null when there is no usable album row. */
    internal fun albumIdOf(thumbnailUri: String): Long? {
        if (!thumbnailUri.contains("/albumart/")) return null
        return thumbnailUri.substringAfterLast('/').toLongOrNull()?.takeIf { it > 0L }
    }

    // The _v2 suffix is load-bearing: it orphans every 512px cache file from
    // the previous cap, so existing songs re-extract at full size on next read
    // instead of forever serving the soft version.
    internal fun artFileName(mediaId: Long, dateModified: Long): String =
        "${mediaId}_${dateModified}_v2.jpg"

    internal fun noneFileName(mediaId: Long, dateModified: Long): String =
        "${mediaId}_${dateModified}_v2.none"
}
