package jukebox.music.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Full-app backup: playlists + songs + every personalization setting, one JSON
 * file through the system picker. No accounts, no servers.
 *
 * Pure kotlinx.serialization.json DOM — no compiler plugin, no Android APIs —
 * so export/import round-trips in a plain JVM unit test.
 *
 * Excluded deliberately: the Downloaded system mirror (rebuilds from the
 * download index), on-device songs (paths don't restore), caches.
 */
object BackupManager {
    const val VERSION = 1

    data class BackupSong(
        val videoId: String,
        val title: String,
        val artist: String,
        val thumb: String,
        val addedAt: Long
    )

    data class BackupPlaylist(
        val name: String,
        val songs: List<BackupSong>
    )

    /** Custom palette as 7 ARGB ints in VoxCustom constructor order. */
    data class BackupSettings(
        val genres: String = "",
        val artists: String = "",
        val themeMode: String = "system",
        val paletteId: String = "classic",
        val customColors: List<Int> = emptyList(),
        val tabOrder: String = "",
        val homeShow: Boolean = true,
        val homeVisibility: String = "",
        val wifiOnly: Boolean = false,
        val playerBackground: String = "APPLE_MUSIC",
        val playerButtons: String = "DEFAULT",
        val playerSlider: String = "WAVY",
        val miniPlayerStyle: String = "DEFAULT",
        val hideVolumeSlider: Boolean = false,
        val appleMusicInspired: Boolean = true,
        val swipeToChangeSong: Boolean = true,
        val playerNothingStyle: Boolean = false,
        val playerLayout: String = "CLASSIC",
        val vinylSpeed: String = "SLOW",
        val vinylTonearm: Boolean = true,
        val cassetteColor: String = "BLACK",
        val lyricsPageStyle: String = "MODERN",
        val lyricsAutoHide: Boolean = true
    )

    data class Backup(
        val playlists: List<BackupPlaylist>,
        val settings: BackupSettings
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun export(playlists: List<BackupPlaylist>, settings: BackupSettings): String =
        buildJsonObject {
            put("version", JsonPrimitive(VERSION))
            put("playlists", buildJsonArray {
                for (p in playlists) {
                    add(buildJsonObject {
                        put("name", JsonPrimitive(p.name))
                        put("songs", buildJsonArray {
                            for (s in p.songs) {
                                add(buildJsonObject {
                                    put("v", JsonPrimitive(s.videoId))
                                    put("t", JsonPrimitive(s.title))
                                    put("a", JsonPrimitive(s.artist))
                                    put("u", JsonPrimitive(s.thumb))
                                    put("at", JsonPrimitive(s.addedAt))
                                })
                            }
                        })
                    })
                }
            })
            put("settings", buildJsonObject {
                put("genres", JsonPrimitive(settings.genres))
                put("artists", JsonPrimitive(settings.artists))
                put("themeMode", JsonPrimitive(settings.themeMode))
                put("paletteId", JsonPrimitive(settings.paletteId))
                put("customColors", buildJsonArray {
                    for (c in settings.customColors) add(JsonPrimitive(c))
                })
                put("tabOrder", JsonPrimitive(settings.tabOrder))
                put("homeShow", JsonPrimitive(settings.homeShow))
                put("homeVisibility", JsonPrimitive(settings.homeVisibility))
                put("wifiOnly", JsonPrimitive(settings.wifiOnly))
                put("playerBackground", JsonPrimitive(settings.playerBackground))
                put("playerButtons", JsonPrimitive(settings.playerButtons))
                put("playerSlider", JsonPrimitive(settings.playerSlider))
                put("miniPlayerStyle", JsonPrimitive(settings.miniPlayerStyle))
                put("hideVolumeSlider", JsonPrimitive(settings.hideVolumeSlider))
                put("appleMusicInspired", JsonPrimitive(settings.appleMusicInspired))
                put("swipeToChangeSong", JsonPrimitive(settings.swipeToChangeSong))
                put("playerNothingStyle", JsonPrimitive(settings.playerNothingStyle))
                put("playerLayout", JsonPrimitive(settings.playerLayout))
                put("vinylSpeed", JsonPrimitive(settings.vinylSpeed))
                put("vinylTonearm", JsonPrimitive(settings.vinylTonearm))
                put("cassetteColor", JsonPrimitive(settings.cassetteColor))
                put("lyricsPageStyle", JsonPrimitive(settings.lyricsPageStyle))
                put("lyricsAutoHide", JsonPrimitive(settings.lyricsAutoHide))
            })
        }.toString()

    /** Null on malformed input — callers toast, never half-restore. */
    fun import(text: String): Backup? = try {
        val root = json.parseToJsonElement(text).jsonObject
        if (root["version"]?.jsonPrimitive?.intOrNull != VERSION) return null
        val playlists = root["playlists"]?.jsonArray.orEmpty().map { entry ->
            val o = entry.jsonObject
            BackupPlaylist(
                name = o["name"]?.jsonPrimitive?.contentOrNull ?: return null,
                songs = o["songs"]?.jsonArray.orEmpty().map { s ->
                    val so = s.jsonObject
                    BackupSong(
                        videoId = so["v"]?.jsonPrimitive?.contentOrNull ?: return null,
                        title = so["t"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        artist = so["a"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        thumb = so["u"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        addedAt = so["at"]?.jsonPrimitive?.longOrNull ?: 0L
                    )
                }
            )
        }
        val s = root["settings"]?.jsonObject ?: JsonObject(emptyMap())
        fun str(key: String) = s[key]?.jsonPrimitive?.contentOrNull.orEmpty()
        Backup(
            playlists,
            BackupSettings(
                genres = str("genres"),
                artists = str("artists"),
                themeMode = str("themeMode").ifBlank { "system" },
                paletteId = str("paletteId").ifBlank { "classic" },
                customColors = s["customColors"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty(),
                tabOrder = str("tabOrder"),
                homeShow = s["homeShow"]?.jsonPrimitive?.booleanOrNull ?: true,
                homeVisibility = str("homeVisibility"),
                wifiOnly = s["wifiOnly"]?.jsonPrimitive?.booleanOrNull ?: false,
                playerBackground = str("playerBackground").ifBlank { "APPLE_MUSIC" },
                playerButtons = str("playerButtons").ifBlank { "DEFAULT" },
                playerSlider = str("playerSlider").ifBlank { "WAVY" },
                miniPlayerStyle = str("miniPlayerStyle").ifBlank { "DEFAULT" },
                hideVolumeSlider =
                    s["hideVolumeSlider"]?.jsonPrimitive?.booleanOrNull ?: false,
                appleMusicInspired =
                    s["appleMusicInspired"]?.jsonPrimitive?.booleanOrNull ?: true,
                swipeToChangeSong =
                    s["swipeToChangeSong"]?.jsonPrimitive?.booleanOrNull ?: true,
                playerNothingStyle =
                    s["playerNothingStyle"]?.jsonPrimitive?.booleanOrNull ?: false,
                playerLayout = str("playerLayout").ifBlank { "CLASSIC" },
                vinylSpeed = str("vinylSpeed").ifBlank { "SLOW" },
                vinylTonearm =
                    s["vinylTonearm"]?.jsonPrimitive?.booleanOrNull ?: true,
                cassetteColor = str("cassetteColor").ifBlank { "BLACK" },
                lyricsPageStyle = str("lyricsPageStyle").ifBlank { "MODERN" },
                lyricsAutoHide =
                    s["lyricsAutoHide"]?.jsonPrimitive?.booleanOrNull ?: true
            )
        )
    } catch (_: Exception) {
        null
    }
}
