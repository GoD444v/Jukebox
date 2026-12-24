package jukebox.music.data.models

import android.content.Context

/**
 * Which full player the lyrics open in.
 *
 * JUKEBOX is the original page: lyrics take the artwork slot (chunky card in
 * the classic layout, plain in Apple-Inspired) over the chosen backdrop.
 * MODERN is the Echo-style page: thumbnail-colour gradient behind the whole
 * player, large bold fading lines — with every player control unchanged.
 * (Stored as "ECHO" before the rename; the getter still reads that.)
 */
enum class LyricsPageStyle {
    JUKEBOX,
    MODERN
}

/** Horizontal placement of lyric lines, both page modes. Default LEFT. */
enum class LyricsPosition {
    LEFT,
    CENTER,
    RIGHT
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
    METRO_LYRICS,
    // Kate word styles (per-word composable rendering, see WordFxLine).
    POP,
    HIGHLIGHTER,
    PILL,
    REVEAL,
    WAVE,
    STRETCH,
    FOCUS
}

/** Lyrics look: persisted in the shared app prefs, no new dependency. */
object LyricsStyleStore {
    private const val FILE = "jukebox"
    private const val KEY_MODE = "lyrics_highlight"
    private const val KEY_COLOR = "lyrics_word_color"
    private const val KEY_ROMANIZE = "lyrics_romanize"
    // Per-language romanize toggles (Echo's LyricsRomanize* keys, defaults on).
    const val KEY_ROMANIZE_JAPANESE = "lyrics_romanize_japanese"
    const val KEY_ROMANIZE_CHINESE = "lyrics_romanize_chinese"
    const val KEY_ROMANIZE_KOREAN = "lyrics_romanize_korean"
    const val KEY_ROMANIZE_HINDI = "lyrics_romanize_hindi"
    const val KEY_ROMANIZE_PUNJABI = "lyrics_romanize_punjabi"
    const val KEY_ROMANIZE_RUSSIAN = "lyrics_romanize_russian"
    const val KEY_ROMANIZE_UKRAINIAN = "lyrics_romanize_ukrainian"
    const val KEY_ROMANIZE_SERBIAN = "lyrics_romanize_serbian"
    const val KEY_ROMANIZE_BULGARIAN = "lyrics_romanize_bulgarian"
    const val KEY_ROMANIZE_BELARUSIAN = "lyrics_romanize_belarusian"
    const val KEY_ROMANIZE_KYRGYZ = "lyrics_romanize_kyrgyz"
    const val KEY_ROMANIZE_MACEDONIAN = "lyrics_romanize_macedonian"
    const val KEY_ROMANIZE_CYRILLIC_BY_LINE = "lyrics_romanize_cyrillic_by_line"
    const val KEY_ROMANIZE_AS_MAIN = "lyrics_romanize_as_main"
    private const val KEY_PAGE = "lyrics_page_style"
    private const val KEY_AUTOHIDE = "lyrics_auto_hide_controls"
    private const val KEY_POSITION = "lyrics_position"
    private const val KEY_APPLE_BLUR = "lyrics_apple_blur"
    private const val KEY_STANDARD_BLUR = "lyrics_standard_blur"
    private const val KEY_AUTOSCROLL = "lyrics_auto_scroll"
    private const val KEY_HIDE_STATUS = "lyrics_hide_status_bar"
    private const val KEY_AI_PROVIDER = "lyrics_ai_provider"
    private const val KEY_AI_KEY = "lyrics_ai_key"
    private const val KEY_AI_MODEL = "lyrics_ai_model"
    private const val KEY_AI_LANG = "lyrics_ai_lang"
    private const val KEY_AI_MODE = "lyrics_ai_mode"
    private const val KEY_AI_AUTO = "lyrics_ai_auto_translate"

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

    fun getRomanizeLang(context: Context, key: String, default: Boolean = true): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(key, default)

    fun setRomanizeLang(context: Context, key: String, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(key, on).apply()
    }

    /** Echo defaults: Cyrillic-by-line and romanize-as-main start off. */
    fun getRomanizeCyrillicByLine(context: Context): Boolean =
        getRomanizeLang(context, KEY_ROMANIZE_CYRILLIC_BY_LINE, default = false)

    fun getRomanizeAsMain(context: Context): Boolean =
        getRomanizeLang(context, KEY_ROMANIZE_AS_MAIN, default = false)

    /**
     * The page-mode default before the user ever picks one: follows the
     * onboarding-era player choice — Modern (Apple-Inspired on) gets the Echo
     * page, Jukebox gets the Jukebox page. Pure so the mapping is testable
     * without a Context.
     */
    internal fun defaultPageStyle(appleInspired: Boolean): LyricsPageStyle =
        if (appleInspired) LyricsPageStyle.MODERN else LyricsPageStyle.JUKEBOX

    /**
     * Explicit page pick, or the onboarding-derived default. An explicit pick
     * always wins — changing the player design later does not drag the lyrics
     * page along with it.
     */
    fun getPageStyle(context: Context): LyricsPageStyle {
        val stored = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_PAGE, null)
        if (stored != null) {
            // "ECHO" was this value's name before the rename to Modern.
            if (stored == "ECHO") return LyricsPageStyle.MODERN
            return runCatching { LyricsPageStyle.valueOf(stored) }
                .getOrDefault(LyricsPageStyle.MODERN)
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
     * brings them back). Off by default, in both page modes: controls stay
     * visible unless the user turns this on.
     */
    fun getAutoHide(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTOHIDE, false)

    fun setAutoHide(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTOHIDE, on).apply()
    }

    /** Line placement, both page modes. LEFT by default (Echo's default). */
    fun getPosition(context: Context): LyricsPosition {
        val stored = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_POSITION, null)
        return runCatching { LyricsPosition.valueOf(stored ?: "") }
            .getOrDefault(LyricsPosition.LEFT)
    }

    fun setPosition(context: Context, position: LyricsPosition) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_POSITION, position.name).apply()
    }

    /** Blur inactive lines under the Apple/Apple V2 highlight styles. Off by default. */
    fun getAppleBlur(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_APPLE_BLUR, false)

    fun setAppleBlur(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_APPLE_BLUR, on).apply()
    }

    /** Blur inactive lines under every non-Apple highlight style. Off by default. */
    fun getStandardBlur(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_STANDARD_BLUR, false)

    fun setStandardBlur(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_STANDARD_BLUR, on).apply()
    }

    /**
     * Follow the sung line automatically. On by default; dragging the list
     * pauses the follow (with a resume affordance) without changing this.
     */
    fun getAutoScroll(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTOSCROLL, true)

    fun setAutoScroll(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTOSCROLL, on).apply()
    }

    /**
     * Hide the status bar in fullscreen lyrics (Echo's hideStatusBar pref;
     * Echo defaults it off, Jukebox defaults it on per explicit request).
     * Swipe-down transiently reveals it (system behaviour flag).
     */
    fun getHideStatusBar(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_HIDE_STATUS, true)

    fun setHideStatusBar(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HIDE_STATUS, on).apply()
    }

    // --- AI translation (Echo-style): provider preset + own API key. ---

    fun getAiProvider(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_AI_PROVIDER, "Kilo") ?: "Kilo"

    fun setAiProvider(context: Context, provider: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_AI_PROVIDER, provider).apply()
    }

    fun getAiKey(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_AI_KEY, "") ?: ""

    fun setAiKey(context: Context, key: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_AI_KEY, key).apply()
    }

    /** Empty = the provider preset's default model. */
    fun getAiModel(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_AI_MODEL, "") ?: ""

    fun setAiModel(context: Context, model: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_AI_MODEL, model).apply()
    }

    fun getAiLang(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_AI_LANG, "en") ?: "en"

    fun setAiLang(context: Context, lang: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_AI_LANG, lang).apply()
    }

    /** "Literal" or "Transcribed" (Echo's modes). */
    fun getAiMode(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_AI_MODE, "Literal") ?: "Literal"

    fun setAiMode(context: Context, mode: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_AI_MODE, mode).apply()
    }

    fun getAiAuto(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_AI_AUTO, false)

    fun setAiAuto(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AI_AUTO, on).apply()
    }
}
