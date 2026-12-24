package jukebox.music.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Kate-style player personalisation (adapted from Kate by jhaiian, GPL-3.0):
 * vinyl layout, extended seek-bar settings, visualiser, lyrics sweep/soften,
 * gestures and button/slot settings. Stored in the shared "jukebox" prefs
 * file (the LyricsStyleStore idiom), so the full-prefs backup covers it.
 * [version] bumps on every save so Compose readers recompose live.
 */
object KatePlayerPrefs {

    var version by mutableIntStateOf(0)
        private set

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext
            .getSharedPreferences("jukebox", Context.MODE_PRIVATE)
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        // editor.apply(block) would be stdlib apply: runs block, never commits.
        val editor = prefs?.edit()
        if (editor != null) {
            editor.block()
            editor.apply()
        }
        version++
    }

    private fun str(key: String, default: String): String =
        prefs?.getString(key, default) ?: default

    private fun bool(key: String, default: Boolean): Boolean =
        prefs?.getBoolean(key, default) ?: default

    private fun int(key: String, default: Int): Int =
        prefs?.getInt(key, default) ?: default

    // ---- Layout / vinyl -----------------------------------------------------
    const val LAYOUT_CLASSIC = "classic"
    const val LAYOUT_VINYL = "vinyl"
    const val VINYL_SLOW = "slow"
    const val VINYL_33 = "rpm33"
    const val VINYL_45 = "rpm45"

    var playerLayout: String
        get() = str("kate_player_layout", LAYOUT_CLASSIC)
        set(v) = edit { putString("kate_player_layout", v) }

    var vinylSpeed: String
        get() = str("kate_vinyl_speed", VINYL_SLOW)
        set(v) = edit { putString("kate_vinyl_speed", v) }

    var vinylTonearm: Boolean
        get() = bool("kate_vinyl_tonearm", true)
        set(v) = edit { putBoolean("kate_vinyl_tonearm", v) }

    fun vinylDegreesPerSecond(): Float = when (vinylSpeed) {
        VINYL_33 -> 200f
        VINYL_45 -> 270f
        else -> 60f
    }

    // ---- Seek bar ------------------------------------------------------------
    const val THUMB_CIRCLE = "circle"
    const val THUMB_LINE = "line"
    const val THUMB_HIDDEN = "hidden"
    const val SIZE_SMALL = "small"
    const val SIZE_MEDIUM = "medium"
    const val SIZE_LARGE = "large"
    const val SEEK_COLOR_ACCENT = "accent"
    const val SEEK_COLOR_GRADIENT = "gradient"
    const val SEEK_COLOR_CUSTOM = "custom"
    const val WAVE_MIRRORED = "mirrored"
    const val WAVE_BOTTOM = "bottom"
    const val DENSITY_FINE = "fine"
    const val DENSITY_CHUNKY = "chunky"

    var seekThumb: String
        get() = str("kate_seek_thumb", THUMB_CIRCLE)
        set(v) = edit { putString("kate_seek_thumb", v) }
    var seekThickness: String
        get() = str("kate_seek_thickness", SIZE_MEDIUM)
        set(v) = edit { putString("kate_seek_thickness", v) }
    var seekColor: String
        get() = str("kate_seek_color", SEEK_COLOR_ACCENT)
        set(v) = edit { putString("kate_seek_color", v) }
    var seekBubble: Boolean
        get() = bool("kate_seek_bubble", true)
        set(v) = edit { putBoolean("kate_seek_bubble", v) }
    var seekLyricMarkers: Boolean
        get() = bool("kate_seek_lyric_markers", false)
        set(v) = edit { putBoolean("kate_seek_lyric_markers", v) }
    var seekWaveShape: String
        get() = str("kate_seek_wave_shape", WAVE_MIRRORED)
        set(v) = edit { putString("kate_seek_wave_shape", v) }
    var seekWaveDensity: String
        get() = str("kate_seek_wave_density", DENSITY_FINE)
        set(v) = edit { putString("kate_seek_wave_density", v) }
    var squiggleHeight: String
        get() = str("kate_squiggle_height", SIZE_MEDIUM)
        set(v) = edit { putString("kate_squiggle_height", v) }
    var squiggleLength: String
        get() = str("kate_squiggle_length", SIZE_MEDIUM)
        set(v) = edit { putString("kate_squiggle_length", v) }
    var squiggleSpeed: String
        get() = str("kate_squiggle_speed", SIZE_MEDIUM)
        set(v) = edit { putString("kate_squiggle_speed", v) }
    var squiggleReactive: Boolean
        get() = bool("kate_squiggle_reactive", false)
        set(v) = edit { putBoolean("kate_squiggle_reactive", v) }
    var seekCustomColor: Int
        get() = int("kate_seek_custom_color", 0xFF6E8AC0.toInt())
        set(v) = edit { putInt("kate_seek_custom_color", v) }
    var showRemainingTime: Boolean
        get() = bool("kate_show_remaining", false)
        set(v) = edit { putBoolean("kate_show_remaining", v) }

    // ---- Visualiser ------------------------------------------------------------
    const val VIS_OFF = "off"
    const val VIS_BARS = "bars"
    const val VIS_MIRROR = "mirror"
    const val VIS_LINE = "line"
    const val VIS_WAVE = "wave"
    const val VIS_RING = "ring"
    const val VIS_PULSE = "pulse"
    const val VIS_ORBITS = "orbits"
    const val VIS_PEAKS = "peaks"
    const val VIS_SNOW = "snow"
    const val VIS_SNOWFLAKES = "snowflakes"
    const val VIS_LEAVES = "leaves"
    const val VIS_SAKURA = "sakura"
    const val VIS_PLACE_BACKGROUND = "background"
    const val VIS_PLACE_MINI = "mini"
    const val VIS_PLACE_LYRICS = "lyrics"
    const val VIS_COLOR_ACCENT = "accent"
    const val VIS_COLOR_GRADIENT = "gradient"
    const val VIS_COLOR_CUSTOM = "custom"

    var visualizerStyle: String
        get() = str("kate_visualizer_style", VIS_OFF)
        set(v) = edit { putString("kate_visualizer_style", v) }
    var visualizerPlacements: Set<String>
        get() = prefs?.getStringSet("kate_visualizer_placements", null)
            ?.filter { it in VIS_PLACEMENTS_ALL }?.toSet() ?: setOf(VIS_PLACE_BACKGROUND)
        set(v) = edit { putStringSet("kate_visualizer_placements", v) }
    var visualizerBars: Int
        get() = int("kate_visualizer_bars", 24).coerceIn(12, 96)
        set(v) = edit { putInt("kate_visualizer_bars", v.coerceIn(12, 96)) }
    var visualizerSensitivity: Int
        get() = int("kate_visualizer_sensitivity", 40).coerceIn(40, 250)
        set(v) = edit { putInt("kate_visualizer_sensitivity", v.coerceIn(40, 250)) }
    var visualizerSmoothing: Int
        get() = int("kate_visualizer_smoothing", 90).coerceIn(0, 90)
        set(v) = edit { putInt("kate_visualizer_smoothing", v.coerceIn(0, 90)) }
    var visualizerColor: String
        get() = str("kate_visualizer_color", VIS_COLOR_ACCENT)
        set(v) = edit { putString("kate_visualizer_color", v) }
    var visualizerCustomColor: Int
        get() = int("kate_visualizer_custom_color", 0xFF6E8AC0.toInt())
        set(v) = edit { putInt("kate_visualizer_custom_color", v) }
    var visualizerFps: Int
        get() = int("kate_visualizer_fps", 60).takeIf { it in listOf(30, 60, 0) } ?: 60
        set(v) = edit { putInt("kate_visualizer_fps", v) }

    // Per-surface visualiser settings: each placement (background/strip/mini/
    // lyrics) carries its own style, colour, bars, sensitivity and smoothing.
    // Absent per-surface values fall back to the legacy global prefs above,
    // so an existing setup applies unchanged until a surface is customised.
    fun styleFor(place: String): String =
        str("kate_visualizer_style_$place", "").ifBlank { visualizerStyle }

    fun setStyleFor(place: String, v: String) =
        edit { putString("kate_visualizer_style_$place", v) }

    fun colorFor(place: String): String =
        str("kate_visualizer_color_$place", "").ifBlank { visualizerColor }

    fun setColorFor(place: String, v: String) =
        edit { putString("kate_visualizer_color_$place", v) }

    fun customColorFor(place: String): Int {
        val v = int("kate_visualizer_custom_color_$place", Int.MIN_VALUE)
        return if (v == Int.MIN_VALUE) visualizerCustomColor else v
    }

    fun setCustomColorFor(place: String, v: Int) =
        edit { putInt("kate_visualizer_custom_color_$place", v) }

    fun barsFor(place: String): Int =
        int("kate_visualizer_bars_$place", -1).takeIf { it >= 0 } ?: visualizerBars

    fun setBarsFor(place: String, v: Int) =
        edit { putInt("kate_visualizer_bars_$place", v.coerceIn(12, 96)) }

    fun sensitivityFor(place: String): Int =
        int("kate_visualizer_sensitivity_$place", -1).takeIf { it >= 0 } ?: visualizerSensitivity

    fun setSensitivityFor(place: String, v: Int) =
        edit { putInt("kate_visualizer_sensitivity_$place", v.coerceIn(40, 250)) }

    /** Lyrics-surface fall origin for snow/leaves/sakura: false = fall from
     *  the top (default), true = start from mid-screen. Superseded per-surface
     *  by [fallFromCentreFor] where set; kept as the Lyrics legacy fallback. */
    var lyricsFallFromCentre: Boolean
        get() = bool("kate_visualizer_lyrics_fall_centre", false)
        set(v) = edit { putBoolean("kate_visualizer_lyrics_fall_centre", v) }

    /** Per-surface fall origin override; null = unset (see [effectiveFallFromCentre]). */
    fun fallFromCentreFor(place: String): Boolean? {
        val key = "kate_visualizer_fall_centre_$place"
        return if (prefs?.contains(key) == true) prefs?.getBoolean(key, false) else null
    }

    fun setFallFromCentreFor(place: String, v: Boolean) =
        edit { putBoolean("kate_visualizer_fall_centre_$place", v) }

    /**
     * Effective fall origin: explicit per-surface choice wins; Lyrics falls
     * back to its legacy toggle (default Top); Player/Mini default to Centre
     * for leaves/sakura and Top for snow styles.
     */
    fun effectiveFallFromCentre(place: String): Boolean =
        fallFromCentreFor(place) ?: if (place == VIS_PLACE_LYRICS) {
            lyricsFallFromCentre
        } else {
            styleFor(place) == VIS_LEAVES || styleFor(place) == VIS_SAKURA
        }

    /** Per-surface fall speed multiplier for snow/leaves/sakura (0.5x–2.5x). */
    fun fallSpeedFor(place: String): Float =
        prefs?.getFloat("kate_visualizer_fall_speed_$place", 1f)
            ?.coerceIn(0.25f, 2.5f) ?: 1f

    fun setFallSpeedFor(place: String, v: Float) =
        edit { putFloat("kate_visualizer_fall_speed_$place", v.coerceIn(0.25f, 2.5f)) }

    fun smoothingFor(place: String): Int =
        int("kate_visualizer_smoothing_$place", -1).takeIf { it >= 0 } ?: visualizerSmoothing

    fun setSmoothingFor(place: String, v: Int) =
        edit { putInt("kate_visualizer_smoothing_$place", v.coerceIn(0, 90)) }

    // ---- Lyrics ---------------------------------------------------------------
    var lyricsLineSweep: Boolean
        get() = bool("kate_lyrics_line_sweep", false)
        set(v) = edit { putBoolean("kate_lyrics_line_sweep", v) }
    var lyricsSoftenLines: Boolean
        get() = bool("kate_lyrics_soften", false)
        set(v) = edit { putBoolean("kate_lyrics_soften", v) }

    // ---- Gestures -------------------------------------------------------------
    const val GESTURE_NONE = "none"
    const val GESTURE_PLAY_PAUSE = "play_pause"
    const val GESTURE_FAVORITE = "favorite"
    const val GESTURE_LYRICS = "lyrics"
    const val GESTURE_MENU = "menu"
    const val GESTURE_QUEUE = "queue"

    var doubleTapAction: String
        get() = str("kate_double_tap", GESTURE_PLAY_PAUSE)
        set(v) = edit { putString("kate_double_tap", v) }
    var doubleTapSides: Boolean
        get() = bool("kate_double_tap_sides", true)
        set(v) = edit { putBoolean("kate_double_tap_sides", v) }
    var longPressAction: String
        get() = str("kate_long_press", GESTURE_NONE)
        set(v) = edit { putString("kate_long_press", v) }
    var miniSwipeSkip: Boolean
        get() = bool("kate_mini_swipe_skip", true)
        set(v) = edit { putBoolean("kate_mini_swipe_skip", v) }
    var miniSwipeDismiss: Boolean
        get() = bool("kate_mini_swipe_dismiss", true)
        set(v) = edit { putBoolean("kate_mini_swipe_dismiss", v) }
    var seekStepSeconds: Int
        get() = int("kate_seek_step", 10).takeIf { it in listOf(5, 10, 15, 30) } ?: 10
        set(v) = edit { putInt("kate_seek_step", v) }

    // ---- Buttons & slots --------------------------------------------------------
    const val BUTTON_JUKEBOX = "jukebox"
    const val BUTTON_MINIMAL = "minimal"
    const val BUTTON_SHARP = "sharp"
    const val BUTTON_ROUNDED = "rounded"
    const val BUTTON_PILL = "pill"
    const val BUTTON_BOLD = "bold"

    const val SLOT_NONE = "none"
    const val SLOT_SHUFFLE = "shuffle"
    const val SLOT_REPEAT = "repeat"
    const val SLOT_FAVORITE = "favorite"
    const val SLOT_LYRICS = "lyrics"
    const val SLOT_QUEUE = "queue"
    const val SLOT_MENU = "menu"
    const val SLOT_REWIND = "rewind"
    const val SLOT_FORWARD = "forward"
    const val SLOT_PREVIOUS = "previous"
    const val SLOT_NEXT = "next"
    const val SLOT_VISUALIZER = "visualizer"

    var buttonPreset: String
        get() = str("kate_button_preset", BUTTON_JUKEBOX)
        set(v) = edit { putString("kate_button_preset", v) }
    var showShuffleButton: Boolean
        get() = bool("kate_show_shuffle", true)
        set(v) = edit { putBoolean("kate_show_shuffle", v) }
    var showRepeatButton: Boolean
        get() = bool("kate_show_repeat", true)
        set(v) = edit { putBoolean("kate_show_repeat", v) }
    var slotLeft: String
        get() = str("kate_slot_left", if (showShuffleButton) SLOT_SHUFFLE else SLOT_NONE)
        set(v) = edit { putString("kate_slot_left", v) }
    var slotInnerLeft: String
        get() = str("kate_slot_inner_left", SLOT_PREVIOUS)
        set(v) = edit { putString("kate_slot_inner_left", v) }
    var slotInnerRight: String
        get() = str("kate_slot_inner_right", SLOT_NEXT)
        set(v) = edit { putString("kate_slot_inner_right", v) }
    var slotRight: String
        get() = str("kate_slot_right", if (showRepeatButton) SLOT_REPEAT else SLOT_NONE)
        set(v) = edit { putString("kate_slot_right", v) }

    // Preset snapshots (pipe-joined fields, see Settings preset toggles).
    var vinylSnapshot: String
        get() = str("kate_snap_vinyl", "")
        set(v) = edit { putString("kate_snap_vinyl", v) }
    var midnightSnapshot: String
        get() = str("kate_snap_midnight", "")
        set(v) = edit { putString("kate_snap_midnight", v) }
    var vinylApplied: String
        get() = str("kate_applied_vinyl", "")
        set(v) = edit { putString("kate_applied_vinyl", v) }
    var midnightApplied: String
        get() = str("kate_applied_midnight", "")
        set(v) = edit { putString("kate_applied_midnight", v) }

    /** Clears every kate_ key (Player style "Reset to defaults"). */
    fun resetAll() {
        val editor = prefs?.edit() ?: return
        prefs?.all?.keys?.filter { it.startsWith("kate_") }?.forEach { editor.remove(it) }
        editor.apply()
        version++
    }

    // ---- Style presets with snapshot restore (Settings toggles + onboarding) ----

    fun presetFieldValues(): List<String> = listOf(
        jukebox.music.ui.theme.ThemeStore.paletteId,
        jukebox.music.ui.theme.ThemeStore.mode,
        playerLayout,
        vinylSpeed,
        vinylTonearm.toString(),
        seekThumb,
        buttonPreset,
        PlayerAppearancePrefs.sliderStyle.name
    )

    fun applyPresetValues(context: Context, parts: List<String>) {
        if (parts.size != 8) return
        jukebox.music.ui.theme.ThemeStore.setPalette(context, parts[0])
        jukebox.music.ui.theme.ThemeStore.setMode(context, parts[1])
        playerLayout = parts[2]
        vinylSpeed = parts[3]
        vinylTonearm = parts[4] == "true"
        seekThumb = parts[5]
        buttonPreset = parts[6]
        PlayerAppearancePrefs.setSliderStyle(
            context,
            runCatching { PlayerSliderStyle.valueOf(parts[7]) }.getOrDefault(PlayerSliderStyle.DEFAULT)
        )
    }

    /**
     * Toggle-off restore that keeps manual edits: a field returns to its
     * pre-preset snapshot value only when it still holds the exact value the
     * preset applied; anything changed manually while on stays.
     */
    fun restorePresetDirty(context: Context, snapshot: String, applied: String, clear: () -> Unit) {
        clear()
        val snap = snapshot.split("|")
        val apps = applied.split("|")
        if (snap.size != 8 || apps.size != 8) return
        val merged = presetFieldValues().mapIndexed { i, current ->
            if (current == apps[i]) snap[i] else current
        }
        applyPresetValues(context, merged)
    }

    /** Dirty-restores both presets if either is currently applied. */
    fun clearActivePresets(context: Context) {
        if (vinylSnapshot.isNotEmpty()) {
            restorePresetDirty(context, vinylSnapshot, vinylApplied) {
                vinylSnapshot = ""; vinylApplied = ""
            }
        }
        if (midnightSnapshot.isNotEmpty()) {
            restorePresetDirty(context, midnightSnapshot, midnightApplied) {
                midnightSnapshot = ""; midnightApplied = ""
            }
        }
    }

    fun applyVinylPreset(context: Context) {
        // Restore first: re-applying (or switching straight from Deep Space)
        // must snapshot the clean pre-preset values, never the other preset's
        // applied values — otherwise toggling off lands back on a preset
        // (theme/icon/layout stuck on Vinyl/Deep Space).
        clearActivePresets(context)
        vinylSnapshot = presetFieldValues().joinToString("|")
        jukebox.music.ui.theme.ThemeStore.setPalette(context, "kate_vinyl")
        jukebox.music.ui.theme.ThemeStore.setMode(context, "dark")
        playerLayout = LAYOUT_VINYL
        vinylSpeed = VINYL_SLOW
        vinylTonearm = true
        seekThumb = THUMB_LINE
        buttonPreset = BUTTON_ROUNDED
        PlayerAppearancePrefs.setSliderStyle(context, PlayerSliderStyle.SQUIGGLY)
        vinylApplied = presetFieldValues().joinToString("|")
    }

    fun applyDeepSpacePreset(context: Context) {
        // Same restore-first rule as vinyl (see applyVinylPreset).
        clearActivePresets(context)
        midnightSnapshot = presetFieldValues().joinToString("|")
        jukebox.music.ui.theme.ThemeStore.setPalette(context, "kate_midnight")
        jukebox.music.ui.theme.ThemeStore.setMode(context, "dark")
        playerLayout = LAYOUT_CLASSIC
        buttonPreset = BUTTON_PILL
        PlayerAppearancePrefs.setSliderStyle(context, PlayerSliderStyle.PILL)
        midnightApplied = presetFieldValues().joinToString("|")
    }

    /** One-shot full refresh (e.g. after a backup import rewrote the prefs file). */
    fun reload() {
        version++
    }

    val VIS_PLACEMENTS_ALL = listOf(VIS_PLACE_BACKGROUND, VIS_PLACE_MINI, VIS_PLACE_LYRICS)
    val VIS_STYLES_ALL = listOf(VIS_OFF, VIS_BARS, VIS_MIRROR, VIS_LINE, VIS_WAVE, VIS_RING, VIS_PULSE, VIS_ORBITS, VIS_PEAKS, VIS_SNOW, VIS_LEAVES, VIS_SAKURA)
    val SIDE_SLOTS = listOf(SLOT_NONE, SLOT_SHUFFLE, SLOT_REPEAT, SLOT_FAVORITE, SLOT_LYRICS, SLOT_QUEUE, SLOT_MENU, SLOT_REWIND, SLOT_FORWARD, SLOT_VISUALIZER)
    val INNER_SLOTS = listOf(SLOT_PREVIOUS, SLOT_NEXT, SLOT_REWIND, SLOT_FORWARD, SLOT_NONE)
    val GESTURE_ACTIONS = listOf(GESTURE_NONE, GESTURE_PLAY_PAUSE, GESTURE_FAVORITE, GESTURE_LYRICS, GESTURE_QUEUE, GESTURE_MENU)
    val BUTTON_PRESETS = listOf(BUTTON_JUKEBOX, BUTTON_MINIMAL, BUTTON_SHARP, BUTTON_ROUNDED, BUTTON_PILL, BUTTON_BOLD)
}
