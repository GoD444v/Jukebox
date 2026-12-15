package jukebox.music.data.models

import android.content.Context

/**
 * Which full player the lyrics open in.
 *
 * JUKEBOX is the original page: lyrics take the artwork slot (chunky card in
 * the classic layout, plain in Apple-Inspired) over the chosen backdrop.
 * ECHO is Echo's page: thumbnail-colour gradient behind the whole player,
 * large bold fading lines — with every player control unchanged.
 */
enum class LyricsPageStyle {
    JUKEBOX,
    ECHO
}

/** Word-highlight renderer for synced lyrics. */
enum class LyricHighlight {
    NONE,
    FADE,
    GLOW,
    SLIDE,
    KARAOKE,
    APPLE,
    APPLE_V2,
    VIVI,
    LYRICS_V2,
    METRO_LYRICS
}

/** Lyrics look: persisted in the shared app prefs, no new dependency. */
object LyricsStyleStore {
    private const val FILE = "jukebox"
    private const val KEY_MODE = "lyrics_highlight"
    private const val KEY_COLOR = "lyrics_word_color"
    private const val KEY_TRANSLATION = "lyrics_translation"
    private const val KEY_ROMANIZE = "lyrics_romanize"
    private const val KEY_PAGE = "lyrics_page_style"
    private const val KEY_AUTOHIDE = "lyrics_auto_hide_controls"

    fun getMode(context: Context): LyricHighlight = try {
        val stored = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_MODE, null) ?: LyricHighlight.APPLE_V2.name
        // LINE was the old static name. Treat it as NONE so an existing pick
        // survives the rename instead of silently resetting to APPLE_V2.
        LyricHighlight.valueOf(if (stored == "LINE") LyricHighlight.NONE.name else stored)
    } catch (_: Exception) {
        LyricHighlight.APPLE_V2
    }

    fun setMode(context: Context, mode: LyricHighlight) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.name).apply()
    }

    /** ARGB int, or null = follow the theme primary. 0 is never a real pick. */
    fun getCustomColor(context: Context): Int? {
        val v = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_COLOR, 0)
        return if (v == 0) null else v
    }

    fun setCustomColor(context: Context, argb: Int?) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putInt(KEY_COLOR, argb ?: 0).apply()
    }

    /**
     * English sub-line above the original. On by default.
     *
     * Read where the translation is PRODUCED rather than where the lyrics are
     * drawn, so turning it off costs nothing per frame. The trade is that a change
     * lands on the next song: the translation runs once per song load, and a
     * running song keeps whatever it already had.
     */
    fun getTranslation(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_TRANSLATION, true)

    fun setTranslation(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TRANSLATION, on).apply()
    }

    /**
     * Latin reading of a Korean line, drawn above the English sub-line. On by
     * default. Unlike the translation this can never be unavailable — it is
     * arithmetic, so there is no model, no network and no first-run download.
     *
     * Read where the reading is PRODUCED rather than where the lyrics are drawn, so
     * turning it off costs nothing per frame. Same trade as the switch above: a
     * change lands on the next song.
     */
    fun getRomanize(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ROMANIZE, true)

    fun setRomanize(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ROMANIZE, on).apply()
    }

    /**
     * The page-mode default before the user ever picks one: follows the
     * onboarding-era player choice — Modern (Apple-Inspired on) gets the Echo
     * page, Jukebox gets the Jukebox page. Pure so the mapping is testable
     * without a Context.
     */
    internal fun defaultPageStyle(appleInspired: Boolean): LyricsPageStyle =
        if (appleInspired) LyricsPageStyle.ECHO else LyricsPageStyle.JUKEBOX

    /**
     * Explicit page pick, or the onboarding-derived default. An explicit pick
     * always wins — changing the player design later does not drag the lyrics
     * page along with it.
     */
    fun getPageStyle(context: Context): LyricsPageStyle {
        val stored = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_PAGE, null)
        if (stored != null) {
            return runCatching { LyricsPageStyle.valueOf(stored) }
                .getOrDefault(LyricsPageStyle.ECHO)
        }
        return defaultPageStyle(
            jukebox.music.data.PlayerAppearancePrefs.appleMusicInspired
        )
    }

    fun setPageStyle(context: Context, style: LyricsPageStyle) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_PAGE, style.name).apply()
    }

    /**
     * Fade the player controls away a few seconds after opening lyrics (tap
     * brings them back). On by default, in both page modes.
     */
    fun getAutoHide(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTOHIDE, true)

    fun setAutoHide(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTOHIDE, on).apply()
    }
}
