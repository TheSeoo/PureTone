package com.puretone.music.data.prefs

import androidx.annotation.StringRes
import com.puretone.music.R

enum class OutputRoutingMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    AUTO(R.string.routing_auto_label, R.string.routing_auto_desc),
    MANUAL(R.string.routing_manual_label, R.string.routing_manual_desc),
}

enum class AudioOutputBackend(
    @StringRes val labelRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    FLOAT_PCM(R.string.backend_float_label, R.string.backend_float_short, R.string.backend_float_desc),
    BIT_PERFECT_API34(R.string.backend_bp_label, R.string.backend_bp_short, R.string.backend_bp_desc),
    USB_EXCLUSIVE(R.string.backend_usb_excl_label, R.string.backend_usb_excl_short, R.string.backend_usb_excl_desc),
    DIRECT_PCM(R.string.backend_direct_label, R.string.backend_direct_short, R.string.backend_direct_desc),
    OFFLOAD(R.string.backend_offload_label, R.string.backend_offload_short, R.string.backend_offload_desc),
}

enum class BackgroundStyle(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    FLUID_MESH(R.string.bg_fluid_label, R.string.bg_fluid_desc),
    STATIC_BLUR(R.string.bg_static_label, R.string.bg_static_desc),
    DARK_SOLID(R.string.bg_dark_label, R.string.bg_dark_desc),
    OLED_BLACK(R.string.bg_oled_label, R.string.bg_oled_desc),
}

enum class MonochromeCoverMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    DEEP_CHARCOAL(R.string.mono_charcoal_label, R.string.mono_charcoal_desc),
    AUTO_LIGHT_THEME(R.string.mono_auto_light_label, R.string.mono_auto_light_desc),
    OLED_BLACK(R.string.mono_oled_label, R.string.mono_oled_desc),
}

enum class CoverArtStyle(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    ROUNDED(R.string.cover_rounded_label, R.string.cover_rounded_desc),
    JEWEL_CASE(R.string.cover_jewel_label, R.string.cover_jewel_desc),
    VINYL(R.string.cover_vinyl_label, R.string.cover_vinyl_desc),
}

enum class CoverAspectMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    ORIGINAL_FIT(R.string.cover_aspect_original_label, R.string.cover_aspect_original_desc),
    SQUARE_CROP(R.string.cover_aspect_square_label, R.string.cover_aspect_square_desc),
}

enum class FrameRateMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    AUTO_DYNAMIC(R.string.fps_dynamic_label, R.string.fps_dynamic_desc),
    HIGH_SMOOTH(R.string.fps_high_label, R.string.fps_high_desc),
    BATTERY_60(R.string.fps_60_label, R.string.fps_60_desc),
}

enum class AppFontMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    GYEOL_FLEX(R.string.font_gyeol_flex_label, R.string.font_gyeol_flex_desc),
    SYSTEM_DEFAULT(R.string.font_system_label, R.string.font_system_desc),
}

enum class LyricsAlignMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    START(R.string.align_start_label, R.string.align_start_desc),
    CENTER(R.string.align_center_label, R.string.align_center_desc),
}

enum class LyricsSourceMode(
    @StringRes val labelRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    AUTO(R.string.lyrics_mode_auto_label, R.string.lyrics_mode_auto_short, R.string.lyrics_mode_auto_desc),
    EMBEDDED_ONLY(R.string.lyrics_mode_embedded_label, R.string.lyrics_mode_embedded_short, R.string.lyrics_mode_embedded_desc),
    LRCLIB_PREFERRED(R.string.lyrics_mode_lrclib_label, R.string.lyrics_mode_lrclib_short, R.string.lyrics_mode_lrclib_desc),
}

enum class PlayerBottomAction(
    @StringRes val labelRes: Int,
) {
    REPEAT_SHUFFLE(R.string.action_repeat_shuffle),
    SLEEP_TIMER(R.string.action_sleep_timer),
    AUDIO_PATH(R.string.action_audio_path),
    QUEUE(R.string.action_queue),
    MORE(R.string.action_more),
    LYRICS(R.string.action_lyrics),
    LYRICS_SOURCE(R.string.lyrics_source_sheet_title),
    SEARCH_LYRICS(R.string.player_more_search_lrclib),
    AUDIO_OUTPUT(R.string.action_output_device),
    SETTINGS(R.string.action_settings),
}

const val MAX_PLAYER_BOTTOM_ACTIONS = 6

val DEFAULT_PLAYER_BOTTOM_ACTIONS: List<PlayerBottomAction> = listOf(
    PlayerBottomAction.REPEAT_SHUFFLE,
    PlayerBottomAction.SLEEP_TIMER,
    PlayerBottomAction.AUDIO_PATH,
    PlayerBottomAction.QUEUE,
    PlayerBottomAction.MORE,
)

fun parsePlayerBottomActions(raw: String?): List<PlayerBottomAction> {
    if (raw.isNullOrBlank()) return DEFAULT_PLAYER_BOTTOM_ACTIONS
    val parsed = raw.split(',')
        .mapNotNull { token -> runCatching { PlayerBottomAction.valueOf(token.trim()) }.getOrNull() }
        .distinct()
        .take(MAX_PLAYER_BOTTOM_ACTIONS)
    return parsed.ifEmpty { DEFAULT_PLAYER_BOTTOM_ACTIONS }
}

data class AppSettings(
    val outputRoutingMode: OutputRoutingMode = OutputRoutingMode.AUTO,
    val manualOutputBackend: AudioOutputBackend = AudioOutputBackend.FLOAT_PCM,
    val usbDacPreferredBackend: AudioOutputBackend = AudioOutputBackend.BIT_PERFECT_API34,
    val bluetoothPreferredBackend: AudioOutputBackend = AudioOutputBackend.FLOAT_PCM,
    val wiredSpeakerPreferredBackend: AudioOutputBackend = AudioOutputBackend.FLOAT_PCM,
    val useFfmpegDecoder: Boolean = true,
    val enable32BitFloat: Boolean = true,
    val enableGapless: Boolean = true,
    val bypassOemEffects: Boolean = true,
    val usbHardwareVolumeDb: Int? = null,
    val excludedFolders: Set<String> = emptySet(),
    val minTrackDurationSec: Int = 15,
    val hasCompletedInitialScan: Boolean = false,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.FLUID_MESH,
    val monochromeCoverMode: MonochromeCoverMode = MonochromeCoverMode.DEEP_CHARCOAL,
    val backgroundAnimationSpeed: Float = 1.0f,
    val backgroundScrimAlpha: Float = 0.16f,
    val coverArtStyle: CoverArtStyle = CoverArtStyle.ROUNDED,
    val coverAspectMode: CoverAspectMode = CoverAspectMode.ORIGINAL_FIT,
    val frameRateMode: FrameRateMode = FrameRateMode.AUTO_DYNAMIC,
    val appFontMode: AppFontMode = AppFontMode.GYEOL_FLEX,
    val enableHapticFeedback: Boolean = true,
    val useExpressiveSeekbar: Boolean = true,
    val showSeekbarLyricsBubble: Boolean = true,
    val showSongSections: Boolean = true,
    val showAudioSpecBadge: Boolean = true,
    val showInlineLyricsOnCover: Boolean = true,
    val playerBottomActions: List<PlayerBottomAction> = DEFAULT_PLAYER_BOTTOM_ACTIONS,
    val lyricsFontSizeSp: Float = 28f,
    val lyricsAlignment: LyricsAlignMode = LyricsAlignMode.START,
    val lyricsBlurStrength: Float = 1.0f,
    val enableWordByWordHighlight: Boolean = true,
    val rightAlignDuetVocals: Boolean = true,
    val enableLrcLibFallback: Boolean = true,
    val lyricsSourceMode: LyricsSourceMode = LyricsSourceMode.AUTO,
    val enableSuperLyric: Boolean = true,
)
