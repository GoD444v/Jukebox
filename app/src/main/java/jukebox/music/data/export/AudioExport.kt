package jukebox.music.data.export

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.container.MdtaMetadataEntry
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMp4Muxer
import androidx.media3.transformer.Transformer
import jukebox.music.JukeboxApplication
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.data.models.SearchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Saves a downloaded song as a standalone audio file in Music/Jukebox.
 *
 * Two formats, because they answer different needs:
 *  - `.m4a` — remuxes the cached stream to AAC. No re-encode, so nothing is
 *    lost; the right choice for keeping a copy.
 *  - `.mp3` — decodes to PCM and encodes with LAME. Required by car head units
 *    and older players that never learned AAC, at the cost of a lossy-to-lossy
 *    pass. Android itself has no MP3 encoder, so the encoder ships in the app.
 *
 * The bytes come from the download cache, so exporting never touches the
 * network.
 *
 * The finished file is tagged: title and artist are written into the MP4's
 * `mdta` box or the MP3's ID3v2.3 tag, and the same values go into the
 * MediaStore row, so the song keeps its name in other players and file
 * managers instead of an opaque blob.
 *
 * The work is split: reading the cache and writing MediaStore happen on IO, the
 * Transformer itself is created and started on the main looper because that is
 * what its API requires.
 */
object AudioExport {

    // Keys from the QuickTime metadata table. Android players that read the
    // MP4 itself (VLC, mpv, Apple's ecosystem) look these up by name.
    private const val TITLE_KEY = "com.apple.quicktime.title"
    private const val ARTIST_KEY = "com.apple.quicktime.artist"

    /** Keeps the Transformer reachable until its listener fires. */
    private val active = CopyOnWriteArraySet<Transformer>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Starts an export. [onStatus] is called on the main thread with a message
     * fit for a toast — "Preparing export…", then the result.
     */
    fun export(context: Context, song: SearchResult, onStatus: (String) -> Unit) {
        val app = context.applicationContext
        if (song.videoId.isBlank() || !JukeboxDownloads.isDownloaded(song.videoId)) {
            onStatus("Download the song first, then export it")
            return
        }
        onStatus("Preparing export…")
        scope.launch {
            val source = runCatching { copyFromCache(app, song.videoId) }.getOrNull()
            if (source == null) {
                onMain { onStatus("Could not read the downloaded file") }
                return@launch
            }
            onMain { transcode(app, song, source, onStatus) }
        }
    }

    /**
     * Exports a downloaded song as a real .mp3: cached bytes are decoded to PCM
     * and re-encoded by LAME, then tagged with ID3v2.3. This is a lossy-to-lossy
     * transcode, so the .m4a export above stays the better choice for archiving;
     * MP3 is here because car stereos and old players still ask for it.
     */
    fun exportMp3(context: Context, song: SearchResult, onStatus: (String) -> Unit) {
        val app = context.applicationContext
        if (song.videoId.isBlank() || !JukeboxDownloads.isDownloaded(song.videoId)) {
            onStatus("Download the song first, then export it")
            return
        }
        onStatus("Encoding MP3…")
        scope.launch {
            val source = runCatching { copyFromCache(app, song.videoId) }.getOrNull()
            if (source == null) {
                onMain { onStatus("Could not read the downloaded file") }
                return@launch
            }
            val outDir = File(app.cacheDir, "exports").apply { mkdirs() }
            val out = File(outDir, "${safeName(song)}.mp3")
            out.delete()
            val encoded = runCatching { encodeToMp3(source, out, song) }.isSuccess &&
                out.length() > 0L
            val saved = if (encoded) {
                runCatching { publish(app, out, song, "mp3", "audio/mpeg") }.getOrNull()
            } else {
                null
            }
            source.delete()
            out.delete()
            onMain { onStatus(if (saved != null) "Saved to $saved" else "MP3 export failed") }
        }
    }

    /**
     * Decode -> ID3 header -> LAME frames -> flush, all streamed into [out].
     * The header goes first because the frame stream is written as it is
     * produced, so the tags are known before the first frame either way.
     */
    private fun encodeToMp3(source: File, out: File, song: SearchResult) {
        FileOutputStream(out).use { stream ->
            Mp3Encoder.writeId3v23(stream, song.title, song.artist)
            var encoder: Mp3Encoder? = null
            try {
                PcmDecoder.decode(
                    file = source,
                    onFormat = { channels, sampleRate ->
                        encoder = Mp3Encoder(channels, sampleRate)
                    }
                ) { left, right, samples ->
                    val active = encoder ?: error("The download produced no audio")
                    stream.write(active.encode(left, right, samples))
                }
                val active = encoder ?: error("The download produced no audio")
                stream.write(active.finish())
            } finally {
                runCatching { encoder?.close() }
            }
        }
    }

    /**
     * Copies the downloaded bytes out of the Media3 cache.
     *
     * `setKey(videoId)` is what makes this a cache hit: downloads are stored
     * under the custom cache key the DownloadRequest was built with, and
     * CacheDataSource looks that key up before it ever considers the upstream
     * source. The export only runs for completed downloads, so the upstream
     * source (which would need googlevideo headers) is never used.
     */
    private fun copyFromCache(app: Context, videoId: String): File? {
        val out = File(app.cacheDir, "export-$videoId.src")
        val dataSource = CacheDataSource.Factory()
            .setCache(JukeboxApplication.getDownloadCache())
            .setUpstreamDataSourceFactory(DefaultDataSource.Factory(app))
            .createDataSource()
        val spec = androidx.media3.datasource.DataSpec.Builder()
            .setUri(Uri.parse("https://jukebox.local/export/$videoId"))
            .setKey(videoId)
            .build()
        var total = 0L
        try {
            dataSource.open(spec)
            out.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = dataSource.read(buffer, 0, buffer.size)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    total += read
                }
            }
        } finally {
            runCatching { dataSource.close() }
        }
        if (total <= 0L) {
            out.delete()
            return null
        }
        return out
    }

    private fun transcode(app: Context, song: SearchResult, source: File, onStatus: (String) -> Unit) {
        val outDir = File(app.cacheDir, "exports").apply { mkdirs() }
        val out = File(outDir, "${safeName(song)}.m4a")
        out.delete()

        var transformer: Transformer? = null
        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                transformer?.let(active::remove)
                scope.launch {
                    val saved = runCatching {
                        publish(app, out, song, "m4a", "audio/mp4")
                    }.getOrNull()
                    source.delete()
                    out.delete()
                    onMain {
                        onStatus(
                            if (saved != null) "Saved to $saved"
                            else "Export finished but could not be saved"
                        )
                    }
                }
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                transformer?.let(active::remove)
                source.delete()
                out.delete()
                onMain { onStatus("Export failed: ${exportException.errorCodeName}") }
            }
        }

        // Title and artist go into the MP4's mdta box so the file still says
        // what it is after it leaves the phone. The muxer accepts metadata
        // through this provider, which is why a factory is built per export.
        val tags = listOf(
            tag(TITLE_KEY, song.title),
            tag(ARTIST_KEY, song.artist)
        )
        val muxerFactory = InAppMp4Muxer.Factory { entries -> entries.addAll(tags) }

        val built = Transformer.Builder(app)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setMuxerFactory(muxerFactory)
            .addListener(listener)
            .build()
        transformer = built
        active.add(built)
        built.start(
            EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(source)))
                .setRemoveVideo(true)
                .build(),
            out.absolutePath
        )
    }

    /** Puts the finished file where the user's music apps can see it. */
    private fun publish(
        app: Context,
        out: File,
        song: SearchResult,
        extension: String,
        mime: String
    ): String {
        val fileName = "${safeName(song)}.$extension"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Jukebox")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                // MediaStore keeps its own index of tags. A player that never
                // parses the file itself (most Android pickers) reads these,
                // so they carry the same title and artist as the embedded tags.
                if (song.title.isNotBlank()) put(MediaStore.Audio.Media.TITLE, song.title)
                if (song.artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, song.artist)
                durationMs(out)?.let { put(MediaStore.Audio.Media.DURATION, it) }
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = app.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore refused the file")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    out.inputStream().use { it.copyTo(output) }
                } ?: error("MediaStore returned no stream")
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            return "Music/Jukebox/$fileName"
        }
        // Before Android 10 there is no scoped MediaStore write, and asking for
        // WRITE_EXTERNAL_STORAGE to export one song would be a worse trade.
        @Suppress("DEPRECATION")
        val dir = File(app.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Jukebox")
        dir.mkdirs()
        val dest = File(dir, fileName)
        out.copyTo(dest, overwrite = true)
        return dest.absolutePath
    }

    /** One UTF-8 value in the MP4 `mdta` key table. */
    private fun tag(key: String, value: String): MdtaMetadataEntry =
        MdtaMetadataEntry(
            key,
            value.toByteArray(Charsets.UTF_8),
            MdtaMetadataEntry.TYPE_INDICATOR_STRING
        )

    /**
     * Length of the finished file, for the MediaStore row. A missing duration
     * only costs the seek bar in other apps; it must never fail the export.
     */
    private fun durationMs(file: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
        } catch (t: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** "Artist - Title", stripped of characters a filesystem refuses. */
    private fun safeName(song: SearchResult): String {
        val title = song.title.ifBlank { song.videoId }
        val base = if (song.artist.isBlank()) title else "${song.artist} - $title"
        return base.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trim('.')
            .take(120)
            .ifBlank { song.videoId }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else Handler(Looper.getMainLooper()).post(block)
    }
}
