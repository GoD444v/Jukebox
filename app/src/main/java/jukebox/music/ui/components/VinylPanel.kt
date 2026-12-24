package jukebox.music.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.isActive
import kotlin.math.sin

// Spinning vinyl disc adapted from Kate by jhaiian (GPL-3.0): grooved black
// record, artwork centre label rotating with playback, optional tonearm that
// tracks progress across the record.
private const val TonearmRestDegrees = -8f
private const val TonearmStartDegrees = 12f
private const val TonearmEndDegrees = 27f
private val VinylBlack = Color(0xFF121214)

@Composable
fun rememberSpinAngle(running: Boolean, degreesPerSecond: Float): State<Float> {
    val angle = remember { mutableFloatStateOf(0f) }
    val speed = animateFloatAsState(
        targetValue = if (running) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "spin_speed"
    )
    LaunchedEffect(running, degreesPerSecond) {
        if (!running && speed.value <= 0.001f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            val seconds = (now - last) / 1_000_000_000f
            last = now
            val factor = speed.value
            if (!running && factor <= 0.001f) break
            angle.floatValue = (angle.floatValue + seconds * degreesPerSecond * factor) % 360f
        }
    }
    return angle
}

@Composable
fun VinylPanel(
    size: Dp,
    artUrl: String?,
    isPlaying: Boolean,
    playbackFraction: Float,
    tonearm: Boolean,
    degreesPerSecond: Float,
    modifier: Modifier = Modifier,
    // Hoisted by the host so the angle survives leaving/re-entering this
    // composition (lyrics fade, layout switch). Null = own internal spin.
    spinAngle: Float? = null
) {
    val accent = MaterialTheme.colorScheme.primary
    val armColor = MaterialTheme.colorScheme.onSurface
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    val diameter = size * if (tonearm) 0.84f else 0.96f
    val centerX = if (tonearm) size * 0.46f else size / 2
    val centerY = size / 2
    val label = diameter * 0.36f
    val armOn = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "tonearm"
    )
    val internalSpin by rememberSpinAngle(running = isPlaying, degreesPerSecond = degreesPerSecond)
    val spin = spinAngle ?: internalSpin

    Box(modifier = modifier.size(size)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(centerX.toPx(), centerY.toPx())
            val radius = diameter.toPx() / 2f
            drawRecord(center, radius, accent)
            if (tonearm) {
                val angle = TonearmRestDegrees +
                    (TonearmStartDegrees + (TonearmEndDegrees - TonearmStartDegrees) * playbackFraction.coerceIn(0f, 1f) - TonearmRestDegrees) * armOn.value
                drawTonearm(this.size.width, angle, armColor, baseColor)
            }
        }
        // Centre label: the artwork disc, rotating with the record.
        Box(
            modifier = Modifier
                .offset(x = centerX - label / 2, y = centerY - label / 2)
                .size(label)
                .graphicsLayer { rotationZ = spin }
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.25f))
        ) {
            if (!artUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Spindle hole.
            Box(
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.Center)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.75f))
            )
        }
    }
}

private fun DrawScope.drawRecord(center: Offset, radius: Float, accent: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent),
            center = center + Offset(0f, radius * 0.04f),
            radius = radius * 1.08f
        ),
        radius = radius * 1.08f,
        center = center + Offset(0f, radius * 0.04f)
    )
    drawCircle(color = VinylBlack, radius = radius, center = center)
    val grooves = 30
    val inner = radius * 0.4f
    val outer = radius * 0.97f
    for (index in 0..grooves) {
        val r = inner + (outer - inner) * index / grooves
        drawCircle(
            color = Color.White.copy(alpha = if (index % 3 == 0) 0.06f else 0.025f),
            radius = r,
            center = center,
            style = Stroke(width = 0.6.dp.toPx())
        )
    }
    drawCircle(
        brush = Brush.sweepGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.10f),
                Color.Transparent,
                Color.Transparent,
                Color.White.copy(alpha = 0.07f),
                Color.Transparent,
                Color.Transparent
            ),
            center = center
        ),
        radius = radius,
        center = center
    )
    drawCircle(color = accent.copy(alpha = 0.7f), radius = radius * 0.38f, center = center, style = Stroke(width = 2.dp.toPx()))
    drawCircle(color = Color.White.copy(alpha = 0.12f), radius = radius, center = center, style = Stroke(width = 1.dp.toPx()))
}

private fun DrawScope.drawTonearm(box: Float, degrees: Float, armColor: Color, baseColor: Color) {
    val pivot = Offset(box * 0.88f, box * 0.12f)
    val length = box * 0.62f
    val radians = Math.toRadians(degrees.toDouble())
    val direction = Offset(-sin(radians).toFloat(), kotlin.math.cos(radians).toFloat())
    val head = pivot + direction * length
    val stroke = box * 0.022f
    drawCircle(color = baseColor, radius = box * 0.065f, center = pivot)
    drawCircle(color = armColor.copy(alpha = 0.5f), radius = box * 0.065f, center = pivot, style = Stroke(width = 1.5.dp.toPx()))
    drawLine(color = armColor, start = pivot - direction * (box * 0.09f), end = pivot, strokeWidth = stroke * 2.2f, cap = StrokeCap.Round)
    drawLine(color = armColor, start = pivot, end = head, strokeWidth = stroke, cap = StrokeCap.Round)
    val shellEnd = head + direction * (box * 0.05f) + Offset(direction.y, -direction.x) * (box * 0.02f)
    drawLine(color = armColor, start = head, end = shellEnd, strokeWidth = stroke * 2.4f, cap = StrokeCap.Round)
    drawCircle(color = armColor.copy(alpha = 0.9f), radius = box * 0.03f, center = pivot)
}
