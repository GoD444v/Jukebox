package jukebox.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.ui.theme.NothingRed
import jukebox.music.ui.theme.NothingTokens
import jukebox.music.ui.theme.nothingTokens

/**
 * Nothing player parts, shown only while the Nothing player style is on
 * (Player style settings toggle — independent of palette and of Apple Music
 * Inspired; both can be on). Ported from Echo's NothingComponents: the dotted
 * mini-player progress and the artwork crop marks. The dotted seekbar itself
 * lives in JukeboxSeekSlider, where the drag handling already is.
 */

/** True while the Nothing player style is on. Reads prefs state, so callers recompose on toggle. */
@Composable
fun isNothingTheme(): Boolean = PlayerAppearancePrefs.nothingStyle

/** Nothing paint for the current light/dark mode: black look in dark, white in light. */
@Composable
fun rememberNothingTokens(): NothingTokens {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return nothingTokens(dark)
}

/**
 * Dotted micro-progress along the mini player's bottom edge: elapsed dots in
 * ink, the rest muted, and a Nothing Red tip dot at the playhead.
 */
@Composable
fun NothingMiniProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    dotCount: Int = 36
) {
    val scheme = MaterialTheme.colorScheme
    val clamped = progress.coerceIn(0f, 1f)
    Canvas(modifier = modifier.fillMaxWidth().height(10.dp)) {
        val cy = size.height / 2f
        val startX = 12.dp.toPx()
        val endX = (size.width - 12.dp.toPx()).coerceAtLeast(startX + 1f)
        val span = endX - startX
        val dotRadius = 1.dp.toPx()
        val effective = dotCount.coerceAtLeast(8)
        for (i in 0 until effective) {
            val f = i.toFloat() / (effective - 1).toFloat()
            val x = startX + span * f
            val elapsed = f <= clamped
            drawCircle(
                color = if (elapsed) scheme.onSurface
                else scheme.onSurfaceVariant.copy(alpha = 0.5f),
                radius = dotRadius,
                center = Offset(x, cy)
            )
        }
        if (clamped > 0f) {
            drawCircle(
                color = NothingRed,
                radius = 2.dp.toPx(),
                center = Offset(startX + span * clamped, cy)
            )
        }
    }
}

/** Hardware corner crop marks drawn over the player artwork under Nothing. */
@Composable
fun NothingCropMarks(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    Canvas(modifier = modifier) {
        val mark = 12.dp.toPx()
        val stroke = 1.5.dp.toPx()
        val inset = 5.dp.toPx()
        val w = size.width
        val h = size.height
        // Four corners, as short L strokes.
        drawLine(color, Offset(inset, inset), Offset(inset + mark, inset), stroke)
        drawLine(color, Offset(inset, inset), Offset(inset, inset + mark), stroke)
        drawLine(color, Offset(w - inset - mark, inset), Offset(w - inset, inset), stroke)
        drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + mark), stroke)
        drawLine(color, Offset(inset, h - inset - mark), Offset(inset, h - inset), stroke)
        drawLine(color, Offset(inset, h - inset), Offset(inset + mark, h - inset), stroke)
        drawLine(color, Offset(w - inset, h - inset - mark), Offset(w - inset, h - inset), stroke)
        drawLine(color, Offset(w - inset - mark, h - inset), Offset(w - inset, h - inset), stroke)
    }
}
