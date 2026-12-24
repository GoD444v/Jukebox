package jukebox.music.data.potoken

import android.util.Log

/** Minimal Timber stand-in so the ported Echo PoToken sources keep their
 *  call sites; forwards to android.util.Log under the same tag. */
internal object Timber {
    fun tag(tag: String): Logger = Logger(tag)

    class Logger(private val tag: String) {
        fun d(message: String) = Log.d(tag, message)
        fun w(message: String) = Log.w(tag, message)
        fun e(message: String) {
            Log.e(tag, message)
        }

        fun e(throwable: Throwable, message: String) {
            Log.e(tag, message, throwable)
        }
    }
}
