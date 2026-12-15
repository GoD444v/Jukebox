package jukebox.music

import jukebox.music.ui.theme.NothingDarkTokens
import jukebox.music.ui.theme.NothingLightTokens
import jukebox.music.ui.theme.NothingRed
import jukebox.music.ui.theme.nothingTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the Nothing player paint (Echo's tokens): black look in dark mode,
 * white look in light mode, Nothing Red the only accent either way. Nothing
 * is a player toggle now, not a palette, so these tokens are its contract.
 */
class NothingTokensTest {

    @Test
    fun `dark mode gets the black look`() {
        val t = nothingTokens(dark = true)
        assertSame(NothingDarkTokens, t)
        assertEquals(0xFF000000.toInt(), argb(t.canvas))
        assertEquals(0xFFFFFFFF.toInt(), argb(t.textPrimary))
        assertEquals(NothingRed, t.accentRed)
    }

    @Test
    fun `light mode gets the white look`() {
        val t = nothingTokens(dark = false)
        assertSame(NothingLightTokens, t)
        assertEquals(0xFFF4F4F4.toInt(), argb(t.canvas))
        assertEquals(0xFFFFFFFF.toInt(), argb(t.surface1))
        assertEquals(0xFF000000.toInt(), argb(t.textPrimary))
        assertEquals(NothingRed, t.accentRed)
    }

    @Test
    fun `the red is the accent in both looks`() {
        assertTrue(NothingDarkTokens.accentRed == NothingLightTokens.accentRed)
        assertEquals(0xFFD71921.toInt(), argb(NothingRed))
    }

    private fun argb(color: androidx.compose.ui.graphics.Color): Int =
        (color.alpha.toFloat() * 255).toInt() shl 24 or
            ((color.red * 255).toInt() shl 16) or
            ((color.green * 255).toInt() shl 8) or
            (color.blue * 255).toInt()
}
