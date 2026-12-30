package com.puretone.music.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.ostrichbat2k.usbdac.UsbAudioManager
import org.ostrichbat2k.usbdac.UsbDacPreferences
import org.ostrichbat2k.usbdac.streaming.RoutingAudioSink
import java.util.concurrent.CopyOnWriteArraySet

class PureToneUsbDacPreferences(
    initialVolumeDb: Int?,
    private val onPersistVolumeDb: suspend (Int?) -> Unit,
) : UsbDacPreferences {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val listeners = CopyOnWriteArraySet<UsbDacPreferences.Listener>()

    @Volatile
    private var _enabled: Boolean = false

    @Volatile
    private var _bitPerfectMode: Boolean = false

    @Volatile
    private var _volumeDb: Int? = initialVolumeDb

    override val enabled: Boolean get() = _enabled
    override val bitPerfectMode: Boolean get() = _bitPerfectMode

    override var volumeDb: Int?
        get() = _volumeDb
        set(value) {
            _volumeDb = value
            scope.launch { onPersistVolumeDb(value) }
        }

    override val abxTestMode: Boolean get() = false
    override val volumeStepPercent: Int get() = 4
    override val maxVolumePercent: Int get() = UsbDacPreferences.DEFAULT_MAX_VOLUME_PERCENT
    override val manualReleaseControl: Boolean get() = false

    fun updateActive(enabled: Boolean, bitPerfectMode: Boolean) {
        val enabledChanged = _enabled != enabled
        val bpChanged = _bitPerfectMode != bitPerfectMode
        _enabled = enabled
        _bitPerfectMode = bitPerfectMode
        if (enabledChanged) listeners.forEach { it.onUsbEnabledChanged() }
        if (bpChanged) listeners.forEach { it.onBitPerfectModeChanged() }
    }

    override fun registerListener(listener: UsbDacPreferences.Listener) {
        listeners.add(listener)
    }

    override fun unregisterListener(listener: UsbDacPreferences.Listener) {
        listeners.remove(listener)
    }
}

object BitPerfectMixerHelper {
    private const val TAG = "BitPerfectMixerHelper"

    fun applyIfSupported(
        context: Context,
        usbDevice: AudioDeviceInfo?,
        sampleRateHz: Int,
        enableBitPerfect: Boolean,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        if (!enableBitPerfect || usbDevice == null) {
            if (usbDevice != null) {
                runCatching { audioManager.clearPreferredMixerAttributes(attrs, usbDevice) }
            }
            return false
        }

        return runCatching {
            val supported = audioManager.getSupportedMixerAttributes(usbDevice)
            val bitPerfectAttrs = supported.filter {
                it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
            }
            val match = bitPerfectAttrs.firstOrNull {
                it.format.sampleRate == sampleRateHz &&
                    it.format.channelMask == AudioFormat.CHANNEL_OUT_STEREO
            } ?: bitPerfectAttrs.firstOrNull {
                it.format.sampleRate == sampleRateHz
            } ?: bitPerfectAttrs.firstOrNull()

            if (match != null) {
                audioManager.setPreferredMixerAttributes(attrs, usbDevice, match)
            } else {
                false
            }
        }.getOrDefault(false)
    }
}

@OptIn(UnstableApi::class)
class HiFiRenderersFactory(
    context: Context,
    private val usbAudioManager: UsbAudioManager,
    private val useFfmpegDecoder: Boolean,
    private val enable32BitFloat: Boolean,
) : NextRenderersFactory(context) {

    init {
        setEnableDecoderFallback(true)
        setExtensionRendererMode(
            if (useFfmpegDecoder) EXTENSION_RENDERER_MODE_PREFER
            else EXTENSION_RENDERER_MODE_OFF
        )
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        val fallbackSink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enable32BitFloat)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(emptyArray())
            .build()
        return RoutingAudioSink(usbAudioManager, fallback = fallbackSink)
    }
}
