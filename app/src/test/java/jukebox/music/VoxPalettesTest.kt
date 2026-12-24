package jukebox.music

import androidx.compose.ui.graphics.Color
import jukebox.music.ui.theme.VoxPalettes
import jukebox.music.ui.theme.paletteById
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the palette catalog: the Jukebox-tuned Classic/Mono/AMOLED/Cyberpunk/
 * Midnight copies were removed (their Vox originals remain), saved choices
 * under the old ids alias to those originals, and every remaining theme
 * keeps its exact upstream/Jukebox colours.
 */
class VoxPalettesTest {

    private fun byId(id: String) = VoxPalettes.first { it.id == id }

    @Test
    fun `remaining jukebox themes are unchanged and still first`() {
        assertEquals(
            listOf("sunset", "kate_midnight", "kate_vinyl"),
            VoxPalettes.take(3).map { it.id }
        )
        // Spot-pin the Jukebox-tuned values the Vox originals deliberately differ on.
        assertEquals(Color(0xFFFFE7D0), byId("sunset").bg)
        assertEquals(Color(0xFFFFB800), byId("sunset").nav)
    }

    @Test
    fun `removed jukebox copies are gone but vox originals stay`() {
        val ids = VoxPalettes.map { it.id }
        assertTrue("classic" !in ids)
        assertTrue("mono" !in ids)
        assertTrue("amoled" !in ids)
        assertTrue("cyberpunk" !in ids)
        assertTrue("midnight" !in ids)
        assertTrue("vox_cyberpunk" in ids)
        assertTrue("vox_midnight" in ids)
        assertTrue("vox_classic" in ids)
        assertTrue("vox_mono" in ids)
        assertTrue("vox_amoled" in ids)
    }

    @Test
    fun `old ids alias to the colour-identical vox originals`() {
        assertEquals(byId("vox_classic"), paletteById("classic"))
        assertEquals(byId("vox_mono"), paletteById("mono"))
        assertEquals(byId("vox_amoled"), paletteById("amoled"))
        assertEquals(Color(0xFFFF0080), paletteById("classic").pink)
        // Cyberpunk's alias changes only the nav pill (tuned cyan -> Vox pink).
        assertEquals(byId("vox_cyberpunk"), paletteById("cyberpunk"))
        assertEquals(Color(0xFFE91E63), paletteById("cyberpunk").nav)
        assertEquals(byId("vox_midnight"), paletteById("midnight"))
    }

    @Test
    fun `vox originals carry upstream exact colours`() {
        val classic = byId("vox_classic")
        assertEquals(Color(0xFFFFDE00), classic.yellow)
        assertEquals(Color(0xFFFF0080), classic.pink)
        assertEquals(Color(0xFF00FFFF), classic.cyan)
        assertEquals(Color(0xFFF4F4F6), classic.bg)
        assertEquals(Color(0xFFFFFFFF), classic.surface)
        assertEquals(Color(0xFF111111), classic.onSurface)
        assertEquals(classic.pink, classic.nav)

        val cyberpunk = byId("vox_cyberpunk")
        assertEquals(Color(0xFFE5FF00), cyberpunk.yellow)
        assertEquals(Color(0xFFE91E63), cyberpunk.pink)
        assertEquals(Color(0xFF00F0FF), cyberpunk.cyan)
        assertEquals(Color(0xFF161622), cyberpunk.bg)
        assertEquals(Color(0xFF222234), cyberpunk.surface)
        assertEquals(Color(0xFFFFFFFF), cyberpunk.onSurface)
        assertEquals(cyberpunk.pink, cyberpunk.nav)

        val sunset = byId("vox_sunset")
        assertEquals(Color(0xFFFFF7EC), sunset.bg)
        assertEquals(Color(0xFFFF4D80), sunset.pink)
        assertEquals(Color(0xFF19E6BA), sunset.cyan)
        assertEquals(Color(0xFFFFB800), sunset.yellow)
        assertEquals(Color(0xFF1A1A1A), sunset.onSurface)
        assertEquals(sunset.pink, sunset.nav)

        val mono = byId("vox_mono")
        assertEquals(Color(0xFFEAEAEA), mono.bg)
        assertEquals(Color(0xFFCCCCCC), mono.pink)
        assertEquals(Color(0xFFB8B8B8), mono.cyan)
        assertEquals(Color(0xFFE0E0E0), mono.yellow)
        assertEquals(Color(0xFF000000), mono.onSurface)

        val amoled = byId("vox_amoled")
        assertEquals(Color(0xFF000000), amoled.bg)
        assertEquals(Color(0xFF0A0A0A), amoled.surface)
        assertEquals(Color(0xFFD81B60), amoled.pink)
        assertEquals(Color(0xFF00F0FF), amoled.cyan)
        assertEquals(Color(0xFFFFB800), amoled.yellow)
        assertEquals(Color(0xFFFFFFFF), amoled.onSurface)

        val midnight = byId("vox_midnight")
        assertEquals(Color(0xFF001A24), midnight.bg)
        assertEquals(Color(0xFF00293D), midnight.surface)
        assertEquals(Color(0xFFB56576), midnight.pink)
        assertEquals(Color(0xFF118AB2), midnight.cyan)
        assertEquals(Color(0xFFFFD166), midnight.yellow)
        assertEquals(Color(0xFFE0E1DD), midnight.onSurface)
    }

    @Test
    fun `catalogue is the three remaining jukebox themes plus the six originals`() {
        assertEquals(9, VoxPalettes.size)
        assertEquals(
            listOf("vox_classic", "vox_cyberpunk", "vox_sunset", "vox_mono", "vox_amoled", "vox_midnight"),
            VoxPalettes.drop(3).map { it.id }
        )
    }
}
