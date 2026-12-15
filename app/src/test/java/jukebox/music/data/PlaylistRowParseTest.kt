package jukebox.music.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pins the two row shapes a playlist page returns.
 *
 * A regular YouTube upload inside a playlist — the kind a "Minecraft farms"
 * playlist is made of — has no watchEndpoint on the row and no play button
 * overlay. Its only video id lives in `playlistItemData`. Dropping those rows is
 * why a 63-track video playlist rendered as a single song while YouTube still
 * reported 63 tracks. The music-row case protects the normal shape from the
 * same fallback.
 */
class PlaylistRowParseTest {

    private val repo = SearchRepository()

    @Test
    fun `a video row with only playlistItemData keeps its id`() {
        val song = repo.mapSearchItem(videoRow)
        assertNotNull(song)
        assertEquals("hVeSHFqjNCg", song!!.videoId)
        assertEquals("Minecraft Easy Automatic String + Emerald Farm", song.title)
        assertEquals("hVeSHFqjNCg", song.thumbnailUrl.substringAfter("/vi/").substringBefore('/'))
        assertEquals("CAE%3D", song.setVideoId)
    }

    @Test
    fun `a music row still resolves through its overlay`() {
        val song = repo.mapSearchItem(musicRow)
        assertNotNull(song)
        assertEquals("dQw4w9WgXcQ", song!!.videoId)
        assertEquals("Never Gonna Give You Up", song.title)
    }

    @Test
    fun `a browse only row stays a navigation result rather than a song`() {
        val browseOnly = Json.parseToJsonElement(
            """
            {
              "flexColumns": [
                {
                  "musicResponsiveListItemFlexColumnRenderer": {
                    "text": { "runs": [ { "text": "Some Album" } ] }
                  }
                }
              ],
              "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_123" } }
            }
            """.trimIndent()
        ).jsonObject
        val row = repo.mapSearchItem(browseOnly)
        assertNull(row?.videoId?.takeIf { it.isNotBlank() })
        assertEquals("MPREb_123", row?.browseId)
    }

    private val videoRow = Json.parseToJsonElement(
        """
        {
          "flexColumns": [
            {
              "musicResponsiveListItemFlexColumnRenderer": {
                "text": {
                  "runs": [
                    { "text": "Minecraft Easy Automatic String + Emerald Farm" }
                  ]
                }
              }
            },
            {
              "musicResponsiveListItemFlexColumnRenderer": {
                "text": { "runs": [ { "text": "Shulkercraft" } ] }
              }
            }
          ],
          "thumbnail": {
            "musicThumbnailRenderer": {
              "thumbnail": {
                "thumbnails": [
                  {
                    "url": "https://i.ytimg.com/vi/hVeSHFqjNCg/hqdefault.jpg?sqp=-oaymwE",
                    "width": 480,
                    "height": 360
                  }
                ]
              }
            }
          },
          "playlistItemData": {
            "videoId": "hVeSHFqjNCg",
            "playlistSetVideoId": "CAE%3D"
          },
          "navigationEndpoint": {
            "addToToastAction": {
              "item": {
                "notificationTextRenderer": {
                  "successResponseText": { "runs": [ { "text": "Added to playlist" } ] }
                }
              }
            }
          }
        }
        """.trimIndent()
    ).jsonObject

    private val musicRow = Json.parseToJsonElement(
        """
        {
          "flexColumns": [
            {
              "musicResponsiveListItemFlexColumnRenderer": {
                "text": { "runs": [ { "text": "Never Gonna Give You Up" } ] }
              }
            },
            {
              "musicResponsiveListItemFlexColumnRenderer": {
                "text": { "runs": [ { "text": "Rick Astley" } ] }
              }
            }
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
        """.trimIndent()
    ).jsonObject
}
