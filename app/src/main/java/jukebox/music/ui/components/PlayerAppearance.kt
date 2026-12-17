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
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
 * The shared player backdrop. Each style paints from the song in its own
 * way instead of a theme wash:
 *
 * - Default: the plain palette background (Kate's Plain)
 * - Apple Music: sharp cover over a 150dp-blurred halo, under a neutral veil
 *   (Kate's blurred-Artwork paint)
 * - Liquid Glass: the cover as a saturated, counter-rotating colour mesh
 * - Drift: two slow artwork-colour blobs drifting over the palette
 *   background (Kate's ambient drift, strength from the cover accents)
 * - Gradient: a top-to-bottom artwork gradient under a veil (Kate's
 *   gradient paint; the same sampling the Modern lyrics page uses)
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
        PlayerBackgroundStyle.LIQUID_GLASS -> LiquidGlassBackdrop(artUrl, compact, modifier)
        PlayerBackgroundStyle.DRIFT ->
            if (compact) Box(modifier.background(MaterialTheme.colorScheme.surface))
            else DriftBackdrop(artUrl, modifier)
        PlayerBackgroundStyle.GRADIENT ->
            if (compact) Box(modifier.background(MaterialTheme.colorScheme.surface))
            else LyricsGradientBackground(artUrl, modifier)
    }
}

/**
 * Kate's ambient drift backdrop, painted in Jukebox's sampled artwork
 * accents: two large radial blobs slide slowly in opposite directions
 * over the palette background. The drift freezes when system animations
 * are off, matching the mesh/glass backdrops.
 */
@Composable
private fun DriftBackdrop(artUrl: String?, modifier: Modifier = Modifier) {
    val colors = rememberArtworkColors(artUrl)
    val motionEnabled = rememberMotionEnabled()
    val infinite = rememberInfiniteTransition(label = "kate_drift_backdrop")
    val drift by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "kate_drift"
    )
    val shift = if (motionEnabled) drift else 0f
    Box(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        Box(
            modifier = Modifier
                .size(320.dp)
                .align(Alignment.TopCenter)
                .offset(y = (-150).dp)
                .graphicsLayer { translationX = shift * 60.dp.toPx() }
                .background(
                    Brush.radialGradient(listOf(colors.a.copy(alpha = 0.34f), Color.Transparent)),
                    CircleShape
                )
        )
        Box(
            modifier = Modifier
                .size(300.dp)
                .align(Alignment.BottomCenter)
                .offset(y = 170.dp)
                .graphicsLayer { translationX = -shift * 50.dp.toPx() }
                .background(
                    Brush.radialGradient(listOf(colors.b.copy(alpha = 0.28f), Color.Transparent)),
                    CircleShape
                )
        )
    }
}

/** The app content layer glass surfaces sample from; set by MainActivity. */
val LocalLiquidBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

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
    blurDp: Float = 8f,
    edgeEffects: Boolean = true,
    tintAlpha: Float = 0.4f
): Modifier {
    val backdrop = LocalLiquidBackdrop.current
    if (backdrop == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    val tint = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color(0xFFFAFAFA)
    } else {
        Color(0xFF121212)
    }
    val density = LocalDensity.current
    val blurPx = with(density) { blurDp.dp.toPx() }
    val lensPx = with(density) { 24.dp.toPx() }
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 1.5f)
            backdropBlur(blurPx)
            if (edgeEffects && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = lensPx,
                    refractionAmount = lensPx,
                    depthEffect = true,
                    chromaticAberration = true
                )
            }
        },
        highlight = if (edgeEffects) ({ Highlight.Default }) else null,
        shadow = if (edgeEffects) ({ Shadow.Default }) else null,
        onDrawSurface = { drawRect(tint.copy(alpha = tintAlpha), size = size) }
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
    // maxresdefault is the crispest Echo layer, but YouTube only generates it
    // for some videos. Keep the mqdefault URL as a real fallback instead of
    // letting a 404 leave the top 68% empty and turn Apple Music into Blur.
    var sharpModel by remember(artUrl) { mutableStateOf(sharpArtUrl(artUrl) ?: artUrl) }
    Box(modifier.background(background)) {
        if (!artUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = artUrl,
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
                    if (sharpModel != artUrl) sharpModel = artUrl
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

/** Best-resolution sibling of a YouTube thumbnail, for the sharp Echo layer. */
private fun sharpArtUrl(url: String?): String? = when {
    url.isNullOrBlank() -> null
    "/mqdefault." in url -> url.replace("/mqdefault.", "/maxresdefault.")
    "/hqdefault." in url -> url.replace("/hqdefault.", "/maxresdefault.")
    "/sddefault." in url -> url.replace("/sddefault.", "/maxresdefault.")
    else -> url
}

/**
 * Echo's mesh recipe: the cover at 1.7x, saturation 1.8, in three blurred
 * counter-rotating copies over black. Painted behind the Liquid Glass
 * full player (Echo runs the same branch for its Live Mesh style).
 */
@Composable
private fun MeshArtBackdrop(artUrl: String?, modifier: Modifier) {
    val colors = rememberArtworkColors(artUrl)
    val motion = rememberMotionEnabled()
    val transition = rememberInfiniteTransition(label = "meshArt")
    val anchorRaw by transition.animateFloat(
        initialValue = 0f,
        targetValue = -360f,
        animationSpec = infiniteRepeatable(
            animation = tween(80000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "anchorRotation"
    )
    val fastRaw by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(40000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fastRotation"
    )
    val slowRaw by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(60000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slowRotation"
    )
    val anchorRotation = if (motion) anchorRaw else 0f
    val fastRotation = if (motion) fastRaw else 0f
    val slowRotation = if (motion) slowRaw else 0f

    Box(modifier.background(Color.Black)) {
        AnimatedContent(
            targetState = artUrl,
            transitionSpec = { fadeIn(tween(1500)) togetherWith fadeOut(tween(1500)) },
            label = "meshArt"
        ) { url ->
            if (!url.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.7f
                            scaleY = 1.7f
                        }
                ) {
                    val matrix = remember {
                        ColorMatrix().apply { setToSaturation(1.8f) }
                    }
                    val filter = remember(matrix) { ColorFilter.colorMatrix(matrix) }
                    SubcomposeAsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = filter,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(100.dp)
                            .graphicsLayer { rotationZ = anchorRotation },
                        loading = {},
                        error = {}
                    )
                    SubcomposeAsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = filter,
                        alignment = Alignment.TopStart,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(120.dp)
                            .graphicsLayer {
                                rotationZ = fastRotation
                                alpha = 0.6f
                            },
                        loading = {},
                        error = {}
                    )
                    SubcomposeAsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = filter,
                        alignment = Alignment.BottomEnd,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(120.dp)
                            .graphicsLayer {
                                rotationZ = slowRotation
                                alpha = 0.5f
                            },
                        loading = {},
                        error = {}
                    )
                }
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(colors.a, colors.b, colors.deep)
                        )
                    )
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.25f))
                    )
                )
        )
    }
}

/**
 * Liquid Glass backdrop, Echo-style. Full player: the mesh recipe —
 * the cover at 1.7x, saturation pushed to 1.8, in three counter-rotating
 * blurred copies over black (colour, not drawn panes: the glass itself
 * lives on the mini-player bar and the poster controls, sampling real
 * backdrop). Compact (mini player paint under the glass surface): a
 * vertical palette wash under a black 0.20 veil.
 */
@Composable
private fun LiquidGlassBackdrop(artUrl: String?, compact: Boolean, modifier: Modifier) {
    val background = MaterialTheme.colorScheme.background
    val colors = rememberArtworkColors(artUrl)
    val motion = rememberMotionEnabled()

    if (compact) {
        Box(modifier.background(background)) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(colors.a, colors.b, colors.deep)
                    )
                )
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
        }
        return
    }

    MeshArtBackdrop(artUrl, modifier)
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
    // Nothing player style: solid elapsed line, dotted remainder, filled
    // accent thumb — Echo's NothingDottedSeekbar paint on this same drag logic.
    dotted: Boolean = false,
    onValueChangeFinished: () -> Unit = {}
) {
    if (style == PlayerSliderStyle.DEFAULT && !dotted) {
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
    val maxAmplitude = if (squiggly) 2.4f else 3.2f
    val amplitude by animateFloatAsState(
        targetValue = if (isPlaying && wavy && motion) maxAmplitude else 0f,
        animationSpec = tween(260, easing = LinearEasing),
        label = "seekWaveAmplitude"
    )
    val phase = if (wavy && isPlaying && motion) {
        val transition = rememberInfiniteTransition(label = "seekWave")
        // Hold the State, not the Float: reading .value inside Canvas draw keeps
        // the 60fps wave out of composition and invalidates only the draw pass.
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                tween(if (squiggly) 1350 else 1900, easing = LinearEasing)
            ),
            label = "seekWavePhase"
        )
    } else null

    val stroke = if (style == PlayerSliderStyle.SLIM) 2.5.dp else 4.dp
    val thumbRadius = if (style == PlayerSliderStyle.SLIM) 5.5.dp else 7.dp
    val trackHeight = if (style == PlayerSliderStyle.SLIM) 38.dp else 44.dp
    val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val dottedInk = MaterialTheme.colorScheme.onSurface
    val dottedRest = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val thumbFill = MaterialTheme.colorScheme.surface

    Canvas(
        modifier = modifier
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
                    dragValue = latest
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        latest = positionToValue(change.position.x)
                        dragValue = latest
                        change.consume()
                    }
                    onValueChange(latest)
                    onValueChangeFinished()
                    dragValue = null
                }
            }
    ) {
        val phaseValue = phase?.value ?: 0f
        val strokePx = stroke.toPx()
        val thumbPx = thumbRadius.toPx()
        val left = thumbPx
        val right = size.width - thumbPx
        val centerY = size.height / 2f
        val endX = left + (right - left) * fraction

        if (dotted) {
            // Solid elapsed line in ink; discrete dots for the remainder, kept
            // clear of the thumb so the playhead reads as one red dot on a line.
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
        } else if (wavy) {
            val wavelength = (if (squiggly) 17.dp else 34.dp).toPx()
            val amplitudePx = amplitude.dp.toPx()
            val step = 2.dp.toPx().coerceAtLeast(1f)
            val wave = androidx.compose.ui.graphics.Path()
            var x = left
            while (x <= right) {
                val y = centerY +
                    sin(((x - left) / wavelength) * (2f * PI).toFloat() + phaseValue) *
                    amplitudePx
                if (x == left) wave.moveTo(x, y) else wave.lineTo(x, y)
                x += step
            }
            drawPath(wave, color = inactive, style = Stroke(strokePx, cap = StrokeCap.Round))
            clipRect(left = 0f, top = 0f, right = endX, bottom = size.height) {
                drawPath(wave, color = accent, style = Stroke(strokePx, cap = StrokeCap.Round))
            }
        } else {
            drawLine(
                color = inactive,
                start = Offset(left, centerY),
                end = Offset(right, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = accent,
                start = Offset(left, centerY),
                end = Offset(endX, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }

        // The dotted branch already drew its filled thumb above.
        if (!dotted) {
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
    shadowOffset: Dp = 4.dp
) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.size(size)) {
        Box(
            modifier = Modifier
                .offset(x = shadowOffset, y = shadowOffset)
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.outline)
        )
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(fill)
                .border(3.dp, BorderBlack, shape)
        ) {
            Icon(
                imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                tint = contentColor,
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

private fun systemAnimationsEnabled(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) > 0f
} catch (_: Exception) {
    true
}
