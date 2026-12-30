package com.puretone.music.audio

import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.puretone.music.PureToneApp
import com.puretone.music.data.prefs.AppSettings
import com.puretone.music.data.prefs.AudioOutputBackend
import com.puretone.music.lyrics.SuperLyricBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null
    private var activeUseFfmpeg: Boolean = true
    private var activeEnableFloat: Boolean = true

    override fun onCreate() {
        super.onCreate()
        val app = application as PureToneApp
        val initialSettings = runCatching {
            runBlocking { app.settingsRepository.settings.first() }
        }.getOrDefault(AppSettings())

        activeUseFfmpeg = initialSettings.useFfmpegDecoder
        activeEnableFloat = initialSettings.enable32BitFloat

        val exoPlayer = buildExoPlayer(app, initialSettings)
        player = exoPlayer
        mediaSession = MediaSession.Builder(this, exoPlayer).build()

        // React live to decoder/float changes, routing mode, OEM EQ/Spatializer bypass, and Offload
        serviceScope.launch {
            combine(
                app.settingsRepository.settings,
                app.audioRouteMonitor.activeRoute,
            ) { settings, route ->
                Triple(resolveEffectiveBackend(settings, route.type), route, settings)
            }.distinctUntilChanged { a, b ->
                a.first == b.first &&
                    a.second == b.second &&
                    a.third.useFfmpegDecoder == b.third.useFfmpegDecoder &&
                    a.third.enable32BitFloat == b.third.enable32BitFloat &&
                    a.third.bypassOemEffects == b.third.bypassOemEffects &&
                    a.third.enableGapless == b.third.enableGapless
            }.collectLatest { (effective, route, settings) ->
                // Rebuild underlying ExoPlayer seamlessly if FFmpeg or 32-bit Float sink configuration changed
                if (settings.useFfmpegDecoder != activeUseFfmpeg ||
                    settings.enable32BitFloat != activeEnableFloat
                ) {
                    rebuildPlayerPreservingState(app, settings)
                }

                val activePlayer = player ?: return@collectLatest

                val updatedAttrs = buildAudioAttributes(settings.bypassOemEffects)
                activePlayer.setAudioAttributes(updatedAttrs, true)

                val offloadMode = if (effective == AudioOutputBackend.OFFLOAD) {
                    TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                } else {
                    TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                }
                val offloadPrefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(offloadMode)
                    .setIsGaplessSupportRequired(settings.enableGapless)
                    .setIsSpeedChangeSupportRequired(false)
                    .build()
                activePlayer.trackSelectionParameters = activePlayer.trackSelectionParameters
                    .buildUpon()
                    .setAudioOffloadPreferences(offloadPrefs)
                    .build()

                val useUsbExclusive = effective == AudioOutputBackend.USB_EXCLUSIVE
                app.usbDacPreferences.updateActive(
                    enabled = useUsbExclusive,
                    bitPerfectMode = useUsbExclusive,
                )
                if (!useUsbExclusive) {
                    app.usbAudioManager.releaseClaim(delayMs = 0L)
                }
                BitPerfectMixerHelper.applyIfSupported(
                    context = this@PlaybackService,
                    usbDevice = route.usbDeviceInfo,
                    sampleRateHz = route.maxSampleRateHz,
                    enableBitPerfect = effective == AudioOutputBackend.BIT_PERFECT_API34,
                )
            }
        }
    }

    private fun buildAudioAttributes(bypassOemEffects: Boolean): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setSpatializationBehavior(
                if (bypassOemEffects) C.SPATIALIZATION_BEHAVIOR_NEVER
                else C.SPATIALIZATION_BEHAVIOR_AUTO
            )
            .build()

    private fun buildExoPlayer(app: PureToneApp, settings: AppSettings): ExoPlayer {
        val renderersFactory = HiFiRenderersFactory(
            context = this,
            usbAudioManager = app.usbAudioManager,
            useFfmpegDecoder = settings.useFfmpegDecoder,
            enable32BitFloat = settings.enable32BitFloat,
        )
        return ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(buildAudioAttributes(settings.bypassOemEffects), /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    private fun rebuildPlayerPreservingState(app: PureToneApp, settings: AppSettings) {
        val old = player ?: return
        val items = (0 until old.mediaItemCount).map { old.getMediaItemAt(it) }
        val index = old.currentMediaItemIndex.coerceAtLeast(0)
        val posMs = old.currentPosition.coerceAtLeast(0L)
        val wasPlaying = old.playWhenReady && old.playbackState != ExoPlayer.STATE_ENDED
        val shuffle = old.shuffleModeEnabled
        val repeat = old.repeatMode

        activeUseFfmpeg = settings.useFfmpegDecoder
        activeEnableFloat = settings.enable32BitFloat

        val replacement = buildExoPlayer(app, settings)
        replacement.shuffleModeEnabled = shuffle
        replacement.repeatMode = repeat
        if (items.isNotEmpty()) {
            replacement.setMediaItems(items, index.coerceAtMost(items.lastIndex), posMs)
            replacement.prepare()
            replacement.playWhenReady = wasPlaying
        }

        mediaSession?.player = replacement
        player = replacement
        old.release()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        SuperLyricBridge.clear()
        val app = application as PureToneApp
        app.usbAudioManager.releaseClaim(delayMs = 0L)
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }
}
