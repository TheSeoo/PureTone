package com.puretone.music.lyrics

/**
 * Automatically infers musical song sections (Intro, Verse, Chorus, Bridge, Interlude, Outro)
 * from synced lyric timing gaps and repeated chorus clusters.
 *
 * Resilient against choppy lyrics or mid-verse pauses: short fragments (< 18s or < 3 lines)
 * are merged with adjacent sections and consecutive identical types are collapsed so the
 * seekbar stays clean and meaningful rather than cluttered with tiny ticks.
 */
object SongSectionDetector {
    private const val INTRO_MIN_MS = 6_000L
    private const val OUTRO_MIN_MS = 6_000L
    private const val SECTION_GAP_MS = 8_000L
    private const val INTERLUDE_GAP_MS = 10_000L
    private const val TARGET_BLOCK_MS = 36_000L
    private const val MIN_BODY_SECTION_MS = 18_000L

    fun detect(lines: List<LyricLine>, totalDurationMs: Long): List<SongSection> {
        if (lines.isEmpty()) return emptyList()

        val rawSections = mutableListOf<SongSection>()
        val duration = maxOf(totalDurationMs, lines.last().endMs)

        // 1. Detect Intro if singing begins after >= 6s
        if (lines.first().startMs >= INTRO_MIN_MS) {
            rawSections += SongSection(SectionType.INTRO, 1, 0L, lines.first().startMs)
        }

        // 2. Partition lyric lines into cohesive blocks (tolerant of normal 4-7s breath pauses)
        val blocks = mutableListOf<MutableList<LyricLine>>()
        var cur = mutableListOf<LyricLine>()
        for (line in lines) {
            if (cur.isEmpty()) {
                cur += line
            } else {
                val prev = cur.last()
                val gap = line.startMs - prev.startMs
                val span = line.startMs - cur.first().startMs
                if (gap >= SECTION_GAP_MS || (span >= TARGET_BLOCK_MS && cur.size >= 4)) {
                    blocks += cur
                    cur = mutableListOf(line)
                } else {
                    cur += line
                }
            }
        }
        if (cur.isNotEmpty()) blocks += cur

        // 3. Identify repeated blocks as CHORUS via normalized token overlap
        val blockTokens = blocks.map { block ->
            block.joinToString(" ") { it.text.lowercase() }
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length >= 2 }
                .toSet()
        }

        val isChorus = BooleanArray(blocks.size)
        for (i in blocks.indices) {
            if (blockTokens[i].size < 3) continue
            for (j in blocks.indices) {
                if (i == j || blockTokens[j].size < 3) continue
                if (jaccard(blockTokens[i], blockTokens[j]) >= 0.46) {
                    isChorus[i] = true
                    isChorus[j] = true
                }
            }
        }

        // 4. Label blocks chronologically and insert Interlude only for long (>= 10s) gaps
        var verseCount = 0
        var lastChorusSeen = false
        for (i in blocks.indices) {
            val block = blocks[i]
            val startMs = block.first().startMs
            val blockEnd = block.last().endMs

            if (i > 0) {
                val prevEnd = blocks[i - 1].last().startMs + 3_500L
                if (startMs - prevEnd >= INTERLUDE_GAP_MS) {
                    rawSections += SongSection(SectionType.INTERLUDE, 1, prevEnd, startMs)
                }
            }

            val endMs = if (i + 1 < blocks.size) {
                minOf(blockEnd, blocks[i + 1].first().startMs)
            } else {
                minOf(maxOf(blockEnd, startMs + 3_000L), duration)
            }

            val isLateUnique = i == blocks.lastIndex - 1 && blocks.size >= 4 && !isChorus[i] && lastChorusSeen
            val type = when {
                isChorus[i] -> {
                    lastChorusSeen = true
                    SectionType.CHORUS
                }
                isLateUnique -> SectionType.BRIDGE
                else -> {
                    verseCount += 1
                    SectionType.VERSE
                }
            }
            rawSections += SongSection(
                type = type,
                index = if (type == SectionType.VERSE) verseCount else 1,
                startMs = startMs,
                endMs = maxOf(endMs, startMs + 1_000L),
            )
        }

        // 5. Detect Outro if trailing instrumental region >= 6s
        val lastEnd = rawSections.lastOrNull()?.endMs ?: 0L
        if (duration - lastEnd >= OUTRO_MIN_MS) {
            rawSections += SongSection(SectionType.OUTRO, 1, lastEnd, duration)
        }

        // 6. Merge tiny sliver sections (< 18s) and collapse consecutive duplicate types
        val sorted = rawSections.sortedBy { it.startMs }.toMutableList()
        val merged = mutableListOf<SongSection>()
        for (sec in sorted) {
            val prev = merged.lastOrNull()
            if (prev == null) {
                merged += sec
                continue
            }
            val isEdge = sec.type == SectionType.INTRO || sec.type == SectionType.OUTRO || sec.type == SectionType.INTERLUDE
            val prevIsEdge = prev.type == SectionType.INTRO || prev.type == SectionType.OUTRO || prev.type == SectionType.INTERLUDE
            val secTooShort = !isEdge && sec.type != SectionType.CHORUS && (sec.endMs - sec.startMs) < MIN_BODY_SECTION_MS
            val sameType = prev.type == sec.type

            if (sameType || (secTooShort && !prevIsEdge && merged.size > 1)) {
                merged[merged.lastIndex] = prev.copy(endMs = maxOf(prev.endMs, sec.endMs))
            } else {
                merged += sec
            }
        }

        // Re-number Verse indices sequentially after merging
        var vIdx = 0
        return merged.map { s ->
            if (s.type == SectionType.VERSE) {
                vIdx += 1
                s.copy(index = vIdx)
            } else s
        }
    }

    fun sectionAt(sections: List<SongSection>, positionMs: Long): SongSection? {
        if (sections.isEmpty()) return null
        return sections.firstOrNull { positionMs in it.startMs until it.endMs }
            ?: sections.lastOrNull { it.startMs <= positionMs }
            ?: sections.first()
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        val union = a.size + b.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union.toDouble()
    }
}
