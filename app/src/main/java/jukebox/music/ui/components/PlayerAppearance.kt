package jukebox.music.ui.components

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import jukebox.music.player.VisualizerTap
import jukebox.music.data.KatePlayerPrefs
import kotlin.math.roundToInt
import kotlin.math.floor
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.palette.graphics.Palette
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as backdropBlur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.PlayerBackgroundStyle
import jukebox.music.data.PlayerButtonStyle
import jukebox.music.data.PlayerSliderStyle
import jukebox.music.ui.theme.BorderBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The palette pair used by the player's primary transport button. Keeping this
 * in one place means the full sheet, the mini player and the settings preview
 * cannot drift apart.
 */
@Composable
fun playerButtonColors(): Pair<Color, Color> = when (PlayerAppearancePrefs.buttonStyle) {
    PlayerButtonStyle.DEFAULT ->
        MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.onSecondary
    PlayerButtonStyle.PRIMARY ->
        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    PlayerButtonStyle.TERTIARY ->
        MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.onTertiary
}

/**
 * The shared player backdrop. Three styles remain, each visibly distinct
 * because each paints the song's own cover instead of a theme wash:
 *
 * - Default: the plain palette background
 * - Apple Music: sharp cover over a 150dp-blurred halo, under a neutral veil
 * - Liquid Glass: the cover as a saturated, counter-rotating colour mesh
 *
 * [compact] is used by the mini player, where a 64dp bar needs tighter scrims
 * than a full screen.
 */
@Composable
fun PlayerBackdrop(
    style: PlayerBackgroundStyle,
    artUrl: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    when (style) {
        PlayerBackgroundStyle.DEFAULT -> Box(
            modifier.background(
                if (compact) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.background
            )
        )
        PlayerBackgroundStyle.APPLE_MUSIC -> AppleMusicBackdrop(artUrl, modifier)
    }
}

/** The app content layer glass surfaces sample from; set by MainActivity. */
val LocalLiquidBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * Full-screen backdrop for dialogs opened over that screen (player menus
 * blur the whole player, not just its artwork). Falls back to
 * [LocalLiquidBackdrop] when unset.
 */
val LocalDialogBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/** True inside dark-glass menus (ChunkyWindow), so shared bits drop their black borders/shadows. */
val LocalDarkGlassMenu = staticCompositionLocalOf { false }

/**
 * Dark scheme for menu/dialog content (Echo image-1 style): white text on
 * dark plum surfaces, whatever the app theme. Accents (primary/secondary/
 * tertiary) pass through so coloured controls keep their palette colours.
 */
@Composable
fun darkMenuColorScheme(): androidx.compose.material3.ColorScheme =
    MaterialTheme.colorScheme.copy(
        background = Color(0xFF171118),
        surface = Color(0xFF211826),
        onBackground = Color.White,
        onSurface = Color.White,
        onSurfaceVariant = Color.White.copy(alpha = 0.72f),
        surfaceVariant = Color(0xFF2B2133),
        surfaceContainerLowest = Color(0xFF171118),
        surfaceContainerLow = Color(0xFF211826),
        surfaceContainer = Color(0xFF2B2133),
        surfaceContainerHigh = Color(0xFF362A42),
        surfaceContainerHighest = Color(0xFF423350),
        surfaceBright = Color(0xFF211826),
        surfaceDim = Color(0xFF171118),
        outline = Color.White.copy(alpha = 0.28f),
        outlineVariant = Color.White.copy(alpha = 0.18f),
        error = Color(0xFFFF8A80)
    )

/** Bottom inset occupied by the floating bars (mini player + nav), so scroll
 *  content can pad past them (Echo's player-aware window insets). */
val LocalBarsBottomPadding = staticCompositionLocalOf { 0.dp }

/**
 * True liquid glass over the captured app backdrop: saturation lift plus
 * RenderEffect blur, optional lens refraction and the specular rim/shadow
 * that make small pills read as physical glass. No-ops below API 31 (no
 * RenderEffect) or when no backdrop was captured, so callers keep their
 * painted fallback underneath.
 */
@Composable
fun Modifier.liquidGlassSurface(
    shape: Shape,
    surfaceTint: Color? = null,
    // Legacy slider-era parameters, kept so older call sites keep compiling;
    // Laya's glass is fixed (one switch), so none of these are consulted.
    blurDp: Float = 8f,
    edgeEffects: Boolean = true,
    tintAlpha: Float = 0.4f,
    backdropOverride: LayerBackdrop? = null,
    darkTint: Boolean = false,
    saturation: Float = 1.5f
): Modifier {
    val backdrop = backdropOverride ?: LocalLiquidBackdrop.current
    if (backdrop == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    // Laya's "reduce dynamic blur": the surface fills solid instead of
    // sampling — one answer here so every glass surface obeys it.
    if (jukebox.music.data.AppSettings.reduceDynamicBlur.value) {
        val solidTint = surfaceTint ?: if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
            Color(0xFFFAFAFA)
        } else {
            Color(0xFF121212)
        }
        return this.clip(shape).background(solidTint, shape)
            .border(GlassEdgeWidth, GlassEdgeColor, shape)
    }
    // Laya's LiquidGlass (impin2rex/Laya, GPL-3.0), constants fixed:
    // saturation 1 + 0.5*vibrancy(1.0) = 1.5, blur 8dp, lens height/amount
    // 0.5 * 48dp = 24dp with depth + chromatic aberration, surface opacity
    // 0.4 over a theme-adaptive tint (FAFAFA light / 121212 dark), kyant
    // default highlight + shadow. Deviation: Laya records/processes its
    // backdrop at 1/3 resolution (backdropScale, vendored kyant not in the
    // published 2.0.x), which softens the sampling; recording full-res at
    // the same nominal 8dp/24dp read visibly more smeared than Laya's bars,
    // so the radii are scaled down here to land on Laya's perceived clarity.
    val themeTint = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color(0xFFFAFAFA)
    } else {
        Color(0xFF121212)
    }
    val tint = surfaceTint ?: themeTint.copy(alpha = 0.4f)
    val density = LocalDensity.current
    val blurPx = with(density) { 5.dp.toPx() }
    val lensPx = with(density) { 12.dp.toPx() }
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 1.5f)
            backdropBlur(blurPx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = lensPx,
                    refractionAmount = lensPx,
                    depthEffect = true,
                    chromaticAberration = true
                )
            }
        },
        highlight = ({ Highlight.Default }),
        shadow = ({ Shadow.Default }),
        onDrawSurface = {
            drawRect(tint, size = size)
        }
    )
}

/** Laya's glass hairline: retained on floating bars even with glass drawn. */
val GlassEdgeWidth = 0.5.dp
val GlassEdgeColor = Color.White.copy(alpha = 0.10f)

/**
 * The one app-wide glass gate: master switch on + RenderEffect-capable +
 * a backdrop was captured. When this is true, chunky Vox styling (3dp ink
 * borders, offset extrusion shadows, flat bright fills) is OFF everywhere
 * and surfaces become liquid glass instead.
 */
@Composable
fun glassEnabled(): Boolean = PlayerAppearancePrefs.liquidEverywhere &&
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
    LocalLiquidBackdrop.current != null

/**
 * Glass selection/indicator tint (Laya's glassIndicatorColor, brightened for
 * dark theme so the selected pill reads as clear glass, not a black hole):
 * white at half strength in light theme, white at 15% in dark.
 */
@Composable
fun glassIndicatorTint(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.White.copy(alpha = 0.5f)
    else Color.White.copy(alpha = 0.15f)

/**
 * Strong menu tint (0.8) so artwork behind a glass menu reads as frosted
 * blur, not a second sharp thumbnail — matching how the calm
 * Listening-activity dialog frosts over a dark page.
 */
@Composable
fun glassMenuTint(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color(0xFFFAFAFA).copy(alpha = 0.8f)
    else Color(0xFF121212).copy(alpha = 0.8f)

/** Content colour on a glass indicator surface (Laya's glassContentColor). */
@Composable
fun glassOnColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

/**
 * Hairline edge for a floating bar that is NOT glass (Laya's barEdgeColor):
 * faint dark line on a light theme (so a white bar reads on a white page),
 * faint white on dark.
 */
@Composable
fun barEdgeColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black.copy(alpha = 0.08f)
    else GlassEdgeColor

/**
 * Laya's nav-bar glass tint: in a dark theme the default dark glass over a
 * near-black page is a hole with no edge, so a faint white frosts the bar
 * grey instead (Laya also gates this on its colour-background setting;
 * Jukebox has no equivalent pref, so dark theme alone decides).
 */
@Composable
fun glassBarTint(): Color? =
    if (MaterialTheme.colorScheme.surface.luminance() <= 0.5f) Color.White.copy(alpha = 0.22f) else null

/**
 * Laya's `lightweightLiquidGlass`: same translucent tint, directional rim
 * and hairline as [liquidGlassSurface], but NO backdrop capture — for
 * surfaces that live INSIDE the recorded backdrop layer (all page content),
 * where sampling would create a RenderNode cycle and crash HWUI with a
 * stack overflow. Real sampling glass is only for floating bars composed
 * outside the recorded layer (nav bar, mini player, player sheet, dialogs).
 */
@Composable
fun Modifier.lightweightGlassSurface(
    shape: Shape,
    surfaceTint: Color? = null,
): Modifier {
    val themeTint = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color(0xFFFAFAFA)
    } else {
        Color(0xFF121212)
    }
    val tint = surfaceTint ?: themeTint.copy(alpha = 0.4f)
    return clip(shape)
        .background(tint, shape)
        .liquidGlassRim(shape)
        .border(GlassEdgeWidth, GlassEdgeColor, shape)
}

/**
 * Just the rim of liquid glass (Laya's `liquidGlassRim`): the directional
 * highlight for a control that keeps its own fill — the player circles. No
 * backdrop capture, so it costs a stroke. Laya draws kyant's
 * Highlight.Default via HighlightElement; the published kyant build marks
 * that internal (Laya's vendored fork exposes it), so we stroke the same
 * top-lit gradient ourselves.
 */
@Composable
fun Modifier.liquidGlassRim(shape: Shape): Modifier = drawWithContent {
    drawContent()
    val outline = shape.createOutline(size, layoutDirection, this)
    drawOutline(
        outline = outline,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.22f),
            )
        ),
        style = Stroke(width = 0.75.dp.toPx()),
    )
}

/** Three accents sampled from the cover plus the deepest tone it carries. */
private data class ArtworkColors(
    val a: Color,
    val b: Color,
    val c: Color,
    val deep: Color
)

/**
 * Coil already decoded and cached this cover for the artwork itself, so asking
 * for a 160px copy is nearly free and Palette runs off the main thread. A
 * monochrome cover falls back to the active Jukebox accents instead of handing
 * the backdrop three shades of grey.
 */
@Composable
private fun rememberArtworkColors(artUrl: String?): ArtworkColors {
    val context = LocalPlatformContext.current
    val scheme = MaterialTheme.colorScheme
    val fallback = ArtworkColors(
        a = scheme.primary,
        b = scheme.secondary,
        c = scheme.tertiary,
        deep = scheme.onBackground
    )
    var colors by remember(artUrl) { mutableStateOf(fallback) }
    LaunchedEffect(artUrl) {
        colors = fallback
        if (artUrl.isNullOrBlank()) return@LaunchedEffect
        val image = runCatching {
            val result = SingletonImageLoader.get(context).execute(
                ImageRequest.Builder(context).data(artUrl).size(160).build()
            )
            (result as? SuccessResult)?.image as? BitmapImage
        }.getOrNull() ?: return@LaunchedEffect
        // Palette needs a software bitmap; Coil may hand back a hardware one.
        val bitmap = if (image.bitmap.config == Bitmap.Config.HARDWARE) {
            runCatching { image.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        } else {
            image.bitmap
        } ?: return@LaunchedEffect
        val palette = withContext(Dispatchers.Default) {
            suspendCancellableCoroutine<Palette?> { cont ->
                Palette.from(bitmap).clearFilters().generate { p ->
                    if (cont.isActive) cont.resume(p)
                }
            }
        } ?: return@LaunchedEffect

        val a = accentFrom(
            palette.vibrantSwatch?.rgb ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb,
            fallback.a
        )
        val b = accentFrom(
            palette.lightVibrantSwatch?.rgb ?: palette.vibrantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb,
            fallback.b,
            avoid = a
        )
        val c = accentFrom(
            palette.darkVibrantSwatch?.rgb ?: palette.mutedSwatch?.rgb
                ?: palette.dominantSwatch?.rgb,
            fallback.c,
            avoid = a,
            avoid2 = b
        )
        val deep = palette.darkMutedSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
        colors = ArtworkColors(
            a = a,
            b = b,
            c = c,
            deep = deep?.let { Color(it) } ?: fallback.deep
        )
    }
    return colors
}

/**
 * The cover's own dominant colour, or null until the artwork has loaded and
 * been sampled. Used to tint the classic player's title plate to match the
 * sleeve instead of the fixed palette yellow.
 */
@Composable
internal fun rememberArtworkAccentOrNull(artUrl: String?): Color? {
    val context = LocalPlatformContext.current
    var accent by remember(artUrl) { mutableStateOf<Color?>(null) }
    LaunchedEffect(artUrl) {
        accent = null
        if (artUrl.isNullOrBlank()) return@LaunchedEffect
        val image = runCatching {
            val result = SingletonImageLoader.get(context).execute(
                ImageRequest.Builder(context).data(artUrl).size(160).build()
            )
            (result as? SuccessResult)?.image as? BitmapImage
        }.getOrNull() ?: return@LaunchedEffect
        val bitmap = if (image.bitmap.config == Bitmap.Config.HARDWARE) {
            runCatching { image.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        } else {
            image.bitmap
        } ?: return@LaunchedEffect
        val palette = withContext(Dispatchers.Default) {
            suspendCancellableCoroutine<Palette?> { cont ->
                Palette.from(bitmap).clearFilters().generate { p ->
                    if (cont.isActive) cont.resume(p)
                }
            }
        } ?: return@LaunchedEffect
        val rgb = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
        accent = rgb?.let { Color(it) }
    }
    return accent
}

private fun accentFrom(
    argb: Int?,
    fallback: Color,
    avoid: Color? = null,
    avoid2: Color? = null
): Color {
    if (argb == null) return fallback
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb, hsv)
    // A grey or near-black swatch cannot carry a background on its own.
    if (hsv[1] < 0.22f || hsv[2] < 0.20f) return fallback
    fun near(other: Color): Boolean {
        val o = FloatArray(3)
        android.graphics.Color.colorToHSV(other.toArgb(), o)
        val d = kotlin.math.abs(hsv[0] - o[0]).let { if (it > 180f) 360f - it else it }
        return d < 26f
    }
    if ((avoid != null && near(avoid)) || (avoid2 != null && near(avoid2))) return fallback
    hsv[1] = hsv[1].coerceAtLeast(0.55f)
    hsv[2] = hsv[2].coerceIn(0.52f, 0.92f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * Raw swatch colours ranked by population × saturation, de-duplicated, then
 * sorted light → dark. Echo's gradient stays inside the artwork's own colour
 * family; the accent-adjusted colours from [rememberArtworkColors] drift
 * hues (purple art turning teal) because they are saturation-boosted and
 * hue-separated on purpose for backdrops. Null until the cover loads.
 */
@Composable
private fun rememberGradientColors(artUrl: String?): List<Color>? {
    val context = LocalPlatformContext.current
    var colors by remember(artUrl) { mutableStateOf<List<Color>?>(null) }
    LaunchedEffect(artUrl) {
        colors = null
        if (artUrl.isNullOrBlank()) return@LaunchedEffect
        val image = runCatching {
            val result = SingletonImageLoader.get(context).execute(
                ImageRequest.Builder(context).data(artUrl).size(160).build()
            )
            (result as? SuccessResult)?.image as? BitmapImage
        }.getOrNull() ?: return@LaunchedEffect
        val bitmap = if (image.bitmap.config == Bitmap.Config.HARDWARE) {
            runCatching { image.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        } else {
            image.bitmap
        } ?: return@LaunchedEffect
        val palette = withContext(Dispatchers.Default) {
            suspendCancellableCoroutine<Palette?> { cont ->
                Palette.from(bitmap).clearFilters().generate { p ->
                    if (cont.isActive) cont.resume(p)
                }
            }
        } ?: return@LaunchedEffect
        val swatches = palette.swatches
        if (swatches.isEmpty()) return@LaunchedEffect
        val ranked = swatches.sortedByDescending { sw ->
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(sw.rgb, hsv)
            sw.population * (0.35f + hsv[1])
        }
        val picked = mutableListOf<Int>()
        for (sw in ranked) {
            val rgb = sw.rgb
            val duplicate = picked.any { existing ->
                val dr = ((rgb shr 16) and 0xFF) - ((existing shr 16) and 0xFF)
                val dg = ((rgb shr 8) and 0xFF) - ((existing shr 8) and 0xFF)
                val db = (rgb and 0xFF) - (existing and 0xFF)
                dr * dr + dg * dg + db * db < 40 * 40
            }
            if (!duplicate) picked.add(rgb)
            if (picked.size >= 3) break
        }
        if (picked.size < 2) return@LaunchedEffect
        colors = picked.map { Color(it) }.sortedByDescending { it.luminance() }
    }
    return colors
}

/**
 * Echo's lyrics background: a vertical gradient sampled from the cover's own
 * colours (its GRADIENT player paint), darkened with a veil so white lyric
 * text stays readable over any artwork. Used behind the full-screen Echo
 * lyrics view regardless of the chosen player backdrop style.
 */
@Composable
fun LyricsGradientBackground(artUrl: String?, modifier: Modifier = Modifier) {
    val accent = rememberArtworkColors(artUrl)
    val raw = rememberGradientColors(artUrl)
    val stops = raw ?: listOf(accent.a, accent.b, accent.deep)
    Box(
        modifier.background(Brush.verticalGradient(stops))
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.22f))
        )
    }
}

@Composable
private fun AppleMusicBackdrop(artUrl: String?, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val colors = rememberArtworkColors(artUrl)
    val dark = background.luminance() < 0.5f
    // Echo's Apple Music layer: a full-screen blurred copy of the cover, with a
    // sharp copy occupying the top 68% that dissolves into it. The foreground
    // still has Jukebox's framed cover and yellow plate; this is only the paint.
    // The sharp copy asks for the hi-res variant first (Echo's resize(1200):
    // ytimg -> maxresdefault, lh3 -> =w1200-h1200) and on error walks the
    // ytimg ladder maxres -> hq720 -> hqdefault instead of dropping straight
    // to 480px — that jump is what turned the big artwork to mush on every
    // video with no maxres. The blurred halo underneath is blurred 150dp
    // anyway, so it keeps the always-generated hqdefault sibling.
    var sharpModel by remember(artUrl) { mutableStateOf(hiResArtUrl(artUrl) ?: artUrl) }
    val blurModel = remember(artUrl) { hqArtUrl(artUrl) ?: artUrl }
    Box(modifier.background(background)) {
        if (!artUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = blurModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(150.dp)
                    .alpha(1f),
                loading = {},
                error = {}
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    Brush.linearGradient(
                        listOf(colors.a, colors.b, background),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height * 0.75f)
                    )
                )
            }
        }
        if (!sharpModel.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = sharpModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = {
                    // Walk one rung at a time (maxres -> hq720 -> hqdefault);
                    // a failed non-ytimg hi-res request (e.g. lh3 =w1200)
                    // steps down to the smaller CDN size, then to the URL
                    // as passed, instead of dead-ending on the failed model.
                    val next = ytimgFallbackUrl(sharpModel)
                        ?: hiResArtUrl(sharpModel, 500)?.takeIf { it != sharpModel }
                        ?: artUrl?.takeIf { it != sharpModel }
                    if (next != null) sharpModel = next
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.68f)
                    // Offscreen is required for DstIn to mask the sharp cover
                    // instead of painting black over the page.
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.00f to Color.Black,
                                    0.70f to Color.Black,
                                    0.88f to Color.Black.copy(alpha = 0.40f),
                                    1.00f to Color.Transparent
                                )
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    },
                loading = {},
                error = {}
            )
        }
        // Echo's controls sit on the still-bright blurred cover. Its veil is a
        // neutral black 0.05→0.40; Jukebox light themes substitute a white veil
        // so the cover keeps its hue without turning the page muddy.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    if (dark) {
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.05f),
                            0.58f to Color.Black.copy(alpha = 0.05f),
                            1.00f to Color.Black.copy(alpha = 0.40f)
                        )
                    } else {
                        Brush.verticalGradient(
                            0.00f to Color.White.copy(alpha = 0.02f),
                            0.58f to Color.White.copy(alpha = 0.05f),
                            1.00f to Color.White.copy(alpha = 0.35f)
                        )
                    }
                )
        )
    }
}

/**
 * Echo's `resize()` for big surfaces: ask the thumbnail CDN for its large
 * variant instead of stretching the stored ~544px (or 480px) URL to a
 * full-width hero. ytimg requests become `maxresdefault` (the fallback
 * ladder below handles the videos that have none), googleusercontent
 * `=w…` suffixes become `=w1200-h1200`, yt3.ggpht `=s…` becomes `s1200`.
 * Unknown hosts pass through untouched. Internal so the player and the
 * Home hero can share it — and so tests can pin it.
 */
internal fun hiResArtUrl(url: String?, size: Int = 1200): String? {
    if (url.isNullOrBlank()) return null
    if (url.contains("i.ytimg.com")) {
        val targetQuality = if (size >= 1200) "maxresdefault.jpg" else "hqdefault.jpg"
        return url.replace(
            Regex("(default|mqdefault|hqdefault|sddefault|maxresdefault|hq720)\\.jpg"),
            targetQuality
        )
    }
    if (url.contains("googleusercontent.com") && url.contains("=w")) {
        val baseUrl = url.split("=w")[0]
        val px = if (size >= 1000) 1200 else 500
        return "$baseUrl=w$px-h$px"
    }
    if (url.contains("yt3.ggpht.com")) {
        val baseUrl = url.substringBefore('=')
        return "$baseUrl=s$size"
    }
    "https://lh\\d\\.googleusercontent\\.com/.*".toRegex().matchEntire(url)?.let {
        val px = if (size >= 1000) 1200 else 500
        return "${url.split("=")[0]}=w$px-h$px"
    }
    return url
}

/**
 * Echo's thumbnail ladder: the NEXT variant to try when one is missing —
 * maxres/sd → hq720 (same 16:9 frame, still sharp) → hqdefault (480px,
 * always generated, visibly soft). Stepping through hq720 instead of
 * jumping straight to hqdefault is what keeps covers crisp on the many
 * videos that have no maxres. Null for non-ytimg URLs / end of ladder.
 */
internal fun ytimgFallbackUrl(url: String?): String? {
    if (url.isNullOrBlank() || !url.contains("ytimg.com")) return null
    val path = url.substringBefore('?')
    val next = when {
        path.endsWith("/maxresdefault.jpg") || path.endsWith("/sddefault.jpg") -> "hq720.jpg"
        path.endsWith("/hq720.jpg") -> "hqdefault.jpg"
        else -> return null
    }
    return path.substringBeforeLast('/') + "/" + next
}

/** The always-generated hqdefault sibling, for layers that are blurred anyway. */
private fun hqArtUrl(url: String?): String? {
    if (url.isNullOrBlank() || !url.contains("ytimg.com")) return url
    val path = url.substringBefore('?')
    return path.substringBeforeLast('/') + "/hqdefault.jpg"
}

/**
 * Seek bar with optional travelling wave. The stock Material slider remains the
 * default. Wavy, Squiggly and Slim keep the same range semantics, tap-to-seek
 * and drag-to-seek behaviour, and report progress to accessibility services.
 */
@Composable
fun JukeboxSeekSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    style: PlayerSliderStyle = PlayerAppearancePrefs.sliderStyle,
    isPlaying: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    dotted: Boolean = false,
    onValueChangeFinished: () -> Unit = {},
    // Kate port: lyric-line markers as 0..1 fractions of the track.
    markers: List<Float> = emptyList()
) {
    KatePlayerPrefs.version
    val thumbKind = KatePlayerPrefs.seekThumb
    val thicknessScale = when (KatePlayerPrefs.seekThickness) {
        KatePlayerPrefs.SIZE_SMALL -> 0.6f
        KatePlayerPrefs.SIZE_LARGE -> 1.8f
        else -> 1f
    }
    val kateExtrasActive = thumbKind != KatePlayerPrefs.THUMB_CIRCLE ||
        KatePlayerPrefs.seekThickness != KatePlayerPrefs.SIZE_MEDIUM ||
        KatePlayerPrefs.seekColor != KatePlayerPrefs.SEEK_COLOR_ACCENT ||
        KatePlayerPrefs.seekLyricMarkers
    if (style == PlayerSliderStyle.DEFAULT && !dotted && !kateExtrasActive) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = modifier.semantics { contentDescription = "Seek" },
            enabled = enabled,
            onValueChangeFinished = onValueChangeFinished
        )
        return
    }

    val motion = rememberMotionEnabled()
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val shown = (dragValue ?: value).coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = if (valueRange.endInclusive > valueRange.start) {
        (shown - valueRange.start) / (valueRange.endInclusive - valueRange.start)
    } else 0f

    val wavy = style == PlayerSliderStyle.WAVY || style == PlayerSliderStyle.SQUIGGLY
    val squiggly = style == PlayerSliderStyle.SQUIGGLY
    // Kate squiggle sizes apply only once touched (non-medium); medium keeps
    // Jukebox's legacy wave so existing setups are pixel-identical.
    val squiggleAmpDp = if (squiggly && KatePlayerPrefs.squiggleHeight != KatePlayerPrefs.SIZE_MEDIUM) {
        when (KatePlayerPrefs.squiggleHeight) {
            KatePlayerPrefs.SIZE_SMALL -> 2.5f
            KatePlayerPrefs.SIZE_LARGE -> 6.5f
            else -> 4f
        }
    } else if (squiggly) 2.4f else 3.2f
    val wavelengthDp = if (squiggly && KatePlayerPrefs.squiggleLength != KatePlayerPrefs.SIZE_MEDIUM) {
        when (KatePlayerPrefs.squiggleLength) {
            KatePlayerPrefs.SIZE_SMALL -> 16f
            KatePlayerPrefs.SIZE_LARGE -> 44f
            else -> 26f
        }
    } else if (squiggly) 17f else 34f
    val phaseMs = if (squiggly && KatePlayerPrefs.squiggleSpeed != KatePlayerPrefs.SIZE_MEDIUM) {
        val cps = when (KatePlayerPrefs.squiggleSpeed) {
            KatePlayerPrefs.SIZE_SMALL -> 0.45f
            KatePlayerPrefs.SIZE_LARGE -> 1.4f
            else -> 0.8f
        }
        (1000f / cps).toInt()
    } else if (squiggly) 1350 else 1900

    val amplitude by animateFloatAsState(
        targetValue = if (isPlaying && wavy && motion) squiggleAmpDp else 0f,
        animationSpec = tween(260, easing = LinearEasing),
        label = "seekWaveAmplitude"
    )
    // Persistent phase (Kate pattern): advances only while playing, so
    // pausing freezes the wave in place instead of snapping to sin(0).
    var wavePhase by remember { mutableStateOf(0f) }
    LaunchedEffect(isPlaying, wavy, motion, phaseMs) {
        if (isPlaying && wavy && motion) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dtMs = (now - last) / 1_000_000f
                last = now
                wavePhase = (wavePhase + dtMs / phaseMs * (2f * PI).toFloat()) % (2f * PI).toFloat()
            }
        }
    }
    val phase = wavePhase

    val baseStroke = if (style == PlayerSliderStyle.SLIM) 2.5.dp else 4.dp
    val stroke = baseStroke * thicknessScale
    val thumbRadius = if (style == PlayerSliderStyle.SLIM) 5.5.dp else 7.dp
    val trackHeight = when (style) {
        PlayerSliderStyle.WAVEFORM -> 44.dp
        PlayerSliderStyle.PILL, PlayerSliderStyle.SQUIGGLY -> 36.dp
        PlayerSliderStyle.SLIM -> 38.dp
        else -> 44.dp
    }
    val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val dottedInk = MaterialTheme.colorScheme.onSurface
    val dottedRest = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val thumbFill = MaterialTheme.colorScheme.surface
    val markerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val fillColor = when (KatePlayerPrefs.seekColor) {
        KatePlayerPrefs.SEEK_COLOR_CUSTOM -> Color(KatePlayerPrefs.seekCustomColor)
        else -> accent
    }
    val fillBrush = if (KatePlayerPrefs.seekColor == KatePlayerPrefs.SEEK_COLOR_GRADIENT) {
        Brush.horizontalGradient(listOf(accent, shiftedHue(accent)))
    } else null

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val widthDp = maxWidth
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .semantics {
                    contentDescription = "Seek"
                    progressBarRangeInfo = ProgressBarRangeInfo(shown, valueRange, 0)
                    if (enabled) {
                        setProgress { target ->
                            onValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                            onValueChangeFinished()
                            true
                        }
                    }
                }
                .pointerInput(enabled, valueRange.start, valueRange.endInclusive, thumbRadius) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val inset = thumbRadius.toPx()
                        val usable = (size.width.toFloat() - inset * 2f).coerceAtLeast(1f)
                        fun positionToValue(x: Float): Float {
                            val f = ((x - inset) / usable).coerceIn(0f, 1f)
                            return valueRange.start +
                                (valueRange.endInclusive - valueRange.start) * f
                        }
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var latest = positionToValue(down.position.x)
                        var completed = false
                        dragValue = latest
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                completed = true
                                break
                            }
                            latest = positionToValue(change.position.x)
                            dragValue = latest
                            change.consume()
                        }
                        // A lost pointer (parent scroll/system cancel) is not
                        // a completed scrub: revert without seeking.
                        if (completed) {
                            onValueChange(latest)
                            onValueChangeFinished()
                        }
                        dragValue = null
                    }
                }
        ) {
            val phaseValue = phase
            val strokePx = stroke.toPx()
            val thumbPx = thumbRadius.toPx()
            val left = thumbPx
            val right = size.width - thumbPx
            val centerY = size.height / 2f
            val endX = left + (right - left) * fraction
            // Filled drawing helper honouring gradient/custom colour modes.
            fun drawFilledLine(x1: Float, x2: Float, y: Float, w: Float) {
                if (fillBrush != null) {
                    drawLine(brush = fillBrush, start = Offset(x1, y), end = Offset(x2, y), strokeWidth = w, cap = StrokeCap.Round)
                } else {
                    drawLine(color = fillColor, start = Offset(x1, y), end = Offset(x2, y), strokeWidth = w, cap = StrokeCap.Round)
                }
            }

            if (KatePlayerPrefs.seekLyricMarkers && markers.isNotEmpty()) {
                markers.forEach { f ->
                    if (f in 0f..1f) {
                        drawCircle(
                            color = markerColor,
                            radius = 1.2.dp.toPx(),
                            center = Offset(left + (right - left) * f, centerY - strokePx - 3.dp.toPx())
                        )
                    }
                }
            }

            when {
                dotted -> {
                    if (endX > left) {
                        drawLine(
                            color = dottedInk,
                            start = Offset(left, centerY),
                            end = Offset(endX, centerY),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round
                        )
                    }
                    val dotR = 1.4.dp.toPx()
                    val spacing = 7.dp.toPx()
                    var x = endX + thumbPx + dotR * 2f
                    while (x <= right) {
                        drawCircle(color = dottedRest, radius = dotR, center = Offset(x, centerY))
                        x += spacing
                    }
                    drawCircle(color = accent, radius = thumbPx, center = Offset(endX, centerY))
                }
                wavy -> {
                    val wavelength = wavelengthDp.dp.toPx()
                    val amplitudePx = amplitude.dp.toPx()
                    val step = 2.dp.toPx().coerceAtLeast(1f)
                    val wavePath = androidx.compose.ui.graphics.Path()
                    var wx = left
                    while (wx <= right) {
                        val y = centerY +
                            sin(((wx - left) / wavelength) * (2f * PI).toFloat() + phaseValue) *
                            amplitudePx
                        if (wx == left) wavePath.moveTo(wx, y) else wavePath.lineTo(wx, y)
                        wx += step
                    }
                    drawPath(wavePath, color = inactive, style = Stroke(strokePx, cap = StrokeCap.Round))
                    clipRect(left = 0f, top = 0f, right = endX, bottom = size.height) {
                        if (fillBrush != null) {
                            drawPath(wavePath, brush = fillBrush, style = Stroke(strokePx, cap = StrokeCap.Round))
                        } else {
                            drawPath(wavePath, color = fillColor, style = Stroke(strokePx, cap = StrokeCap.Round))
                        }
                    }
                }
                style == PlayerSliderStyle.PILL -> {
                    val pillStroke = (size.height * 0.42f * thicknessScale).coerceAtLeast(strokePx)
                    drawLine(
                        color = inactive,
                        start = Offset(left, centerY),
                        end = Offset(right, centerY),
                        strokeWidth = pillStroke,
                        cap = StrokeCap.Round
                    )
                    drawFilledLine(left, endX, centerY, pillStroke)
                }
                style == PlayerSliderStyle.DOTS -> {
                    drawLine(
                        color = inactive,
                        start = Offset(left, centerY),
                        end = Offset(right, centerY),
                        strokeWidth = strokePx.coerceAtMost(2.dp.toPx()),
                        cap = StrokeCap.Round
                    )
                    drawFilledLine(left, endX, centerY, strokePx)
                    val dotR = 1.6.dp.toPx()
                    val spacing = 9.dp.toPx()
                    var dx = endX + thumbPx + dotR * 2f
                    while (dx <= right) {
                        drawCircle(color = inactive, radius = dotR, center = Offset(dx, centerY))
                        dx += spacing
                    }
                }
                style == PlayerSliderStyle.WAVEFORM -> {
                    // Deterministic pseudo-peaks (Kate computes real peaks per
                    // track; upgrade path: WaveformStore.fromAudioFile).
                    val barCount = if (KatePlayerPrefs.seekWaveDensity == KatePlayerPrefs.DENSITY_CHUNKY) 36 else 96
                    val slot = (right - left) / barCount
                    val barWidth = (slot * if (KatePlayerPrefs.seekWaveDensity == KatePlayerPrefs.DENSITY_CHUNKY) 0.55f else 0.66f).coerceAtLeast(1f)
                    val mirrored = KatePlayerPrefs.seekWaveShape == KatePlayerPrefs.WAVE_MIRRORED
                    for (i in 0 until barCount) {
                        val peak = pseudoPeak(i)
                        val filled = left + slot * i <= endX
                        val color = if (filled) fillColor else inactive
                        val brushToUse = if (filled) fillBrush else null
                        val cx = left + slot * i + slot / 2f
                        if (mirrored) {
                            val h = (peak * size.height * 0.42f).coerceAtLeast(barWidth / 2f)
                            if (brushToUse != null) {
                                drawLine(brush = brushToUse, start = Offset(cx, centerY - h), end = Offset(cx, centerY + h), strokeWidth = barWidth, cap = StrokeCap.Round)
                            } else {
                                drawLine(color = color, start = Offset(cx, centerY - h), end = Offset(cx, centerY + h), strokeWidth = barWidth, cap = StrokeCap.Round)
                            }
                        } else {
                            val h = (peak * size.height * 0.85f).coerceAtLeast(barWidth / 2f)
                            if (brushToUse != null) {
                                drawLine(brush = brushToUse, start = Offset(cx, size.height - h), end = Offset(cx, size.height), strokeWidth = barWidth, cap = StrokeCap.Round)
                            } else {
                                drawLine(color = color, start = Offset(cx, size.height - h), end = Offset(cx, size.height), strokeWidth = barWidth, cap = StrokeCap.Round)
                            }
                        }
                    }
                }
                else -> {
                    drawLine(
                        color = inactive,
                        start = Offset(left, centerY),
                        end = Offset(right, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                    drawFilledLine(left, endX, centerY, strokePx)
                }
            }

            // Thumb (the dotted branch already drew its filled thumb above).
            if (!dotted) {
                when (thumbKind) {
                    KatePlayerPrefs.THUMB_HIDDEN -> Unit
                    KatePlayerPrefs.THUMB_LINE -> {
                        val lineH = size.height * 0.62f
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(endX - 1.5.dp.toPx(), centerY - lineH / 2f),
                            size = Size(3.dp.toPx(), lineH),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                        )
                    }
                    else -> {
                        drawCircle(
                            color = thumbFill,
                            radius = thumbPx,
                            center = Offset(endX, centerY)
                        )
                        drawCircle(
                            color = accent,
                            radius = thumbPx,
                            center = Offset(endX, centerY),
                            style = Stroke(if (style == PlayerSliderStyle.SLIM) 2.dp.toPx() else 3.dp.toPx())
                        )
                    }
                }
            }
        }

        if (KatePlayerPrefs.seekBubble && dragValue != null) {
            val bubbleMs = shown.toLong()
            val totalSec = (bubbleMs / 1000L).coerceAtLeast(0L)
            val label = "%d:%02d".format(totalSec / 60, totalSec % 60)
            var bubbleSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
            val bubbleW = with(androidx.compose.ui.platform.LocalDensity.current) { bubbleSize.width.toDp() }
            val bubbleX = (widthDp * fraction - bubbleW / 2).coerceIn(0.dp, (widthDp - bubbleW).coerceAtLeast(0.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .onSizeChanged { bubbleSize = it }
                    .offset(x = bubbleX - (widthDp / 2 - bubbleW / 2), y = (-30).dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(2.dp, BorderBlack, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** Deterministic pseudo-random peak in (0.12..1) for waveform bars. */
private fun pseudoPeak(index: Int): Float {
    val s = sin(index * 127.1 + 311.7) * 43758.5453
    val frac = (s - floor(s)).toFloat()
    return 0.12f + 0.88f * frac
}


/** Kate button presets in Jukebox chunky terms: shape/border/shadow geometry. */
fun chunkyButtonShape(preset: String, size: androidx.compose.ui.unit.Dp): RoundedCornerShape =
    when (preset) {
        KatePlayerPrefs.BUTTON_MINIMAL -> RoundedCornerShape(10.dp)
        KatePlayerPrefs.BUTTON_SHARP -> RoundedCornerShape(4.dp)
        KatePlayerPrefs.BUTTON_ROUNDED -> RoundedCornerShape(24.dp)
        KatePlayerPrefs.BUTTON_PILL -> RoundedCornerShape(size / 2)
        KatePlayerPrefs.BUTTON_BOLD -> RoundedCornerShape(12.dp)
        else -> RoundedCornerShape(16.dp)
    }

fun chunkyButtonBorderWidth(preset: String): androidx.compose.ui.unit.Dp = when (preset) {
    KatePlayerPrefs.BUTTON_MINIMAL -> 1.5.dp
    KatePlayerPrefs.BUTTON_BOLD -> 4.5.dp
    else -> 3.dp
}

/**
 * The square transport stamp. It deliberately shares the 16dp corner radius and
 * 3dp ink border used by every other chunky button, so play/pause reads as part
 * of the same control family instead of a lone circle.
 */
@Composable
fun ChunkyPlayButton(
    playing: Boolean,
    onClick: () -> Unit,
    size: Dp,
    fill: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    shadowOffset: Dp = 4.dp,
    // Which surface's glass toggle governs this button: the full player by
    // default (effective = master switch, like every other player control);
    // the mini player passes its own capsule state so its play
    // button follows the Mini toggle, not the Player one.
    glassSurface: Boolean = PlayerAppearancePrefs.liquidPlayerEffective
) {
    KatePlayerPrefs.version
    val preset = KatePlayerPrefs.buttonPreset
    // Liquid glass everywhere: frosted glass circle sampling the backdrop
    // behind the player (Echo-style), no chunky paint/border/shadow.
    val glass = PlayerAppearancePrefs.liquidEverywhere && glassSurface &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        LocalLiquidBackdrop.current != null
    val shape: androidx.compose.ui.graphics.Shape =
        if (glass) androidx.compose.foundation.shape.CircleShape else chunkyButtonShape(preset, size)
    val effectiveShadow = if (glass || preset == KatePlayerPrefs.BUTTON_MINIMAL) 0.dp else shadowOffset
    Box(modifier.size(size)) {
        if (!glass) {
            Box(
                modifier = Modifier
                    .offset(x = effectiveShadow, y = effectiveShadow)
                    .size(size)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .clip(shape)
                .then(
                    // App-wide glass: player circles are full glass surfaces.
                    if (glass) Modifier.liquidGlassSurface(shape)
                        .border(GlassEdgeWidth, GlassEdgeColor, shape)
                    else Modifier.background(fill).border(chunkyButtonBorderWidth(preset), BorderBlack, shape)
                )
        ) {
            Icon(
                imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                tint = if (glass) MaterialTheme.colorScheme.onSurface else contentColor,
                modifier = Modifier.size((size * 0.44f).coerceAtLeast(20.dp))
            )
        }
    }
}

/**
 * The system "remove animations" switch also turns off Compose animations.
 * Reading the global setting keeps the seek wave and the ambient player paints
 * honest for users who explicitly asked for less motion.
 */
@Composable
fun rememberMotionEnabled(): Boolean {
    // The in-app Reduce animations toggle wins over the system switch.
    if (jukebox.music.data.AppSettings.reduceAnimations.value) return false
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(systemAnimationsEnabled(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = systemAnimationsEnabled(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return enabled
}

/**
 * Animated cover art (Laya's living artwork): a slow zoom pulse on the
 * player's sleeve while playing. Graphics-layer only, so the image itself
 * never recomposes; off when paused, when Reduce animations is on, or when
 * the setting is disabled.
 */
@Composable
fun Modifier.animatedCoverArt(playing: Boolean): Modifier {
    if (!playing || !jukebox.music.data.AppSettings.animatedCoverArt.value) return this
    if (!rememberMotionEnabled()) return this
    val transition = rememberInfiniteTransition(label = "coverArtPulse")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Reverse),
        label = "coverArtScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private fun systemAnimationsEnabled(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) > 0f
} catch (_: Exception) {
    true
}
