package jukebox.music

import jukebox.music.data.db.entities.PlayHistoryEntity
import jukebox.music.ui.screens.computeListeningStats
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ListeningStatsTest {
    private fun at(year: Int, month: Int, day: Int, hour: Int): Long =
        LocalDateTime.of(year, month, day, hour, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @Test
    fun emptyHistoryProducesZeroedStats() {
        val stats = computeListeningStats(emptyList(), now = at(2026, 12, 17, 12))
        assertEquals(0, stats.totalPlays)
        assertEquals(0, stats.uniqueSongs)
        assertEquals(0, stats.uniqueArtists)
        assertEquals(null, stats.activeHour)
        assertEquals(emptyList<Pair<String, Int>>(), stats.topSongs)
    }

    @Test
    fun computesTopListsYearCountAndActiveHour() {
        val now = at(2026, 12, 17, 12)
        val entries = listOf(
            PlayHistoryEntity(videoId = "a", title = "Song A", artist = "Artist X", playedAt = at(2026, 1, 2, 9)),
            PlayHistoryEntity(videoId = "a", title = "Song A", artist = "Artist X", playedAt = at(2026, 1, 2, 9)),
            PlayHistoryEntity(videoId = "a", title = "Song A", artist = "Artist X", playedAt = at(2026, 6, 3, 21)),
            PlayHistoryEntity(videoId = "b", title = "Song B", artist = "Artist Y", playedAt = at(2025, 11, 4, 21)),
            PlayHistoryEntity(videoId = "c", title = "Song C", artist = "Artist Y", playedAt = at(2026, 6, 3, 21))
        )
        val stats = computeListeningStats(entries, now = now)
        assertEquals(5, stats.totalPlays)
        assertEquals(3, stats.uniqueSongs)
        assertEquals(2, stats.uniqueArtists)
        assertEquals(4, stats.yearPlays)
        assertEquals("Song A · Artist X" to 3, stats.topSongs.first())
        assertEquals("Artist X" to 3, stats.topArtists.first())
        assertEquals(21, stats.activeHour)
        assertEquals(210 * 5 / 60, stats.estimatedMinutes)
        assertEquals(at(2025, 11, 4, 21), stats.firstPlay)
        assertEquals(at(2026, 6, 3, 21), stats.lastPlay)
    }
}
