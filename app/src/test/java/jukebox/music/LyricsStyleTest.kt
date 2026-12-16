package jukebox.music

import jukebox.music.data.models.LyricHighlight
import jukebox.music.ui.screens.ModeLabels
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The picker reads its order from [ModeLabels]. A style added to the enum but
 * forgotten here used to crash the settings screen on an unguarded `first`;
 * the lookup is robust now, but the visible list still has to stay complete.
 */
class LyricsStyleTest {

    @Test
    fun `every highlight style has exactly one picker label`() {
        val labelled = ModeLabels.map { it.first }
        assertEquals(LyricHighlight.entries.toSet(), labelled.toSet())
        assertEquals(labelled.size, labelled.distinct().size)
    }
}
