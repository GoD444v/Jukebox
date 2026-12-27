package jukebox.music

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Looper
import android.os.Process
import android.util.Log
import jukebox.music.data.PlaybackDiagnostics
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.system.exitProcess

/**
 * Echo-style crash funnel: persist the crash, show a shareable report screen,
 * then die cleanly. Also suppresses the two failure classes that must never
 * kill the process (a refused background-service start on the main thread,
 * and a dropped connection on a worker thread whose request already failed).
 *
 * The last crash is kept in `files/last-crash.log` so it can be exported later
 * from Settings → About → "Export crash report", not only at crash time.
 */
class CrashHandler private constructor(private val applicationContext: Context) :
    Thread.UncaughtExceptionHandler {

    private val defaultHandler: Thread.UncaughtExceptionHandler? =
        Thread.getDefaultUncaughtExceptionHandler()

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            throwable is android.app.ForegroundServiceStartNotAllowedException
        ) {
            Log.e(TAG, "Suppressed ForegroundServiceStartNotAllowedException", throwable)
            if (thread == Looper.getMainLooper().thread) {
                while (true) {
                    try {
                        Looper.loop()
                    } catch (e: Throwable) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            e is android.app.ForegroundServiceStartNotAllowedException
                        ) {
                            Log.e(TAG, "Suppressed another ForegroundServiceStartNotAllowedException", e)
                        } else {
                            uncaughtException(thread, e)
                            break
                        }
                    }
                }
            }
            return
        }

        if (thread != Looper.getMainLooper().thread && isNetworkFailure(throwable)) {
            Log.w(TAG, "Suppressed uncaught network failure on thread ${thread.name}", throwable)
            return
        }

        try {
            val crashLog = buildCrashLog(throwable)
            runCatching {
                File(applicationContext.filesDir, LAST_CRASH_FILE).writeText(crashLog)
            }
            PlaybackDiagnostics.log("CRASH thread=${thread.name} err=${throwable.javaClass.simpleName}: ${throwable.message}")
            Log.e(TAG, "App crashed", throwable)

            val intent = Intent(applicationContext, CrashActivity::class.java).apply {
                putExtra(EXTRA_CRASH_LOG, crashLog)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            applicationContext.startActivity(intent)
            Process.killProcess(Process.myPid())
            exitProcess(1)
        } catch (e: Exception) {
            Log.e(TAG, "Error handling crash", e)
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun isNetworkFailure(throwable: Throwable): Boolean {
        val visited = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        var current: Throwable? = throwable
        while (current != null && visited.add(current)) {
            if (current is SocketException || current is SocketTimeoutException ||
                current is UnknownHostException || current is SSLException
            ) return true
            current = current.cause
        }
        return false
    }

    private fun buildCrashLog(throwable: Throwable): String {
        val stackTrace = StringWriter().apply { throwable.printStackTrace(PrintWriter(this)) }.toString()
        val version = runCatching {
            val info = applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("unknown")
        return buildString {
            appendLine("Jukebox Crash Report")
            appendLine("=".repeat(50))
            appendLine()
            appendLine("Manufacturer: ${Build.MANUFACTURER}")
            appendLine("Device: ${Build.MODEL}")
            appendLine("Android version: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("App version: $version")
            appendLine()
            appendLine("=".repeat(50))
            appendLine("Stacktrace:")
            appendLine("=".repeat(50))
            appendLine()
            append(stackTrace)
            val diag = PlaybackDiagnostics.tail(80)
            if (diag.isNotBlank()) {
                appendLine()
                appendLine("=".repeat(50))
                appendLine("Playback diagnostics (tail):")
                appendLine("=".repeat(50))
                appendLine()
                append(diag)
            }
        }
    }

    companion object {
        const val EXTRA_CRASH_LOG = "crash_log"
        private const val TAG = "JukeboxCrash"
        private const val LAST_CRASH_FILE = "last-crash.log"

        fun install(context: Context) {
            Thread.setDefaultUncaughtExceptionHandler(CrashHandler(context.applicationContext))
        }

        /** The most recent persisted crash report, or null if none was recorded. */
        fun lastCrashLog(context: Context): String? =
            runCatching { File(context.applicationContext.filesDir, LAST_CRASH_FILE).readText() }
                .getOrNull()?.takeIf { it.isNotBlank() }

        /** Shares the last crash report; false (nothing shared) when there is none. */
        fun shareLastCrash(context: Context): Boolean {
            val log = lastCrashLog(context) ?: return false
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Jukebox crash report")
                putExtra(Intent.EXTRA_TEXT, log)
            }
            context.startActivity(
                Intent.createChooser(intent, "Share crash report")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return true
        }
    }
}
