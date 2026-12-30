package com.puretone.music.audio

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import com.puretone.music.R
import com.puretone.music.data.prefs.AppSettings
import com.puretone.music.data.prefs.AudioOutputBackend
import com.puretone.music.data.prefs.OutputRoutingMode
import com.puretone.music.data.prefs.SettingsRepository
import org.ostrichbat2k.usbdac.UsbAudioManager

data class OutputDeviceCapability(
    val name: String,
    val typeLabel: String,
    val sampleRates: List<Int>,
    val supportsBitPerfectNow: Boolean,
)

data class RecommendedAudioConfig(
    val routingMode: OutputRoutingMode,
    val usbDacBackend: AudioOutputBackend,
    val bluetoothBackend: AudioOutputBackend,
    val wiredSpeakerBackend: AudioOutputBackend,
    val useFfmpegDecoder: Boolean,
    val enable32BitFloat: Boolean,
    val enableGapless: Boolean,
    val bypassOemEffects: Boolean,
    val reasons: List<String>,
)

data class AudioProbeReport(
    val probedAtMs: Long,
    val deviceModel: String,
    val androidVersionLabel: String,
    val halSampleRateHz: Int,
    val halFramesPerBuffer: Int,
    val activeRouteLabel: String,
    val activeRouteType: ActiveRouteType,
    val connectedDevices: List<OutputDeviceCapability>,
    val api34BitPerfectStatus: String,
    val supportsApi34BitPerfect: Boolean,
    val supportsDirectPcm24: Boolean,
    val supportsDirectFloat: Boolean,
    val supportsOffload: Boolean,
    val supportsOemBypassDirect: Boolean,
    val oemBypassStatus: String,
    val hasUsbHostFeature: Boolean,
    val usbExclusiveDriverReady: Boolean,
    val attachedUacDevicesCount: Int,
    val ffmpegDecoderReady: Boolean,
    val recommended: RecommendedAudioConfig,
)

object AudioCapabilityProber {

    /**
     * Purely read-only and completely silent capability probe.
     * Never plays audio or modifies device volume.
     */
    fun probe(context: Context, usbAudioManager: UsbAudioManager?): AudioProbeReport {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val halRate = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            ?: usbAudioManager?.halOutputSampleRate()
            ?: 48_000
        val halFrames = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 0

        val musicAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val deviceCaps = outputs.map { info ->
            val bitPerfectHere = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                isUsbType(info.type)
            ) {
                runCatching {
                    audioManager.getSupportedMixerAttributes(info).any {
                        it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
                    }
                }.getOrDefault(false)
            } else false

            OutputDeviceCapability(
                name = info.productName?.toString()?.takeIf { it.isNotBlank() } ?: deviceTypeLabel(context, info.type),
                typeLabel = deviceTypeLabel(context, info.type),
                sampleRates = info.sampleRates.toList().sorted(),
                supportsBitPerfectNow = bitPerfectHere,
            )
        }

        val usbOutputs = outputs.filter { isUsbType(it.type) }
        val (supportsBitPerfect, bitPerfectStatus) = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                false to context.getString(R.string.probe_bp_pre14)
            }
            usbOutputs.isEmpty() -> {
                true to context.getString(R.string.probe_bp_no_usb)
            }
            else -> {
                val verified = usbOutputs.any { dev ->
                    runCatching {
                        audioManager.getSupportedMixerAttributes(dev).any {
                            it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
                        }
                    }.getOrDefault(false)
                }
                if (verified) {
                    true to context.getString(R.string.probe_bp_verified)
                } else {
                    false to context.getString(R.string.probe_bp_blocked)
                }
            }
        }

        val supportsDirectPcm24 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val format24 = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_24BIT_PACKED)
                    .setSampleRate(96_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
                AudioManager.getDirectPlaybackSupport(format24, musicAttrs) !=
                    AudioManager.DIRECT_PLAYBACK_NOT_SUPPORTED
            }.getOrDefault(false)
        } else false

        val supportsDirectFloat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val formatFloat = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(96_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
                AudioManager.getDirectPlaybackSupport(formatFloat, musicAttrs) !=
                    AudioManager.DIRECT_PLAYBACK_NOT_SUPPORTED
            }.getOrDefault(false)
        } else false

        val supportsOffload = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val flacFormat = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_MP3)
                    .setSampleRate(44_100)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
                AudioManager.isOffloadedPlaybackSupported(flacFormat, musicAttrs)
            }.getOrDefault(false)
        } else false

        val hasUsbHost = context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        val attachedUacCount = usbAudioManager?.devices?.value?.size ?: 0
        val ffmpegReady = runCatching {
            Class.forName("io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegAudioRenderer")
            true
        }.getOrDefault(false)

        val spatializerAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            runCatching { audioManager.spatializer.isAvailable }.getOrDefault(false)
        } else false
        val supportsOemBypassDirect = supportsDirectFloat || supportsDirectPcm24 || supportsBitPerfect || hasUsbHost
        val oemBypassStatus = when {
            (supportsDirectFloat || supportsDirectPcm24) && spatializerAvailable ->
                context.getString(R.string.probe_oem_bypass_direct_and_spatial)
            supportsDirectFloat || supportsDirectPcm24 ->
                context.getString(R.string.probe_oem_bypass_direct)
            supportsBitPerfect || hasUsbHost ->
                context.getString(R.string.probe_oem_bypass_usb_only)
            else ->
                context.getString(R.string.probe_oem_bypass_partial)
        }

        val activeRoute = when {
            usbOutputs.isNotEmpty() -> ActiveRouteType.USB_DAC to (usbOutputs.first().productName?.toString()
                ?: context.getString(R.string.device_usb_default))
            outputs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES } ->
                ActiveRouteType.WIRED to context.getString(R.string.device_wired_default)
            outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP } -> {
                val bt = outputs.first { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
                ActiveRouteType.BLUETOOTH to (bt.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.device_bt_default))
            }
            else -> ActiveRouteType.SPEAKER to context.getString(R.string.device_speaker_default)
        }

        val reasons = mutableListOf<String>()
        val recUsbBackend = when {
            supportsBitPerfect -> {
                reasons += context.getString(R.string.probe_reason_usb_bp)
                AudioOutputBackend.BIT_PERFECT_API34
            }
            hasUsbHost -> {
                reasons += context.getString(R.string.probe_reason_usb_excl)
                AudioOutputBackend.USB_EXCLUSIVE
            }
            else -> {
                reasons += context.getString(R.string.probe_reason_usb_float)
                AudioOutputBackend.FLOAT_PCM
            }
        }
        val recBtBackend = AudioOutputBackend.FLOAT_PCM.also {
            reasons += context.getString(R.string.probe_reason_bt)
        }
        val recWiredBackend = if (supportsDirectFloat || supportsDirectPcm24) {
            reasons += context.getString(R.string.probe_reason_wired_direct)
            AudioOutputBackend.DIRECT_PCM
        } else {
            reasons += context.getString(R.string.probe_reason_wired_float)
            AudioOutputBackend.FLOAT_PCM
        }
        reasons += context.getString(
            if (supportsOemBypassDirect) R.string.probe_reason_oem_bypass_on else R.string.probe_reason_oem_bypass_partial
        )
        if (ffmpegReady) {
            reasons += context.getString(R.string.probe_reason_ffmpeg)
        }

        val recommended = RecommendedAudioConfig(
            routingMode = OutputRoutingMode.AUTO,
            usbDacBackend = recUsbBackend,
            bluetoothBackend = recBtBackend,
            wiredSpeakerBackend = recWiredBackend,
            useFfmpegDecoder = ffmpegReady,
            enable32BitFloat = true,
            enableGapless = true,
            bypassOemEffects = true,
            reasons = reasons,
        )

        return AudioProbeReport(
            probedAtMs = System.currentTimeMillis(),
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            halSampleRateHz = halRate,
            halFramesPerBuffer = halFrames,
            activeRouteLabel = activeRoute.second,
            activeRouteType = activeRoute.first,
            connectedDevices = deviceCaps,
            api34BitPerfectStatus = bitPerfectStatus,
            supportsApi34BitPerfect = supportsBitPerfect,
            supportsDirectPcm24 = supportsDirectPcm24,
            supportsDirectFloat = supportsDirectFloat,
            supportsOffload = supportsOffload,
            supportsOemBypassDirect = supportsOemBypassDirect,
            oemBypassStatus = oemBypassStatus,
            hasUsbHostFeature = hasUsbHost,
            usbExclusiveDriverReady = hasUsbHost,
            attachedUacDevicesCount = attachedUacCount,
            ffmpegDecoderReady = ffmpegReady,
            recommended = recommended,
        )
    }

    suspend fun applyRecommended(settingsRepository: SettingsRepository, config: RecommendedAudioConfig) {
        settingsRepository.update { s ->
            s.copy(
                outputRoutingMode = config.routingMode,
                usbDacPreferredBackend = config.usbDacBackend,
                bluetoothPreferredBackend = config.bluetoothBackend,
                wiredSpeakerPreferredBackend = config.wiredSpeakerBackend,
                useFfmpegDecoder = config.useFfmpegDecoder,
                enable32BitFloat = config.enable32BitFloat,
                enableGapless = config.enableGapless,
                bypassOemEffects = config.bypassOemEffects,
            )
        }
    }

    private fun isUsbType(type: Int): Boolean =
        type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_USB_ACCESSORY

    private fun deviceTypeLabel(context: Context, type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> context.getString(R.string.device_speaker_default)
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> context.getString(R.string.device_earpiece)
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> context.getString(R.string.device_wired_default)
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> context.getString(R.string.device_wired_default)
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> context.getString(R.string.device_bt_default)
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> context.getString(R.string.device_bt_sco)
        AudioDeviceInfo.TYPE_USB_DEVICE -> context.getString(R.string.device_usb_device)
        AudioDeviceInfo.TYPE_USB_HEADSET -> context.getString(R.string.device_usb_headset)
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> context.getString(R.string.device_usb_accessory)
        AudioDeviceInfo.TYPE_HDMI -> context.getString(R.string.device_hdmi)
        AudioDeviceInfo.TYPE_BLE_HEADSET -> context.getString(R.string.device_le_headset)
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> context.getString(R.string.device_le_speaker)
        else -> context.getString(R.string.device_other, type)
    }
}

fun resolveEffectiveBackend(settings: AppSettings, routeType: ActiveRouteType): AudioOutputBackend {
    return when (settings.outputRoutingMode) {
        OutputRoutingMode.MANUAL -> settings.manualOutputBackend
        OutputRoutingMode.AUTO -> when (routeType) {
            ActiveRouteType.USB_DAC -> settings.usbDacPreferredBackend
            ActiveRouteType.BLUETOOTH -> settings.bluetoothPreferredBackend
            ActiveRouteType.WIRED, ActiveRouteType.SPEAKER -> settings.wiredSpeakerPreferredBackend
        }
    }
}
