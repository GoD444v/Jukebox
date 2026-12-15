package jukebox.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import jukebox.music.ui.theme.NothingRed
import jukebox.music.ui.theme.ThemeStore
import jukebox.music.ui.theme.isNothing
import jukebox.music.ui.theme.paletteById

/**
 * Nothing-style key components, shown only while a Nothing palette is active.
 *
 * Ported in spirit from Echo's NothingComponents (hardware pill switch,
 * dotted rules, dotted mini-player progress, artwork crop marks, Nothing Red
 * tips), recoloured through the Jukebox palette slots instead of Echo's token
 * set so the parts follow whichever Nothing palette is selected. Everything
 * else in the app keeps the chunky Jukebox anatomy; [JukeboxSwitch] is the one
 * component that swaps behaviour, exactly like Echo's EchoSwitch.
 */

/** True while a Nothing palette is selected. Reads theme state, so callers recompose on switch. */
@Composable
fun isNothingTheme(): Boolean = paletteById(ThemeStore.paletteId).isNothing

/**
 * The app's switch: Nothing's red hardware pill under a Nothing palette, the
 * palette-coloured Material switch everywhere else. Settings rows route
 * through here so the two looks cannot drift apart.
 */
@Composable
fun JukeboxSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val pal = paletteById(ThemeStore.paletteId)
    if (pal.isNothing) {
        NothingSwitch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
    } else {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = pal.yellow,
                checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                uncheckedThumbColor = pal.onSurface,
                uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
            )
        )
    }
}

/** Hardware-inspired Nothing pill switch: red when on, grey when off, white knob. */
@Composable
fun NothingSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled && checked -> NothingRed.copy(alpha = 0.45f)
            !enabled -> scheme.surfaceVariant.copy(alpha = 0.5f)
            checked -> NothingRed
            else -> scheme.surfaceVariant
        },
        label = "nothingSwitchTrack"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            checked && enabled -> NothingRed
            checked -> NothingRed.copy(alpha = 0.45f)
            else -> scheme.outlineVariant
        },
        label = "nothingSwitchBorder"
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) Color.White else scheme.onSurfaceVariant,
        label = "nothingSwitchKnob"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "nothingSwitchOffset"
    )
    Box(
        modifier = modifier
            .size(width = 52.dp, height = 30.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, borderColor, CircleShape)
            .then(
                if (onCheckedChange != null) {
                    Modifier.clickable(
                        enabled = enabled,
                        role = Role.Switch,
                        onClick = { onCheckedChange(!checked) }
                    )
                } else Modifier
            )
            .semantics { stateDescription = if (checked) "On" else "Off" }
            .padding(4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .size(22.dp)
                .clip(CircleShape)
                .background(knobColor)
        )
    }
}

/** Crisp horizontal dotted rule used for Nothing section breaks. */
@Composable
fun NothingDottedDivider(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.outlineVariant,
    dotSize: Dp = 2.dp,
    gap: Dp = 6.dp
) {
    Canvas(modifier = modifier.fillMaxWidth().height(dotSize + 2.dp)) {
        val dPx = dotSize.toPx()
        val step = dPx + gap.toPx()
        val radius = dPx / 2f
        val cy = size.height / 2f
        var x = radius
        while (x <= size.width - radius) {
            drawCircle(color = color, radius = radius, center = Offset(x, cy))
            x += step
        }
    }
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
