package jukebox.music.data.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import jukebox.music.data.SearchRepository
import jukebox.music.data.models.SearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/**
 * YouTube song -> system ringtone, Echo's flow with a real trim: resolve or
 * reuse the audio, cut the chosen range with ffmpeg-kit (already shipped for
 * export), publish the clip into MediaStore's Ringtones collection, and let
 * the system picker make it the default. No WRITE_SETTINGS grant needed —
 * the picker confirmation is what applies it.
 */
object RingtoneExporter {

    /** Echo caps at 30s; Jukebox allows up to 5 minutes of a song. */
    const val MAX_RINGTONE_MS = 300_000L

    /**
     * Clamp a trim selection into [0, totalMs] with at most [maxMs] selected
     * (and at least 1s when the song is long enough to allow it).
     */
    fun clampRange(
        startMs: Long,
        endMs: Long,
        totalMs: Long,
        maxMs: Long = MAX_RINGTONE_MS
    ): Pair<Long, Long> {
        if (totalMs <= 0L) return 0L to 0L
        var start = startMs.coerceIn(0L, totalMs)
        var end = endMs.coerceIn(start, totalMs)
        if (end - start > maxMs) end = start + maxMs
        if (end > totalMs) {
            end = totalMs
            start = (end - maxMs).coerceAtLeast(0L)
        }
        if (end - start < 1_000L) {
            end = (start + 1_000L).coerceAtMost(totalMs)
            if (end - start < 1_000L) start = (end - 1_000L).coerceAtLeast(0L)
        }
        return start to end
    }

    /**
     * Builds the ringtone file and publishes it to MediaStore. Returns the
     * new ringtone's content URI, or null on failure (progress messages say
     * how far it got). [onProgress] fires on IO threads; Compose state
     * updates from there are safe.
     */
    suspend fun makeRingtone(
        context: Context,
        song: SearchResult,
        startMs: Long,
        endMs: Long,
        onProgress: (Float, String) -> Unit
    ): Uri? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        var source: File? = null
        var sourceIsTempCopy = false
        var clip: File? = null
        try {
            onProgress(0.05f, "Getting audio stream...")
            val cached = AudioExport.cachedFile(app, song.videoId)
            if (cached != null) {
                source = cached
                sourceIsTempCopy = true
                onProgress(0.3f, "Using downloaded audio...")
            } else {
                val repo = SearchRepository()
                val url = repo.getAudioStreamUrl(song.videoId)
                if (url == null) {
                    Log.w("JukeboxRingtone", "no stream url for ${song.videoId}")
                    return@withContext null
                }
                val tmp = File(app.cacheDir, "ringtone-src-${song.videoId}")
                downloadTo(url, repo.streamHeadersFor(url), tmp) { frac ->
                    onProgress(0.1f + frac * 0.4f, "Downloading... ${(frac * 100).toInt()}%")
                }
                if (tmp.length() <= 0L) {
                    tmp.delete()
                    return@withContext null
                }
                source = tmp
                sourceIsTempCopy = true
            }

            onProgress(0.6f, "Processing audio...")
            val src = source ?: return@withContext null
            val out = File(app.cacheDir, "ringtone-clip-${song.videoId}.m4a")
            out.delete()
            clip = out
            val trimmed = trimWithFfmpeg(src, out, startMs, endMs)
            if (!trimmed || out.length() <= 0L) {
                Log.w("JukeboxRingtone", "ffmpeg trim failed for ${song.videoId}")
                return@withContext null
            }

            onProgress(0.85f, "Saving ringtone...")
            val uri = publishToMediaStore(app, out, song)
            onProgress(1f, "Done!")
            uri
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("JukeboxRingtone", "makeRingtone failed for ${song.videoId}", e)
            null
        } finally {
            if (sourceIsTempCopy) source?.delete()
            clip?.delete()
        }
    }

    private suspend fun downloadTo(
        url: String,
        headers: Map<String, String>,
        out: File,
        onFrac: (Float) -> Unit
    ) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (getRequestProperty("User-Agent").isNullOrBlank()) {
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            }
        }
        try {
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val total = conn.contentLengthLong
                    val buffer = ByteArray(64 * 1024)
                    var readTotal = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        readTotal += read
                        if (total > 0) onFrac((readTotal.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Real cut (Echo's current trimAudio only copies): seek + re-encode AAC. */
    private suspend fun trimWithFfmpeg(
        source: File,
        out: File,
        startMs: Long,
        endMs: Long
    ): Boolean {
        val startSec = (startMs.coerceAtLeast(0L)) / 1000.0
        val durationSec = ((endMs - startMs).coerceAtLeast(1_000L)) / 1000.0
        return suspendCancellableCoroutine { continuation ->
            val args = arrayOf(
                "-y",
                "-ss", startSec.toString(),
                "-i", source.absolutePath,
                "-t", durationSec.toString(),
                "-vn", "-c:a", "aac", "-b:a", "192k",
                out.absolutePath
            )
            val session = FFmpegKit.executeWithArgumentsAsync(args) { completed ->
                val done = ReturnCode.isSuccess(completed.returnCode) && out.length() > 0L
                if (!done) {
                    Log.w(
                        "JukeboxRingtone",
                        "ffmpeg trim rc=${completed.returnCode} tail=${completed.output?.takeLast(400)}"
                    )
                }
                if (continuation.isActive) continuation.resume(done)
            }
            continuation.invokeOnCancellation {
                runCatching { FFmpegKit.cancel(session.sessionId) }
            }
        }
    }

    private fun publishToMediaStore(app: Context, clip: File, song: SearchResult): Uri? {
        val safeTitle = song.title.replace(Regex("[^a-zA-Z0-9\\s]"), "").trim()
            .ifBlank { "Ringtone" }
        val fileName = "${safeTitle}_trimmed_${song.videoId}.m4a"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
                put(MediaStore.Audio.Media.IS_RINGTONE, true)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, true)
                put(MediaStore.Audio.Media.IS_ALARM, true)
                put(MediaStore.Audio.Media.TITLE, "${song.title} (Ringtone)")
                put(MediaStore.Audio.Media.ARTIST, song.artist)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = app.contentResolver.insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values
            ) ?: return null
            app.contentResolver.openOutputStream(uri)?.use { out ->
                clip.inputStream().use { it.copyTo(out) }
            } ?: return null
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            app.contentResolver.update(uri, values, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_RINGTONES
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            clip.copyTo(file, overwrite = true)
            val values = ContentValues().apply {
                @Suppress("DEPRECATION")
                put(MediaStore.Audio.Media.DATA, file.absolutePath)
                put(MediaStore.Audio.Media.TITLE, "${song.title} (Ringtone)")
                put(MediaStore.Audio.Media.ARTIST, song.artist)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.IS_RINGTONE, true)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, true)
                put(MediaStore.Audio.Media.IS_ALARM, true)
            }
            app.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: Uri.fromFile(file)
        }
    }

    /** System picker with [uri] preselected (Echo's finish); falls back to Sound settings. */
    fun openRingtonePicker(context: Context, uri: Uri?) {
        val picker = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Ringtone")
            if (uri != null) putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, uri)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(picker) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SOUND_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}
