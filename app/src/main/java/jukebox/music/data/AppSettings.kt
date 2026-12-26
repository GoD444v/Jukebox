package jukebox.music.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Streaming quality ceiling, as offered by the extractor.
 *
 * Deliberately three steps, not Echo's four: the innertubex extractor ships
 * AUTO/LOW/HIGH/MP4 and MP4 is a container choice, not a quality one — exposing
 * it as "quality" would be a lie.
 */
enum class AudioQualityOption(val label: String, val detail: String = "") {
    AUTO("Auto", "Extractor's default rendition"),
    HIGH("High", "Best available · lossless addons / 320 kbps when the source allows"),
    LOSSLESS("Lossless", "Lossless catalogues first (FLAC), then the highest rendition available"),
    LOW("Low", "~64 kbps · about 29 MB/hr data-saver rendition")
}

/**
 * Playback resolution engine (Echo's Playback Engine, in Jukebox terms: Jukebox
 * has no BravePipe/PoToken library, so "both" means both of its free resolvers).
 * AUTO tries the lossless/320 catalogues first (per [AudioSourceOption]) and
 * falls back to YouTube Music; the strict choices pin one side.
 */
enum class PlaybackEngineOption(val label: String, val description: String) {
    AUTO("Auto (Try Both)", "Try lossless / 320 catalogues, then YouTube Music"),
    CATALOGUES("Catalogues First", "Prefer FLAC / 320 kbps catalogues, fall back to YouTube"),
    YOUTUBE("YouTube Music Only", "Always resolve through YouTube Music")
}

/**
 * Where the player tries to fetch the audio bytes from.
 *
 * JioSaavn and Monochrome are free, keyless third-party catalogues. They are
 * unofficial, so every attempt falls back to YouTube Music when a track cannot
 * be matched or a request fails.
 */
enum class AudioSourceOption(val label: String, val description: String) {
    AUTO("Auto (best available)", "FLAC / 320 kbps when available, then YouTube Music"),
    YOUTUBE("YouTube Music", "Always stream from YouTube Music"),
    MONOCHROME("Monochrome (FLAC)", "Prefer lossless FLAC, fall back to JioSaavn / YouTube"),
    JIOSAAVN("JioSaavn (320 kbps)", "Prefer AAC 320 kbps, fall back to YouTube")
}

/**
 * One persisted boolean with an observable value.
 *
 * SharedPreferences, not DataStore, on purpose: the playback service, the
 * volume-key receiver and the download manager all read these from places with
 * no coroutine scope to collect a Flow in, and `value` is synchronous. The
 * StateFlow is only there for Compose.
 */
class BoolSetting internal constructor(
    private val key: String,
    default: Boolean
) {
    private val _state = MutableStateFlow(default)
    val state: StateFlow<Boolean> = _state
    val value: Boolean get() = _state.value

    fun set(enabled: Boolean) {
        if (_state.value == enabled) return
        _state.value = enabled
        AppSettings.persist { putBoolean(key, enabled) }
    }

    internal fun load(prefs: SharedPreferences) {
        _state.value = prefs.getBoolean(key, _state.value)
    }
}

/** Same idea as [BoolSetting], for a fixed set of enum options. */
class EnumSetting<T : Enum<T>> internal constructor(
    private val key: String,
    private val entries: List<T>,
    default: T
) {
    private val _state = MutableStateFlow(default)
    val state: StateFlow<T> = _state
    val value: T get() = _state.value

    fun set(option: T) {
        if (_state.value == option) return
        _state.value = option
        AppSettings.persist { putString(key, option.name) }
    }

    internal fun load(prefs: SharedPreferences) {
        val raw = prefs.getString(key, null) ?: return
        // A value written by a newer build (or a hand-edited pref) must fall back
        // to the default rather than crash on valueOf.
        entries.firstOrNull { it.name == raw }?.let { _state.value = it }
    }
}

/** Same idea again, for a plain string (the excluded-folders list, newline-joined). */
class StringSetting internal constructor(
    private val key: String,
    default: String
) {
    private val _state = MutableStateFlow(default)
    val state: StateFlow<String> = _state
    val value: String get() = _state.value

    fun set(option: String) {
        if (_state.value == option) return
        _state.value = option
        AppSettings.persist { putString(key, option) }
    }

    internal fun load(prefs: SharedPreferences) {
        _state.value = prefs.getString(key, _state.value) ?: _state.value
    }
}

/** Same idea as [BoolSetting], for a small integer choice such as a limit. */
class IntSetting internal constructor(
    private val key: String,
    default: Int
) {
    private val _state = MutableStateFlow(default)
    val state: StateFlow<Int> = _state
    val value: Int get() = _state.value

    fun set(option: Int) {
        if (_state.value == option) return
        _state.value = option
        AppSettings.persist { putInt(key, option) }
    }

    internal fun load(prefs: SharedPreferences) {
        _state.value = prefs.getInt(key, _state.value)
    }
}

/**
 * Everything under Settings → Audio & Downloads, Queue & Playback, and the
 * Account sync switch.
 *
 * One object so the service, the ViewModel and the settings screen read the
 * same value. Keys are stable strings: a pref written by 2.1.0 must still be
 * read by 2.1.1.
 */
object AppSettings {

    private const val PREFS = "jukebox"

    private var prefs: SharedPreferences? = null

    // ---- Account -----------------------------------------------------------

    /**
     * Master switch for every YouTube account mutation: likes, dislikes and the
     * playlist mirror. Off means the app is local-only, which is the whole point
     * for anyone who does not want their library touched.
     */
    val youtubeSync = BoolSetting("youtube_sync", true)

    /** Animated canvas over the player artwork (Echo's canvas pref; Jukebox defaults on). */
    val canvasEnabled = BoolSetting("canvas_enabled", false)

    /** Search tab source: false = online (YouTube), true = library (on-device). */
    val searchLibraryMode = BoolSetting("search_library_mode", false)

    // ---- Audio quality -----------------------------------------------------

    val dataSaver = BoolSetting("data_saver", false)
    val audioQualityWifi = EnumSetting(
        "audio_quality_wifi", AudioQualityOption.entries, AudioQualityOption.HIGH
    )
    val audioQualityCellular = EnumSetting(
        // Echo default: Low on cellular (data-saver rendition, ~29 MB/hr).
        "audio_quality_cellular", AudioQualityOption.entries, AudioQualityOption.LOW
    )
    val playbackEngine = EnumSetting(
        "playback_engine", PlaybackEngineOption.entries, PlaybackEngineOption.AUTO
    )
    val downloadQuality = EnumSetting(
        "download_quality", AudioQualityOption.entries, AudioQualityOption.HIGH
    )
    /** Echo-style master switch for the JioSaavn catalogue (races YouTube when on). */
    val jioSaavnEnabled = BoolSetting("jio_saavn_enabled", true)
    /** Echo-style master switch for the Monochrome catalogue (FLAC when it answers). */
    val monochromeEnabled = BoolSetting("monochrome_enabled", true)
    val audioSource = EnumSetting(
        "audio_source", AudioSourceOption.entries, AudioSourceOption.AUTO
    )

    // ---- Downloads ---------------------------------------------------------

    val autoDownloadLiked = BoolSetting("auto_download_liked", false)
    val autoDownloadFrequent = BoolSetting("auto_download_frequent", false)
    val downloadLimit = IntSetting("download_limit", 3)
    val autoDownloadLimit = IntSetting("auto_download_limit", 25)

    // ---- Playback ----------------------------------------------------------

    val preloadLyrics = BoolSetting("preload_lyrics", false)
    // Echo defaults: preload next on, limit 10, seek buttons off.
    val preloadNextSong = BoolSetting("preload_next_song", true)
    val preloadLimit = IntSetting("preload_limit", 10)
    val showSeekButtons = BoolSetting("show_seek_buttons", false)
    /** Global lyrics timing offset in ms (Echo clamps per-song to ±3000). */
    val lyricsOffsetMs = IntSetting("lyrics_offset_ms", 0)
    /** Home top-bar shortcuts (Settings → Playback → Home icons). */
    val showPodcastsHomeIcon = BoolSetting("show_podcasts_home_icon", true)
    val showChartsHomeIcon = BoolSetting("show_charts_home_icon", true)
    val autoSkipOnError = BoolSetting("auto_skip_on_error", false)
    val stopOnTaskClear = BoolSetting("stop_on_task_clear", false)
    val pauseWhenMuted = BoolSetting("pause_when_muted", false)
    val screenOffVolumeKeys = BoolSetting("screen_off_volume_keys", false)
    val resumeOnBluetooth = BoolSetting("resume_on_bluetooth", false)
    val keepScreenOn = BoolSetting("keep_screen_on", false)
    val skipSilence = BoolSetting("skip_silence", false)
    val loudnessNormalization = BoolSetting("loudness_normalization", false)
    val sponsorBlock = BoolSetting("sponsor_block", false)
    val playbackSpeedPct = IntSetting("playback_speed_pct", 100)
    val pitchSemitones = IntSetting("pitch_semitones", 0)
    val crossfadeSeconds = IntSetting("crossfade_seconds", 4)
    /** Laya's "stats for nerds": codec/depth/rate badge in the player. On by default (the badge has always shown when known). */
    val statsForNerds = BoolSetting("stats_for_nerds", true)
    /** Stream-cache ceiling in MB (Laya's song-cache limit). Read when the cache is created, so changes apply on restart. */
    val songCacheLimitMb = IntSetting("song_cache_limit_mb", 500)
    /** Laya's non-music filter: IS_MUSIC rows of at least the scan floor (30s clips/voice notes/recordings stay out). */
    val filterNonMusicAudio = BoolSetting("filter_non_music_audio", true)
    /** Local-scan excluded folder segments (relative paths like "Music/Recordings"), newline-joined. */
    val excludedLocalFolders = StringSetting("excluded_local_folders", "")

    // ---- Laya-parity playback/display toggles --------------------------------

    /** Reduce animations: stops app-driven motion (seek wave, cover pulse), on top of the system switch. */
    val reduceAnimations = BoolSetting("reduce_animations", false)
    /** Laya's "reduce dynamic blur": glass surfaces fill solid instead of sampling the backdrop. */
    val reduceDynamicBlur = BoolSetting("reduce_dynamic_blur", false)
    /** Material You dynamic colour from the wallpaper, in place of the picked palette. */
    val dynamicColor = BoolSetting("dynamic_color", false)
    /** Prefer spatial/Atmos renditions when the source exposes them (best effort). */
    val dolbyAtmos = BoolSetting("dolby_atmos", false)
    /** Prefer the 256 kbps Premium renditions when a Premium account is signed in (best effort). */
    val ytPremiumAudio = BoolSetting("yt_premium_audio", false)
    /** Basic automix: crossfade points chosen from track length instead of a fixed window. No ML model. */
    val automixOn = BoolSetting("automix_on", false)
    /** Automix performance tier: 0 Eco, 1 Balanced, 2 Performance (scales the auto fade window). */
    val automixPerformance = IntSetting("automix_performance", 1)
    /** Slow zoom pulse on the player artwork while playing. */
    val animatedCoverArt = BoolSetting("animated_cover_art", true)

    /** The excluded folders as a set, for [LocalSongScanConfig]. */
    val excludedLocalFolderSet: Set<String>
        get() = excludedLocalFolders.value.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun setExcludedLocalFolders(folders: Set<String>) {
        excludedLocalFolders.set(folders.joinToString("\n"))
    }

    // ---- Display & ambient -------------------------------------------------

    val highRefreshRate = BoolSetting("high_refresh_rate", false)
    val ambientShowLyrics = BoolSetting("ambient_show_lyrics", true)
    val ambientShowControls = BoolSetting("ambient_show_controls", true)
    val ambientShowClock = BoolSetting("ambient_show_clock", false) // Echo ambient has no clock by default
    val ambientGlow = BoolSetting("ambient_glow", true)
    val ambientShowArt = BoolSetting("ambient_show_art", true)
    val ambientShowTitle = BoolSetting("ambient_show_title", false) // Echo default off
    val ambientShowArtist = BoolSetting("ambient_show_artist", false) // Echo default off

    // ---- Queue -------------------------------------------------------------

    val persistentQueue = BoolSetting("persistent_queue", true)
    val autoLoadMore = BoolSetting("auto_load_more", true)
    /** Echo Brain (local): radio top-ups also seed from your most-played recent track. */
    val echoBrain = BoolSetting("echo_brain", false)
    val rememberShuffleRepeat = BoolSetting("remember_shuffle_repeat", false)
    val persistentShuffle = BoolSetting("persistent_shuffle", false)
    val shuffleFirst = BoolSetting("shuffle_first", false)
    val preventDuplicates = BoolSetting("prevent_duplicates", true)

    // ---- Per-song lyrics offset (Echo: 3-dot menu in the player) -----------

    private fun songOffsetKey(videoId: String) = "lyrics_offset_song_$videoId"

    /** Explicit per-song offset, or null when the song follows the global one. */
    fun songLyricsOffset(videoId: String): Int? {
        if (videoId.isBlank()) return null
        val p = prefs ?: return null
        val key = songOffsetKey(videoId)
        return if (p.contains(key)) p.getInt(key, 0).coerceIn(-3000, 3000) else null
    }

    fun setSongLyricsOffset(videoId: String, ms: Int) {
        if (videoId.isBlank()) return
        persist { putInt(songOffsetKey(videoId), ms.coerceIn(-3000, 3000)) }
    }

    /** Clears the per-song override so the global offset applies again. */
    fun clearSongLyricsOffset(videoId: String) {
        if (videoId.isBlank()) return
        persist { remove(songOffsetKey(videoId)) }
    }

    /** Per-song override when set, otherwise the global lyrics offset. */
    fun effectiveLyricsOffsetMs(videoId: String): Int =
        songLyricsOffset(videoId) ?: lyricsOffsetMs.value.coerceIn(-3000, 3000)

    /** Reads every persisted value once. Idempotent — Application.onCreate may re-run. */
    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        youtubeSync.load(p)
        canvasEnabled.load(p)
        searchLibraryMode.load(p)
        dataSaver.load(p)
        audioQualityWifi.load(p)
        audioQualityCellular.load(p)
        playbackEngine.load(p)
        downloadQuality.load(p)
        audioSource.load(p)
        jioSaavnEnabled.load(p)
        monochromeEnabled.load(p)
        autoDownloadLiked.load(p)
        autoDownloadFrequent.load(p)
        downloadLimit.load(p)
        autoDownloadLimit.load(p)
        preloadLyrics.load(p)
        preloadNextSong.load(p)
        preloadLimit.load(p)
        showSeekButtons.load(p)
        lyricsOffsetMs.load(p)
        showPodcastsHomeIcon.load(p)
        showChartsHomeIcon.load(p)
        autoSkipOnError.load(p)
        stopOnTaskClear.load(p)
        pauseWhenMuted.load(p)
        screenOffVolumeKeys.load(p)
        resumeOnBluetooth.load(p)
        keepScreenOn.load(p)
        skipSilence.load(p)
        loudnessNormalization.load(p)
        sponsorBlock.load(p)
        playbackSpeedPct.load(p)
        pitchSemitones.load(p)
        crossfadeSeconds.load(p)
        statsForNerds.load(p)
        songCacheLimitMb.load(p)
        filterNonMusicAudio.load(p)
        excludedLocalFolders.load(p)
        reduceAnimations.load(p)
        reduceDynamicBlur.load(p)
        dynamicColor.load(p)
        dolbyAtmos.load(p)
        ytPremiumAudio.load(p)
        automixOn.load(p)
        automixPerformance.load(p)
        animatedCoverArt.load(p)
        highRefreshRate.load(p)
        ambientShowLyrics.load(p)
        ambientShowControls.load(p)
        ambientShowClock.load(p)
        ambientGlow.load(p)
        ambientShowArt.load(p)
        ambientShowTitle.load(p)
        ambientShowArtist.load(p)
        persistentQueue.load(p)
        autoLoadMore.load(p)
        rememberShuffleRepeat.load(p)
        persistentShuffle.load(p)
        shuffleFirst.load(p)
        preventDuplicates.load(p)
    }

    internal fun persist(block: SharedPreferences.Editor.() -> Unit) {
        // NOTE: prefs.edit().apply(block) would resolve to stdlib apply (runs
        // the block, never calls Editor.apply()) and persist nothing — every
        // setting was silently lost on process death until this was fixed.
        val editor = prefs?.edit() ?: return
        editor.block()
        editor.apply()
    }
}
