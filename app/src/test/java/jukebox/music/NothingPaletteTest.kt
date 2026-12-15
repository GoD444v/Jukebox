package jukebox.music

import jukebox.music.ui.theme.NothingRed
import jukebox.music.ui.theme.VoxPalettes
import jukebox.music.ui.theme.isNothing
import jukebox.music.ui.theme.paletteById
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the Nothing palettes (Echo's Nothing theme adapted to Jukebox slots):
 * monochrome paint with a single red accent, so the Nothing components have a
 * stable contract to read from — pink is the red, yellow collapses to ink,
 * cyan to the secondary grey, and nothing else may introduce a hue.
 */
class NothingPaletteTest {

    @Test
    fun `nothing dark is pure black with red as the only accent`() {
        val pal = paletteById("nothing_dark")
        assertTrue(pal.isNothing)
        assertEquals(NothingRed, pal.pink)
        assertEquals(NothingRed, pal.nav)
        assertEquals(0xFF000000.toInt(), argb(pal.bg))
        assertEquals(0xFF111111.toInt(), argb(pal.surface))
        assertEquals(0xFFFFFFFF.toInt(), argb(pal.onSurface))
    }

    @Test
    fun `nothing light inverts the ink without losing the red`() {
        val pal = paletteById("nothing_light")
        assertTrue(pal.isNothing)
        assertEquals(NothingRed, pal.pink)
        assertEquals(0xFFF4F4F4.toInt(), argb(pal.bg))
        assertEquals(0xFFFFFFFF.toInt(), argb(pal.surface))
        assertEquals(0xFF000000.toInt(), argb(pal.onSurface))
    }

    @Test
    fun `the classic palette is not a nothing palette`() {
        assertFalse(paletteById("classic").isNothing)
        assertTrue(VoxPalettes.any { it.id == "nothing_dark" })
        assertTrue(VoxPalettes.any { it.id == "nothing_light" })
    }

    private fun argb(color: androidx.compose.ui.graphics.Color): Int =
        (color.alpha * 255).toInt() shl 24 or
            ((color.red * 255).toInt() shl 16) or
            ((color.green * 255).toInt() shl 8) or
            (color.blue * 255).toInt()
}
