package com.puretone.music

import com.puretone.music.audio.AudioSpecInspector
import com.puretone.music.data.prefs.DEFAULT_PLAYER_BOTTOM_ACTIONS
import com.puretone.music.data.prefs.MAX_PLAYER_BOTTOM_ACTIONS
import com.puretone.music.data.prefs.MonochromeCoverMode
import com.puretone.music.data.prefs.PlayerBottomAction
import com.puretone.music.data.prefs.parsePlayerBottomActions
import com.puretone.music.data.repository.FolderFilter
import com.puretone.music.lyrics.EmbeddedLyricsWriter
import com.puretone.music.lyrics.LyricsParser
import com.puretone.music.lyrics.LyricsSource
import com.puretone.music.lyrics.SectionType
import com.puretone.music.lyrics.SongSectionDetector
import com.puretone.music.lyrics.SuperLyricBridge
import com.puretone.music.lyrics.VoiceTag
import com.puretone.music.lyrics.YouTubeCaptionsClient
import com.puretone.music.ui.player.ArtworkColorExtractor
import com.puretone.music.ui.player.computeInterludeCountdownProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PureToneUnitTests {

    @Test
    fun lyricsParser_stripsVoiceTagsAndRoutesDuet() {
        val raw = """
            [00:10.00]v1:<00:10.00>I <00:10.50>found <00:11.00>you
            [00:14.00]v2:<00:14.00>Stay <00:14.60>with <00:15.10>me
            [00:18.00][bg:oh oh oh]
        """.trimIndent()

        val parsed = LyricsParser.parse(raw, LyricsSource.EMBEDDED)
        assertTrue(parsed.isSynced)
        assertTrue(parsed.isWordSynced)
        assertEquals(3, parsed.lines.size)

        assertEquals(VoiceTag.PRIMARY, parsed.lines[0].voiceTag)
        assertEquals("I found you", parsed.lines[0].text)
        assertFalse(parsed.lines[0].text.contains("v1:"))

        assertEquals(VoiceTag.SECONDARY, parsed.lines[1].voiceTag)
        assertEquals("Stay with me", parsed.lines[1].text)
        assertFalse(parsed.lines[1].text.contains("v2:"))

        assertTrue(parsed.lines[2].isBackground)
        assertEquals("oh oh oh", parsed.lines[2].text)
    }

    @Test
    fun lyricsParser_mergesBilingualLinesAndDetectsInterlude() {
        val raw = """
            [00:08.00]Hello world
            [00:08.00]안녕 세상아
            [00:20.00]Next verse
        """.trimIndent()

        val parsed = LyricsParser.parse(raw, LyricsSource.EMBEDDED)
        assertEquals(2, parsed.lines.size)
        assertEquals("Hello world", parsed.lines[0].text)
        assertEquals("안녕 세상아", parsed.lines[0].translation)
        assertTrue(LyricsParser.isInInterlude(parsed.lines, 2_000L))
        assertTrue(LyricsParser.isInInterlude(parsed.lines, 15_000L))
    }

    @Test
    fun artworkColorExtractor_fixesWhiteAndBlackCoverContrast() {
        val whiteDarkMode = ArtworkColorExtractor.buildPaletteFromStats(
            rawRgbList = listOf(0xFFFFFFFF.toInt()),
            meanLuminance = 0.96f,
            meanSaturation = 0.02f,
            monochromeMode = MonochromeCoverMode.DEEP_CHARCOAL,
        )
        assertTrue(whiteDarkMode.isMonochromeDetected)
        assertFalse(whiteDarkMode.isLightBackground)
        assertTrue(ArtworkColorExtractor.contrastRatio(whiteDarkMode.onBackgroundPrimary, whiteDarkMode.color1) >= 4.5)

        val whiteLightMode = ArtworkColorExtractor.buildPaletteFromStats(
            rawRgbList = listOf(0xFFFFFFFF.toInt()),
            meanLuminance = 0.96f,
            meanSaturation = 0.02f,
            monochromeMode = MonochromeCoverMode.AUTO_LIGHT_THEME,
        )
        assertTrue(whiteLightMode.isLightBackground)
        assertTrue(ArtworkColorExtractor.contrastRatio(whiteLightMode.onBackgroundPrimary, whiteLightMode.color1) >= 4.5)

        val blackCover = ArtworkColorExtractor.buildPaletteFromStats(
            rawRgbList = listOf(0xFF000000.toInt()),
            meanLuminance = 0.02f,
            meanSaturation = 0.0f,
            monochromeMode = MonochromeCoverMode.DEEP_CHARCOAL,
        )
        assertTrue(blackCover.isMonochromeDetected)
        assertTrue(ArtworkColorExtractor.contrastRatio(blackCover.onBackgroundPrimary, blackCover.color1) >= 4.5)
    }

    @Test
    fun folderFilter_matchesExactAndNestedDirectories() {
        val excluded = setOf("/storage/emulated/0/Recordings", "/storage/emulated/0/Music/Podcasts/")
        assertTrue(FolderFilter.isExcluded("/storage/emulated/0/Recordings", excluded))
        assertTrue(FolderFilter.isExcluded("/storage/emulated/0/Recordings/Calls", excluded))
        assertTrue(FolderFilter.isExcluded("/storage/emulated/0/Music/Podcasts", excluded))
        assertFalse(FolderFilter.isExcluded("/storage/emulated/0/Music/FLAC", excluded))
        assertTrue(FolderFilter.isLikelyNonMusicFolder("/storage/emulated/0/Recordings/Call"))
        assertFalse(FolderFilter.isLikelyNonMusicFolder("/storage/emulated/0/Music/HiRes"))
    }

    @Test
    fun flacEmbedder_writesVorbisCommentAndPreservesAudioBytesBitIdentically() {
        // Minimal synthetic FLAC: "fLaC" + last STREAMINFO block (34 bytes) + synthetic audio frames
        val streamInfo = ByteArray(34) { (it + 1).toByte() }
        val audioFrames = byteArrayOf(0xFF.toByte(), 0xF8.toByte(), 0x11, 0x22, 0x33, 0x44, 0x55)
        val input = ByteArray(4 + 4 + streamInfo.size + audioFrames.size)
        input[0] = 'f'.code.toByte(); input[1] = 'L'.code.toByte(); input[2] = 'a'.code.toByte(); input[3] = 'C'.code.toByte()
        input[4] = 0x80.toByte() // isLast=1, type=0 (STREAMINFO)
        input[5] = 0; input[6] = 0; input[7] = 34
        System.arraycopy(streamInfo, 0, input, 8, streamInfo.size)
        System.arraycopy(audioFrames, 0, input, 8 + streamInfo.size, audioFrames.size)

        val lrc = "[00:05.00]Hello FLAC\n[00:10.00]Bit perfect!"
        val updated = EmbeddedLyricsWriter.embedIntoFlacBytes(input, lrc)

        // Verify audio frames at the tail are 100% bit-identical
        val tail = updated.copyOfRange(updated.size - audioFrames.size, updated.size)
        assertTrue(audioFrames.contentEquals(tail))

        // Verify UTF-8 LYRICS tag exists in metadata header
        val headerText = String(updated, 0, updated.size - audioFrames.size, Charsets.UTF_8)
        assertTrue(headerText.contains("LYRICS=$lrc"))
    }

    @Test
    fun songSectionDetector_detectsIntroVerseChorusAndLookup() {
        val raw = """
            [00:10.00]First verse line one
            [00:14.00]First verse line two
            [00:22.00]Shine bright tonight forever
            [00:26.00]We rise above the sky
            [00:36.00]Second verse story unfolds
            [00:40.00]Walking down the quiet road
            [00:50.00]Shine bright tonight forever
            [00:54.00]We rise above the sky
        """.trimIndent()

        val parsed = LyricsParser.parse(raw, LyricsSource.EMBEDDED, totalDurationMs = 75_000L)
        assertTrue(parsed.sections.any { it.type == SectionType.INTRO })
        assertTrue(parsed.sections.any { it.type == SectionType.CHORUS })
        assertTrue(parsed.sections.any { it.type == SectionType.OUTRO })

        val intro = SongSectionDetector.sectionAt(parsed.sections, 3_000L)
        assertEquals(SectionType.INTRO, intro?.type)
        val chorus = SongSectionDetector.sectionAt(parsed.sections, 23_000L)
        assertEquals(SectionType.CHORUS, chorus?.type)
    }

    @Test
    fun youTubeCaptionsParser_convertsJson3ToSyncedLrc() {
        val sampleJson = """
            {
              "events": [
                {
                  "tStartMs": 12500,
                  "segs": [
                    {"utf8": "Hello ", "tOffsetMs": 0},
                    {"utf8": "world", "tOffsetMs": 500}
                  ]
                },
                {
                  "tStartMs": 18000,
                  "segs": [{"utf8": "[Music]"}]
                },
                {
                  "tStartMs": 22000,
                  "segs": [{"utf8": "Second line"}]
                }
              ]
            }
        """.trimIndent()

        val lrc = YouTubeCaptionsClient().parseJson3ToLrc(sampleJson)
        assertTrue(lrc.contains("[00:12.50]<00:12.50>Hello <00:13.00>world"))
        assertFalse(lrc.contains("[Music]"))
        assertTrue(lrc.contains("[00:22.00]Second line"))
    }

    @Test
    fun superLyricBridge_buildsSortedWordSyncedDocumentAndAppliesOffset() {
        val raw = """
            [00:10.00]<00:10.00>Hello <00:10.50>world
            [00:10.00]안녕 세상아
            [00:14.00]<00:14.00>Second <00:14.40>line
        """.trimIndent()
        val parsed = LyricsParser.parse(raw, LyricsSource.EMBEDDED, extraOffsetMs = 1000L, totalDurationMs = 30_000L)
        val doc = SuperLyricBridge.buildSuperLyricDocument(
            trackId = "42",
            title = "Test Song",
            artist = "Test Artist",
            album = "Test Album",
            durationMs = 30_000L,
            parsed = parsed,
        )
        assertTrue(doc != null)
        assertEquals(2, doc!!.lineCount)
        assertEquals(9_000L, doc.lines[0].start) // 10_000 - 1_000 offset
        assertEquals("안녕 세상아", doc.lines[0].translation)
        assertEquals(2, doc.lines[0].words?.size)
        assertEquals(9_000L, doc.lines[0].words!![0].start)
        assertEquals(9_500L, doc.lines[0].words!![1].start)

        val unsynced = LyricsParser.parse("Just plain text", LyricsSource.EMBEDDED)
        assertEquals(
            null,
            SuperLyricBridge.buildSuperLyricDocument("42", "Test Song", "Artist", "Album", 30_000L, unsynced),
        )
    }

    @Test
    fun artworkColorExtractor_preservesBrightColorfulArtworkWithWhiteMargin() {
        val whitePaperWithCoral = ArtworkColorExtractor.buildPaletteFromStats(
            rawRgbList = listOf(0xFFE86A58.toInt(), 0xFFFFA570.toInt()),
            meanLuminance = 0.86f,
            meanSaturation = 0.09f, // low global average due to white background!
            monochromeMode = MonochromeCoverMode.DEEP_CHARCOAL,
            colorfulRatio = 0.22f, // coral grapefruit & peach occupy 22% of pixels
        )
        assertFalse(whitePaperWithCoral.isMonochromeDetected)
        assertTrue(whitePaperWithCoral.color1.red > whitePaperWithCoral.color1.blue)
    }

    @Test
    fun songSectionDetector_avoidsOverFragmentationOnShortPauses() {
        val raw = """
            [00:10.00]Line one of verse
            [00:15.50]Line two after pause
            [00:21.50]Line three after pause
            [00:27.00]Line four after pause
            [00:32.50]Line five after pause
            [00:48.00]Chorus repeats right here
            [00:52.00]Shining bright tonight
            [00:56.00]Chorus repeats right here
            [01:00.00]Shining bright tonight
            [01:25.00]Chorus repeats right here
            [01:29.00]Shining bright tonight
            [01:33.00]Chorus repeats right here
            [01:37.00]Shining bright tonight
        """.trimIndent()
        val parsed = LyricsParser.parse(raw, LyricsSource.EMBEDDED, totalDurationMs = 110_000L)
        val nonEdge = parsed.sections.filter {
            it.type != SectionType.INTRO && it.type != SectionType.OUTRO && it.type != SectionType.INTERLUDE
        }
        assertTrue("Expected clean merged sections, got ${parsed.sections}", nonEdge.size <= 4)
        nonEdge.forEach { sec ->
            assertTrue("Section $sec too short", (sec.endMs - sec.startMs) >= 10_000L)
        }
    }

    @Test
    fun interludeCountdown_handlesFastAndStandardIntros() {
        val fastIntro = LyricsParser.parse("[00:01.60]Fast first line\n[00:06.00]Second line", LyricsSource.EMBEDDED)
        val (fastActive, fastProgress) = computeInterludeCountdownProgress(fastIntro.lines, 800L)
        assertTrue(fastActive)
        assertTrue(fastProgress in 0.45f..0.55f)

        val stdIntro = LyricsParser.parse("[00:10.00]Standard first line\n[00:14.00]Second line", LyricsSource.EMBEDDED)
        val (stdActive, stdProgress) = computeInterludeCountdownProgress(stdIntro.lines, 7_750L)
        assertTrue(stdActive)
        assertTrue(stdProgress in 0.45f..0.55f)
    }

    @Test
    fun interludeCountdown_doesNotHijackNormalLinesMidSong() {
        // Normal 6.5-second ballad line must NEVER prematurely jump to 3 dots!
        val ballad = LyricsParser.parse(
            "[00:10.00]어디로 어디로 어디로\n[00:16.50]어린 개야 울음을 멈추고 알려줘\n[00:32.00]Next verse after real interlude",
            LyricsSource.EMBEDDED,
        )
        assertFalse(computeInterludeCountdownProgress(ballad.lines, 14_000L).first)
        assertFalse(computeInterludeCountdownProgress(ballad.lines, 16_000L).first)

        // During a genuine 15.5s interlude (16.5s -> 32.0s), stays on current lyric while singing (20s),
        // then smoothly enters 3-dot countdown leading into the next verse (29.5s)
        assertFalse(computeInterludeCountdownProgress(ballad.lines, 20_000L).first)
        val (realInterlude, progress) = computeInterludeCountdownProgress(ballad.lines, 29_600L)
        assertTrue(realInterlude)
        assertTrue(progress in 0.4f..0.6f)
    }

    @Test
    fun lyricsParser_appliesLrcOffsetTagToBothLineAndWordTimestamps() {
        val raw = """
            [offset:500]
            [00:10.00]<00:10.00>Hello <00:10.80>world
        """.trimIndent()
        val parsed = LyricsParser.parse(raw, LyricsSource.EMBEDDED)
        assertEquals(9_500L, parsed.lines[0].startMs)
        assertEquals(9_500L, parsed.lines[0].words[0].startMs)
        assertEquals(10_300L, parsed.lines[0].words[1].startMs)
    }

    @Test
    fun audioSpecInspector_parsesWavFmtChunkAfterJunkHeader() {
        // Synthetic RIFF WAVE with a 12-byte JUNK chunk preceding a 24-bit 96kHz stereo "fmt " chunk
        val buf = java.nio.ByteBuffer.allocate(64).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray())
        buf.putInt(56)
        buf.put("WAVE".toByteArray())
        buf.put("JUNK".toByteArray())
        buf.putInt(8)
        buf.putLong(0L)
        buf.put("fmt ".toByteArray())
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(2) // stereo
        buf.putInt(96_000)
        buf.putInt(96_000 * 6) // byteRate
        buf.putShort(6) // blockAlign
        buf.putShort(24) // 24-bit
        val spec = AudioSpecInspector.readHeaderSpec(java.io.ByteArrayInputStream(buf.array()), 1_000_000L, 10_000L)
        assertTrue(spec != null)
        assertEquals("WAV", spec!!.codec)
        assertEquals(96_000, spec.sampleRateHz)
        assertEquals(24, spec.bitDepth)
    }

    @Test
    fun playerBottomActions_parsesDeduplicatesAndCapsAtMaxSix() {
        assertEquals(DEFAULT_PLAYER_BOTTOM_ACTIONS, parsePlayerBottomActions(null))
        assertEquals(DEFAULT_PLAYER_BOTTOM_ACTIONS, parsePlayerBottomActions("INVALID_TOKEN"))

        val custom = parsePlayerBottomActions(
            "QUEUE,LYRICS,QUEUE,AUDIO_PATH,SLEEP_TIMER,MORE,SETTINGS,AUDIO_OUTPUT"
        )
        assertEquals(MAX_PLAYER_BOTTOM_ACTIONS, custom.size)
        assertEquals(
            listOf(
                PlayerBottomAction.QUEUE,
                PlayerBottomAction.LYRICS,
                PlayerBottomAction.AUDIO_PATH,
                PlayerBottomAction.SLEEP_TIMER,
                PlayerBottomAction.MORE,
                PlayerBottomAction.SETTINGS,
            ),
            custom,
        )
    }
}
