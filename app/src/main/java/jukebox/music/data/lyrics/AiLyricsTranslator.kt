package jukebox.music.data.lyrics

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import jukebox.music.data.models.LyricsStyleStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.URLEncoder

/**
 * Echo-style AI lyric translation: your own API key, provider presets,
 * per-song cache. Own implementation following the same public APIs Echo
 * uses (OpenAI-compatible chat completions + DeepL REST) — no Echo code.
 *
 * Kilo's gateway needs no key (free models); OpenRouter/DeepL/Mistral/AI-ML
 * need a key from the user, stored only in the app's private prefs. Results
 * cache per song + language + mode under cacheDir/translations, so a song
 * translated once never costs a second request.
 */
object AiLyricsTranslator {

    data class Preset(
        val name: String,
        val url: String,
        val defaultModel: String,
        val requiresKey: Boolean,
        val deepL: Boolean = false
    )

    val PRESETS = listOf(
        Preset("Kilo", "https://api.kilo.ai/api/gateway/chat/completions", "kilo-auto/free", requiresKey = false),
        Preset("OpenRouter", "https://openrouter.ai/api/v1/chat/completions", "openrouter/free", requiresKey = true),
        Preset("Mistral", "https://api.mistral.ai/v1/chat/completions", "mistral-small-latest", requiresKey = true),
        Preset("AI/ML API", "https://api.aimlapi.com/v1/chat/completions", "", requiresKey = true),
        Preset("DeepL", "https://api-free.deepl.com/v2/translate", "", requiresKey = true, deepL = true)
    )

    data class Config(
        val provider: String,
        val apiKey: String,
        val model: String,
        val lang: String,
        val mode: String
    ) {
        val preset: Preset get() = PRESETS.firstOrNull { it.name == provider } ?: PRESETS[0]
        val configured: Boolean get() = !preset.requiresKey || apiKey.isNotBlank()
    }

    fun config(context: Context): Config = Config(
        provider = LyricsStyleStore.getAiProvider(context),
        apiKey = LyricsStyleStore.getAiKey(context),
        model = LyricsStyleStore.getAiModel(context),
        lang = LyricsStyleStore.getAiLang(context),
        mode = LyricsStyleStore.getAiMode(context)
    )

    fun isConfigured(config: Config): Boolean = config.configured

    private val http = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 90_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 90_000
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val LANG_NAMES = mapOf(
        "en" to "English", "hi" to "Hindi", "es" to "Spanish", "fr" to "French",
        "de" to "German", "it" to "Italian", "pt" to "Portuguese", "ru" to "Russian",
        "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese", "ar" to "Arabic",
        "tr" to "Turkish", "pl" to "Polish", "nl" to "Dutch", "id" to "Indonesian"
    )

    /**
     * Translates [lines] (aligned output), cache first. [cacheKey] is the
     * song identity (videoId or title|artist). Cancellation propagates.
     */
    suspend fun translateTexts(
        lines: List<String>,
        config: Config,
        cacheDir: File?,
        cacheKey: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            loadCache(cacheDir, cacheKey, config)?.let { return@runCatching it }
            val translated = if (config.preset.deepL) translateDeepL(lines, config)
            else translateChat(lines, config)
            saveCache(cacheDir, cacheKey, config, translated)
            translated
        }
    }

    /** Cached translations for this song/lang/mode, or null. No network. */
    fun loadCache(dir: File?, cacheKey: String, config: Config): List<String>? {
        val file = cacheFile(dir, cacheKey, config) ?: return null
        if (!file.isFile) return null
        return runCatching {
            val root = json.parseToJsonElement(file.readText()).jsonObject
            root["texts"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
        }.getOrNull()
    }

    private fun saveCache(dir: File?, cacheKey: String, config: Config, texts: List<String>) {
        val file = cacheFile(dir, cacheKey, config) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(buildJsonObject {
                put("lang", config.lang)
                put("mode", config.mode)
                put("texts", buildJsonArray { texts.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            }.toString())
        }
    }

    internal fun cacheFile(dir: File?, cacheKey: String, config: Config): File? {
        if (dir == null) return null
        val encoded = runCatching { URLEncoder.encode(cacheKey, "UTF-8") }.getOrNull() ?: return null
        val safe = if (encoded.length <= 100) encoded else encoded.take(100) + "_" + cacheKey.hashCode().toString(16)
        return File(dir, "${safe}_${config.lang}_${config.mode}_${config.model.hashCode().toString(16)}.json")
    }

    private suspend fun translateChat(lines: List<String>, config: Config): List<String> {
        val langName = LANG_NAMES[config.lang.lowercase()] ?: config.lang.uppercase()
        val modeGuide = if (config.mode == "Transcribed") {
            "Transcribe each line naturally into $langName as if sung in $langName, keeping a similar length and rhythm to the original."
        } else {
            "Translate each line faithfully and literally into $langName, preserving meaning line by line."
        }
        val system = "You translate song lyrics. $modeGuide " +
            "Reply ONLY with a JSON array of strings: exactly one translated string per input line, same order and count, no explanation, no fences."
        val model = config.model.ifBlank { config.preset.defaultModel }
        require(model.isNotBlank()) { "No model set for ${config.preset.name}" }
        val body = buildJsonObject {
            put("model", model)
            put("temperature", 0)
            put("messages", buildJsonArray {
                add(buildJsonObject { put("role", "system"); put("content", system) })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray { lines.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }.toString())
                })
            })
        }.toString()
        val response = http.post(config.preset.url) {
            contentType(ContentType.Application.Json)
            if (config.apiKey.isNotBlank()) {
                header("Authorization", "Bearer ${config.apiKey}")
            }
            setBody(body)
        }.bodyAsText()
        val content = runCatching {
            json.parseToJsonElement(response).jsonObject["choices"]?.jsonArray
                ?.firstOrNull()?.jsonObject?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: error("Unexpected AI response")
        parseChatContent(content, lines.size)?.let { return it }
        // Count mismatch or unparseable batch: fall back to one line per call.
        return lines.map { single ->
            val singleBody = buildJsonObject {
                put("model", model)
                put("temperature", 0)
                put("messages", buildJsonArray {
                    add(buildJsonObject { put("role", "system"); put("content", system) })
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(single)) }.toString())
                    })
                })
            }.toString()
            val singleResponse = http.post(config.preset.url) {
                contentType(ContentType.Application.Json)
                if (config.apiKey.isNotBlank()) {
                    header("Authorization", "Bearer ${config.apiKey}")
                }
                setBody(singleBody)
            }.bodyAsText()
            val singleContent = runCatching {
                json.parseToJsonElement(singleResponse).jsonObject["choices"]?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("message")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.contentOrNull
            }.getOrNull() ?: error("Unexpected AI response")
            // An unparseable reply must fail the whole batch (and cache
            // nothing) instead of caching the original line as its own
            // "translation" forever.
            parseChatContent(singleContent, 1)?.firstOrNull()
                ?: error("Unparseable translation response")
        }
    }

    private suspend fun translateDeepL(lines: List<String>, config: Config): List<String> {
        val target = config.lang.uppercase().replace("_", "-")
        val form = buildString {
            lines.forEachIndexed { i, line ->
                if (i > 0) append('&')
                append("text=").append(URLEncoder.encode(line, "UTF-8"))
            }
            append("&target_lang=").append(URLEncoder.encode(target, "UTF-8"))
        }
        val response = http.post(config.preset.url) {
            header("Authorization", "DeepL-Auth-Key ${config.apiKey}")
            header("Content-Type", "application/x-www-form-urlencoded")
            setBody(form)
        }.bodyAsText()
        val texts = runCatching {
            json.parseToJsonElement(response).jsonObject["translations"]?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
        }.getOrNull() ?: error("Unexpected DeepL response")
        require(texts.size == lines.size) { "DeepL returned ${texts.size} translations for ${lines.size} lines" }
        return texts
    }

    /**
     * Extracts the JSON string array from a chat reply. Tolerates code fences
     * and surrounding prose by taking the first `[...]` span. Null on any
     * mismatch — callers fall back per-line. Pure, so it is unit-testable.
     */
    internal fun parseChatContent(content: String, expected: Int): List<String>? {
        val cleaned = content.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        val parsed = runCatching { json.parseToJsonElement(cleaned.substring(start, end + 1)) as? JsonArray }
            .getOrNull() ?: return null
        val texts = parsed.mapNotNull { it.jsonPrimitive.contentOrNull }
        return texts.takeIf { it.size == expected }
    }
}
