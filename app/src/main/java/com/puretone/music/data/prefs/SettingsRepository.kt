package com.puretone.music.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "puretone_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ROUTING_MODE = stringPreferencesKey("output_routing_mode")
        val MANUAL_BACKEND = stringPreferencesKey("manual_output_backend")
        val USB_BACKEND = stringPreferencesKey("usb_dac_backend")
        val BT_BACKEND = stringPreferencesKey("bluetooth_backend")
        val WIRED_BACKEND = stringPreferencesKey("wired_speaker_backend")
        val USE_FFMPEG = booleanPreferencesKey("use_ffmpeg_decoder")
        val ENABLE_FLOAT = booleanPreferencesKey("enable_32bit_float")
        val ENABLE_GAPLESS = booleanPreferencesKey("enable_gapless")
        val BYPASS_OEM_EFFECTS = booleanPreferencesKey("bypass_oem_effects")
        val USB_VOL_DB = intPreferencesKey("usb_hardware_volume_db")

        val EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
        val MIN_DURATION_SEC = intPreferencesKey("min_track_duration_sec")
        val INITIAL_SCAN_DONE = booleanPreferencesKey("has_completed_initial_scan")

        val BG_STYLE = stringPreferencesKey("background_style")
        val MONO_MODE = stringPreferencesKey("monochrome_cover_mode")
        val BG_SPEED = floatPreferencesKey("background_anim_speed")
        val BG_SCRIM = floatPreferencesKey("background_scrim_alpha")
        val COVER_STYLE = stringPreferencesKey("cover_art_style")
        val COVER_ASPECT = stringPreferencesKey("cover_aspect_mode")
        val FPS_MODE = stringPreferencesKey("frame_rate_mode")
        val APP_FONT_MODE = stringPreferencesKey("app_font_mode")
        val ENABLE_HAPTICS = booleanPreferencesKey("enable_haptic_feedback")
        val EXPRESSIVE_SEEK = booleanPreferencesKey("use_expressive_seekbar")
        val SEEK_LYRICS = booleanPreferencesKey("show_seekbar_lyrics_bubble")
        val SONG_SECTIONS = booleanPreferencesKey("show_song_sections")
        val SHOW_SPEC = booleanPreferencesKey("show_audio_spec_badge")
        val SHOW_INLINE_LYRICS = booleanPreferencesKey("show_inline_lyrics_on_cover")
        val PLAYER_BOTTOM_ACTIONS = stringPreferencesKey("player_bottom_actions")

        val LYRICS_FONT_SP = floatPreferencesKey("lyrics_font_size_sp")
        val LYRICS_ALIGN = stringPreferencesKey("lyrics_alignment")
        val LYRICS_BLUR = floatPreferencesKey("lyrics_blur_strength")
        val LYRICS_WORD_SYNC = booleanPreferencesKey("lyrics_word_sync")
        val LYRICS_DUET_RIGHT = booleanPreferencesKey("lyrics_duet_right")
        val ENABLE_LRCLIB = booleanPreferencesKey("enable_lrclib_fallback")
        val LYRICS_SOURCE_MODE = stringPreferencesKey("lyrics_source_mode")
        val ENABLE_SUPERLYRIC = booleanPreferencesKey("enable_superlyric")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map(::readSettings)

    private fun readSettings(p: Preferences): AppSettings = AppSettings(
        outputRoutingMode = enumOrDefault(p[Keys.ROUTING_MODE], OutputRoutingMode.AUTO),
        manualOutputBackend = enumOrDefault(p[Keys.MANUAL_BACKEND], AudioOutputBackend.FLOAT_PCM),
        usbDacPreferredBackend = enumOrDefault(p[Keys.USB_BACKEND], AudioOutputBackend.BIT_PERFECT_API34),
        bluetoothPreferredBackend = enumOrDefault(p[Keys.BT_BACKEND], AudioOutputBackend.FLOAT_PCM),
        wiredSpeakerPreferredBackend = enumOrDefault(p[Keys.WIRED_BACKEND], AudioOutputBackend.FLOAT_PCM),
        useFfmpegDecoder = p[Keys.USE_FFMPEG] ?: true,
        enable32BitFloat = p[Keys.ENABLE_FLOAT] ?: true,
        enableGapless = p[Keys.ENABLE_GAPLESS] ?: true,
        bypassOemEffects = p[Keys.BYPASS_OEM_EFFECTS] ?: true,
        usbHardwareVolumeDb = p[Keys.USB_VOL_DB],
        excludedFolders = p[Keys.EXCLUDED_FOLDERS] ?: emptySet(),
        minTrackDurationSec = p[Keys.MIN_DURATION_SEC] ?: 15,
        hasCompletedInitialScan = p[Keys.INITIAL_SCAN_DONE] ?: false,
        backgroundStyle = enumOrDefault(p[Keys.BG_STYLE], BackgroundStyle.FLUID_MESH),
        monochromeCoverMode = enumOrDefault(p[Keys.MONO_MODE], MonochromeCoverMode.DEEP_CHARCOAL),
        backgroundAnimationSpeed = p[Keys.BG_SPEED] ?: 1.0f,
        backgroundScrimAlpha = p[Keys.BG_SCRIM] ?: 0.16f,
        coverArtStyle = enumOrDefault(p[Keys.COVER_STYLE], CoverArtStyle.ROUNDED),
        coverAspectMode = enumOrDefault(p[Keys.COVER_ASPECT], CoverAspectMode.ORIGINAL_FIT),
        frameRateMode = enumOrDefault(p[Keys.FPS_MODE], FrameRateMode.AUTO_DYNAMIC),
        appFontMode = enumOrDefault(p[Keys.APP_FONT_MODE], AppFontMode.GYEOL_FLEX),
        enableHapticFeedback = p[Keys.ENABLE_HAPTICS] ?: true,
        useExpressiveSeekbar = p[Keys.EXPRESSIVE_SEEK] ?: true,
        showSeekbarLyricsBubble = p[Keys.SEEK_LYRICS] ?: true,
        showSongSections = p[Keys.SONG_SECTIONS] ?: true,
        showAudioSpecBadge = p[Keys.SHOW_SPEC] ?: true,
        showInlineLyricsOnCover = p[Keys.SHOW_INLINE_LYRICS] ?: true,
        playerBottomActions = parsePlayerBottomActions(p[Keys.PLAYER_BOTTOM_ACTIONS]),
        lyricsFontSizeSp = p[Keys.LYRICS_FONT_SP] ?: 28f,
        lyricsAlignment = enumOrDefault(p[Keys.LYRICS_ALIGN], LyricsAlignMode.START),
        lyricsBlurStrength = p[Keys.LYRICS_BLUR] ?: 1.0f,
        enableWordByWordHighlight = p[Keys.LYRICS_WORD_SYNC] ?: true,
        rightAlignDuetVocals = p[Keys.LYRICS_DUET_RIGHT] ?: true,
        enableLrcLibFallback = p[Keys.ENABLE_LRCLIB] ?: true,
        lyricsSourceMode = enumOrDefault(p[Keys.LYRICS_SOURCE_MODE], LyricsSourceMode.AUTO),
        enableSuperLyric = p[Keys.ENABLE_SUPERLYRIC] ?: true,
    )

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { p ->
            val current = readSettings(p)
            val next = transform(current)
            p[Keys.ROUTING_MODE] = next.outputRoutingMode.name
            p[Keys.MANUAL_BACKEND] = next.manualOutputBackend.name
            p[Keys.USB_BACKEND] = next.usbDacPreferredBackend.name
            p[Keys.BT_BACKEND] = next.bluetoothPreferredBackend.name
            p[Keys.WIRED_BACKEND] = next.wiredSpeakerPreferredBackend.name
            p[Keys.USE_FFMPEG] = next.useFfmpegDecoder
            p[Keys.ENABLE_FLOAT] = next.enable32BitFloat
            p[Keys.ENABLE_GAPLESS] = next.enableGapless
            p[Keys.BYPASS_OEM_EFFECTS] = next.bypassOemEffects
            if (next.usbHardwareVolumeDb != null) {
                p[Keys.USB_VOL_DB] = next.usbHardwareVolumeDb
            } else {
                p.remove(Keys.USB_VOL_DB)
            }
            p[Keys.EXCLUDED_FOLDERS] = next.excludedFolders
            p[Keys.MIN_DURATION_SEC] = next.minTrackDurationSec
            p[Keys.INITIAL_SCAN_DONE] = next.hasCompletedInitialScan
            p[Keys.BG_STYLE] = next.backgroundStyle.name
            p[Keys.MONO_MODE] = next.monochromeCoverMode.name
            p[Keys.BG_SPEED] = next.backgroundAnimationSpeed
            p[Keys.BG_SCRIM] = next.backgroundScrimAlpha
            p[Keys.COVER_STYLE] = next.coverArtStyle.name
            p[Keys.COVER_ASPECT] = next.coverAspectMode.name
            p[Keys.FPS_MODE] = next.frameRateMode.name
            p[Keys.APP_FONT_MODE] = next.appFontMode.name
            p[Keys.ENABLE_HAPTICS] = next.enableHapticFeedback
            p[Keys.EXPRESSIVE_SEEK] = next.useExpressiveSeekbar
            p[Keys.SEEK_LYRICS] = next.showSeekbarLyricsBubble
            p[Keys.SONG_SECTIONS] = next.showSongSections
            p[Keys.SHOW_SPEC] = next.showAudioSpecBadge
            p[Keys.SHOW_INLINE_LYRICS] = next.showInlineLyricsOnCover
            val sanitizedActions = next.playerBottomActions.distinct().take(MAX_PLAYER_BOTTOM_ACTIONS)
                .ifEmpty { DEFAULT_PLAYER_BOTTOM_ACTIONS }
            p[Keys.PLAYER_BOTTOM_ACTIONS] = sanitizedActions.joinToString(",") { it.name }
            p[Keys.LYRICS_FONT_SP] = next.lyricsFontSizeSp
            p[Keys.LYRICS_ALIGN] = next.lyricsAlignment.name
            p[Keys.LYRICS_BLUR] = next.lyricsBlurStrength
            p[Keys.LYRICS_WORD_SYNC] = next.enableWordByWordHighlight
            p[Keys.LYRICS_DUET_RIGHT] = next.rightAlignDuetVocals
            p[Keys.ENABLE_LRCLIB] = next.enableLrcLibFallback
            p[Keys.LYRICS_SOURCE_MODE] = next.lyricsSourceMode.name
            p[Keys.ENABLE_SUPERLYRIC] = next.enableSuperLyric
        }
    }

    suspend fun setUsbVolumeDb(valueDb: Int?) {
        context.settingsDataStore.edit { p ->
            if (valueDb == null) p.remove(Keys.USB_VOL_DB) else p[Keys.USB_VOL_DB] = valueDb
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
