package jukebox.music.data

import jukebox.music.data.models.SearchResult
import jukebox.music.viewmodel.LibraryPlaylistRow
import jukebox.music.viewmodel.filterLibraryPlaylists
import jukebox.music.viewmodel.filterLibrarySongs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the Search-tab additions: pasted-link parsing (submit only), the
 * library filter, and the Top-result suggestion parser (section 1 only —
 * text suggestions in section 0 stay hidden while typing, like Echo).
 */
class SearchTabTest {

    private val repo = SearchRepository()

    @Test
    fun `watch and short links resolve to a video`() {
        assertEquals(
            "dQw4w9WgXcQ",
            parseYouTubeLink("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc")?.videoId
        )
        assertEquals(
            "dQw4w9WgXcQ",
            parseYouTubeLink("https://youtu.be/dQw4w9WgXcQ")?.videoId
        )
        assertEquals(
            "dQw4w9WgXcQ",
            parseYouTubeLink("https://www.youtube.com/shorts/dQw4w9WgXcQ")?.videoId
        )
    }

    @Test
    fun `channel link resolves, handle and plain text do not`() {
        assertEquals(
            "UC1234567890abcdefghij",
            parseYouTubeLink("https://music.youtube.com/channel/UC1234567890abcdefghij")?.channelId
        )
        assertNull(parseYouTubeLink("https://youtube.com/@someartist"))
        assertNull(parseYouTubeLink("midnight city owl city"))
        assertNull(parseYouTubeLink("   "))
    }

    @Test
    fun `library filter matches title or artist, blank query keeps all`() {
        val songs = listOf(
            SearchResult("v1", "Midnight City", "Owl City", ""),
            SearchResult("v2", "Daylight", "Matt Kearney", "")
        )
        assertEquals(listOf("v1"), filterLibrarySongs(songs, "owl").map { it.videoId })
        assertEquals(listOf("v1"), filterLibrarySongs(songs, "MIDNIGHT").map { it.videoId })
        assertEquals(2, filterLibrarySongs(songs, "  ").size)
        assertTrue(filterLibrarySongs(songs, "zzzz").isEmpty())
    }

    @Test
    fun `library playlist filter matches names only`() {
        val rows = listOf(
            LibraryPlaylistRow(1L, "Morning Mix", 12),
            LibraryPlaylistRow(2L, "Gym", 30)
        )
        assertEquals(listOf(1L), filterLibraryPlaylists(rows, "mix").map { it.id })
        assertEquals(2, filterLibraryPlaylists(rows, "").size)
    }

    @Test
    fun `top results come from section 1 only`() {
        val results = repo.parseTopResults(suggestionsPage.jsonObject)
        assertEquals(listOf("dQw4w9WgXcQ", ""), results.map { it.videoId })
        assertEquals("Never Gonna Give You Up", results[0].title)
        assertEquals("MPREb_123", results[1].browseId)
    }

    private val suggestionsPage = Json.parseToJsonElement(
        """
        {
          "contents": [
            {
              "searchSuggestionsSectionRenderer": {
                "contents": [
                  { "searchSuggestionRenderer": { "suggestion": { "runs": [ { "text": "never gonna" } ] } } }
                ]
              }
            },
            {
              "searchSuggestionsSectionRenderer": {
                "contents": [
                  {
                    "musicResponsiveListItemRenderer": {
                      "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Never Gonna Give You Up" } ] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Rick Astley" } ] } } }
                      ],
                      "overlay": {
                        "musicItemThumbnailOverlayRenderer": {
                          "content": {
                            "musicPlayButtonRenderer": {
                              "playNavigationEndpoint": {
                                "watchEndpoint": { "videoId": "dQw4w9WgXcQ" }
                              }
                            }
                          }
                        }
                      },
                      "musicVideoType": "MUSIC_VIDEO_TYPE_ATV",
                      "playlistItemData": { "videoId": "dQw4w9WgXcQ" }
                    }
                  },
                  {
                    "musicResponsiveListItemRenderer": {
                      "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Some Album" } ] } } }
                      ],
                      "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_123" } }
                    }
                  }
                ]
              }
            }
          ]
        }
        """.trimIndent()
    )
}
