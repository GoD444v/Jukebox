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
enum class AudioQualityOption(val label: String) {
    AUTO("Auto"),
    HIGH("High"),
    LOW("Low")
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

    // ---- Audio quality -----------------------------------------------------

    val dataSaver = BoolSetting("data_saver", false)
    val audioQualityWifi = EnumSetting(
        "audio_quality_wifi", AudioQualityOption.entries, AudioQualityOption.HIGH
    )
    val audioQualityCellular = EnumSetting(
        "audio_quality_cellular", AudioQualityOption.entries, AudioQualityOption.HIGH
    )
    val downloadQuality = EnumSetting(
        "download_quality", AudioQualityOption.entries, AudioQualityOption.HIGH
    )

    // ---- Downloads ---------------------------------------------------------

    val autoDownloadLiked = BoolSetting("auto_download_liked", false)
    val autoDownloadFrequent = BoolSetting("auto_download_frequent", false)
    val downloadLimit = IntSetting("download_limit", 3)
    val autoDownloadLimit = IntSetting("auto_download_limit", 25)

    // ---- Playback ----------------------------------------------------------

    val preloadLyrics = BoolSetting("preload_lyrics", false)
    val autoSkipOnError = BoolSetting("auto_skip_on_error", false)
    val stopOnTaskClear = BoolSetting("stop_on_task_clear", false)
    val pauseWhenMuted = BoolSetting("pause_when_muted", false)
    val screenOffVolumeKeys = BoolSetting("screen_off_volume_keys", false)
    val resumeOnBluetooth = BoolSetting("resume_on_bluetooth", false)
    val keepScreenOn = BoolSetting("keep_screen_on", false)

    // ---- Queue -------------------------------------------------------------

    val persistentQueue = BoolSetting("persistent_queue", true)
    val autoLoadMore = BoolSetting("auto_load_more", true)
    val rememberShuffleRepeat = BoolSetting("remember_shuffle_repeat", false)
    val persistentShuffle = BoolSetting("persistent_shuffle", false)
    val shuffleFirst = BoolSetting("shuffle_first", false)
    val preventDuplicates = BoolSetting("prevent_duplicates", true)

    /** Reads every persisted value once. Idempotent — Application.onCreate may re-run. */
    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        youtubeSync.load(p)
        dataSaver.load(p)
        audioQualityWifi.load(p)
        audioQualityCellular.load(p)
        downloadQuality.load(p)
        autoDownloadLiked.load(p)
        autoDownloadFrequent.load(p)
        downloadLimit.load(p)
        autoDownloadLimit.load(p)
        preloadLyrics.load(p)
        autoSkipOnError.load(p)
        stopOnTaskClear.load(p)
        pauseWhenMuted.load(p)
        screenOffVolumeKeys.load(p)
        resumeOnBluetooth.load(p)
        keepScreenOn.load(p)
        persistentQueue.load(p)
        autoLoadMore.load(p)
        rememberShuffleRepeat.load(p)
        persistentShuffle.load(p)
        shuffleFirst.load(p)
        preventDuplicates.load(p)
    }

    internal fun persist(block: SharedPreferences.Editor.() -> Unit) {
        prefs?.edit()?.apply(block)
    }
}
