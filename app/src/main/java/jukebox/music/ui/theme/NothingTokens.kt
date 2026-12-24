package jukebox.music.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Nothing paint tokens (Echo's NothingTokens, values unchanged).
 *
 * Nothing is app-wide in Jukebox (Echo parity) — a toggle in Layout &
 * backdrop settings, applied to the picked palette via [VoxPalette.asNothing]
 * in [JukeboxTheme]: a black canvas in dark mode, a white one in light mode,
 * everything else ink and grey, with Nothing Red as the single accent.
 */
@Immutable
data class NothingTokens(
    val isDark: Boolean,
    val canvas: Color,
    val surface1: Color,
    val surface2: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentRed: Color = NothingRed
)

val NothingDarkTokens = NothingTokens(
    isDark = true,
    canvas = Color(0xFF000000),
    surface1 = Color(0xFF111111),
    surface2 = Color(0xFF1C1C1E),
    border = Color(0xFF2A2A2D),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF8E8E93),
    textMuted = Color(0xFF48484A)
)

val NothingLightTokens = NothingTokens(
    isDark = false,
    canvas = Color(0xFFF4F4F4),
    surface1 = Color(0xFFFFFFFF),
    surface2 = Color(0xFFE8E8EA),
    border = Color(0xFFD4D4D8),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF636366),
    textMuted = Color(0xFFAEAEB2)
)

/** The black look in dark mode, the white look in light mode — Echo's rule. */
fun nothingTokens(dark: Boolean): NothingTokens =
    if (dark) NothingDarkTokens else NothingLightTokens

/**
 * This palette repainted as Nothing (app-wide, Echo parity): canvas becomes
 * the background, cards take surface1, ink takes textPrimary, the pink slot
 * (primary) goes textPrimary, cyan (secondary) textSecondary, yellow
 * (tertiary) Nothing Red — the same role mapping as Echo's
 * [nothingColorScheme]. Applied in [JukeboxTheme] and to the Settings
 * palette so the whole app, not just the player, wears the Nothing paint.
 */
fun VoxPalette.asNothing(dark: Boolean): VoxPalette {
    val t = nothingTokens(dark)
    return copy(
        yellow = NothingRed,
        pink = t.textPrimary,
        cyan = t.textSecondary,
        bg = t.canvas,
        surface = t.surface1,
        onBg = t.textPrimary,
        onSurface = t.textPrimary,
        nav = t.surface2
    )
}
