package com.puretone.music.lyrics

import com.hchen.superlyricapi.Publisher
import com.hchen.superlyricapi.SuperLyric
import com.hchen.superlyricapi.model.Line
import com.hchen.superlyricapi.model.Lyric
import com.hchen.superlyricapi.model.Word
import com.puretone.music.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class SuperLyricStatus(
    val available: Boolean = false,
    val serverApiVersion: Int = 0,
    val lastResult: String = "IDLE",
)

/**
 * Native publisher bridge for HChenX/SuperLyric (v4 Binder API + legacy 3.x compatibility).
 * Safe on unrooted devices or devices without SuperLyric installed.
 */
object SuperLyricBridge {
    private val _status = MutableStateFlow(SuperLyricStatus())
    val status: StateFlow<SuperLyricStatus> = _status.asStateFlow()

    fun refreshAvailability() {
        val available = runCatching { SuperLyric.isAvailable() }.getOrDefault(false)
        val version = if (available) runCatching { SuperLyric.serverApiVersion() }.getOrDefault(0) else 0
        _status.value = _status.value.copy(available = available, serverApiVersion = version)
    }

    suspend fun publish(track: Track, parsed: ParsedLyrics, actualDurationMs: Long) {
        val doc = buildSuperLyricDocument(
            trackId = track.id.toString(),
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = actualDurationMs,
            parsed = parsed,
        )
        if (doc == null) {
            clear()
            return
        }

        withContext(Dispatchers.IO) {
            val available = runCatching { SuperLyric.isAvailable() }.getOrDefault(false)
            val version = if (available) runCatching { SuperLyric.serverApiVersion() }.getOrDefault(0) else 0
            if (!available) {
                _status.value = SuperLyricStatus(
                    available = false,
                    serverApiVersion = 0,
                    lastResult = Publisher.PublishResult.SERVICE_UNAVAILABLE.name,
                )
                return@withContext
            }

            var result = runCatching { SuperLyric.publisher().publish(doc) }
                .getOrElse { Publisher.PublishResult.SERVICE_UNAVAILABLE }

            // Retry once if MediaSession metadata hadn't settled across Binder yet
            if (result == Publisher.PublishResult.REJECTED_TRACK_MISMATCH) {
                delay(350L)
                result = runCatching { SuperLyric.publisher().publish(doc) }
                    .getOrElse { Publisher.PublishResult.SERVICE_UNAVAILABLE }
            }

            _status.value = SuperLyricStatus(
                available = true,
                serverApiVersion = version,
                lastResult = result.name,
            )
        }
    }

    fun clear() {
        runCatching {
            if (SuperLyric.isAvailable()) {
                SuperLyric.publisher().clear()
            }
        }
    }

    /**
     * Pure JVM-testable converter from PureTone [ParsedLyrics] to SuperLyricApi [Lyric].
     * Applies user timing offset (`offsetMs`) and guarantees sorted non-overlapping invariants.
     */
    fun buildSuperLyricDocument(
        trackId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        parsed: ParsedLyrics,
    ): Lyric? {
        if (!parsed.isSynced || parsed.lines.isEmpty() || title.isBlank()) return null

        val offsetMs = parsed.offsetMs
        val convertedLines = parsed.lines
            .mapNotNull { line ->
                val text = line.text.trim()
                if (text.isEmpty()) return@mapNotNull null

                val start = (line.startMs - offsetMs).coerceAtLeast(0L)
                val rawEnd = (line.endMs - offsetMs).coerceAtLeast(start)
                val end = maxOf(rawEnd, start + 100L)

                val words = line.words
                    .mapNotNull { w ->
                        if (w.text.isEmpty()) return@mapNotNull null
                        val wStart = (w.startMs - offsetMs).coerceAtLeast(0L)
                        val wEnd = maxOf((w.endMs - offsetMs).coerceAtLeast(wStart), wStart)
                        Word(w.text, wStart, wEnd)
                    }
                    .sortedBy { it.start }
                    .takeIf { it.isNotEmpty() }

                Line(
                    text = text,
                    start = start,
                    end = end,
                    words = words,
                    translation = line.translation?.takeIf { it.isNotBlank() },
                    phonetic = null,
                )
            }
            .sortedBy { it.start }

        if (convertedLines.isEmpty()) return null

        val safeId = trackId.ifBlank { "puretone_track" }
        return runCatching {
            Lyric(
                id = safeId,
                title = title.trim(),
                artist = artist,
                album = album,
                duration = durationMs.coerceAtLeast(0L),
                lines = convertedLines,
            )
        }.getOrNull()
    }
}
