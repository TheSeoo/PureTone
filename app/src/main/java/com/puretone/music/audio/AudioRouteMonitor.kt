package com.puretone.music.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

import androidx.annotation.StringRes
import com.puretone.music.R

enum class ActiveRouteType(@StringRes val labelRes: Int) {
    USB_DAC(R.string.route_usb_dac),
    BLUETOOTH(R.string.route_bluetooth),
    WIRED(R.string.route_wired),
    SPEAKER(R.string.route_speaker),
}

data class ActiveAudioRoute(
    val type: ActiveRouteType,
    val deviceName: String,
    val usbDeviceInfo: AudioDeviceInfo? = null,
    val maxSampleRateHz: Int = 48_000,
)

class AudioRouteMonitor(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _activeRoute = MutableStateFlow(computeActiveRoute())
    val activeRoute: StateFlow<ActiveAudioRoute> = _activeRoute.asStateFlow()

    private val _outputDevices = MutableStateFlow(queryOutputDevices())
    val outputDevices: StateFlow<List<AudioDeviceInfo>> = _outputDevices.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }
    }

    fun start() {
        runCatching {
            audioManager.registerAudioDeviceCallback(callback, mainHandler)
        }
        refresh()
    }

    fun stop() {
        runCatching {
            audioManager.unregisterAudioDeviceCallback(callback)
        }
    }

    fun refresh() {
        _outputDevices.value = queryOutputDevices()
        _activeRoute.value = computeActiveRoute()
    }

    private fun queryOutputDevices(): List<AudioDeviceInfo> {
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
    }

    private fun computeActiveRoute(): ActiveAudioRoute {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

        val usb = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }
        if (usb != null) {
            val maxRate = usb.sampleRates.maxOrNull() ?: 96_000
            return ActiveAudioRoute(
                type = ActiveRouteType.USB_DAC,
                deviceName = usb.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Audio DAC",
                usbDeviceInfo = usb,
                maxSampleRateHz = maxRate,
            )
        }

        val wired = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
                it.type == AudioDeviceInfo.TYPE_LINE_DIGITAL
        }
        if (wired != null) {
            val maxRate = wired.sampleRates.maxOrNull() ?: 48_000
            return ActiveAudioRoute(
                type = ActiveRouteType.WIRED,
                deviceName = wired.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.device_wired_default),
                maxSampleRateHz = maxRate,
            )
        }

        val bt = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        }
        if (bt != null) {
            val maxRate = bt.sampleRates.maxOrNull() ?: 48_000
            return ActiveAudioRoute(
                type = ActiveRouteType.BLUETOOTH,
                deviceName = bt.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.device_bt_default),
                maxSampleRateHz = maxRate,
            )
        }

        val speaker = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        val maxRate = speaker?.sampleRates?.maxOrNull()
            ?: audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            ?: 48_000
        return ActiveAudioRoute(
            type = ActiveRouteType.SPEAKER,
            deviceName = context.getString(R.string.device_speaker_default),
            maxSampleRateHz = maxRate,
        )
    }
}
