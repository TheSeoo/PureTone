package com.puretone.music.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
data class LrcLibResponse(
    val id: Long = 0,
    val trackName: String = "",
    val artistName: String = "",
    val albumName: String = "",
    val duration: Double = 0.0,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
)

class LrcLibClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun getExact(
        title: String,
        artist: String,
        album: String,
        durationSec: Int,
    ): LrcLibResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title)
                .addQueryParameter("artist_name", artist)
                .apply { if (album.isNotBlank() && album != "<unknown>" && album != "Unknown album" && album != "알 수 없는 앨범") addQueryParameter("album_name", album) }
                .apply { if (durationSec > 0) addQueryParameter("duration", durationSec.toString()) }
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PureTone/1.0.0 (Android Hi-Fi Music Player)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                json.decodeFromString<LrcLibResponse>(body)
            }
        }.getOrNull()
    }

    suspend fun search(query: String): List<LrcLibResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", query.trim())
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PureTone/1.0.0 (Android Hi-Fi Music Player)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                json.decodeFromString<List<LrcLibResponse>>(body)
            }
        }.getOrDefault(emptyList())
    }
}
