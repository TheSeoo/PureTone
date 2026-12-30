package com.puretone.music.lyrics

import android.content.Context
import com.puretone.music.data.db.CachedLyricsEntity
import com.puretone.music.data.db.LyricsCacheDao
import com.puretone.music.data.model.Track
import com.puretone.music.data.prefs.LyricsSourceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LyricsRepository(
    private val context: Context,
    private val lyricsCacheDao: LyricsCacheDao,
    private val lrcLibClient: LrcLibClient = LrcLibClient(),
    private val youtubeClient: YouTubeCaptionsClient = YouTubeCaptionsClient(),
) {
    fun cacheKeyFor(track: Track): String {
        val durSec = (track.durationMs / 1000L).toInt()
        return "${track.title.trim().lowercase()}|${track.artist.trim().lowercase()}|$durSec"
    }

    suspend fun loadLyrics(
        track: Track,
        allowOnlineFallback: Boolean,
        sourceMode: LyricsSourceMode = LyricsSourceMode.AUTO,
    ): ParsedLyrics = withContext(Dispatchers.IO) {
        val key = cacheKeyFor(track)
        val cached = lyricsCacheDao.getByKey(key)
        val savedOffset = cached?.offsetMs ?: 0L

        if (sourceMode == LyricsSourceMode.AUTO &&
            cached != null &&
            (cached.source == LyricsSource.MANUAL.name || cached.source == LyricsSource.YOUTUBE_CAPTIONS.name)
        ) {
            val raw = cached.syncedLyrics?.takeIf { it.isNotBlank() } ?: cached.plainLyrics.orEmpty()
            if (raw.isNotBlank()) {
                val src = runCatching { LyricsSource.valueOf(cached.source) }.getOrDefault(LyricsSource.MANUAL)
                return@withContext LyricsParser.parse(raw, src, savedOffset, track.durationMs)
            }
        }

        if (sourceMode == LyricsSourceMode.LRCLIB_PREFERRED) {
            // Try cache (LRCLIB/MANUAL) -> Online LRCLIB -> fallback to Embedded/Sidecar
            if (cached != null) {
                val raw = cached.syncedLyrics?.takeIf { it.isNotBlank() } ?: cached.plainLyrics.orEmpty()
                if (raw.isNotBlank()) {
                    val src = runCatching { LyricsSource.valueOf(cached.source) }.getOrDefault(LyricsSource.LRCLIB_CACHE)
                    return@withContext LyricsParser.parse(raw, src, cached.offsetMs, track.durationMs)
                }
            }
            fetchFromLrcLib(track, key, savedOffset)?.let { return@withContext it }
            readLocalLyrics(track, savedOffset)?.let { return@withContext it }
            return@withContext ParsedLyrics(emptyList(), isSynced = false, isWordSynced = false, source = LyricsSource.NONE)
        }

        // AUTO or EMBEDDED_ONLY: read local tags & .lrc first
        readLocalLyrics(track, savedOffset)?.let { return@withContext it }

        if (sourceMode == LyricsSourceMode.EMBEDDED_ONLY) {
            return@withContext ParsedLyrics(emptyList(), isSynced = false, isWordSynced = false, source = LyricsSource.NONE)
        }

        // AUTO: check cached LRCLIB -> online LRCLIB fallback
        if (cached != null) {
            val raw = cached.syncedLyrics?.takeIf { it.isNotBlank() } ?: cached.plainLyrics.orEmpty()
            if (raw.isNotBlank()) {
                return@withContext LyricsParser.parse(raw, LyricsSource.LRCLIB_CACHE, cached.offsetMs, track.durationMs)
            }
        }

        if (allowOnlineFallback) {
            fetchFromLrcLib(track, key, savedOffset)?.let { return@withContext it }
        }

        ParsedLyrics(emptyList(), isSynced = false, isWordSynced = false, source = LyricsSource.NONE)
    }

    private fun readLocalLyrics(track: Track, savedOffset: Long): ParsedLyrics? {
        val embedded = EmbeddedLyricsReader.readEmbedded(context, track.contentUri)
        if (!embedded.isNullOrBlank()) {
            return LyricsParser.parse(embedded, LyricsSource.EMBEDDED, savedOffset, track.durationMs)
        }
        val sidecar = EmbeddedLyricsReader.readSidecarLrc(track.filePath)
        if (!sidecar.isNullOrBlank()) {
            return LyricsParser.parse(sidecar, LyricsSource.SIDECAR_LRC, savedOffset, track.durationMs)
        }
        return null
    }

    private suspend fun fetchFromLrcLib(track: Track, key: String, savedOffset: Long): ParsedLyrics? {
        val durationSec = (track.durationMs / 1000L).toInt()
        val exact = lrcLibClient.getExact(
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationSec = durationSec,
        )
        val best = exact?.takeIf { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }
            ?: lrcLibClient.search("${track.title} ${track.artist}").firstOrNull {
                !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank()
            } ?: return null

        lyricsCacheDao.upsert(
            CachedLyricsEntity(
                cacheKey = key,
                syncedLyrics = best.syncedLyrics,
                plainLyrics = best.plainLyrics,
                source = LyricsSource.LRCLIB_ONLINE.name,
                offsetMs = savedOffset,
            )
        )
        val raw = best.syncedLyrics?.takeIf { it.isNotBlank() } ?: best.plainLyrics.orEmpty()
        return LyricsParser.parse(raw, LyricsSource.LRCLIB_ONLINE, savedOffset, track.durationMs)
    }

    suspend fun searchOnline(query: String): List<LrcLibResponse> = lrcLibClient.search(query)

    suspend fun searchYouTubeCaptions(queryOrUrl: String): List<YouTubeCaptionCandidate> =
        youtubeClient.searchCaptions(queryOrUrl)

    suspend fun fetchAndSaveYouTubeCaption(track: Track, candidate: YouTubeCaptionCandidate): ParsedLyrics? =
        withContext(Dispatchers.IO) {
            val lrc = youtubeClient.fetchAsLrc(candidate.baseUrl) ?: return@withContext null
            val key = cacheKeyFor(track)
            lyricsCacheDao.upsert(
                CachedLyricsEntity(
                    cacheKey = key,
                    syncedLyrics = lrc,
                    plainLyrics = null,
                    source = LyricsSource.YOUTUBE_CAPTIONS.name,
                    offsetMs = 0L,
                )
            )
            LyricsParser.parse(lrc, LyricsSource.YOUTUBE_CAPTIONS, 0L, track.durationMs)
        }

    suspend fun saveManualSelection(track: Track, result: LrcLibResponse): ParsedLyrics = withContext(Dispatchers.IO) {
        val key = cacheKeyFor(track)
        lyricsCacheDao.upsert(
            CachedLyricsEntity(
                cacheKey = key,
                syncedLyrics = result.syncedLyrics,
                plainLyrics = result.plainLyrics,
                source = LyricsSource.MANUAL.name,
                offsetMs = 0L,
            )
        )
        val raw = result.syncedLyrics?.takeIf { it.isNotBlank() } ?: result.plainLyrics.orEmpty()
        LyricsParser.parse(raw, LyricsSource.MANUAL, 0L, track.durationMs)
    }

    suspend fun updateOffset(track: Track, offsetMs: Long) = withContext(Dispatchers.IO) {
        val key = cacheKeyFor(track)
        val existing = lyricsCacheDao.getByKey(key)
        if (existing != null) {
            lyricsCacheDao.updateOffset(key, offsetMs)
        } else {
            lyricsCacheDao.upsert(
                CachedLyricsEntity(
                    cacheKey = key,
                    syncedLyrics = null,
                    plainLyrics = null,
                    source = LyricsSource.EMBEDDED.name,
                    offsetMs = offsetMs,
                )
            )
        }
    }

    suspend fun promoteLocalLyricsAfterEmbed(track: Track, preservedOffsetMs: Long): ParsedLyrics =
        withContext(Dispatchers.IO) {
            val key = cacheKeyFor(track)
            lyricsCacheDao.upsert(
                CachedLyricsEntity(
                    cacheKey = key,
                    syncedLyrics = null,
                    plainLyrics = null,
                    source = LyricsSource.EMBEDDED.name,
                    offsetMs = preservedOffsetMs,
                )
            )
            readLocalLyrics(track, preservedOffsetMs)
                ?: ParsedLyrics(emptyList(), isSynced = false, isWordSynced = false, source = LyricsSource.NONE)
        }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        lyricsCacheDao.clearAll()
    }
}
