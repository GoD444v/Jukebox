package jukebox.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import jukebox.music.data.KatePlayerPrefs
import jukebox.music.player.SpectrumAnalyzer
import jukebox.music.player.VisualizerTap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Visualiser renderer adapted from Kate by jhaiian (GPL-3.0), recoloured to
// Jukebox's palette. One Canvas, style-dispatched drawing; spectrum from the
// in-process VisualizerTap processor.
private const val FFT_SIZE = 1024
private const val WAVE_POINTS = 192
private const val MIN_FREQUENCY = 40.0

/** Hue-shifted copy of [color] for gradient mode (Kate's gradient secondary). */
fun shiftedHue(color: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    hsv[0] = (hsv[0] + 48f) % 360f
    hsv[1] = (hsv[1] * 1.05f).coerceAtMost(1f)
    return Color(android.graphics.Color.HSVToColor((color.alpha * 255).roundToInt(), hsv))
}

@Composable
fun AudioVisualizer(
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    playing: Boolean = true,
    placement: String = KatePlayerPrefs.VIS_PLACE_BACKGROUND,
    demo: Boolean = false
) {
    // Read the version so style/bars/etc. changes recompose this surface.
    KatePlayerPrefs.version
    val style = KatePlayerPrefs.styleFor(placement)
    if (style == KatePlayerPrefs.VIS_OFF) return
    val barCount = KatePlayerPrefs.barsFor(placement)
    val sensitivity = KatePlayerPrefs.sensitivityFor(placement) / 100f
    val smoothing = KatePlayerPrefs.smoothingFor(placement) / 100f
    val fps = KatePlayerPrefs.visualizerFps
    DisposableEffect(Unit) {
        VisualizerTap.acquire()
        onDispose { VisualizerTap.release() }
    }
    val analyzer = remember { SpectrumAnalyzer(FFT_SIZE) }
    val spectrum = remember { FloatArray(FFT_SIZE / 2) }
    val levels = remember(barCount) { FloatArray(barCount) }
    val peaks = remember(barCount) { FloatArray(barCount) }
    val wave = remember { FloatArray(WAVE_POINTS) }
    val fallKind = style == KatePlayerPrefs.VIS_SNOW ||
        style == KatePlayerPrefs.VIS_SNOWFLAKES ||
        style == KatePlayerPrefs.VIS_LEAVES || style == KatePlayerPrefs.VIS_SAKURA
    // Fall origin is per-surface (Top/Centre), with legacy defaults handled
    // inside effectiveFallFromCentre.
    val spawnMinY = if (KatePlayerPrefs.effectiveFallFromCentre(placement)) 0.5f else 0f
    val fallSpeed = KatePlayerPrefs.fallSpeedFor(placement)
    val particles = remember(placement, style, barCount, spawnMinY, fallSpeed) {
        FallParticles(
            count = when (style) {
                KatePlayerPrefs.VIS_SNOW -> (barCount * 5).coerceIn(80, 180)
                KatePlayerPrefs.VIS_SNOWFLAKES -> (barCount * 2).coerceIn(36, 90)
                KatePlayerPrefs.VIS_SAKURA -> 44
                else -> 40
            },
            seed = placement.hashCode() * 31 + style.hashCode(),
            speedScale = when (style) {
                KatePlayerPrefs.VIS_LEAVES -> 0.5f
                KatePlayerPrefs.VIS_SAKURA -> 0.65f
                else -> 1f
            } * fallSpeed,
            spawnMinY = spawnMinY
        )
    }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(barCount, sensitivity, smoothing, fps, playing, style, placement) {
        val minFrameNs = if (fps > 0) 1_000_000_000L / fps else 0L
        var last = 0L
        var lastFallNs = 0L
        while (true) {
            withFrameNanos { now ->
                if (now - last >= minFrameNs) {
                    last = now
                    val fresh = playing && VisualizerTap.read(analyzer.samples)
                    if (fresh) {
                        analyzer.magnitudes(spectrum)
                        fillBars(spectrum, levels, VisualizerTap.rate, sensitivity, smoothing)
                        for (i in peaks.indices) {
                            peaks[i] = maxOf(levels[i], peaks[i] * 0.985f)
                        }
                        val stride = FFT_SIZE / WAVE_POINTS
                        for (i in wave.indices) {
                            val target = (analyzer.samples[i * stride] * 2.2f * sensitivity).coerceIn(-1f, 1f)
                            wave[i] = wave[i] * smoothing * 0.5f + target * (1f - smoothing * 0.5f)
                        }
                    } else if (demo) {
                        // Settings preview with nothing playing: synthesize a
                        // gentle spectrum so the preview row is never blank.
                        val t = now / 1_000_000_000f
                        for (i in levels.indices) {
                            levels[i] = (0.22f + 0.55f * kotlin.math.abs(
                                sin(t * 1.9f + i * 0.55f)
                            ) * (0.65f + 0.35f * sin(t * 0.8f + i * 0.13f))
                                ).coerceIn(0f, 1f)
                            peaks[i] = maxOf(levels[i], peaks[i] * 0.985f)
                        }
                        for (i in wave.indices) {
                            wave[i] = sin(t * 2.2f + i * 0.08f) * 0.6f
                        }
                    } else {
                        for (i in levels.indices) levels[i] *= 0.86f
                        for (i in peaks.indices) peaks[i] *= 0.985f
                        for (i in wave.indices) wave[i] *= 0.8f
                    }
                    frame = now
                    if (fallKind) {
                        val dt = if (lastFallNs == 0L) 0.016f
                        else ((now - lastFallNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        lastFallNs = now
                        particles.step(dt, levels, playing)
                    }
                }
            }
        }
    }
    val measurer = rememberTextMeasurer()
    val leafCache = remember { mutableMapOf<Float, androidx.compose.ui.text.TextLayoutResult>() }
    val sakuraCache = remember { mutableMapOf<Float, androidx.compose.ui.text.TextLayoutResult>() }
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary
    val primary = when (KatePlayerPrefs.colorFor(placement)) {
        KatePlayerPrefs.VIS_COLOR_CUSTOM -> Color(KatePlayerPrefs.customColorFor(placement))
        else -> accent
    }
    val secondary = if (KatePlayerPrefs.colorFor(placement) == KatePlayerPrefs.VIS_COLOR_GRADIENT) shiftedHue(accent) else primary
    Canvas(modifier = modifier) {
        if (frame < 0L) return@Canvas
        val brush = Brush.verticalGradient(listOf(secondary.copy(alpha = alpha), primary.copy(alpha = alpha)))
        when (style) {
            KatePlayerPrefs.VIS_MIRROR -> drawMirror(levels, brush)
            KatePlayerPrefs.VIS_LINE -> drawSpectrumLine(levels, primary.copy(alpha = alpha), secondary.copy(alpha = alpha * 0.35f))
            KatePlayerPrefs.VIS_WAVE -> drawWave(wave, primary.copy(alpha = alpha))
            KatePlayerPrefs.VIS_RING -> drawRing(levels, primary.copy(alpha = alpha), secondary.copy(alpha = alpha))
            KatePlayerPrefs.VIS_PULSE -> drawPulse(levels, primary.copy(alpha = alpha), secondary.copy(alpha = alpha))
            KatePlayerPrefs.VIS_ORBITS -> drawOrbits(levels, primary.copy(alpha = alpha), secondary.copy(alpha = alpha), frame / 1_000_000_000f)
            KatePlayerPrefs.VIS_PEAKS -> {
                drawBars(levels, brush)
                drawPeaks(peaks, accent)
            }
            KatePlayerPrefs.VIS_SNOW -> drawSnow(particles, alpha, frame / 1_000_000_000f)
            KatePlayerPrefs.VIS_SNOWFLAKES -> drawSnow(particles, alpha, frame / 1_000_000_000f)
            KatePlayerPrefs.VIS_LEAVES -> drawLeaves(particles, alpha, frame / 1_000_000_000f, measurer, leafCache, density)
            KatePlayerPrefs.VIS_SAKURA -> drawSakura(particles, alpha, frame / 1_000_000_000f, measurer, sakuraCache, density)
            else -> drawBars(levels, brush)
        }
    }
}

private fun fillBars(spectrum: FloatArray, levels: FloatArray, rate: Int, sensitivity: Float, smoothing: Float) {
    val bins = spectrum.size
    val binHz = rate.toDouble() / FFT_SIZE
    val maxFrequency = rate / 2.0 * 0.95
    val logMin = ln(MIN_FREQUENCY)
    val logSpan = ln(maxFrequency) - logMin
    for (bar in levels.indices) {
        val lowHz = exp(logMin + logSpan * bar / levels.size)
        val highHz = exp(logMin + logSpan * (bar + 1) / levels.size)
        val low = (lowHz / binHz).toInt().coerceIn(1, bins - 1)
        val high = (highHz / binHz).toInt().coerceIn(low, bins - 1)
        var peak = 0f
        for (bin in low..high) if (spectrum[bin] > peak) peak = spectrum[bin]
        val tilt = 1f + bar.toFloat() / levels.size
        val db = 20f * log10(peak * tilt + 1e-9f)
        val target = ((db + 62f) / 56f * sensitivity).coerceIn(0f, 1f)
        val current = levels[bar]
        levels[bar] = if (target > current) current + (target - current) * 0.65f else current * smoothing + target * (1f - smoothing)
    }
}

private fun DrawScope.drawBars(levels: FloatArray, brush: Brush) {
    val slot = size.width / levels.size
    val width = slot * 0.66f
    val radius = CornerRadius(width / 2f, width / 2f)
    levels.forEachIndexed { index, level ->
        // Silent bars draw nothing (previously min-height circles formed a
        // dotted row floating mid-screen while paused).
        val height = if (level <= 0.01f) 0f else (level * size.height).coerceAtLeast(width)
        if (height <= 0f) return@forEachIndexed
        drawRoundRect(
            brush = brush,
            topLeft = Offset(index * slot + (slot - width) / 2f, size.height - height),
            size = Size(width, height),
            cornerRadius = radius
        )
    }
}

private fun DrawScope.drawMirror(levels: FloatArray, brush: Brush) {
    val slot = size.width / levels.size
    val width = slot * 0.6f
    val radius = CornerRadius(width / 2f, width / 2f)
    val center = size.height / 2f
    levels.forEachIndexed { index, level ->
        if (level <= 0.01f) return@forEachIndexed
        val half = (level * size.height / 2f).coerceAtLeast(width / 2f)
        drawRoundRect(
            brush = brush,
            topLeft = Offset(index * slot + (slot - width) / 2f, center - half),
            size = Size(width, half * 2f),
            cornerRadius = radius
        )
    }
}

private fun DrawScope.drawSpectrumLine(levels: FloatArray, stroke: Color, fill: Color) {
    if (levels.size < 2) return
    val step = size.width / (levels.size - 1)
    val path = Path()
    levels.forEachIndexed { index, level ->
        val x = index * step
        val y = size.height - level * size.height
        if (index == 0) path.moveTo(x, y) else {
            val previousX = (index - 1) * step
            val previousY = size.height - levels[index - 1] * size.height
            val midX = (previousX + x) / 2f
            path.cubicTo(midX, previousY, midX, y, x, y)
        }
    }
    val area = Path().apply {
        addPath(path)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(area, Brush.verticalGradient(listOf(fill, Color.Transparent)))
    drawPath(path, stroke, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawWave(wave: FloatArray, color: Color) {
    val step = size.width / (wave.size - 1)
    val center = size.height / 2f
    val path = Path()
    wave.forEachIndexed { index, value ->
        val x = index * step
        val y = center - value * center * 0.9f
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawRing(levels: FloatArray, inner: Color, outer: Color) {
    val minSide = min(size.width, size.height)
    val radius = minSide * 0.3f
    val reach = minSide * 0.18f
    val center = Offset(size.width / 2f, size.height / 2f)
    val strokeWidth = (2 * PI * radius / levels.size * 0.55).toFloat().coerceAtLeast(1.5f)
    levels.forEachIndexed { index, level ->
        val angle = 2 * PI * index / levels.size - PI / 2
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        val length = level * reach + strokeWidth
        drawLine(
            brush = Brush.linearGradient(
                listOf(inner, outer),
                start = Offset(center.x + dx * radius, center.y + dy * radius),
                end = Offset(center.x + dx * (radius + reach), center.y + dy * (radius + reach))
            ),
            start = Offset(center.x + dx * radius, center.y + dy * radius),
            end = Offset(center.x + dx * (radius + length), center.y + dy * (radius + length)),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawPulse(levels: FloatArray, core: Color, glow: Color) {
    val bassCount = (levels.size / 6).coerceAtLeast(1)
    var bass = 0f
    for (i in 0 until bassCount) bass += levels[i]
    bass /= bassCount
    var overall = 0f
    for (level in levels) overall += level
    overall /= levels.size
    val minSide = min(size.width, size.height)
    val center = Offset(size.width / 2f, size.height / 2f)
    val radius = minSide * (0.2f + bass * 0.22f)
    drawCircle(
        brush = Brush.radialGradient(listOf(glow.copy(alpha = glow.alpha * 0.8f), Color.Transparent), center = center, radius = radius * 2.2f),
        radius = radius * 2.2f,
        center = center
    )
    drawCircle(color = core.copy(alpha = core.alpha * (0.25f + overall * 0.5f)), radius = radius, center = center)
    drawCircle(color = core, radius = radius * (1.04f + overall * 0.12f), center = center, style = Stroke(width = 2.dp.toPx()))
}

private fun DrawScope.drawPeaks(peaks: FloatArray, color: Color) {
    val slot = size.width / peaks.size
    val width = slot * 0.66f
    val capH = 3.dp.toPx()
    peaks.forEachIndexed { index, peak ->
        if (peak <= 0.01f) return@forEachIndexed
        val capY = size.height - peak * size.height - capH
        drawRoundRect(
            color = color,
            topLeft = Offset(index * slot + (slot - width) / 2f, capY.coerceAtLeast(0f)),
            size = Size(width, capH),
            cornerRadius = CornerRadius(capH / 2f, capH / 2f)
        )
    }
}

private fun DrawScope.drawOrbits(levels: FloatArray, inner: Color, outer: Color, timeSec: Float) {
    val minSide = min(size.width, size.height)
    val center = Offset(size.width / 2f, size.height / 2f)
    val bands = intArrayOf(
        (levels.size * 0.08f).toInt().coerceAtLeast(1),
        (levels.size * 0.30f).toInt().coerceAtLeast(2),
        (levels.size * 0.55f).toInt().coerceAtLeast(3)
    )
    for (ring in 0..2) {
        val bass = levels.getOrElse(bands[ring]) { 0.35f }
        val radius = minSide * (0.20f + ring * 0.13f) * (1f + bass * 0.18f)
        val segments = (levels.size / (ring + 2)).coerceAtLeast(8)
        val rotation = timeSec * (12f + ring * 7f) * if (ring == 1) -1f else 1f
        val strokeW = (2 * PI * radius / segments * 0.5).toFloat().coerceAtLeast(2f)
        for (i in 0 until segments) {
            val level = levels[(i * 7 + ring * 13) % levels.size]
            val startAngle = rotation + i * 360f / segments
            drawArc(
                color = if (ring == 1) outer else inner,
                startAngle = startAngle,
                sweepAngle = 360f / segments * 0.62f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokeW * (0.5f + level), cap = StrokeCap.Round)
            )
        }
    }
}


/**
 * Normalized falling particles for the Snow / Leaves / Sakura styles:
 * positions are 0..1 fractions of the canvas. Particles fall *down* at a
 * steady pace (louder passages fall a little faster, never sideways) and
 * sway is a draw-time oscillation around the particle's own column, so
 * nothing wanders across the screen. Leaves/petals tumble slowly.
 */
private class FallParticles(
    count: Int,
    seed: Int,
    val speedScale: Float,
    val spawnMinY: Float = 0f
) {
    val x = FloatArray(count)
    val y = FloatArray(count)
    val speed = FloatArray(count)
    val size = FloatArray(count)
    val phase = FloatArray(count)
    val angle = FloatArray(count)
    val rotSpeed = FloatArray(count)
    val sway = FloatArray(count)
    val pick = IntArray(count)
    private val rnd = kotlin.random.Random(seed + 999)

    init {
        for (i in 0 until count) {
            val s = rnd.nextFloat()
            x[i] = rnd.nextFloat()
            y[i] = spawnMinY + rnd.nextFloat() * (1f - spawnMinY)
            speed[i] = (0.035f + s * 0.085f) * (0.7f + rnd.nextFloat() * 0.6f)
            size[i] = s
            phase[i] = rnd.nextFloat() * 6.283f
            angle[i] = rnd.nextFloat() * 360f
            rotSpeed[i] = (rnd.nextFloat() - 0.5f) * 110f
            sway[i] = 0.006f + rnd.nextFloat() * 0.02f
            pick[i] = rnd.nextInt(5)
        }
    }

    fun step(dt: Float, levels: FloatArray, playing: Boolean) {
        val tempo = if (playing) 1f else 0.3f
        for (i in x.indices) {
            val col = (x[i] * levels.size).toInt().coerceIn(0, levels.lastIndex)
            val level = levels.getOrElse(col) { 0f }
            y[i] += dt * speed[i] * speedScale * (0.35f + level * 1.6f) * tempo
            angle[i] += rotSpeed[i] * dt * tempo
            if (y[i] > 1.06f) {
                y[i] = spawnMinY - rnd.nextFloat() * 0.05f
                x[i] = rnd.nextFloat()
            }
        }
    }
}

private fun DrawScope.drawSnow(p: FallParticles, alpha: Float, timeSec: Float) {
    // Combined snowfall: ~70% soft round flakes, ~30% six-armed ❄ flakes.
    val minSide = min(size.width, size.height)
    val density = (minSide / 900f).coerceIn(0.7f, 1.6f)
    for (i in p.x.indices) {
        val cx = p.x[i] * size.width +
            sin(timeSec * 0.9f + p.phase[i]) * p.sway[i] * size.width * 1.6f
        val cy = p.y[i] * size.height
        val a = alpha * (0.3f + p.size[i] * 0.65f)
        if ((i * 7 + p.pick[i]) % 10 < 3) {
            // ❄ flake: six arms with branch ticks, slowly rotating.
            val r = (3f + p.size[i] * 5f) * density
            val baseAng = p.phase[i] + p.angle[i] * PI.toFloat() / 180f * 0.3f
            val armColor = Color.White.copy(alpha = a)
            for (k in 0 until 6) {
                val ang = baseAng + k * 1.047f
                val dx = cos(ang)
                val dy = sin(ang)
                val tipX = cx + dx * r
                val tipY = cy + dy * r
                drawLine(armColor, Offset(cx, cy), Offset(tipX, tipY),
                    strokeWidth = 1.2f * density, cap = StrokeCap.Round)
                val bx = cx + dx * r * 0.58f
                val by = cy + dy * r * 0.58f
                for (side in listOf(-1f, 1f)) {
                    val bang = ang + side * 0.7f
                    drawLine(
                        armColor,
                        Offset(bx, by),
                        Offset(bx + cos(bang) * r * 0.34f, by + sin(bang) * r * 0.34f),
                        strokeWidth = 1f * density,
                        cap = StrokeCap.Round
                    )
                }
            }
            drawCircle(armColor, radius = r * 0.16f, center = Offset(cx, cy))
        } else {
            val r = (1.1f + p.size[i] * 3.4f) * density
            if (r > 4f) {
                for (k in 0..2) {
                    val ang = p.phase[i] + k * 1.047f
                    drawLine(
                        color = Color.White.copy(alpha = a),
                        start = Offset(cx - cos(ang) * r, cy - sin(ang) * r),
                        end = Offset(cx + cos(ang) * r, cy + sin(ang) * r),
                        strokeWidth = 1.1f * density,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(
                    Color.White.copy(alpha = a),
                    radius = r * 0.35f,
                    center = Offset(cx, cy)
                )
            } else {
                drawCircle(
                    color = Color.White.copy(alpha = a),
                    radius = r,
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

private fun DrawScope.drawLeaves(
    p: FallParticles,
    alpha: Float,
    timeSec: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
    leafCache: MutableMap<Float, androidx.compose.ui.text.TextLayoutResult>,
    density: androidx.compose.ui.unit.Density
) {
    // Anthum fall (mirror of Sakura): ~70% single drawn petals in the 🍁
    // emoji's autumn colours (sakura-petal shape, not a maple star),
    // ~30% 🍁 emoji glyphs — same size buckets/physics.
    val palette = listOf(
        Color(0xFFE67E22), Color(0xFFC0392B), Color(0xFFD4AC0D),
        Color(0xFFBA4A00), Color(0xFF943126)
    )
    val minSide = min(size.width, size.height)
    val densityScale = (minSide / 900f).coerceIn(0.7f, 1.6f)
    val layouts = (0..2).map { bucket ->
        val fontPx = (34f + bucket * 15f) * densityScale
        leafCache.getOrPut(fontPx) {
            measurer.measure(
                androidx.compose.ui.text.AnnotatedString("\uD83C\uDF41"),
                style = TextStyle(fontSize = with(density) { fontPx.toSp() })
            )
        }
    }
    for (i in p.x.indices) {
        val cx = p.x[i] * size.width +
            sin(timeSec * 1.1f + p.phase[i]) * p.sway[i] * size.width * 2.4f
        val cy = p.y[i] * size.height
        val flip = 0.35f + 0.65f * kotlin.math.abs(cos(p.angle[i] * PI.toFloat() / 180f))
        val layout = layouts[(p.size[i] * 3).toInt().coerceIn(0, 2)]
        if ((i * 7 + p.pick[i]) % 10 < 3) {
            withTransform({
                translate(cx, cy)
                rotate(p.angle[i] * 0.35f, pivot = Offset.Zero)
                scale(flip, 1f, pivot = Offset.Zero)
            }) {
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(-layout.size.width / 2f, -layout.size.height / 2f),
                    alpha = alpha
                )
            }
        } else {
            // Single autumn petal (like sakura's, in 🍁 colours): rounded
            // tip, tapered stem end, length matched to the emoji bucket.
            val s = layout.size.height * 0.52f
            withTransform({
                translate(cx, cy)
                rotate(p.angle[i] * 0.35f, pivot = Offset.Zero)
                scale(flip, 1f, pivot = Offset.Zero)
            }) {
                val petal = Path().apply {
                    moveTo(0f, -s)
                    quadraticBezierTo(s * 0.72f, -s * 0.35f, s * 0.45f, s * 0.35f)
                    quadraticBezierTo(s * 0.25f, s * 0.8f, 0f, s)
                    quadraticBezierTo(-s * 0.25f, s * 0.8f, -s * 0.45f, s * 0.35f)
                    quadraticBezierTo(-s * 0.72f, -s * 0.35f, 0f, -s)
                    close()
                }
                drawPath(petal, palette[p.pick[i] % palette.size].copy(alpha = alpha * 0.95f))
                drawLine(
                    color = Color(0xFF6E5100).copy(alpha = alpha * 0.55f),
                    start = Offset(0f, -s * 0.85f),
                    end = Offset(0f, s * 0.55f),
                    strokeWidth = (s * 0.09f).coerceAtLeast(1f),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun DrawScope.drawSakura(
    p: FallParticles,
    alpha: Float,
    timeSec: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
    sakuraCache: MutableMap<Float, androidx.compose.ui.text.TextLayoutResult>,
    density: androidx.compose.ui.unit.Density
) {
    // Sakura fall: ~70% single falling petals in sakura colours (pale pink
    // teardrops, like the reference image), ~30% 🌸 emoji — same size
    // buckets as the 🍁 leaves so neither dominates visually.
    val palette = listOf(
        Color(0xFFFCE4EC), Color(0xFFF8BBD0),
        Color(0xFFF48FB1), Color(0xFFFFF0F5)
    )
    val minSide = min(size.width, size.height)
    val densityScale = (minSide / 900f).coerceIn(0.7f, 1.6f)
    // 🌸 is a colour glyph and cannot be palette-tinted; a lighting colour
    // matrix (multiply + add, via a saveLayer paint) lifts it toward lighter
    // pink while keeping its shape. This Compose version's drawText has no
    // colorFilter parameter, hence the framework-paint layer.
    val lighterPinkPaint = androidx.compose.ui.graphics.Paint().apply {
        asFrameworkPaint().colorFilter = android.graphics.ColorMatrixColorFilter(
            floatArrayOf(
                1f, 0f, 0f, 0f, 0.20f,
                0f, 0.88f, 0f, 0f, 0.10f,
                0f, 0f, 0.92f, 0f, 0.16f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }
    val layouts = (0..2).map { bucket ->
        // Emoji drawn at 62% of the leaf/petal size so it sits subtly
        // among the falling petals instead of dominating them.
        val fontPx = (34f + bucket * 15f) * densityScale * 0.62f
        sakuraCache.getOrPut(fontPx) {
            measurer.measure(
                androidx.compose.ui.text.AnnotatedString("\uD83C\uDF38"),
                style = TextStyle(fontSize = with(density) { fontPx.toSp() })
            )
        }
    }
    for (i in p.x.indices) {
        val cx = p.x[i] * size.width +
            sin(timeSec * 1.0f + p.phase[i]) * p.sway[i] * size.width * 2.8f
        val cy = p.y[i] * size.height
        val flip = 0.3f + 0.7f * kotlin.math.abs(cos(p.angle[i] * PI.toFloat() / 180f))
        val layout = layouts[(p.size[i] * 3).toInt().coerceIn(0, 2)]
        if ((i * 7 + p.pick[i]) % 10 >= 3) {
            // Single petal: rounded tip, tapered stem end. Sized from the
            // unscaled bucket (0.52/0.62) so petals keep their previous size
            // while the 🌸 emoji shrinks around them.
            val s = layout.size.height * 0.84f
            withTransform({
                translate(cx, cy)
                rotate(p.angle[i] * 0.5f, pivot = Offset.Zero)
                scale(flip, 1f, pivot = Offset.Zero)
            }) {
                val petal = Path().apply {
                    moveTo(0f, -s)
                    quadraticBezierTo(s * 0.72f, -s * 0.35f, s * 0.45f, s * 0.35f)
                    quadraticBezierTo(s * 0.25f, s * 0.8f, 0f, s)
                    quadraticBezierTo(-s * 0.25f, s * 0.8f, -s * 0.45f, s * 0.35f)
                    quadraticBezierTo(-s * 0.72f, -s * 0.35f, 0f, -s)
                    close()
                }
                drawPath(petal, palette[p.pick[i] % palette.size].copy(alpha = alpha * 0.95f))
            }
        } else {
            withTransform({
                translate(cx, cy)
                rotate(p.angle[i] * 0.5f, pivot = Offset.Zero)
                scale(flip, 1f, pivot = Offset.Zero)
            }) {
                drawContext.canvas.saveLayer(
                    androidx.compose.ui.geometry.Rect(
                        Offset(-layout.size.width.toFloat(), -layout.size.height.toFloat()),
                        androidx.compose.ui.geometry.Size(layout.size.width * 2f, layout.size.height * 2f)
                    ),
                    lighterPinkPaint
                )
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(-layout.size.width / 2f, -layout.size.height / 2f),
                    alpha = alpha
                )
                drawContext.canvas.restore()
            }
        }
    }
}
