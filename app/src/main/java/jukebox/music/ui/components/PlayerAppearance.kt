package jukebox.music.ui.components

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.PlayerButtonStyle
import jukebox.music.data.PlayerSliderStyle
import jukebox.music.ui.theme.BorderBlack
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
 * Apple-Music-inspired wash: the current artwork, heavily softened, fading into
 * the active palette background. It deliberately does not use a blur on API 24
 * through 30 — `Modifier.blur` becomes a no-op there — so the scrim does the
 * legibility work on every device.
 */
@Composable
fun AppleMusicBackdrop(artUrl: String?, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.secondary
    Box(modifier.background(background)) {
        if (!artUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = artUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(64.dp)
                    .alpha(0.62f),
                loading = {},
                error = {}
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(accent.copy(alpha = 0.22f), background)
                        )
                    )
            )
        }
        // The art is brightest at the top and melts into the normal palette by
        // the time the title, slider and cards begin. That keeps every existing
        // text colour readable instead of forcing a second, white-only theme.
        // The base scrim matters on API 24–30, where Modifier.blur is a no-op:
        // the sheet still has to carry dark ink over saturated artwork.
        Box(
            Modifier
                .fillMaxSize()
                .background(background.copy(alpha = 0.22f))
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to background.copy(alpha = 0.10f),
                        0.30f to background.copy(alpha = 0.52f),
                        0.66f to background.copy(alpha = 0.92f),
                        1.00f to background
                    )
                )
        )
    }
}

/**
 * Seek bar with an optional travelling wave. The stock Material slider remains
 * the default. The wavy variant keeps the same range semantics, tap-to-seek and
 * drag-to-seek behaviour, and reports progress to accessibility services.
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
    onValueChangeFinished: () -> Unit = {}
) {
    if (style == PlayerSliderStyle.DEFAULT) {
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
    val amplitude by animateFloatAsState(
        targetValue = if (isPlaying) 3.2f else 0f,
        animationSpec = tween(260, easing = LinearEasing),
        label = "seekWaveAmplitude"
    )
    val phase = if (isPlaying && motion) {
        val transition = rememberInfiniteTransition(label = "seekWave")
        // Hold the State, not the Float: reading .value inside Canvas draw keeps
        // the 60fps wave out of composition and invalidates only the draw pass.
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing)),
            label = "seekWavePhase"
        )
    } else null
    val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val thumbFill = MaterialTheme.colorScheme.surface

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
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
            .pointerInput(enabled, valueRange.start, valueRange.endInclusive) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val inset = 7.dp.toPx()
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
        val stroke = 4.dp.toPx()
        val thumbRadius = 7.dp.toPx()
        val left = thumbRadius
        val right = size.width - thumbRadius
        val centerY = size.height / 2f
        val endX = left + (right - left) * fraction
        val wavelength = 34.dp.toPx()
        val amplitudePx = amplitude.dp.toPx()
        val step = 2.dp.toPx().coerceAtLeast(1f)

        val wave = Path()
        var x = left
        while (x <= right) {
            val y = centerY + sin(((x - left) / wavelength) * (2f * PI).toFloat() + phaseValue) *
                amplitudePx
            if (x == left) wave.moveTo(x, y) else wave.lineTo(x, y)
            x += step
        }

        drawPath(wave, color = inactive, style = Stroke(stroke, cap = StrokeCap.Round))
        clipRect(left = 0f, top = 0f, right = endX, bottom = size.height) {
            drawPath(wave, color = accent, style = Stroke(stroke, cap = StrokeCap.Round))
        }

        drawCircle(
            color = thumbFill,
            radius = thumbRadius,
            center = Offset(endX, centerY)
        )
        drawCircle(
            color = accent,
            radius = thumbRadius,
            center = Offset(endX, centerY),
            style = Stroke(3.dp.toPx())
        )
    }
}

/**
 * Play/pause button with a gently lobed outline while music is playing. Paused
 * (or waves switched off) it settles to a plain circle. The shape is static
 * between play/pause changes; the seek bar owns the continuous motion, so the
 * button does not recompose every frame on low-end devices.
 */
@Composable
fun WavyPlayButton(
    playing: Boolean,
    onClick: () -> Unit,
    size: Dp,
    fill: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    wavy: Boolean = PlayerAppearancePrefs.wavyPlayPause,
    shadowOffset: Dp = 4.dp
) {
    val indent by animateFloatAsState(
        targetValue = if (playing && wavy) 0.085f else 0f,
        animationSpec = tween(320, easing = LinearEasing),
        label = "wavyButtonIndent"
    )
    val shape: Shape = remember(wavy, indent) {
        if (wavy) WavyButtonShape(lobes = 9, indent = indent)
        else RoundedCornerShape(16.dp)
    }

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

/** Polar rose sampled into a path. Nine shallow lobes read as a soft stamp. */
private data class WavyButtonShape(
    val lobes: Int,
    val indent: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val steps = 120
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rx = cx
        val ry = cy
        for (i in 0..steps) {
            val angle = i * (2f * PI.toFloat()) / steps
            val radius = 1f - indent + indent * cos(lobes * angle)
            val x = cx + rx * radius * cos(angle)
            val y = cy + ry * radius * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * The system "remove animations" switch also turns off Compose animations.
 * Reading the global setting keeps the seek wave and the lyrics slide
 * entrance honest for users who explicitly asked for less motion.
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
