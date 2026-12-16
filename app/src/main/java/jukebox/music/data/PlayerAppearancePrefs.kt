package jukebox.music.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.playerAppearanceDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "jukebox_player_appearance")

/**
 * The three now-playing backdrops. Gradient, Blur, Glow Animated and Live
 * Mesh were removed entirely — their looks collapsed into the same muddy
 * wash next to Apple Music and Liquid Glass, and three distinct paints
 * beat seven similar ones.
 */
enum class PlayerBackgroundStyle(val label: String) {
    DEFAULT("Default"),
    APPLE_MUSIC("Apple Music"),
    LIQUID_GLASS("Liquid Glass")
}

/** Which palette accent fills the main play/pause control. */
enum class PlayerButtonStyle(val label: String) {
    DEFAULT("Default"),
    PRIMARY("Primary"),
    TERTIARY("Tertiary")
}

/** Seek-bar shape. Every variant is drawn locally so it works on every supported API. */
enum class PlayerSliderStyle(val label: String) {
    DEFAULT("Bar"),
    WAVY("Wavy"),
    SQUIGGLY("Squiggly"),
    SLIM("Slim")
}

/**
 * Mini-player surfaces. Only Default and Liquid Glass remain (see
 * [PlayerBackgroundStyle]); Liquid Glass is the real backdrop-sampled
 * glass bar, Default follows the theme surface.
 */
enum class MiniPlayerStyle(val label: String) {
    DEFAULT("Default"),
    LIQUID_GLASS("Liquid Glass");

    fun backgroundStyle(): PlayerBackgroundStyle = when (this) {
        DEFAULT -> PlayerBackgroundStyle.DEFAULT
        LIQUID_GLASS -> PlayerBackgroundStyle.LIQUID_GLASS
    }
}

/**
 * Player-only personalisation. Same object + Compose state + DataStore idiom as
 * [HomePrefs] and [ThemeStore], so changing a value updates an already-composed
 * player immediately and survives a restart.
 */
object PlayerAppearancePrefs {
    var backgroundStyle by mutableStateOf(PlayerBackgroundStyle.APPLE_MUSIC)
        private set
    var buttonStyle by mutableStateOf(PlayerButtonStyle.DEFAULT)
        private set
    var sliderStyle by mutableStateOf(PlayerSliderStyle.WAVY)
        private set
    var miniPlayerStyle by mutableStateOf(MiniPlayerStyle.DEFAULT)
        private set
    var hideVolumeSlider by mutableStateOf(false)
        private set
    var appleMusicInspired by mutableStateOf(true)
        private set
    var swipeToChangeSong by mutableStateOf(true)
        private set
    /**
     * Nothing player paint (Echo's Nothing style): monochrome black/white
     * hardware look with the dotted seekbar, independent of the palette and of
     * [appleMusicInspired] — both toggles can be on at once. Black in dark
     * mode, white in light mode; see NothingTokens.
     */
    var nothingStyle by mutableStateOf(false)
        private set

    private var dataStore: DataStore<Preferences>? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun init(context: Context) {
        dataStore = context.applicationContext.playerAppearanceDataStore
        runBlocking {
            val prefs = dataStore!!.data.first()
            backgroundStyle = prefs[stringPreferencesKey("player_background")]
                .toEnum(PlayerBackgroundStyle.APPLE_MUSIC)
            buttonStyle = prefs[stringPreferencesKey("player_buttons")]
                .toEnum(PlayerButtonStyle.DEFAULT)
            sliderStyle = prefs[stringPreferencesKey("player_slider")]
                .toEnum(PlayerSliderStyle.WAVY)
            miniPlayerStyle = prefs[stringPreferencesKey("mini_player_background")]
                .toEnum(MiniPlayerStyle.DEFAULT)
            hideVolumeSlider = prefs[booleanPreferencesKey("hide_volume_slider")] ?: false
            appleMusicInspired = prefs[booleanPreferencesKey("apple_music_inspired")] ?: true
            swipeToChangeSong = prefs[booleanPreferencesKey("swipe_to_change_song")] ?: true
            nothingStyle = prefs[booleanPreferencesKey("player_nothing_style")] ?: false
        }
    }

    fun setBackgroundStyle(context: Context, value: PlayerBackgroundStyle) {
        backgroundStyle = value
        scope.launch {
            dataStore?.edit { it[stringPreferencesKey("player_background")] = value.name }
        }
    }

    fun setButtonStyle(context: Context, value: PlayerButtonStyle) {
        buttonStyle = value
        scope.launch {
            dataStore?.edit { it[stringPreferencesKey("player_buttons")] = value.name }
        }
    }

    fun setSliderStyle(context: Context, value: PlayerSliderStyle) {
        sliderStyle = value
        scope.launch {
            dataStore?.edit { it[stringPreferencesKey("player_slider")] = value.name }
        }
    }

    fun setMiniPlayerStyle(context: Context, value: MiniPlayerStyle) {
        miniPlayerStyle = value
        scope.launch {
            dataStore?.edit { it[stringPreferencesKey("mini_player_background")] = value.name }
        }
    }

    fun setHideVolumeSlider(context: Context, value: Boolean) {
        hideVolumeSlider = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("hide_volume_slider")] = value }
        }
    }

    fun setAppleMusicInspired(context: Context, value: Boolean) {
        appleMusicInspired = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("apple_music_inspired")] = value }
        }
    }

    fun setSwipeToChangeSong(context: Context, value: Boolean) {
        swipeToChangeSong = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("swipe_to_change_song")] = value }
        }
    }

    fun setNothingStyle(context: Context, value: Boolean) {
        nothingStyle = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("player_nothing_style")] = value }
        }
    }

    /** Restore from a backup file without emitting one write per field. */
    fun restore(
        context: Context,
        background: String,
        buttons: String,
        slider: String,
        miniPlayer: String,
        hideVolume: Boolean,
        appleMusicInspired: Boolean,
        swipeToChangeSong: Boolean,
        nothingStyle: Boolean = false
    ) {
        backgroundStyle = background.toEnum(PlayerBackgroundStyle.APPLE_MUSIC)
        buttonStyle = buttons.toEnum(PlayerButtonStyle.DEFAULT)
        sliderStyle = slider.toEnum(PlayerSliderStyle.WAVY)
        miniPlayerStyle = miniPlayer.toEnum(MiniPlayerStyle.DEFAULT)
        hideVolumeSlider = hideVolume
        this.appleMusicInspired = appleMusicInspired
        this.swipeToChangeSong = swipeToChangeSong
        this.nothingStyle = nothingStyle
        scope.launch {
            dataStore?.edit { prefs ->
                prefs[stringPreferencesKey("player_background")] = backgroundStyle.name
                prefs[stringPreferencesKey("player_buttons")] = buttonStyle.name
                prefs[stringPreferencesKey("player_slider")] = sliderStyle.name
                prefs[stringPreferencesKey("mini_player_background")] = miniPlayerStyle.name
                prefs[booleanPreferencesKey("hide_volume_slider")] = hideVolumeSlider
                prefs[booleanPreferencesKey("apple_music_inspired")] =
                    PlayerAppearancePrefs.appleMusicInspired
                prefs[booleanPreferencesKey("swipe_to_change_song")] =
                    PlayerAppearancePrefs.swipeToChangeSong
                prefs[booleanPreferencesKey("player_nothing_style")] =
                    PlayerAppearancePrefs.nothingStyle
            }
        }
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(fallback: T): T =
    if (this == null) fallback
    else enumValues<T>().firstOrNull { it.name == this } ?: fallback
