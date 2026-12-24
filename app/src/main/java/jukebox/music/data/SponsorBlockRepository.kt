package jukebox.music.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SponsorSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String
)

/**
 * SponsorBlock skip segments for a YouTube video.
 *
 * Uses the public, keyless API and caches each video's answer. Categories are
 * limited to the ones that interrupt music listening: sponsor reads, self
 * promos, interaction reminders, intros, outros and non-music sections.
 */
object SponsorBlockRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
    private const val API = "https://sponsor.ajay.app/api/skipSegments"
    private val CATEGORIES = listOf("sponsor", "selfpromo", "interaction", "intro", "outro", "music_offtopic")
    private val cache = ConcurrentHashMap<String, List<SponsorSegment>>()

    suspend fun segments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        cache[videoId]?.let { return@withContext it }
        val cats = URLEncoder.encode(CATEGORIES.joinToString(",", "[", "]") { "\"$it\"" }, "UTF-8")
        val req = Request.Builder()
            .url("$API?videoID=${URLEncoder.encode(videoId, "UTF-8")}&categories=$cats")
            .header("Accept", "application/json")
            .header("User-Agent", "Jukebox/2.1 (Android)")
            .build()
        // Only successful answers are cached: a transient failure cached as
        // "no segments" would stick for the whole process (invalidate() has
        // no callers). A successful empty answer (no submissions) IS cached.
        val list = runCatching {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                parse(resp.body?.string().orEmpty())
            }
        }.getOrNull() ?: return@withContext emptyList()
        cache[videoId] = list
        list
    }

    internal fun parse(body: String): List<SponsorSegment> {
        val root = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return root.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val category = (obj["category"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            if (category !in CATEGORIES) return@mapNotNull null
            val seg = obj["segment"] as? JsonArray ?: return@mapNotNull null
            val start = (seg.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val end = (seg.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            if (end <= start) return@mapNotNull null
            SponsorSegment(
                startMs = (start * 1000.0).toLong(),
                endMs = (end * 1000.0).toLong(),
                category = category
            )
        }.sortedBy { it.startMs }
    }

    fun invalidate() = cache.clear()
}
