package jukebox.music.data

import jukebox.music.data.auth.SYNC_COOLDOWN_MS
import jukebox.music.data.auth.syncDue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the account-sync row parser shared by playlists / liked albums /
 * subscriptions, and the 30-minute sync cooldown decision.
 */
class AccountSyncTest {

    private val repo = SearchRepository()

    @Test
    fun `shelf album row maps through its navigation endpoint`() {
        val rows = repo.parseLibraryRows(listOf(albumRow.jsonObject))
        assertEquals(1, rows.size)
        assertEquals("MPREb_album1", rows[0].browseId)
        assertEquals("Album X", rows[0].title)
        assertEquals("Artist Y", rows[0].subtitle)
        assertEquals("https://img.example/a.jpg", rows[0].thumbnailUrl)
    }

    @Test
    fun `two-row artist row maps plain title and last subtitle run`() {
        val rows = repo.parseLibraryRows(listOf(artistRow.jsonObject))
        assertEquals(1, rows.size)
        assertEquals("UC_artist1", rows[0].browseId)
        assertEquals("Artist Z", rows[0].title)
        assertEquals("1.2M subscribers", rows[0].subtitle)
    }

    @Test
    fun `playlist overlay id still wins for playlist rows`() {
        val rows = repo.parseLibraryRows(listOf(playlistRow.jsonObject))
        assertEquals(1, rows.size)
        assertEquals("PL123", rows[0].browseId)
        assertEquals("My Playlist", rows[0].title)
    }

    @Test
    fun `row without any id or with blank title is dropped`() {
        val rows = repo.parseLibraryRows(
            listOf(noIdRow.jsonObject, blankTitleRow.jsonObject)
        )
        assertTrue(rows.isEmpty())
    }

    @Test
    fun `never synced is always due`() {
        assertTrue(syncDue(0L, now = 1_000L, force = false))
    }

    @Test
    fun `inside the cooldown is not due unless forced`() {
        val last = 1_000_000L
        assertFalse(syncDue(last, now = last + 5 * 60_000L, force = false))
        assertTrue(syncDue(last, now = last + 5 * 60_000L, force = true))
    }

    @Test
    fun `past the cooldown is due again`() {
        val last = 1_000_000L
        assertTrue(syncDue(last, now = last + SYNC_COOLDOWN_MS + 1, force = false))
    }

    private val albumRow = Json.parseToJsonElement(
        """
        {
          "flexColumns": [
            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Album X" } ] } } },
            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Artist Y" } ] } } }
          ],
          "thumbnail": {
            "musicThumbnailRenderer": {
              "thumbnail": { "thumbnails": [ { "url": "https://img.example/a.jpg" } ] }
            }
          },
          "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_album1" } }
        }
        """.trimIndent()
    )

    private val artistRow = Json.parseToJsonElement(
        """
        {
          "title": "Artist Z",
          "subtitle": { "runs": [ { "text": "Artist" }, { "text": "1.2M subscribers" } ] },
          "thumbnailRenderer": {
            "musicThumbnailRenderer": {
              "thumbnail": { "thumbnails": [ { "url": "https://img.example/z.jpg" } ] }
            }
          },
          "navigationEndpoint": { "browseEndpoint": { "browseId": "UC_artist1" } }
        }
        """.trimIndent()
    )

    private val playlistRow = Json.parseToJsonElement(
        """
        {
          "flexColumns": [
            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "My Playlist" } ] } } },
            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "42 songs" } ] } } }
          ],
          "overlay": {
            "musicItemThumbnailOverlayRenderer": {
              "content": {
                "musicPlayButtonRenderer": {
                  "playNavigationEndpoint": {
                    "watchPlaylistEndpoint": { "playlistId": "PL123" }
                  }
                }
              }
            }
          }
        }
        """.trimIndent()
    )

    private val noIdRow = Json.parseToJsonElement(
        """{ "flexColumns": [ { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Ghost" } ] } } } ] }"""
    )

    private val blankTitleRow = Json.parseToJsonElement(
        """
        {
          "flexColumns": [
            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "" } ] } } }
          ],
          "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_blank" } }
        }
        """.trimIndent()
    )
}
