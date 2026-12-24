package jukebox.music.ui.theme

// ponytail: palette data ported from VoxMusic (MIT) — see licenses/VOXMUSIC-MIT.txt
// SPDX-License-Identifier: GPL-3.0-or-later
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import android.graphics.Typeface
import jukebox.music.data.AppSettings
import jukebox.music.data.PlayerAppearancePrefs
import java.io.File

// DataStore instance for theme preferences — replaces SharedPreferences
private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "jukebox_theme")

// VoxMusic draws its 3D shadow in the border colour, not black (vox_widgets.dart:43).
// On a dark palette black-on-black is invisible, so dark palettes get a grey shadow.
private val DarkShadow = Color(0xFF2E2E2E)

// VoxMusic concept: 6 full palettes — each carries bg + accents, exactly like VoxMusic
data class VoxPalette(
    val id: String,
    val name: String,
    val yellow: Color,   // tertiary
    val pink: Color,     // primary
    val cyan: Color,     // secondary
    val bg: Color,       // colorScheme.background
    val surface: Color,  // colorScheme.surface
    val onBg: Color,     // colorScheme.onBackground
    val onSurface: Color, // colorScheme.onSurface
    val nav: Color = pink // bottom-nav pill (colorScheme.primaryContainer). Defaults to pink.
)

val VoxPalettes = listOf(
    VoxPalette(
        id = "sunset", name = "Sunset Arcade 90s",
        yellow = Color(0xFFFFB800), pink = Color(0xFFFF4D80), cyan = Color(0xFF19E6BA),
        // bg was #FFF7EC — almost the same as Classic's #F4F4F6, so the two picker circles
        // looked identical. Warm peach now reads clearly as "sunset".
        bg = Color(0xFFFFE7D0), surface = Color(0xFFFFFFFF),
        onBg = Color(0xFF1A1A1A), onSurface = Color(0xFF1A1A1A),
        // Warm amber rather than the default pink: on a peach background the pink
        // pill was nearly the same hue as the bar it sits on, so the selected tab
        // barely stood out. Amber is the warm end of this palette.
        nav = Color(0xFFFFB800)
    ),
    VoxPalette(
        // Kate's Midnight preset colours (dark): bg #0B0E16, accent #6E8AC0.
        id = "kate_midnight", name = "Deep Space",
        yellow = Color(0xFF34497A), pink = Color(0xFF6E8AC0), cyan = Color(0xFF9DB4DC),
        bg = Color(0xFF0B0E16), surface = Color(0xFF121A26),
        onBg = Color(0xFFE8ECF5), onSurface = Color(0xFFE8ECF5),
        nav = Color(0xFF34497A)
    ),
    VoxPalette(
        // Kate's Vinyl preset base: warm dark lounge browns with copper accent.
        id = "kate_vinyl", name = "Vinyl Lounge",
        yellow = Color(0xFFE0A458), pink = Color(0xFFC97B3D), cyan = Color(0xFF7FB069),
        bg = Color(0xFF171008), surface = Color(0xFF241A10),
        onBg = Color(0xFFF5E9D7), onSurface = Color(0xFFF5E9D7),
        nav = Color(0xFFC97B3D)
    ),
    // VoxMusic originals, verbatim: the same six presets as upstream
    // (lib/theme/vox_theme.dart), added alongside the Jukebox-tuned copies
    // above WITHOUT touching them. Vox's extra red/purple/dark fields have no
    // Jukebox slot and are dropped; nav defaults to pink (Vox's selected pill).
    // Four of these are colour-identical to the tuned copies; Cyberpunk
    // (nav pink, not cyan) and Sunset (bg #FFF7EC, nav pink) differ.
    VoxPalette(
        id = "vox_classic", name = "Classic 80s Vox (Original)",
        yellow = Color(0xFFFFDE00), pink = Color(0xFFFF0080), cyan = Color(0xFF00FFFF),
        bg = Color(0xFFF4F4F6), surface = Color(0xFFFFFFFF),
        onBg = Color(0xFF111111), onSurface = Color(0xFF111111)
    ),
    VoxPalette(
        id = "vox_cyberpunk", name = "Cyberpunk Neon Matrix (Original)",
        yellow = Color(0xFFE5FF00), pink = Color(0xFFE91E63), cyan = Color(0xFF00F0FF),
        bg = Color(0xFF161622), surface = Color(0xFF222234),
        onBg = Color(0xFFFFFFFF), onSurface = Color(0xFFFFFFFF)
    ),
    VoxPalette(
        id = "vox_sunset", name = "Sunset Arcade 90s (Original)",
        yellow = Color(0xFFFFB800), pink = Color(0xFFFF4D80), cyan = Color(0xFF19E6BA),
        bg = Color(0xFFFFF7EC), surface = Color(0xFFFFFFFF),
        onBg = Color(0xFF1A1A1A), onSurface = Color(0xFF1A1A1A)
    ),
    VoxPalette(
        id = "vox_mono", name = "Neo Brutalist Mono (Original)",
        yellow = Color(0xFFE0E0E0), pink = Color(0xFFCCCCCC), cyan = Color(0xFFB8B8B8),
        bg = Color(0xFFEAEAEA), surface = Color(0xFFFFFFFF),
        onBg = Color(0xFF000000), onSurface = Color(0xFF000000)
    ),
    VoxPalette(
        id = "vox_amoled", name = "AMOLED Pure Black (Original)",
        yellow = Color(0xFFFFB800), pink = Color(0xFFD81B60), cyan = Color(0xFF00F0FF),
        bg = Color(0xFF000000), surface = Color(0xFF0A0A0A),
        onBg = Color(0xFFFFFFFF), onSurface = Color(0xFFFFFFFF)
    ),
    VoxPalette(
        id = "vox_midnight", name = "Midnight Deep Blue (Original)",
        yellow = Color(0xFFFFD166), pink = Color(0xFFB56576), cyan = Color(0xFF118AB2),
        bg = Color(0xFF001A24), surface = Color(0xFF00293D),
        onBg = Color(0xFFE0E1DD), onSurface = Color(0xFFE0E1DD)
    )
    // Nothing is app-wide in Jukebox now (Echo parity, toggle in Layout &
    // backdrop): [JukeboxTheme] repaints the picked palette via
    // [VoxPalette.asNothing] — black canvas in dark mode, white in light.
    // See NothingTokens / PlayerAppearancePrefs.nothingStyle.
)

/**
 * Echo's dot-matrix display face, used for the Nothing player's title when the
 * Nothing player style is on. Lazy because building a FontFamily touches
 * resources that JVM unit tests cannot serve.
 */
val DotMatrixFontFamily: FontFamily by lazy {
    FontFamily(Font(jukebox.music.R.font.dot_gothic_16))
}

/**
 * Bundled open-source families plus the user's own imported TTF/OTF. Every
 * option is a real font resource; "System" keeps the platform default.
 */
data class AppFontOption(
    val id: String,
    val label: String,
    val description: String,
    val fontRes: Int? = null
)

val AppFontOptions = listOf(
    AppFontOption("system", "System default", "Android's default typeface"),
    AppFontOption("google_sans", "Google Sans Flex", "Friendly geometric sans", jukebox.music.R.font.google_sans_flex),
    AppFontOption("inter", "Inter", "Neutral UI sans-serif", jukebox.music.R.font.inter),
    AppFontOption("outfit", "Outfit", "Rounded modern geometric", jukebox.music.R.font.outfit),
    AppFontOption("jakarta", "Plus Jakarta Sans", "Humanist sans-serif", jukebox.music.R.font.plus_jakarta_sans),
    AppFontOption("jetbrains", "JetBrains Mono", "Monospace coding face", jukebox.music.R.font.jetbrains_mono),
    AppFontOption("bbh_bartle", "BBH Bartle", "Chunky display face", jukebox.music.R.font.bbh_bartle_regular)
)

/**
 * Resolves the chosen font into a Compose FontFamily. On a bad/missing custom
 * font file this falls back to the system face rather than crashing the UI.
 */
@Composable
fun rememberAppFontFamily(): FontFamily {
    val id = ThemeStore.fontId
    val customPath = ThemeStore.customFontPath
    return remember(id, customPath) {
        if (id == "custom") {
            customPath?.let { path ->
                runCatching { FontFamily(Typeface.createFromFile(File(path))) }.getOrNull()
            } ?: FontFamily.Default
        } else {
            AppFontOptions.firstOrNull { it.id == id }?.fontRes?.let { res ->
                FontFamily(Font(res))
            } ?: FontFamily.Default
        }
    }
}

@Composable
private fun rememberAppTypography(): Typography {
    val family = rememberAppFontFamily()
    return remember(family) {
        val base = Typography()
        Typography(
            displayLarge = base.displayLarge.copy(fontFamily = family),
            displayMedium = base.displayMedium.copy(fontFamily = family),
            displaySmall = base.displaySmall.copy(fontFamily = family),
            headlineLarge = base.headlineLarge.copy(fontFamily = family),
            headlineMedium = base.headlineMedium.copy(fontFamily = family),
            headlineSmall = base.headlineSmall.copy(fontFamily = family),
            titleLarge = base.titleLarge.copy(fontFamily = family),
            titleMedium = base.titleMedium.copy(fontFamily = family),
            titleSmall = base.titleSmall.copy(fontFamily = family),
            bodyLarge = base.bodyLarge.copy(fontFamily = family),
            bodyMedium = base.bodyMedium.copy(fontFamily = family),
            bodySmall = base.bodySmall.copy(fontFamily = family),
            labelLarge = base.labelLarge.copy(fontFamily = family),
            labelMedium = base.labelMedium.copy(fontFamily = family),
            labelSmall = base.labelSmall.copy(fontFamily = family)
        )
    }
}

// ---- Custom palette: the 7 colours the user picks in Settings, stored as ARGB ints ----
data class VoxCustom(
    val bg: Int = 0xFF101014.toInt(),
    val card: Int = 0xFF1C1C24.toInt(),
    val icons: Int = 0xFFFFFFFF.toInt(),
    val nav: Int = 0xFFFF6B9D.toInt(),
    val pink: Int = 0xFFFF6B9D.toInt(),
    val teal: Int = 0xFF00D4AA.toInt(),
    val yellow: Int = 0xFFFFC700.toInt()
)

fun VoxCustom.toPalette() = VoxPalette(
    id = "custom", name = "My Palette",
    yellow = Color(yellow), pink = Color(pink), cyan = Color(teal),
    bg = Color(bg), surface = Color(card),
    onBg = Color(icons), onSurface = Color(icons),
    nav = Color(nav)
)

/**
 * Black or white, whichever is readable on [background].
 *
 * Uses the same WCAG relative-luminance formula Material's own contrast checks use.
 * Chosen over a fixed constant because the accents are user-editable in the custom
 * palette: no single "text on pink" value is right for all of them.
 */
private fun onColorFor(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFF111111) else Color(0xFFFFFFFF)

/**
 * The `surfaceContainer` ramp for a palette, derived from its own two colours.
 *
 * Material's tonal-elevation ramp is a fixed set of tinted greys meant for M3's purple
 * baseline. A Vox palette is a flat surface plus one ink colour, so the ramp is rebuilt
 * as small alpha steps of [VoxPalette.onSurface] over [VoxPalette.surface] — the same ink
 * the text already uses, so a container and the label on it cannot disagree.
 *
 * [mutedText] is the 70%-alpha ink the rest of the app uses for secondary labels
 * (SongMenuSheet's artist line), promoted to a named role so components that ask for
 * `onSurfaceVariant` get it instead of Material's purple-grey.
 */
private class SurfaceRamp(
    val step1: Color,
    val step2: Color,
    val step3: Color,
    val step4: Color,
    val dim: Color,
    val mutedText: Color
)

private fun surfaceRamp(palette: VoxPalette): SurfaceRamp {
    val ink = palette.onSurface
    val surface = palette.surface
    return SurfaceRamp(
        step1 = blend(surface, ink, 0.03f),
        step2 = blend(surface, ink, 0.06f),
        step3 = blend(surface, ink, 0.10f),
        step4 = blend(surface, ink, 0.14f),
        dim = blend(surface, ink, 0.12f),
        mutedText = ink.copy(alpha = 0.70f)
    )
}

/** [over] laid on [under] at [fraction] opacity. */
private fun blend(under: Color, over: Color, fraction: Float): Color =
    androidx.compose.ui.graphics.Color(
        red = under.red + (over.red - under.red) * fraction,
        green = under.green + (over.green - under.green) * fraction,
        blue = under.blue + (over.blue - under.blue) * fraction,
        alpha = 1f
    )

fun VoxPalette.toCustom(): VoxCustom = VoxCustom(
    bg = bg.toArgb(), card = surface.toArgb(), icons = onSurface.toArgb(),
    nav = nav.toArgb(), pink = pink.toArgb(), teal = cyan.toArgb(), yellow = yellow.toArgb()
)

// One lookup for every screen: the 6 built-ins plus the user's own palette.
// Preset palettes (Vinyl Lounge / Deep Space) honour per-preset colour edits.
fun paletteById(id: String): VoxPalette {
    if (id == "custom") return ThemeStore.custom.toPalette()
    // The removed Jukebox-tuned copies (classic/mono/amoled) resolve to their
    // colour-identical Vox originals, so saved choices, defaults, backups and
    // previews still referencing the old ids render the same theme.
    val effectiveId = when (id) {
        "classic" -> "vox_classic"
        "mono" -> "vox_mono"
        "amoled" -> "vox_amoled"
        "cyberpunk" -> "vox_cyberpunk"
        "midnight" -> "vox_midnight"
        else -> id
    }
    val base = VoxPalettes.firstOrNull { it.id == effectiveId }
        ?: return VoxPalettes.first { it.id == "vox_classic" }
    val override = ThemeStore.presetCustoms[effectiveId] ?: return base
    return base.copy(
        yellow = Color(override.yellow), pink = Color(override.pink), cyan = Color(override.teal),
        bg = Color(override.bg), surface = Color(override.card),
        onBg = Color(override.icons), onSurface = Color(override.icons), nav = Color(override.nav)
    )
}

object ThemeStore {
    var mode by mutableStateOf("system")
        private set
    var paletteId by mutableStateOf("classic")
        private set
    var custom by mutableStateOf(VoxCustom())
        private set
    /** Per-preset-palette colour overrides (Vinyl Lounge / Deep Space), kept across re-enables. */
    var presetCustoms by mutableStateOf<Map<String, VoxCustom>>(emptyMap())
        private set
    var fontId by mutableStateOf("system")
        private set
    var customFontPath by mutableStateOf<String?>(null)
        private set

    private var dataStore: DataStore<Preferences>? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun init(context: Context) {
        dataStore = context.applicationContext.themeDataStore
        runBlocking {
            val prefs = dataStore!!.data.first()
            mode = prefs[stringPreferencesKey("theme_mode")] ?: "system"
            paletteId = prefs[stringPreferencesKey("palette_id")] ?: "classic"
            val d = VoxCustom()
            custom = VoxCustom(
                bg = prefs[intPreferencesKey("c_bg")] ?: d.bg,
                card = prefs[intPreferencesKey("c_card")] ?: d.card,
                icons = prefs[intPreferencesKey("c_icons")] ?: d.icons,
                nav = prefs[intPreferencesKey("c_nav")] ?: d.nav,
                pink = prefs[intPreferencesKey("c_pink")] ?: d.pink,
                teal = prefs[intPreferencesKey("c_teal")] ?: d.teal,
                yellow = prefs[intPreferencesKey("c_yellow")] ?: d.yellow
            )
            presetCustoms = listOf("kate_vinyl", "kate_midnight").mapNotNull { pid ->
                val bg = prefs[intPreferencesKey("preset_${pid}_bg")] ?: return@mapNotNull null
                pid to VoxCustom(
                    bg = bg,
                    card = prefs[intPreferencesKey("preset_${pid}_card")] ?: bg,
                    icons = prefs[intPreferencesKey("preset_${pid}_icons")] ?: bg,
                    nav = prefs[intPreferencesKey("preset_${pid}_nav")] ?: bg,
                    pink = prefs[intPreferencesKey("preset_${pid}_pink")] ?: bg,
                    teal = prefs[intPreferencesKey("preset_${pid}_teal")] ?: bg,
                    yellow = prefs[intPreferencesKey("preset_${pid}_yellow")] ?: bg
                )
            }.toMap()
            fontId = prefs[stringPreferencesKey("font_id")] ?: "system"
            customFontPath = prefs[stringPreferencesKey("custom_font_path")]
                ?.takeIf { File(it).isFile } 
        }
    }

    fun setCustom(context: Context, next: VoxCustom) {
        custom = next
        scope.launch {
            dataStore?.edit { prefs ->
                prefs[intPreferencesKey("c_bg")] = next.bg
                prefs[intPreferencesKey("c_card")] = next.card
                prefs[intPreferencesKey("c_icons")] = next.icons
                prefs[intPreferencesKey("c_nav")] = next.nav
                prefs[intPreferencesKey("c_pink")] = next.pink
                prefs[intPreferencesKey("c_teal")] = next.teal
                prefs[intPreferencesKey("c_yellow")] = next.yellow
            }
        }
    }

    fun setPresetCustom(context: Context, paletteId: String, next: VoxCustom) {
        presetCustoms = presetCustoms + (paletteId to next)
        scope.launch {
            dataStore?.edit { prefs ->
                prefs[intPreferencesKey("preset_${paletteId}_bg")] = next.bg
                prefs[intPreferencesKey("preset_${paletteId}_card")] = next.card
                prefs[intPreferencesKey("preset_${paletteId}_icons")] = next.icons
                prefs[intPreferencesKey("preset_${paletteId}_nav")] = next.nav
                prefs[intPreferencesKey("preset_${paletteId}_pink")] = next.pink
                prefs[intPreferencesKey("preset_${paletteId}_teal")] = next.teal
                prefs[intPreferencesKey("preset_${paletteId}_yellow")] = next.yellow
            }
        }
    }

    fun setMode(context: Context, next: String) {
        mode = next
        scope.launch {
            dataStore?.edit { prefs ->
                prefs[stringPreferencesKey("theme_mode")] = next
            }
        }
    }

    fun setPalette(context: Context, next: String) {
        paletteId = next
        scope.launch {
            dataStore?.edit { prefs ->
                prefs[stringPreferencesKey("palette_id")] = next
            }
        }
    }

    fun setFont(context: Context, id: String) {
        fontId = id
        scope.launch {
            dataStore?.edit { prefs ->
                prefs[stringPreferencesKey("font_id")] = id
            }
        }
    }

    /**
     * Copies a picked TTF/OTF into app storage and activates it. Returns false
     * when the file cannot be read or is not a usable font.
     */
    fun importCustomFont(context: Context, uri: android.net.Uri): Boolean {
        val file = File(context.applicationContext.filesDir, "custom_font.ttf")
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            // Validate before switching: createFromFile throws on garbage/HTML.
            Typeface.createFromFile(file)
            true
        }.getOrDefault(false)
        if (!ok) {
            runCatching { file.delete() }
            return false
        }
        fontId = "custom"
        customFontPath = file.absolutePath
        scope.launch {
            dataStore?.edit { prefs ->
                prefs[stringPreferencesKey("font_id")] = "custom"
                prefs[stringPreferencesKey("custom_font_path")] = file.absolutePath
            }
        }
        return true
    }
}

private val LightColors = lightColorScheme(
    primary = NeonPink,
    secondary = MintTeal,
    tertiary = SunnyYellow,
    background = CreamBackground,
    surface = CreamSurface,
    onBackground = TextBlack,
    onSurface = TextBlack,
    onPrimary = TextWhite,
    onSecondary = TextBlack,
    onTertiary = TextBlack
)

private val DarkGrayColors = darkColorScheme(
    primary = NeonPink,
    secondary = MintTeal,
    tertiary = SunnyYellow,
    background = DarkSurface,
    surface = DarkSurface,
    onBackground = TextWhite,
    onSurface = TextWhite,
    onPrimary = TextWhite,
    onSecondary = TextBlack,
    onTertiary = TextBlack
)

private val DarkColors = darkColorScheme(
    primary = NeonPink,
    secondary = MintTeal,
    tertiary = SunnyYellow,
    background = AmoledBlack,
    surface = AmoledBlack,
    onBackground = TextWhite,
    onSurface = TextWhite,
    onPrimary = TextWhite,
    onSecondary = TextBlack,
    onTertiary = TextBlack
)

@Composable
fun JukeboxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    mode: String = ThemeStore.mode,
    paletteId: String = ThemeStore.paletteId,
    content: @Composable () -> Unit
) {
    // Nothing is app-wide (Echo parity): when on, the whole theme — every
    // screen reading colorScheme — wears the Nothing canvas/surface/ink
    // mapping instead of the picked palette's colours. The player keeps its
    // own full Nothing scheme on top of this.
    val nothingDark = when (mode) {
        "light" -> false
        "dark", "amoled" -> true
        else -> darkTheme
    }
    val palette = paletteById(paletteId).let {
        if (PlayerAppearancePrefs.nothingStyle) it.asNothing(nothingDark) else it
    }
    val base = when (mode) {
        "light" -> LightColors
        "dark" -> DarkGrayColors
        "amoled" -> DarkColors
        else -> if (darkTheme) DarkColors else LightColors
    }
    // Each palette carries its OWN bg/surface/text — switching palettes changes the whole look,
    // exactly like VoxMusic's pal.bg / pal.cardBg / pal.text
    //
    // The surface-container ramp is derived HERE, once, rather than pinned at each call
    // site. A VoxPalette names eight colours and no more, so every Material role outside
    // that list — surfaceContainer*, surfaceVariant, onSurfaceVariant, outlineVariant —
    // kept Material's default purple-tinted value while the TEXT on top of it used the
    // palette's own onSurface. That mismatch is what made the sort dropdown unreadable
    // under Classic80s Vox, and it is latent in all five AlertDialogs and the player's
    // Slider for the same reason. Deriving the ramp from surface/onSurface fixes every
    // one of them at the point they all route through, instead of five separate patches
    // that a sixth component would forget.
    //
    // surfaceTintColor is set to the surface colour itself so tonal elevation stops
    // tinting panels purple: the Vox look is flat fills with hard borders, not tonal
    // elevation, and a tint fights the 3px borders everything here is built from.
    val surfaceRamp = surfaceRamp(palette)
    val colors = base.copy(
        primary = palette.pink,
        secondary = palette.cyan,
        tertiary = palette.yellow,
        // primaryContainer is our "Navigation" slot — read only by the bottom-nav pill
        primaryContainer = palette.nav,
        background = palette.bg,
        surface = palette.surface,
        onBackground = palette.onBg,
        onSurface = palette.onSurface,
        // outline = our shared 3D-shadow colour (unused by Material3 elsewhere in Jukebox)
        outline = if (palette.bg.luminance() < 0.5f) DarkShadow else BorderBlack,
        // Roles Material derives FROM surface. Filling the ramp here is what stops any
        // component that reads one from landing on an undefined colour.
        surfaceVariant = surfaceRamp.dim,
        onSurfaceVariant = surfaceRamp.mutedText,
        surfaceContainerLowest = palette.surface,
        surfaceContainerLow = surfaceRamp.step1,
        surfaceContainer = surfaceRamp.step2,
        surfaceContainerHigh = surfaceRamp.step3,
        surfaceContainerHighest = surfaceRamp.step4,
        surfaceBright = palette.surface,
        surfaceDim = surfaceRamp.step1,
        // onPrimary/onSecondary/onTertiary were inherited as TextWhite from the base
        // schemes, so a chip label was white on every palette's pink — invisible on
        // Neo Brutalist Mono's #CCCCCC at 1.6:1, and under 4.5:1 on four others.
        onPrimary = onColorFor(palette.pink),
        onSecondary = onColorFor(palette.cyan),
        onTertiary = onColorFor(palette.yellow),
        outlineVariant = surfaceRamp.dim,
        surfaceTint = palette.surface
    )
    val typography = rememberAppTypography()
    // Material You dynamic colour (API 31+): the wallpaper scheme replaces
    // the palette's paint roles. The palette's outline survives the swap so
    // the chunky 3D shadow/border system keeps its theme-correct colour.
    val themeContext = LocalContext.current
    val finalColors = if (AppSettings.dynamicColor.value && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dyn = if (nothingDark) dynamicDarkColorScheme(themeContext)
        else dynamicLightColorScheme(themeContext)
        dyn.copy(outline = colors.outline, outlineVariant = colors.outlineVariant)
    } else {
        colors
    }
    MaterialTheme(
        colorScheme = finalColors,
        typography = typography
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides typography.bodyLarge,
            content = content
        )
    }
}
