package jukebox.music

import jukebox.music.data.models.LyricsPageStyle
import jukebox.music.data.models.LyricsStyleStore
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the no-explicit-pick default: it follows the onboarding-era player
 * choice (Modern = Apple-Inspired on → Echo page; Jukebox → Jukebox page),
 * so fresh installs land on the page matching the player they picked.
 */
class LyricsPageStyleTest {

    @Test
    fun `modern player defaults to the modern page`() {
        assertEquals(
            LyricsPageStyle.MODERN,
            LyricsStyleStore.defaultPageStyle(appleInspired = true)
        )
    }

    @Test
    fun `jukebox player defaults to the jukebox page`() {
        assertEquals(
            LyricsPageStyle.JUKEBOX,
            LyricsStyleStore.defaultPageStyle(appleInspired = false)
        )
    }
}
