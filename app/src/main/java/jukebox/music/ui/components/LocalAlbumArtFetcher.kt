package jukebox.music.ui.components

import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import coil3.ImageLoader
import coil3.Uri as CoilUri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.toAndroidUri

/**
 * Album art for a local audio file, read through MediaStore.
 *
 * Local rows carry either `content://media/external/audio/albumart/<albumId>` or,
 * when the file has no album tag, its own `content://media/external/audio/media/<id>`.
 * Neither opens as an image on Android 10+: the albumart URI is legacy and the
 * track URI is audio, so Coil's content fetcher decoded nothing and every Local
 * row, the mini player and the full player fell back to the title letter even
 * though the file carried a cover. The supported route is
 * ContentResolver.loadThumbnail on the album or track URI, which is what Echo's
 * LocalAlbumArtFetcher does and why its local list shows art on the same files.
 *
 * A just-written file may not have a generated MediaStore thumbnail yet, so the
 * embedded picture is read straight out of the track when that lookup is empty.
 */
internal class LocalAlbumArtFetcher(
    private val album: Boolean,
    private val id: Long,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val uri = uri()
        val bitmap = thumbnail(uri)
            ?: (if (album) embeddedInAlbum() else embedded(uri))
            ?: return null
        return ImageFetchResult(
            image = bitmap.asImage(),
            isSampled = false,
            dataSource = DataSource.DISK
        )
    }

    private fun uri(): Uri = ContentUris.withAppendedId(
        if (album) MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        id
    )

    /** The modern replacement for the deprecated albumart URI. */
    private fun thumbnail(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            options.context.contentResolver.loadThumbnail(uri, Size(SIZE, SIZE), null)
        }.getOrNull()
    }

    /** APIC/covr picture. Only a track URI can be opened this way. */
    private fun embedded(uri: Uri): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(options.context, uri)
            retriever.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    /**
     * The album's own thumbnail can be missing right after a file lands, and on
     * players where MediaStore never extracted one. Any track in the album carries
     * the same picture, so read it from the first row that exists.
     */
    private fun embeddedInAlbum(): Bitmap? = runCatching {
        options.context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID),
            "${MediaStore.Audio.Media.ALBUM_ID} = ?",
            arrayOf(id.toString()),
            null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val trackId = cursor.getLong(0)
            embedded(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, trackId))
        }
    }.getOrNull()

    class Factory : Fetcher.Factory<CoilUri> {
        override fun create(data: CoilUri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val uri = data.toAndroidUri()
            if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY) return null
            // content://media/external/audio/{albumart|media}/<id>
            val segments = uri.pathSegments
            if (segments.size < 4 || segments[0] != "external" || segments[1] != "audio") {
                return null
            }
            val album = when (segments[2]) {
                "albumart" -> true
                "media" -> false
                else -> return null
            }
            // Below Q the legacy albumart URI still serves bytes directly, so let
            // Coil's own content fetcher handle it rather than guessing here.
            if (album && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            val id = segments[3].toLongOrNull() ?: return null
            return LocalAlbumArtFetcher(album, id, options)
        }
    }

    private companion object {
        const val SIZE = 1024
    }
}
