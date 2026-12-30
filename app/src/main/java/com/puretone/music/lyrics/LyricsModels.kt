package com.puretone.music.lyrics

import androidx.annotation.StringRes
import com.puretone.music.R

enum class VoiceTag {
    PRIMARY,
    SECONDARY,
    UNKNOWN,
}

enum class SectionType(@StringRes val labelRes: Int) {
    INTRO(R.string.section_intro),
    VERSE(R.string.section_verse),
    CHORUS(R.string.section_chorus),
    BRIDGE(R.string.section_bridge),
    INTERLUDE(R.string.section_interlude),
    OUTRO(R.string.section_outro),
}

data class SongSection(
    val type: SectionType,
    val index: Int = 1,
    val startMs: Long,
    val endMs: Long,
)

enum class LyricsSource(@StringRes val labelRes: Int) {
    EMBEDDED(R.string.lyrics_src_embedded),
    SIDECAR_LRC(R.string.lyrics_src_sidecar),
    LRCLIB_CACHE(R.string.lyrics_src_cache),
    LRCLIB_ONLINE(R.string.lyrics_src_online),
    YOUTUBE_CAPTIONS(R.string.lyrics_src_youtube),
    MANUAL(R.string.lyrics_src_manual),
    NONE(R.string.lyrics_src_none),
}

data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val translation: String? = null,
    val voiceTag: VoiceTag = VoiceTag.UNKNOWN,
    val isBackground: Boolean = false,
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val isWordSynced: Boolean,
    val source: LyricsSource,
    val offsetMs: Long = 0L,
    val rawText: String = "",
    val sections: List<SongSection> = emptyList(),
)
