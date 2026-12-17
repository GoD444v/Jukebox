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
 * Now-playing backdrops. Default / Apple Music / Liquid Glass are the
 * original three; Drift and Gradient are Kate's player backgrounds
 * (drifting artwork-colour blobs, and a vertical artwork gradient).
 * Kate's Plain is [DEFAULT] and its blurred-Artwork paint is
 * [APPLE_MUSIC], so those are not duplicated here.
 */
enum class PlayerBackgroundStyle(val label: String) {
    DEFAULT("Default"),
    APPLE_MUSIC("Apple Music"),
    LIQUID_GLASS("Liquid Glass"),
    DRIFT("Drift"),
    GRADIENT("Gradient")
}

/**
 * Player screen layout, ported from Kate's player layouts. CLASSIC is the
 * pre-existing Jukebox sheet (the Apple Music Inspired toggle still picks
 * between the classic column and the Apple body inside it); every other
 * value replaces the sheet body with that layout — see FullSheetPlayer.
 */
enum class PlayerLayoutStyle(val label: String) {
    CLASSIC("Jukebox Classic"),
    BIG_ART("Big Art"),
    MINIMAL("Minimal"),
    VINYL("Vinyl"),
    CASSETTE("Cassette"),
    CARD("Card")
}

/** Vinyl spin speed in degrees per second (Kate's slow / 33 / 45 options). */
enum class VinylSpeed(val label: String, val degreesPerSecond: Float) {
    SLOW("Slow", 60f),
    RPM33("33 RPM", 200f),
    RPM45("45 RPM", 270f)
}

/** Cassette shell colour (Kate's black / clear / white tapes). */
enum class CassetteColor(val label: String) {
    BLACK("Black"),
    CLEAR("Clear"),
    WHITE("White")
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
    /** Kate player layout; CLASSIC keeps the existing sheet bodies. */
    var playerLayout by mutableStateOf(PlayerLayoutStyle.CLASSIC)
        private set
    var vinylSpeed by mutableStateOf(VinylSpeed.SLOW)
        private set
    var vinylTonearm by mutableStateOf(true)
        private set
    var cassetteColor by mutableStateOf(CassetteColor.BLACK)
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
            playerLayout = prefs[stringPreferencesKey("player_layout_style")]
                .toEnum(PlayerLayoutStyle.CLASSIC)
            vinylSpeed = prefs[stringPreferencesKey("player_vinyl_speed")]
                .toEnum(VinylSpeed.SLOW)
            vinylTonearm = prefs[booleanPreferencesKey("player_vinyl_tonearm")] ?: true
            cassetteColor = prefs[stringPreferencesKey("player_cassette_color")]
                .toEnum(CassetteColor.BLACK)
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

    fun setPlayerLayout(context: Context, value: PlayerLayoutStyle) {
        playerLayout = value
        scope.launch {
            dataStore?.edit { it[stringPreferencesKey("player_layout_style")] = value.name }
        }
    }

    fun setVinylSpeed(context: Context, value: VinylSpeed) {
        vinylSpeed = value
        scope.launch {
            dataStore?.edit { it[stringPreferencesKey("player_vinyl_speed")] = value.name }
        }
    }

    fun setVinylTonearm(context: Context, value: Boolean) {
        vinylTonearm = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("player_vinyl_tonearm")] = value }
        }
    }

    fun setCassetteColor(context: Context, value: CassetteColor) {
        cassetteColor = value
        scope.launch {
            dataStore?.edit { it[stringPreferencesKey("player_cassette_color")] = value.name }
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
        nothingStyle: Boolean = false,
        playerLayout: String = "CLASSIC",
        vinylSpeed: String = "SLOW",
        vinylTonearm: Boolean = true,
        cassetteColor: String = "BLACK"
    ) {
        backgroundStyle = background.toEnum(PlayerBackgroundStyle.APPLE_MUSIC)
        buttonStyle = buttons.toEnum(PlayerButtonStyle.DEFAULT)
        sliderStyle = slider.toEnum(PlayerSliderStyle.WAVY)
        miniPlayerStyle = miniPlayer.toEnum(MiniPlayerStyle.DEFAULT)
        hideVolumeSlider = hideVolume
        this.appleMusicInspired = appleMusicInspired
        this.swipeToChangeSong = swipeToChangeSong
        this.nothingStyle = nothingStyle
        this.playerLayout = playerLayout.toEnum(PlayerLayoutStyle.CLASSIC)
        this.vinylSpeed = vinylSpeed.toEnum(VinylSpeed.SLOW)
        this.vinylTonearm = vinylTonearm
        this.cassetteColor = cassetteColor.toEnum(CassetteColor.BLACK)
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
                prefs[stringPreferencesKey("player_layout_style")] =
                    PlayerAppearancePrefs.playerLayout.name
                prefs[stringPreferencesKey("player_vinyl_speed")] =
                    PlayerAppearancePrefs.vinylSpeed.name
                prefs[booleanPreferencesKey("player_vinyl_tonearm")] =
                    PlayerAppearancePrefs.vinylTonearm
                prefs[stringPreferencesKey("player_cassette_color")] =
                    PlayerAppearancePrefs.cassetteColor.name
            }
        }
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(fallback: T): T =
    if (this == null) fallback
    else enumValues<T>().firstOrNull { it.name == this } ?: fallback
