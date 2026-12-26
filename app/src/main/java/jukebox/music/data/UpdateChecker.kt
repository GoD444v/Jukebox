package jukebox.music.data

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** One titled group of release-note bullets. */
data class ChangelogSection(val title: String, val items: List<String>)

/** A release with everything the update UI needs. */
data class ReleaseInfo(
    val version: String,
    val isBeta: Boolean,
    val apkUrl: String,
    val fileSize: String,
    val releaseDate: String,
    val changelog: List<ChangelogSection>,
    val description: String?,
    val imageUrl: String?,
    val releaseUrl: String
)

/** Release notes for the version the user just installed. */
data class WhatsNewInfo(
    val version: String,
    val changelog: List<ChangelogSection>,
    val description: String?,
    val imageUrl: String?,
    val releaseUrl: String
)

/** The outcome of an update check. */
sealed class UpdateResult {
    data class UpToDate(val currentVersion: String) : UpdateResult()

    data class UpdateAvailable(
        val latestVersion: String,
        val apkUrl: String,
        val fileSize: String,
        val releaseDate: String = "",
        val changelog: List<ChangelogSection> = emptyList(),
        val description: String? = null,
        val imageUrl: String? = null,
        val releaseUrl: String = "",
        val isBeta: Boolean = false
    ) : UpdateResult()

    data class Error(val message: String) : UpdateResult()
}

private data class ParsedChangelog(
    val description: String?,
    val imageUrl: String?,
    val sections: List<ChangelogSection>
)

/**
 * Checks the GitHub releases of GoD444v/Jukebox for a newer build.
 *
 * Mirrors Echo's update model: the app never downloads the APK from here. It
 * reports that an update exists, shows the release notes, and hands the user
 * to the ad-supported website. GitHub Releases stays the single source of
 * truth, and the website resolves the real APK from the same API.
 *
 * Release notes come from one of three places, in order:
 * 1. A `changelog.json` asset attached to the release.
 * 2. `https://github.com/<repo>/releases/download/<tag>/changelog.json`.
 * 3. The release body, parsed as Markdown.
 */
object UpdateChecker {
    private const val REPO = "GoD444v/Jukebox"
    private const val RELEASES_URL = "https://api.github.com/repos/$REPO/releases?per_page=30"
    private const val CHANGELOG_BASE = "https://github.com/$REPO/releases/download"

    private val json = Json { ignoreUnknownKeys = true }

    private val http = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 8_000
        }
    }

    /**
     * Checks the newest release against the installed version.
     *
     * @param includeBeta when true, pre-releases are eligible. Stable checks
     * skip them so a beta tag can never be offered to a stable-only user.
     */
    suspend fun check(context: Context, includeBeta: Boolean = false): UpdateResult {
        val current = installedVersion(context)
        return try {
            val release = fetchRelease(includeBeta)
                ?: return UpdateResult.Error(
                    if (includeBeta) "No release published yet"
                    else "No stable release published yet"
                )
            if (!isNewerVersion(release.version, current)) {
                UpdateResult.UpToDate(current)
            } else {
                UpdateResult.UpdateAvailable(
                    latestVersion = release.version,
                    apkUrl = release.apkUrl,
                    fileSize = release.fileSize,
                    releaseDate = release.releaseDate,
                    changelog = release.changelog,
                    description = release.description,
                    imageUrl = release.imageUrl,
                    releaseUrl = release.releaseUrl,
                    isBeta = release.isBeta
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            UpdateResult.Error("Could not check for updates. Try again.")
        }
    }

    /** Newest release, for the Settings "What's New" card. Never throws. */
    suspend fun fetchLatestRelease(includeBeta: Boolean = false): ReleaseInfo? =
        try {
            fetchRelease(includeBeta)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    /**
     * Finds the release matching the installed version and returns its notes.
     * Returns null while the release is still being published or the network
     * is unavailable, so the caller can retry on the next launch.
     */
    suspend fun fetchWhatsNew(currentVersion: String): WhatsNewInfo? = withContext(Dispatchers.IO) {
        try {
            val cleanCurrent = normalizeVersion(currentVersion)
            val release = fetchReleases().firstOrNull {
                normalizeVersion(it.string("tag_name").orEmpty()) == cleanCurrent
            } ?: return@withContext null

            val tag = release.string("tag_name").orEmpty()
            val assets = release["assets"] as? JsonArray ?: JsonArray(emptyList())
            val parsed = fetchChangelog(tag, assets)
                ?: parseMarkdown(release.string("body").orEmpty())
                ?: return@withContext null

            WhatsNewInfo(
                version = tag,
                changelog = parsed.sections,
                description = parsed.description,
                imageUrl = parsed.imageUrl,
                releaseUrl = release.string("html_url").orEmpty()
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    private suspend fun fetchRelease(includeBeta: Boolean): ReleaseInfo? =
        withContext(Dispatchers.IO) {
            val release = fetchReleases().firstOrNull { candidate ->
                if (candidate.boolean("draft") == true) return@firstOrNull false
                includeBeta || !isPreRelease(candidate)
            } ?: return@withContext null

            val tag = release.string("tag_name")?.trim().orEmpty()
            if (tag.isBlank()) return@withContext null

            val assets = release["assets"] as? JsonArray ?: JsonArray(emptyList())
            val apk = assets.asSequence()
                .mapNotNull { it as? JsonObject }
                .firstOrNull { asset ->
                    val name = asset.string("name").orEmpty()
                    name.endsWith(".apk", ignoreCase = true) &&
                        !name.contains("debug", ignoreCase = true)
                } ?: return@withContext null

            val apkUrl = apk.string("browser_download_url").orEmpty()
            if (apkUrl.isBlank()) return@withContext null

            val parsed = fetchChangelog(tag, assets)
                ?: parseMarkdown(release.string("body").orEmpty())

            ReleaseInfo(
                version = tag,
                isBeta = isPreRelease(release),
                apkUrl = apkUrl,
                fileSize = apk.long("size")?.let {
                    String.format(Locale.US, "%.1f MB", it / (1024.0 * 1024.0))
                }.orEmpty(),
                releaseDate = formatReleaseDate(release.string("published_at").orEmpty()),
                changelog = parsed?.sections.orEmpty(),
                description = parsed?.description,
                imageUrl = parsed?.imageUrl,
                releaseUrl = release.string("html_url").orEmpty()
            )
        }

    private suspend fun fetchReleases(): List<JsonObject> {
        val body = http.get(RELEASES_URL) {
            header("Accept", "application/vnd.github+json")
            header("User-Agent", "Jukebox-Android")
        }.bodyAsText()
        return (json.parseToJsonElement(body) as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            .orEmpty()
    }

    /**
     * Reads the structured changelog asset when it exists, then falls back to
     * the conventional release-download URL. A 404 here is normal for releases
     * that only carry an APK, so it quietly returns null.
     */
    private suspend fun fetchChangelog(tag: String, assets: JsonArray): ParsedChangelog? {
        val asset = assets.asSequence()
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it.string("name").equals("changelog.json", ignoreCase = true) }
        val url = asset?.string("browser_download_url")?.takeIf { it.isNotBlank() }
            ?: "$CHANGELOG_BASE/$tag/changelog.json"

        return try {
            val body = http.get(url) {
                header("Accept", "application/json")
                header("User-Agent", "Jukebox-Android")
            }.bodyAsText()
            parseChangelogJson(body)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    private fun parseChangelogJson(text: String): ParsedChangelog? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return null
        val description = root.string("description")?.trim()?.takeIf { it.isNotEmpty() }
        val imageUrl = root.string("image")?.trim()?.takeIf { it.isNotEmpty() }
        val sections = (root["changelog"] as? JsonArray)?.mapNotNull { element ->
            val section = element as? JsonObject ?: return@mapNotNull null
            val title = section.string("title").orEmpty().trim()
            val items = (section["items"] as? JsonArray)?.mapNotNull { item ->
                (item as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            }.orEmpty()
            if (title.isEmpty() && items.isEmpty()) null else ChangelogSection(title, items)
        }.orEmpty()

        if (description == null && sections.isEmpty()) return null
        return ParsedChangelog(description, imageUrl, sections)
    }

    /** Strips inline Markdown so raw `code`, **bold**, links and \[escapes\] never reach the UI. */
    private fun cleanInline(text: String): String =
        text.replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), "")
            .replace(Regex("\\[([^\\]]+)\\]\\([^)]*\\)"), "$1")
            .replace("\\[", "[")
            .replace("\\]", "]")
            .replace("\\*", "*")
            .replace("**", "")
            .replace("`", "")
            .trim()

    /** Minimal Markdown release-note parser: headings, bullets, intro text. */
    private fun parseMarkdown(body: String): ParsedChangelog? {
        val imageRegex = Regex("!\\[[^\\]]*\\]\\((https?://[^)\\s]+)\\)")
        val imageUrl = imageRegex.find(body)?.groupValues?.getOrNull(1)
        val cleaned = body.replace(imageRegex, "").trim()
        if (cleaned.isBlank()) return null

        val sections = mutableListOf<ChangelogSection>()
        val intro = mutableListOf<String>()
        val boldHeading = Regex("^\\*\\*.+\\*\\*:?$")
        var title: String? = null
        var items = mutableListOf<String>()

        fun flush() {
            if (title != null || items.isNotEmpty()) {
                sections += ChangelogSection(title.orEmpty(), items.toList())
                title = null
                items = mutableListOf()
            }
        }

        cleaned.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix(">").trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("# ") || line.startsWith("## ") || line.startsWith("### ") -> {
                    flush()
                    title = cleanInline(line.trimStart('#').trim())
                }
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                    items += cleanInline(line.drop(2).trim())
                }
                boldHeading.matches(line) -> {
                    flush()
                    title = cleanInline(line.removeSurrounding("**").removeSuffix(":").trim())
                }
                title != null || items.isNotEmpty() -> items += cleanInline(line)
                else -> intro += cleanInline(line)
            }
        }
        flush()

        val description = intro.joinToString(" ").trim().takeIf { it.isNotEmpty() }
        if (description == null && sections.isEmpty()) return null
        return ParsedChangelog(description, imageUrl, sections)
    }

    private fun installedVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    /**
     * Pre-release detection is belt-and-braces: the API flag is authoritative,
     * but a `b` tag prefix or a semver suffix still marks a beta when the
     * publisher forgets the checkbox. Stable checks must never offer one.
     */
    private fun isPreRelease(release: JsonObject): Boolean {
        val tag = release.string("tag_name").orEmpty().trim()
        return release.boolean("prerelease") == true ||
            tag.startsWith("b", ignoreCase = true) ||
            Regex("(?:^|[-_.])(alpha|beta|rc|pre)", RegexOption.IGNORE_CASE)
                .containsMatchIn(tag)
    }

    private fun normalizeVersion(value: String): String =
        value.trim()
            .removePrefix("v")
            .removePrefix("V")
            .removePrefix("b")
            .removePrefix("B")
            .trim()

    private fun formatReleaseDate(iso: String): String {
        val day = iso.take(10)
        if (day.length != 10) return ""
        return runCatching {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val formatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
            parser.parse(day)?.let { formatter.format(it) } ?: day
        }.getOrDefault(day)
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.boolean(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
}
