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
        val lyricsPageStyle: String = "MODERN",
        val lyricsAutoHide: Boolean = false,
        val homeHorizontalLayout: Boolean = false,
        val homeEqualizerEnabled: Boolean = true,
        // Every entry of the "jukebox" SharedPreferences file (all AppSettings
        // switches + lyrics style), encoded "key" -> "<type>:<value>" with type
        // b/i/l/f/s. This is what makes a backup survive a reinstall: without
        // it, quality/DSP/ambient/preload settings silently reset to defaults
        // whenever the app is reinstalled (e.g. switching signing identity).
        val appPrefs: Map<String, String> = emptyMap(),
        val fontId: String = "system",
        // "pid,bg,card,icons,nav,pink,teal,yellow;..." per edited preset palette.
        val presetColors: String = "",
        val liquidEverywhere: Boolean = false,
        val liquidBlurDp: Float = 8f,
        val liquidTintAlpha: Float = 0.4f,
        // Per-surface glass toggles; defaults on so pre-upgrade backups
        // (keys absent) restore the old all-surfaces behaviour.
        val liquidPlayer: Boolean = true,
        val liquidMini: Boolean = true,
        val liquidNav: Boolean = true,
        val liquidMenus: Boolean = true,
        val eqStyle: String = "JUKEBOX",
        /** Podcast resume positions by videoId (cross-device sync via backup file). */
        val podcastProgress: Map<String, Long> = emptyMap(),
        val blockedSongs: List<BackupSong> = emptyList(),
        val dislikedIds: List<String> = emptyList(),
        // Encoded "browseId<TAB>name" per entry.
        val blockedArtists: List<String> = emptyList(),
        val extensionsJson: String = ""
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
                put("lyricsPageStyle", JsonPrimitive(settings.lyricsPageStyle))
                put("lyricsAutoHide", JsonPrimitive(settings.lyricsAutoHide))
                put("homeHorizontalLayout", JsonPrimitive(settings.homeHorizontalLayout))
                put("homeEqualizerEnabled", JsonPrimitive(settings.homeEqualizerEnabled))
                put("fontId", JsonPrimitive(settings.fontId))
                put("presetColors", JsonPrimitive(settings.presetColors))
                put("liquidEverywhere", JsonPrimitive(settings.liquidEverywhere))
                put("liquidBlurDp", JsonPrimitive(settings.liquidBlurDp.toDouble()))
                put("liquidTintAlpha", JsonPrimitive(settings.liquidTintAlpha.toDouble()))
                put("liquidPlayer", JsonPrimitive(settings.liquidPlayer))
                put("liquidMini", JsonPrimitive(settings.liquidMini))
                put("liquidNav", JsonPrimitive(settings.liquidNav))
                put("liquidMenus", JsonPrimitive(settings.liquidMenus))
                put("eqStyle", JsonPrimitive(settings.eqStyle))
                put("podcastProgress", buildJsonObject {
                    for ((k, v) in settings.podcastProgress) put(k, JsonPrimitive(v))
                })
                put("blockedSongs", buildJsonArray {
                    for (song in settings.blockedSongs) {
                        add(buildJsonObject {
                            put("v", JsonPrimitive(song.videoId))
                            put("t", JsonPrimitive(song.title))
                            put("a", JsonPrimitive(song.artist))
                            put("u", JsonPrimitive(song.thumb))
                            put("at", JsonPrimitive(song.addedAt))
                        })
                    }
                })
                put("dislikedIds", buildJsonArray {
                    for (id in settings.dislikedIds) add(JsonPrimitive(id))
                })
                put("blockedArtists", buildJsonArray {
                    for (a in settings.blockedArtists) add(JsonPrimitive(a))
                })
                put("extensionsJson", JsonPrimitive(settings.extensionsJson))
                put("appPrefs", buildJsonObject {
                    for ((k, v) in settings.appPrefs) put(k, JsonPrimitive(v))
                })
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
                lyricsPageStyle = str("lyricsPageStyle").ifBlank { "MODERN" },
                lyricsAutoHide =
                    s["lyricsAutoHide"]?.jsonPrimitive?.booleanOrNull ?: false,
                homeHorizontalLayout =
                    s["homeHorizontalLayout"]?.jsonPrimitive?.booleanOrNull ?: false,
                homeEqualizerEnabled =
                    s["homeEqualizerEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                appPrefs = s["appPrefs"]?.jsonObject
                    ?.mapValues { it.value.jsonPrimitive.contentOrNull.orEmpty() }
                    ?: emptyMap(),
                fontId = str("fontId").ifBlank { "system" },
                presetColors = str("presetColors"),
                liquidEverywhere =
                    s["liquidEverywhere"]?.jsonPrimitive?.booleanOrNull ?: false,
                liquidBlurDp =
                    s["liquidBlurDp"]?.jsonPrimitive?.contentOrNull?.toFloatOrNull() ?: 8f,
                liquidTintAlpha =
                    s["liquidTintAlpha"]?.jsonPrimitive?.contentOrNull?.toFloatOrNull() ?: 0.4f,
                liquidPlayer =
                    s["liquidPlayer"]?.jsonPrimitive?.booleanOrNull ?: true,
                liquidMini =
                    s["liquidMini"]?.jsonPrimitive?.booleanOrNull ?: true,
                liquidNav =
                    s["liquidNav"]?.jsonPrimitive?.booleanOrNull ?: true,
                liquidMenus =
                    s["liquidMenus"]?.jsonPrimitive?.booleanOrNull ?: true,
                eqStyle = s["eqStyle"]?.jsonPrimitive?.contentOrNull ?: "JUKEBOX",
                podcastProgress = s["podcastProgress"]?.jsonObject
                    ?.mapValues { it.value.jsonPrimitive.longOrNull ?: 0L }
                    ?.filterValues { it > 0L } ?: emptyMap(),
                blockedSongs = s["blockedSongs"]?.jsonArray.orEmpty().mapNotNull { el ->
                    val o = el.jsonObject
                    val vid = o["v"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (vid.isBlank()) null else BackupSong(
                        videoId = vid,
                        title = o["t"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        artist = o["a"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        thumb = o["u"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        addedAt = o["at"]?.jsonPrimitive?.longOrNull ?: 0L
                    )
                },
                dislikedIds = s["dislikedIds"]?.jsonArray
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    ?.filter { it.isNotBlank() } ?: emptyList(),
                blockedArtists = s["blockedArtists"]?.jsonArray
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
                extensionsJson = str("extensionsJson")
            )
        )
    } catch (_: Exception) {
        null
    }
}
