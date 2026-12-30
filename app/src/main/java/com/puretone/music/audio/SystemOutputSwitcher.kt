package com.puretone.music.audio

import android.content.Context
import android.content.Intent
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings

/**
 * Opens the native Android System Media Output Switcher (speaker / Bluetooth / USB DAC dialog).
 * Falls back cleanly to false if the OEM or OS version rejects it so the app can display
 * its own Audio Signal Path bottom sheet instead.
 */
object SystemOutputSwitcher {

    fun open(context: Context): Boolean {
        // 1. Official Android 14+ (API 34+) MediaRouter2 System Output Switcher
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val ok = runCatching {
                MediaRouter2.getInstance(context).showSystemOutputSwitcher()
            }.getOrDefault(false)
            if (ok) return true
        }

        // 2. SystemUI Media Output Dialog broadcast (Android 11–13 / OEM fallback)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sent = runCatching {
                val intent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                    .setPackage("com.android.systemui")
                    .putExtra("package_name", context.packageName)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                context.sendBroadcast(intent)
                true
            }.getOrDefault(false)
            if (sent) return true
        }

        // 3. Last resort: system volume panel (includes output switcher pill on modern Android)
        return runCatching {
            val panel = Intent(Settings.Panel.ACTION_VOLUME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(panel)
            true
        }.getOrDefault(false)
    }
}
