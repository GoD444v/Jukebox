package jukebox.music.data

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persistent playback diagnostics (Echo's PlaybackLogManager idea, file-backed).
 *
 * "Couldn't load audio" used to be diagnosable only from a live logcat
 * capture, and logcat buffers rotate in seconds on this device — which is
 * why the failure kept arriving with no evidence attached. Every resolve
 * attempt, probe verdict, PoToken outcome and refusal now lands in
 * `files/playback-diagnostics.log` (plus a logcat mirror), so the next
 * dead-cold-start can be read back after the fact.
 */
object PlaybackDiagnostics {

    private const val TAG = "JukeboxDiag"
    private const val MAX_BYTES = 512 * 1024L

    @Volatile
    private var file: File? = null

    private val lock = Any()
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    fun init(context: Context) {
        file = File(context.applicationContext.filesDir, "playback-diagnostics.log")
    }

    fun log(event: String) {
        Log.w(TAG, event)
        val target = file ?: return
        synchronized(lock) {
            runCatching {
                if (target.length() > MAX_BYTES) target.writeText("")
                target.appendText("${stamp.format(Date())} $event\n")
            }
        }
    }

    /** Last [maxLines] lines, for support/Settings display. Empty when unset. */
    fun tail(maxLines: Int = 200): String {
        val target = file ?: return ""
        return synchronized(lock) {
            runCatching {
                if (!target.isFile) ""
                else target.readLines().takeLast(maxLines).joinToString("\n")
            }.getOrDefault("")
        }
    }
}
