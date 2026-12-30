package com.puretone.music.lyrics

object LyricsParser {
    private val LINE_TS_REGEX = Regex("""^((?:\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?\])+)(.*)$""")
    private val SINGLE_TS_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
    private val WORD_TS_REGEX = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
    private val META_TAG_REGEX = Regex("""^\[(?:ar|ti|al|by|offset|length|re|ve|au|id|la):.*\]$""", RegexOption.IGNORE_CASE)
    private val OFFSET_TAG_REGEX = Regex("""^\[offset:([+-]?\d+)\]$""", RegexOption.IGNORE_CASE)

    // Matches Apple/ELRC speaker prefixes such as "v1:", "v2:", "v1000:", "[bg:", "bg:"
    private val VOICE_PREFIX_REGEX = Regex("""^(v\d+)\s*:\s*""", RegexOption.IGNORE_CASE)
    private val BG_WRAPPED_REGEX = Regex("""^\[bg:\s*(.*)\]$""", RegexOption.IGNORE_CASE)
    private val BG_PREFIX_REGEX = Regex("""^bg\s*:\s*""", RegexOption.IGNORE_CASE)

    const val INTERLUDE_GAP_MS = 8500L

    fun parse(
        raw: String,
        source: LyricsSource,
        extraOffsetMs: Long = 0L,
        totalDurationMs: Long = 0L,
    ): ParsedLyrics {
        val cleaned = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (cleaned.isEmpty()) {
            return ParsedLyrics(emptyList(), isSynced = false, isWordSynced = false, source = source, rawText = "")
        }

        val rawLines = cleaned.split('\n')
        var fileOffsetMs = 0L
        for (rawLine in rawLines) {
            OFFSET_TAG_REGEX.matchEntire(rawLine.trim())?.let { m ->
                fileOffsetMs = m.groupValues[1].toLongOrNull() ?: 0L
            }
        }
        val timedEntries = mutableListOf<TempTimedLine>()
        var anyWordSynced = false

        for (rawLine in rawLines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            if (OFFSET_TAG_REGEX.matches(trimmed)) continue
            if (META_TAG_REGEX.matches(trimmed)) continue

            val match = LINE_TS_REGEX.matchEntire(trimmed) ?: continue
            val tsBlock = match.groupValues[1]
            val body = match.groupValues[2].trim()
            if (body.isEmpty()) continue

            val timestamps = SINGLE_TS_REGEX.findAll(tsBlock).map { m ->
                parseTimestampMs(m.groupValues[1], m.groupValues[2], m.groupValues[3])
            }.toList()

            val (voiceTag, isBg, strippedBody) = extractVoiceAndBg(body)
            if (strippedBody.isBlank()) continue

            val parsedWords = parseWordTags(strippedBody, fileOffsetMs)
            val displayText = if (parsedWords.isNotEmpty()) {
                anyWordSynced = true
                parsedWords.joinToString("") { it.text }.trim()
            } else {
                // Ensure no stray <mm:ss.xx> tags leak to screen
                WORD_TS_REGEX.replace(strippedBody, "").trim()
            }
            if (displayText.isBlank()) continue

            for (ts in timestamps) {
                // Standard LRC [offset:+ms] makes lyrics appear earlier (shifts timestamps down by fileOffsetMs)
                timedEntries += TempTimedLine(
                    startMs = (ts - fileOffsetMs).coerceAtLeast(0L),
                    text = displayText,
                    words = parsedWords,
                    voiceTag = voiceTag,
                    isBackground = isBg,
                )
            }
        }

        // Plain (unsynced) fallback
        if (timedEntries.isEmpty()) {
            val plain = rawLines.mapNotNull { line ->
                val t = line.trim()
                if (t.isEmpty() || META_TAG_REGEX.matches(t)) return@mapNotNull null
                val (voiceTag, isBg, stripped) = extractVoiceAndBg(t)
                val clean = WORD_TS_REGEX.replace(stripped, "").trim()
                if (clean.isEmpty()) null else LyricLine(
                    startMs = 0L,
                    endMs = 0L,
                    text = clean,
                    voiceTag = voiceTag,
                    isBackground = isBg,
                )
            }
            return ParsedLyrics(
                lines = plain,
                isSynced = false,
                isWordSynced = false,
                source = source,
                offsetMs = extraOffsetMs,
                rawText = cleaned,
            )
        }

        // Sort & merge consecutive entries sharing exact same start timestamp into primary + translation
        val sorted = timedEntries.sortedBy { it.startMs }
        val merged = mutableListOf<LyricLine>()
        var i = 0
        while (i < sorted.size) {
            val cur = sorted[i]
            var translation: String? = null
            if (i + 1 < sorted.size &&
                sorted[i + 1].startMs == cur.startMs &&
                !sorted[i + 1].isBackground &&
                sorted[i + 1].voiceTag == VoiceTag.UNKNOWN
            ) {
                translation = sorted[i + 1].text
                i += 2
            } else {
                i += 1
            }

            val nextStart = if (i < sorted.size) sorted[i].startMs else cur.startMs + 4000L
            val lineEndMs = maxOf(nextStart, cur.startMs + 300L)
            val fixedWords = if (cur.words.isNotEmpty()) {
                cur.words.mapIndexed { idx, w ->
                    val end = if (idx + 1 < cur.words.size) cur.words[idx + 1].startMs else lineEndMs
                    w.copy(endMs = maxOf(end, w.startMs + 50L))
                }
            } else emptyList()

            merged += LyricLine(
                startMs = cur.startMs,
                endMs = lineEndMs,
                text = cur.text,
                words = fixedWords,
                translation = translation,
                voiceTag = cur.voiceTag,
                isBackground = cur.isBackground,
            )
        }

        val sections = SongSectionDetector.detect(merged, totalDurationMs)
        return ParsedLyrics(
            lines = merged,
            isSynced = true,
            isWordSynced = anyWordSynced,
            source = source,
            offsetMs = extraOffsetMs,
            rawText = cleaned,
            sections = sections,
        )
    }

    /**
     * Strips raw `v1:` / `v2:` / `bg:` / `[bg:...]` tags so they NEVER render literally.
     */
    internal fun extractVoiceAndBg(input: String): Triple<VoiceTag, Boolean, String> {
        var text = input.trim()
        var voiceTag = VoiceTag.UNKNOWN
        var isBg = false

        VOICE_PREFIX_REGEX.find(text)?.let { m ->
            val tag = m.groupValues[1].lowercase()
            voiceTag = when (tag) {
                "v1" -> VoiceTag.PRIMARY
                "v2" -> VoiceTag.SECONDARY
                else -> VoiceTag.PRIMARY
            }
            text = text.removeRange(m.range).trimStart()
        }

        BG_WRAPPED_REGEX.matchEntire(text)?.let { m ->
            isBg = true
            text = m.groupValues[1].trim()
        } ?: BG_PREFIX_REGEX.find(text)?.let { m ->
            isBg = true
            text = text.removeRange(m.range).trimStart()
        }

        return Triple(voiceTag, isBg, text)
    }

    private fun parseWordTags(body: String, fileOffsetMs: Long = 0L): List<LyricWord> {
        val matches = WORD_TS_REGEX.findAll(body).toList()
        if (matches.isEmpty()) return emptyList()

        val result = mutableListOf<LyricWord>()
        for (i in matches.indices) {
            val m = matches[i]
            val rawStartMs = parseTimestampMs(m.groupValues[1], m.groupValues[2], m.groupValues[3])
            val startMs = (rawStartMs - fileOffsetMs).coerceAtLeast(0L)
            val textStart = m.range.last + 1
            val textEnd = if (i + 1 < matches.size) matches[i + 1].range.first else body.length
            val rawChunk = body.substring(textStart, textEnd)
            val cleanedChunk = rawChunk.replace(Regex("""</?\s*bg\s*>""", RegexOption.IGNORE_CASE), "")
            if (cleanedChunk.isNotEmpty()) {
                result += LyricWord(startMs = startMs, endMs = startMs + 300L, text = cleanedChunk)
            }
        }
        return result
    }

    private fun parseTimestampMs(minStr: String, secStr: String, fracStr: String): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val ms = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return min * 60_000L + sec * 1000L + ms
    }

    fun isInInterlude(lines: List<LyricLine>, positionMs: Long): Boolean {
        if (lines.isEmpty()) return false
        if (positionMs < lines.first().startMs && lines.first().startMs >= 5000L) {
            return true
        }
        val activeIdx = lines.indexOfLast { it.startMs <= positionMs }
        if (activeIdx in 0 until lines.lastIndex) {
            val cur = lines[activeIdx]
            val next = lines[activeIdx + 1]
            val gap = next.startMs - cur.startMs
            val singingEndMs = estimateSingingEndMs(cur, next.startMs)
            val silenceMs = next.startMs - singingEndMs
            if (gap >= INTERLUDE_GAP_MS && silenceMs >= 3500L && positionMs >= singingEndMs && positionMs < next.startMs - 500L) {
                return true
            }
        }
        return false
    }

    fun estimateSingingEndMs(cur: LyricLine, nextStartMs: Long): Long {
        val rawEnd = if (cur.words.isNotEmpty()) {
            (cur.words.last().startMs + 1200L).coerceAtLeast(cur.startMs + 2500L)
        } else {
            cur.startMs + (cur.text.length * 165L).coerceIn(4200L, 6500L)
        }
        return rawEnd.coerceAtMost((nextStartMs - 1000L).coerceAtLeast(cur.startMs + 1500L))
    }

    private data class TempTimedLine(
        val startMs: Long,
        val text: String,
        val words: List<LyricWord>,
        val voiceTag: VoiceTag,
        val isBackground: Boolean,
    )
}
