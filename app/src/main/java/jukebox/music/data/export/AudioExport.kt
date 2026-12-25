package jukebox.music.data.export

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Intent
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.media3.common.MediaItem
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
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
import jukebox.music.data.LyricsRepository
import jukebox.music.data.models.SearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.coroutines.resume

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

    /** Live export jobs, so the notification's Cancel action can stop them. */
    private val exportJobs = CopyOnWriteArraySet<Job>()

    /** Cancels every running export (notification action; Echo has the same). */
    fun cancelExports() {
        exportJobs.forEach { it.cancel() }
    }

    private fun track(job: Job): Job {
        exportJobs.add(job)
        job.invokeOnCompletion { exportJobs.remove(job) }
        return job
    }

    /** Stage timing for export diagnostics (JukeboxExport tag). */
    private suspend inline fun <T> timed(stage: String, block: suspend () -> T): T {
        val t0 = System.currentTimeMillis()
        try {
            return block()
        } finally {
            Log.i("JukeboxExport", "$stage ${System.currentTimeMillis() - t0}ms")
        }
    }

    private const val EXPORT_CHANNEL_ID = "jukebox_exports"
    private const val EXPORT_NOTIFICATION_ID = 2010

    /**
     * Starts an export. [onStatus] is called on the main thread with a message
     * fit for a toast — "Preparing export…", then the result.
     *
     * A song that is not downloaded yet is downloaded first (see
     * [prepareAndSave]) so the row works from every song menu, not only on the
     * Downloaded list.
     */
    fun export(context: Context, song: SearchResult, onStatus: (String) -> Unit) =
        exportSong(context, song, Format.M4A, onStatus)

    /**
     * Exports a song as a real .mp3: cached bytes are decoded to PCM and
     * re-encoded by LAME, then tagged with ID3v2.3 and the cover art. This is a
     * lossy-to-lossy transcode, so the .m4a export above stays the better choice
     * for archiving; MP3 is here because car stereos and old players still ask
     * for it.
     */
    fun exportMp3(context: Context, song: SearchResult, onStatus: (String) -> Unit) =
        exportSong(context, song, Format.MP3, onStatus)

    private fun exportSong(
        context: Context,
        song: SearchResult,
        format: Format,
        onStatus: (String) -> Unit
    ) {
        val app = context.applicationContext
        if (song.videoId.isBlank()) {
            onStatus("This song cannot be exported")
            return
        }
        onStatus("Preparing ${format.label} export…")
        track(scope.launch {
            try {
                val saved = prepareAndSave(app, song, format)
                onMain {
                    onStatus(
                        if (saved != null) "Saved to $saved"
                        else "Export failed"
                    )
                }
            } catch (e: CancellationException) {
                onMain { onStatus("Export cancelled") }
                throw e
            }
        })
    }

    /**
     * Downloads the song if needed, then encodes it.
     *
     * The notification is the export's progress surface now. A single song can
     * spend a minute downloading before the encoder starts, and a toast that only
     * says "Preparing" looks like the tap was ignored. Same channel and id as a
     * batch export on purpose: one ongoing row for "Jukebox is writing files",
     * never two competing ones.
     */
    private suspend fun prepareAndSave(
        app: Context,
        song: SearchResult,
        format: Format
    ): String? {
        val already = JukeboxDownloads.isDownloaded(song.videoId)
        Log.i("JukeboxExport", "prepare start format=$format video=${song.videoId} downloaded=$already")
        if (!already) {
            notifyProgress(app, format, 0, 0, "Downloading for export…")
            if (!timed("downloadWait") { downloadAndWait(song) }) {
                cancelProgress(app)
                return null
            }
        }
        notifyProgress(app, format, 0, 0, "Saving ${format.label}…")
        val saved = if (format == Format.MP3) saveMp3(app, song) else saveM4a(app, song)
        cancelProgress(app)
        return saved
    }

    /** Which container a batch export writes. */
    enum class Format(val label: String) { M4A("m4a"), MP3("MP3") }

    /**
     * A temp copy of a completed download's bytes, for callers outside export
     * (ringtone making). Null when the song is not downloaded. The returned
     * file is in cacheDir; callers own deleting it.
     */
    suspend fun cachedFile(context: Context, videoId: String): File? =
        if (JukeboxDownloads.isDownloaded(videoId)) {
            copyFromCache(context.applicationContext, videoId)
        } else {
            null
        }

    /**
     * Saves every song in a playlist as a file, one at a time.
     *
     * A song that is not downloaded yet is downloaded first and awaited, because
     * [saveMp3] and [saveM4a] read the download cache and never the network — a batch
     * export of a playlist nobody downloaded would otherwise fail on every track.
     *
     * Sequential on purpose. Media3's own scheduler already paces downloads, and LAME's
     * encoder holds the whole PCM stream in memory, so two songs encoding at once is how
     * a mid-range phone gets killed by its own task.
     */
    fun exportPlaylist(
        context: Context,
        songs: List<SearchResult>,
        format: Format,
        onStatus: (String) -> Unit
    ) {
        if (songs.isEmpty()) {
            onStatus("This playlist has no songs")
            return
        }
        val app = context.applicationContext
        onStatus("Saving ${songs.size} songs as ${format.label}…")
        track(scope.launch {
          try {
            var saved = 0
            var failed = 0
            songs.forEachIndexed { index, song ->
                if (!JukeboxDownloads.isDownloaded(song.videoId)) {
                    notifyProgress(app, format, index, songs.size, "Downloading ${index + 1} of ${songs.size}")
                    if (!downloadAndWait(song)) {
                        failed++
                        return@forEachIndexed
                    }
                }
                notifyProgress(app, format, index, songs.size, "Saving ${index + 1} of ${songs.size}")
                val path = if (format == Format.MP3) saveMp3(app, song) else saveM4a(app, song)
                if (path != null) saved++ else failed++
            }
            cancelProgress(app)
            onMain {
                onStatus(
                    when {
                        failed == 0 -> "Saved $saved songs to Music/Jukebox"
                        saved == 0 -> "Could not save any of the ${songs.size} songs"
                        else -> "Saved $saved of ${songs.size} songs"
                    }
                )
            }
          } catch (e: CancellationException) {
            cancelProgress(app)
            onMain { onStatus("Export cancelled") }
            throw e
          }
        })
    }

    /**
     * Enqueues [song] and waits for it to finish. False on failure or after five
     * minutes, which is a stall rather than a slow connection — and a stalled queue must
     * not hold the whole batch hostage.
     */
    private suspend fun downloadAndWait(song: SearchResult): Boolean {
        JukeboxDownloads.enqueue(song)
        val deadline = System.currentTimeMillis() + 5 * 60_000L
        while (System.currentTimeMillis() < deadline) {
            if (JukeboxDownloads.isDownloaded(song.videoId)) return true
            if (JukeboxDownloads.stateOf(song.videoId) == androidx.media3.exoplayer.offline.Download.STATE_FAILED) {
                return false
            }
            delay(500)
        }
        return false
    }

    private suspend fun saveM4a(app: Context, song: SearchResult): String? {
        val source = withContext(Dispatchers.IO) {
            try {
                copyFromCache(app, song.videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        } ?: return null
        // Fetched before the muxer runs and applied after it: Media3's in-app MP4
        // muxer can write mdta keys but has no API for `covr`, which is where
        // Android and car players look for a cover. Null just means no art.
        val cover = timed("coverFetch") { withContext(Dispatchers.IO) { CoverArt.fetch(song) } }
        val exportLyrics = timed("lyricsProbe") { withContext(Dispatchers.IO) { cachedLyricsText(app, song) } }
        val outDir = File(app.cacheDir, "exports").apply { mkdirs() }
        val out = File(outDir, "${safeName(song)}.m4a")
        out.delete()
        // Fast path: a cached MP4/AAC download needs no re-encode at all — copy
        // the bytes and patch the iTunes-style tags/cover in with Mp4Artwork,
        // the same embedding the slow path applies after muxing. Only the
        // container/codec is verified; anything else (Opus/WebM) still goes
        // through the Transformer below.
        val mp4Aac = cover != null && withContext(Dispatchers.IO) { isMp4Aac(source) }
        Log.i("JukeboxExport", "m4a fastCandidate=$mp4Aac cover=${cover != null} coverBytes=${cover?.bytes?.size} lyricsChars=${exportLyrics.length}")
        if (mp4Aac) {
            // Only publish the copy when the tag patch actually landed: a
            // container the patcher refuses (fragmented MP4) would otherwise
            // ship untagged, and players then show whatever art MediaStore
            // cached for the folder/generic album — e.g. an earlier MP3's cover.
            val embedded = withContext(Dispatchers.IO) {
                runCatching {
                    source.copyTo(out, overwrite = true)
                    Mp4Artwork.embed(out, cover, song.title, song.artist, exportLyrics, albumName(song).orEmpty())
                }.getOrDefault(false)
            }
            Log.i("JukeboxExport", "m4a fast embed ok=$embedded")
            if (embedded) {
                val saved = withContext(Dispatchers.IO) {
                    runCatching { publish(app, out, song, "m4a", "audio/mp4") }.getOrNull()
                }
                withContext(Dispatchers.IO) {
                    source.delete()
                    out.delete()
                }
                return saved
            }
            out.delete()
        }
        Log.i("JukeboxExport", "m4a transformer starting (source=${source.length()}B)")
        val completed = timed("transformer") { withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Boolean> { continuation ->
                var transformer: Transformer? = null
                val listener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        transformer?.let(active::remove)
                        if (continuation.isActive) continuation.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        transformer?.let(active::remove)
                        if (continuation.isActive) continuation.resume(false)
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
                continuation.invokeOnCancellation {
                    runCatching { built.cancel() }
                    active.remove(built)
                }
                built.start(
                    EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(source)))
                        .setRemoveVideo(true)
                        .build(),
                    out.absolutePath
                )
            }
        } }
        Log.i("JukeboxExport", "m4a transformer completed=$completed out=${out.length()}B")
        val saved = if (completed) {
            withContext(Dispatchers.IO) {
                if (cover != null) {
                    // A failed patch is not a failed export: the untagged m4a still
                    // plays, and refusing to save it would lose the download too.
                    Mp4Artwork.embed(out, cover, song.title, song.artist, exportLyrics, albumName(song).orEmpty())
                }
                runCatching { publish(app, out, song, "m4a", "audio/mp4") }.getOrNull()
            }
        } else {
            null
        }
        withContext(Dispatchers.IO) {
            source.delete()
            out.delete()
        }
        return saved
    }

    private suspend fun saveMp3(app: Context, song: SearchResult): String? {
        val source = withContext(Dispatchers.IO) {
            try {
                copyFromCache(app, song.videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        } ?: return null
        val cover = timed("coverFetch") { withContext(Dispatchers.IO) { CoverArt.fetch(song) } }
        val exportLyrics = timed("lyricsProbe") { withContext(Dispatchers.IO) { cachedLyricsText(app, song) } }
        val outDir = File(app.cacheDir, "exports").apply { mkdirs() }
        val out = File(outDir, "${safeName(song)}.mp3")
        out.delete()
        val encoded = withContext(Dispatchers.IO) {
            // Native ffmpeg first (seconds); pure-Java LAME only as fallback.
            // Cancellation must survive both attempts: runCatching would
            // otherwise swallow it and start the slow path after a cancel.
            val fast = try {
                timed("ffmpegEncode") { encodeToMp3Fast(source, out, song, cover, exportLyrics) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            }
            if (fast && out.length() > 0L) {
                true
            } else {
                out.delete()
                val ctx = currentCoroutineContext()
                Log.w("JukeboxExport", "ffmpeg path failed/empty, falling back to pure-Java LAME")
                try {
                    timed("javaLameFallback") { encodeToMp3(source, out, song, cover, exportLyrics) { ctx[Job]?.isActive ?: true } }
                    out.length() > 0L
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    false
                }
            }
        }
        val saved = if (encoded) {
            withContext(Dispatchers.IO) {
                runCatching { publish(app, out, song, "mp3", "audio/mpeg") }.getOrNull()
            }
        } else {
            null
        }
        withContext(Dispatchers.IO) {
            source.delete()
            out.delete()
        }
        return saved
    }

    /** One progress notification for the whole batch: "3 of 12" beats twelve toasts. */
    private fun notifyProgress(app: Context, format: Format, index: Int, total: Int, text: String) {
        runCatching {
            val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    android.app.NotificationChannel(
                        EXPORT_CHANNEL_ID,
                        "File exports",
                        android.app.NotificationManager.IMPORTANCE_LOW
                    ).apply { description = "Saving songs as MP3/m4a files" }
                )
            }
            val cancelIntent = PendingIntent.getBroadcast(
                app, 0,
                Intent(app, ExportCancelReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = androidx.core.app.NotificationCompat.Builder(app, EXPORT_CHANNEL_ID)
                .setSmallIcon(jukebox.music.R.drawable.ic_notification)
                .setContentTitle("Saving ${format.label} files")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
            // total = 0 means the work has no countable steps yet (a single export
            // that may still be downloading), so the bar spins instead of claiming
            // a determinate 0%.
            if (total > 0) builder.setProgress(total, index, false)
            else builder.setProgress(0, 0, true)
            androidx.core.app.NotificationManagerCompat.from(app)
                .notify(EXPORT_NOTIFICATION_ID, builder.build())
        }
    }

    private fun cancelProgress(app: Context) {
        runCatching {
            androidx.core.app.NotificationManagerCompat.from(app)
                .cancel(EXPORT_NOTIFICATION_ID)
        }
    }

    /**
     * True when [file] is already MP4-wrapped AAC, so an .m4a export is a copy
     * plus tag patch instead of a decode/re-encode round trip.
     */
    private fun isMp4Aac(file: File): Boolean {
        val head = ByteArray(12)
        val read = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (read < 12) return false
        if (!head.slice(4..7).toByteArray().contentEquals("ftyp".toByteArray(Charsets.ISO_8859_1))) {
            return false
        }
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            (0 until extractor.trackCount).any { index ->
                when (extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)) {
                    "audio/mp4a-latm", "audio/aac" -> true
                    else -> false
                }
            }
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Native MP3 encode via ffmpeg-kit (libmp3lame), Echo's export engine.
     * Frames are encoded headerless (`-id3v2_version 0`) and our own ID3v2.3
     * header — the jump3r path's tested tagging — is prepended afterwards, so
     * the delivered file is tagged identically either way.
     */
    private suspend fun encodeToMp3Fast(
        source: File,
        out: File,
        song: SearchResult,
        cover: CoverArt.Image?,
        lyrics: String = ""
    ): Boolean {
        // Must END in .mp3: ffmpeg infers the muxer from the output extension,
        // and ".frames" made it fail before encoding a single frame (which then
        // silently fell back to the minutes-long pure-Java LAME path).
        val frames = File(out.parentFile, out.name.removeSuffix(".mp3") + ".frames.mp3")
        frames.delete()
        val ok = suspendCancellableCoroutine<Boolean> { continuation ->
            val args = arrayOf(
                "-y", "-i", source.absolutePath,
                "-vn", "-codec:a", "libmp3lame", "-b:a", "192k",
                "-id3v2_version", "0", "-write_xing", "0",
                frames.absolutePath
            )
            val session = FFmpegKit.executeWithArgumentsAsync(args) { completed ->
                val done = ReturnCode.isSuccess(completed.returnCode) && frames.length() > 0L
                if (!done) {
                    Log.w("JukeboxExport", "ffmpeg failed rc=${completed.returnCode} frames=${frames.length()}B tail=${completed.output?.takeLast(400)}")
                }
                if (continuation.isActive) continuation.resume(done)
            }
            continuation.invokeOnCancellation {
                runCatching { FFmpegKit.cancel(session.sessionId) }
            }
        }
        if (!ok) {
            frames.delete()
            return false
        }
        FileOutputStream(out).use { stream ->
            Mp3Encoder.writeId3v23(stream, song.title, song.artist, cover, lyrics, albumName(song).orEmpty())
            frames.inputStream().use { it.copyTo(stream) }
        }
        frames.delete()
        return true
    }

    /**
     * Decode -> ID3 header -> LAME frames -> flush, all streamed into [out].
     * The header goes first because the frame stream is written as it is
     * produced, so the tags and cover are known before the first frame either way.
     */
    private fun encodeToMp3(
        source: File,
        out: File,
        song: SearchResult,
        cover: CoverArt.Image?,
        lyrics: String = "",
        isActive: () -> Boolean = { true }
    ) {
        FileOutputStream(out).use { stream ->
            Mp3Encoder.writeId3v23(stream, song.title, song.artist, cover, lyrics, albumName(song).orEmpty())
            var encoder: Mp3Encoder? = null
            try {
                PcmDecoder.decode(
                    file = source,
                    onFormat = { channels, sampleRate ->
                        encoder = Mp3Encoder(channels, sampleRate)
                    }
                ) { left, right, samples ->
                    // The Java LAME loop is blocking; poll the job here so the
                    // notification's Cancel stops a fallback encode promptly.
                    if (!isActive()) throw CancellationException("Export cancelled")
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
     * Per-song album tag for exports. A single exported song has no real album;
     * using its title keeps MediaStore's album-art cache (keyed by album) from
     * serving one export's cover on another, and matches in embedded tags.
     */
    private fun albumName(song: SearchResult): String? =
        song.title.ifBlank { song.artist }.ifBlank { null }

    /**
     * Lyrics text to embed in an export, from the on-device cache only (never a
     * network fetch — that would slow every export). Synced lines are rendered
     * as LRC timestamps so players that parse a lyrics field show them timed;
     * plain lyrics embed as-is. Empty when nothing is cached for this song.
     */
    private suspend fun cachedLyricsText(app: Context, song: SearchResult): String {
        val hit = runCatching {
            LyricsRepository(cacheDirProvider = { File(app.cacheDir, "lyrics") })
                .cachedLyrics(song.title, song.artist, song.videoId)
        }.getOrNull() ?: return ""
        return if (hit.isSynced) {
            hit.lines.joinToString("\n") { line ->
                val totalSec = line.timeMs / 1000
                "[%02d:%02d.%02d]%s".format(
                    totalSec / 60, totalSec % 60, (line.timeMs % 1000) / 10, line.text
                )
            }
        } else {
            hit.plainText.ifBlank { hit.lines.joinToString("\n") { it.text } }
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
    private suspend fun copyFromCache(app: Context, videoId: String): File? {
        val copyT0 = System.currentTimeMillis()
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
                    currentCoroutineContext().ensureActive()
                    val read = dataSource.read(buffer, 0, buffer.size)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    total += read
                }
            }
        } finally {
            runCatching { dataSource.close() }
        }
        Log.i("JukeboxExport", "copyFromCache ${System.currentTimeMillis() - copyT0}ms bytes=$total video=$videoId")
        if (total <= 0L) {
            out.delete()
            return null
        }
        return out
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
                // Per-song album: with no album tag every export lands in the
                // shared "<unknown>" album, whose cached art (e.g. from an
                // earlier MP3 export) then shows on unrelated m4a files.
                albumName(song)?.let { put(MediaStore.Audio.Media.ALBUM, it) }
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
            Log.i("JukeboxExport", "publish done -> Music/Jukebox/$fileName")
            return "Music/Jukebox/$fileName"
        }
        // Before Android 10 there is no scoped MediaStore write, and asking for
        // WRITE_EXTERNAL_STORAGE to export one song would be a worse trade.
        @Suppress("DEPRECATION")
        val dir = File(app.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Jukebox")
        dir.mkdirs()
        val dest = File(dir, fileName)
        out.copyTo(dest, overwrite = true)
        Log.i("JukeboxExport", "publish done -> $dest")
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

/** Notification action target: cancels every running export. */
class ExportCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        AudioExport.cancelExports()
    }
}
