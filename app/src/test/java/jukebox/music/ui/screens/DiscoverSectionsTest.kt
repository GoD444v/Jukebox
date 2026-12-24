package jukebox.music.ui.screens

import jukebox.music.data.GenreItem
import jukebox.music.data.GenreSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins Echo's discover mapping: API sections keep YouTube's order/titles,
 * curated art/colours/search terms attach by ytParams, unmatched items get
 * stripe-darkened colours, and an empty API list falls back to the curated
 * grid (whose param-less cards search by term — Hits -> "Top Hits").
 */
class DiscoverSectionsTest {

    @Test
    fun `curated match attaches art colours and search term by params`() {
        val sections = buildDiscoverSections(
            listOf(
                GenreSection(
                    title = "Genres",
                    items = listOf(
                        GenreItem("Pop", "FEmusic_moods_and_genres_category", "ggMPOg1uX1BmNzc2V2p0YXJ5", 0xFF123456)
                    )
                )
            )
        )
        assertEquals(1, sections.size)
        assertEquals("Genres", sections[0].title)
        val pop = sections[0].categories.single()
        assertEquals("Pop Hits", pop.searchQuery)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFEC4899), pop.startColor)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFDB2777), pop.endColor)
        assertTrue(pop.imageUrl!!.contains("unsplash"))
        assertEquals("ggMPOg1uX1BmNzc2V2p0YXJ5", pop.ytParams)
    }

    @Test
    fun `unmatched item gets stripe-darkened colours and searches its title`() {
        val sections = buildDiscoverSections(
            listOf(
                GenreSection(
                    title = null,
                    items = listOf(GenreItem("Tamil", "bid1", "params-tamil", 0xFFFF0000))
                )
            )
        )
        val item = sections.single().categories.single()
        assertEquals("Tamil", item.searchQuery)
        assertNull(item.imageUrl)
        // 0xFFFF0000 darkened by 0.35 / 0.6
        assertEquals(0.65f, item.startColor.red, 0.001f)
        assertEquals(0f, item.startColor.green, 0.001f)
        assertEquals(0.4f, item.endColor.red, 0.001f)
    }

    @Test
    fun `empty api list falls back to the curated grid in curated order`() {
        val sections = buildDiscoverSections(emptyList())
        assertEquals(1, sections.size)
        assertNull(sections[0].title)
        val categories = sections[0].categories
        assertEquals("Apple Music Live", categories[0].title)
        val hits = categories[1]
        assertEquals("Hits", hits.title)
        assertEquals("Top Hits", hits.searchQuery)
        assertNull(hits.ytParams)
        assertTrue(categories.size >= 20)
    }

    @Test
    fun `section order and titles are preserved verbatim`() {
        val sections = buildDiscoverSections(
            listOf(
                GenreSection("Moods", listOf(GenreItem("Chill", "b", "ggMPOg1uX1JOQWZFeDByc2Jm", 0L))),
                GenreSection("Genres", listOf(GenreItem("Jazz", "b", "ggMPOg1uX3lPcDFRaE9wM1BS", 0L)))
            )
        )
        assertEquals(listOf("Moods", "Genres"), sections.map { it.title })
        assertEquals("Chill Vibes", sections[0].categories[0].searchQuery)
        assertEquals("Jazz Classics", sections[1].categories[0].searchQuery)
    }
}
