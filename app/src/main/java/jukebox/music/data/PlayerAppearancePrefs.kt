package jukebox.music.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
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
    APPLE_MUSIC("Apple Music")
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
    SLIM("Slim"),
    // Kate's seek styles added alongside Jukebox's own four.
    PILL("Pill"),
    DOTS("Dots"),
    WAVEFORM("Waveform")
}

/** Studio equalizer paint: Jukebox chunky vertical faders or Modern (Echo-style horizontal band sliders). */
enum class EqStyle(val label: String) {
    JUKEBOX("Jukebox"),
    MODERN("Modern")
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
        LIQUID_GLASS -> PlayerBackgroundStyle.APPLE_MUSIC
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
    var miniPlayerStyle by mutableStateOf(MiniPlayerStyle.LIQUID_GLASS)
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

    /**
     * App-wide Liquid Glass (Echo's global glass): when on, the bottom nav
     * bar, windows/dialogs and the mini player sample the captured app
     * backdrop through [liquidGlassSurface], using these blur/tint values.
     * Off keeps every surface on its painted theme colour.
     */
    var liquidEverywhere by mutableStateOf(false)
        private set
    var liquidBlurDp by mutableStateOf(8f)
        private set
    var liquidTintAlpha by mutableStateOf(0.22f)
        private set

    /**
     * Per-surface Liquid Glass toggles (under the main [liquidEverywhere]
     * switch): each surface is glass only when the master switch AND its own
     * toggle are both on. The master switch in Settings sets all four
     * together; each can then be turned off individually. Pre-upgrade users
     * (no keys stored) default to all-on, preserving the old behaviour —
     * except mini, which derives from the previously picked mini style so an
     * explicit chunky mini stays chunky.
     */
    var liquidPlayer by mutableStateOf(false)
        private set
    var liquidMini by mutableStateOf(false)
        private set
    var liquidNav by mutableStateOf(false)
        private set
    var liquidMenus by mutableStateOf(false)
        private set

    /**
     * Effective glass per surface. Laya-style full replacement: one master
     * switch drives every glass surface (the per-surface toggles below are
     * retained only so old backups/settings keys keep parsing).
     */
    val liquidPlayerEffective: Boolean get() = liquidEverywhere
    val liquidMiniEffective: Boolean get() = liquidEverywhere
    val liquidNavEffective: Boolean get() = liquidEverywhere
    val liquidMenusEffective: Boolean get() = liquidEverywhere

    /** Studio equalizer paint (see [EqStyle]); chosen in Settings. */
    var eqStyle by mutableStateOf(EqStyle.JUKEBOX)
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
                .toEnum(MiniPlayerStyle.LIQUID_GLASS)
            hideVolumeSlider = prefs[booleanPreferencesKey("hide_volume_slider")] ?: true // Apple Inspired default: volume hidden
            appleMusicInspired = prefs[booleanPreferencesKey("apple_music_inspired")] ?: true
            swipeToChangeSong = prefs[booleanPreferencesKey("swipe_to_change_song")] ?: true
            nothingStyle = prefs[booleanPreferencesKey("player_nothing_style")] ?: false
            liquidEverywhere = prefs[booleanPreferencesKey("liquid_everywhere")] ?: false
            liquidBlurDp = prefs[floatPreferencesKey("liquid_blur_dp")] ?: 8f
            liquidTintAlpha = prefs[floatPreferencesKey("liquid_tint_alpha")] ?: 0.22f
            liquidPlayer = prefs[booleanPreferencesKey("liquid_player")] ?: true
            liquidNav = prefs[booleanPreferencesKey("liquid_nav")] ?: true
            liquidMenus = prefs[booleanPreferencesKey("liquid_menus")] ?: true
            // Mini derives from the pre-upgrade picker when its own key is
            // absent, so an explicit chunky mini survives the upgrade.
            liquidMini = prefs[booleanPreferencesKey("liquid_mini")]
                ?: (miniPlayerStyle != MiniPlayerStyle.DEFAULT)
            eqStyle = prefs[stringPreferencesKey("eq_style")].toEnum(EqStyle.JUKEBOX)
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

    fun setLiquidEverywhere(context: Context, value: Boolean) {
        liquidEverywhere = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("liquid_everywhere")] = value }
        }
    }

    fun setLiquidBlurDp(context: Context, value: Float) {
        liquidBlurDp = value.coerceIn(0f, 24f)
        scope.launch {
            dataStore?.edit { it[floatPreferencesKey("liquid_blur_dp")] = liquidBlurDp }
        }
    }

    fun setLiquidTintAlpha(context: Context, value: Float) {
        liquidTintAlpha = value.coerceIn(0.05f, 0.85f)
        scope.launch {
            dataStore?.edit { it[floatPreferencesKey("liquid_tint_alpha")] = liquidTintAlpha }
        }
    }

    fun setLiquidPlayer(context: Context, value: Boolean) {
        liquidPlayer = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("liquid_player")] = value }
        }
    }

    fun setLiquidMini(context: Context, value: Boolean) {
        liquidMini = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("liquid_mini")] = value }
        }
    }

    fun setLiquidNav(context: Context, value: Boolean) {
        liquidNav = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("liquid_nav")] = value }
        }
    }

    fun setLiquidMenus(context: Context, value: Boolean) {
        liquidMenus = value
        scope.launch {
            dataStore?.edit { it[booleanPreferencesKey("liquid_menus")] = value }
        }
    }

    /** Set all four surface toggles at once (the master Liquid Glass switch). */
    fun setLiquidSurfaces(context: Context, value: Boolean) {
        liquidPlayer = value
        liquidMini = value
        liquidNav = value
        liquidMenus = value
        scope.launch {
            dataStore?.edit {
                it[booleanPreferencesKey("liquid_player")] = value
                it[booleanPreferencesKey("liquid_mini")] = value
                it[booleanPreferencesKey("liquid_nav")] = value
                it[booleanPreferencesKey("liquid_menus")] = value
            }
        }
    }

    fun setEqStyle(context: Context, value: EqStyle) {
        eqStyle = value
        scope.launch {
            dataStore?.edit { it[stringPreferencesKey("eq_style")] = value.name }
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
        liquidEverywhere: Boolean = false,
        liquidBlurDp: Float = 8f,
        liquidTintAlpha: Float = 0.22f,
        liquidPlayer: Boolean = true,
        liquidMini: Boolean = true,
        liquidNav: Boolean = true,
        liquidMenus: Boolean = true,
        eqStyle: String = EqStyle.JUKEBOX.name
    ) {
        backgroundStyle = background.toEnum(PlayerBackgroundStyle.APPLE_MUSIC)
        buttonStyle = buttons.toEnum(PlayerButtonStyle.DEFAULT)
        sliderStyle = slider.toEnum(PlayerSliderStyle.WAVY)
        miniPlayerStyle = miniPlayer.toEnum(MiniPlayerStyle.DEFAULT)
        hideVolumeSlider = hideVolume
        this.appleMusicInspired = appleMusicInspired
        this.swipeToChangeSong = swipeToChangeSong
        this.nothingStyle = nothingStyle
        this.liquidEverywhere = liquidEverywhere
        this.liquidBlurDp = liquidBlurDp.coerceIn(0f, 24f)
        this.liquidTintAlpha = liquidTintAlpha.coerceIn(0.05f, 0.85f)
        this.liquidPlayer = liquidPlayer
        this.liquidMini = liquidMini
        this.liquidNav = liquidNav
        this.liquidMenus = liquidMenus
        this.eqStyle = eqStyle.toEnum(EqStyle.JUKEBOX)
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
                prefs[booleanPreferencesKey("liquid_everywhere")] =
                    PlayerAppearancePrefs.liquidEverywhere
                prefs[floatPreferencesKey("liquid_blur_dp")] =
                    PlayerAppearancePrefs.liquidBlurDp
                prefs[floatPreferencesKey("liquid_tint_alpha")] =
                    PlayerAppearancePrefs.liquidTintAlpha
                prefs[booleanPreferencesKey("liquid_player")] = liquidPlayer
                prefs[booleanPreferencesKey("liquid_mini")] = liquidMini
                prefs[booleanPreferencesKey("liquid_nav")] = liquidNav
                prefs[booleanPreferencesKey("liquid_menus")] = liquidMenus
                prefs[stringPreferencesKey("eq_style")] = PlayerAppearancePrefs.eqStyle.name
            }
        }
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(fallback: T): T =
    if (this == null) fallback
    else enumValues<T>().firstOrNull { it.name == this } ?: fallback
