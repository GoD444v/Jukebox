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

/** How the now-playing sheet paints the space behind its chunky controls. */
enum class PlayerBackgroundStyle(val label: String) {
    DEFAULT("Default"),
    APPLE_MUSIC("Apple Music")
}

/** Which palette accent fills the main play/pause control. */
enum class PlayerButtonStyle(val label: String) {
    DEFAULT("Default"),
    PRIMARY("Primary"),
    TERTIARY("Tertiary")
}

/** Seek-bar shape. Wavy is drawn locally so it works on every supported API. */
enum class PlayerSliderStyle(val label: String) {
    DEFAULT("Default"),
    WAVY("Wavy")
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
    var hideVolumeSlider by mutableStateOf(false)
        private set
    var wavyPlayPause by mutableStateOf(true)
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
            hideVolumeSlider = prefs[booleanPreferencesKey("hide_volume_slider")] ?: false
            wavyPlayPause = prefs[booleanPreferencesKey("wavy_play_pause")] ?: true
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

    fun setHideVolumeSlider(context: Context, value: Boolean) {
        hideVolumeSlider = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("hide_volume_slider")] = value }
        }
    }

    fun setWavyPlayPause(context: Context, value: Boolean) {
        wavyPlayPause = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("wavy_play_pause")] = value }
        }
    }

    /** Restore from a backup file without emitting one write per field. */
    fun restore(
        context: Context,
        background: String,
        buttons: String,
        slider: String,
        hideVolume: Boolean,
        wavyPlayPause: Boolean
    ) {
        backgroundStyle = background.toEnum(PlayerBackgroundStyle.APPLE_MUSIC)
        buttonStyle = buttons.toEnum(PlayerButtonStyle.DEFAULT)
        sliderStyle = slider.toEnum(PlayerSliderStyle.WAVY)
        hideVolumeSlider = hideVolume
        this.wavyPlayPause = wavyPlayPause
        scope.launch {
            dataStore?.edit { prefs ->
                prefs[stringPreferencesKey("player_background")] = backgroundStyle.name
                prefs[stringPreferencesKey("player_buttons")] = buttonStyle.name
                prefs[stringPreferencesKey("player_slider")] = sliderStyle.name
                prefs[booleanPreferencesKey("hide_volume_slider")] = hideVolumeSlider
                prefs[booleanPreferencesKey("wavy_play_pause")] =
                    PlayerAppearancePrefs.wavyPlayPause
            }
        }
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(fallback: T): T =
    if (this == null) fallback
    else enumValues<T>().firstOrNull { it.name == this } ?: fallback
