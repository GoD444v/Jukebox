package jukebox.music.ui.screens

import jukebox.music.data.KatePlayerPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the visualiser style label mapping: the label shown as selected in
 * Settings must be the style that actually plays. (Reported bug: picking
 * Falling leaves / Sakura showed "Snowfall" as selected.)
 */
class VisualiserLabelTest {

    @Test
    fun `fall styles label as themselves`() {
        assertEquals("Snowfall", visualiserStyleLabel(KatePlayerPrefs.VIS_SNOW))
        assertEquals("Anthum", visualiserStyleLabel(KatePlayerPrefs.VIS_LEAVES))
        assertEquals("Sakura", visualiserStyleLabel(KatePlayerPrefs.VIS_SAKURA))
    }

    @Test
    fun `every style round-trips label to itself`() {
        for (style in KatePlayerPrefs.VIS_STYLES_ALL) {
            val label = visualiserStyleLabel(style)
            val back = KatePlayerPrefs.VIS_STYLES_ALL.firstOrNull {
                visualiserStyleLabel(it) == label
            }
            assertEquals("roundtrip for $style ($label)", style, back)
        }
    }

    @Test
    fun `labels are unique so picking by label is unambiguous`() {
        val labels = KatePlayerPrefs.VIS_STYLES_ALL.map { visualiserStyleLabel(it) }
        assertEquals(labels.size, labels.toSet().size)
        assertTrue("Off" in labels)
    }
}
