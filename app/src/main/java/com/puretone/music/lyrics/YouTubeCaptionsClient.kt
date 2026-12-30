package com.puretone.music.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class YouTubeCaptionCandidate(
    val videoId: String,
    val title: String,
    val channel: String,
    val languageCode: String,
    val languageName: String,
    val baseUrl: String,
)

/**
 * Fetches synced subtitles/captions from YouTube videos (via URL, video ID, or search query)
 * and converts YouTube's json3 timedtext format into standard/word-timed LRC lyrics.
 */
class YouTubeCaptionsClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val videoIdRegex = Regex("""(?:v=|youtu\.be/|embed/|shorts/|music\.youtube\.com/watch\?v=)([A-Za-z0-9_-]{11})""")
    private val bareIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val searchVideoIdRegex = Regex(""""videoId":"([A-Za-z0-9_-]{11})"""")
    private val captionTracksRegex = Regex(""""captionTracks":(\[.*?\])(?:,"audioTracks"|,"translationLanguages"|,"defaultAudioTrackIndex"|\})""")
    private val titleMetaRegex = Regex("""<title>(.*?)\s*-\s*YouTube</title>""")
    private val authorRegex = Regex(""""author":"([^"]+)"""")

    suspend fun searchCaptions(queryOrUrl: String): List<YouTubeCaptionCandidate> = withContext(Dispatchers.IO) {
        val trimmed = queryOrUrl.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val directId = extractVideoId(trimmed)
        if (directId != null) {
            return@withContext fetchTracksForVideo(directId)
        }

        // Search YouTube for matching video IDs and gather caption tracks from top candidates
        val videoIds = searchVideoIds(trimmed).take(4)
        val all = mutableListOf<YouTubeCaptionCandidate>()
        for (vid in videoIds) {
            all += fetchTracksForVideo(vid)
            if (all.size >= 8) break
        }
        all
    }

    suspend fun fetchAsLrc(baseUrl: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = if (baseUrl.contains("fmt=")) baseUrl else "$baseUrl&fmt=json3"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept-Language", "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                parseJson3ToLrc(body).ifBlank { null }
            }
        }.getOrNull()
    }

    private fun extractVideoId(input: String): String? {
        if (bareIdRegex.matches(input)) return input
        return videoIdRegex.find(input)?.groupValues?.getOrNull(1)
    }

    private fun searchVideoIds(query: String): List<String> = runCatching {
        val url = "https://www.youtube.com/results".toHttpUrl().newBuilder()
            .addQueryParameter("search_query", query)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept-Language", "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val html = resp.body?.string().orEmpty()
            searchVideoIdRegex.findAll(html).map { it.groupValues[1] }.distinct().take(6).toList()
        }
    }.getOrDefault(emptyList())

    private fun fetchTracksForVideo(videoId: String): List<YouTubeCaptionCandidate> = runCatching {
        val url = "https://www.youtube.com/watch?v=$videoId"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept-Language", "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val html = resp.body?.string().orEmpty()
            val videoTitle = titleMetaRegex.find(html)?.groupValues?.getOrNull(1)
                ?.unescapeHtml()?.trim().orEmpty().ifBlank { videoId }
            val channel = authorRegex.find(html)?.groupValues?.getOrNull(1)
                ?.unescapeJson().orEmpty().ifBlank { "YouTube" }
            val tracksMatch = captionTracksRegex.find(html)?.groupValues?.getOrNull(1) ?: return@use emptyList()
            val tracksArray = json.parseToJsonElement(tracksMatch).jsonArray

            tracksArray.mapNotNull { el ->
                val obj = el.jsonObject
                val baseUrl = obj["baseUrl"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val langCode = obj["languageCode"]?.jsonPrimitive?.content ?: "und"
                val langName = obj["name"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
                    ?: obj["name"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()
                        ?.jsonObject?.get("text")?.jsonPrimitive?.content
                    ?: langCode
                YouTubeCaptionCandidate(
                    videoId = videoId,
                    title = videoTitle,
                    channel = channel,
                    languageCode = langCode,
                    languageName = langName,
                    baseUrl = baseUrl.replace("\\u0026", "&"),
                )
            }.sortedBy { candidate ->
                when {
                    candidate.languageCode.startsWith("ko") -> 0
                    candidate.languageCode.startsWith("en") -> 1
                    candidate.languageCode.startsWith("ja") -> 2
                    else -> 3
                }
            }
        }
    }.getOrDefault(emptyList())

    /**
     * Pure JVM-testable converter from YouTube timedtext json3 format to LRC / Enhanced LRC.
     */
    fun parseJson3ToLrc(jsonString: String): String {
        val root = runCatching { json.parseToJsonElement(jsonString).jsonObject }.getOrNull() ?: return ""
        val events = root["events"]?.jsonArray ?: return ""
        val sb = StringBuilder()

        for (eventEl in events) {
            val ev = eventEl.jsonObject
            val startMs = ev["tStartMs"]?.jsonPrimitive?.longOrNull ?: continue
            val segs = ev["segs"]?.jsonArray ?: continue
            if (segs.isEmpty()) continue

            val hasOffsets = segs.any { it.jsonObject["tOffsetMs"]?.jsonPrimitive?.longOrNull != null }
            val plain = buildString {
                for (s in segs) {
                    val txt = s.jsonObject["utf8"]?.jsonPrimitive?.content.orEmpty()
                    append(txt)
                }
            }.replace('\n', ' ').trim()

            if (plain.isEmpty() || plain == "[Music]" || plain == "[음악]" || plain == "♪") continue

            sb.append(formatLrcLineTag(startMs))
            if (hasOffsets && segs.size > 1) {
                for (s in segs) {
                    val obj = s.jsonObject
                    val txt = obj["utf8"]?.jsonPrimitive?.content.orEmpty().replace('\n', ' ')
                    if (txt.isEmpty()) continue
                    val offset = obj["tOffsetMs"]?.jsonPrimitive?.longOrNull ?: 0L
                    sb.append(formatLrcWordTag((startMs + offset).coerceAtLeast(startMs)))
                    sb.append(txt)
                }
            } else {
                sb.append(plain)
            }
            sb.append('\n')
        }
        return sb.toString().trim()
    }

    private fun formatLrcLineTag(ms: Long): String {
        val min = ms / 60_000L
        val sec = (ms % 60_000L) / 1000L
        val cs = (ms % 1000L) / 10L
        return String.format("[%02d:%02d.%02d]", min, sec, cs)
    }

    private fun formatLrcWordTag(ms: Long): String {
        val min = ms / 60_000L
        val sec = (ms % 60_000L) / 1000L
        val cs = (ms % 1000L) / 10L
        return String.format("<%02d:%02d.%02d>", min, sec, cs)
    }

    private fun String.unescapeHtml(): String =
        replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")

    private fun String.unescapeJson(): String =
        replace("\\\"", "\"").replace("\\u0026", "&").replace("\\\\", "\\")

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
