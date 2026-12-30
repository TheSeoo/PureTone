package com.puretone.music.ui

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * Crisp, low-latency haptic feedback controller tuned for Android linear motors (O-Haptics / QTI).
 * Prefers native View HapticFeedbackConstants and falls back cleanly to predefined VibrationEffect
 * primitives if view-level touch haptics are suppressed by custom ROM settings.
 */
@Immutable
class PureToneHaptics(
    private val view: View?,
    private val vibrator: Vibrator?,
    val enabled: Boolean,
) {
    /** Standard button, icon, tab, chip, switch, or row tap. */
    fun tap() {
        if (!enabled) return
        val performed = view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) == true
        if (!performed) {
            vibratePredefined(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.EFFECT_TICK else -1,
                fallbackMs = 8L,
            )
        }
    }

    /** Primary action click (Play/Pause, FAB, Reset, Apply, Pull-to-refresh). */
    fun click() {
        if (!enabled) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        val performed = view?.performHapticFeedback(constant) == true
        if (!performed) {
            vibratePredefined(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.EFFECT_CLICK else -1,
                fallbackMs = 12L,
            )
        }
    }

    /** Subtle micro-tick for 1-unit slider snaps, scrub section markers, and pull-dismiss threshold. */
    fun tick() {
        if (!enabled) return
        val performed = view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) == true
        if (!performed) {
            vibratePredefined(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.EFFECT_TICK else -1,
                fallbackMs = 6L,
            )
        }
    }

    private fun vibratePredefined(effectId: Int, fallbackMs: Long) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && effectId >= 0) {
                val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)
                vib.vibrate(VibrationEffect.createPredefined(effectId), attrs)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && effectId >= 0) {
                vib.vibrate(VibrationEffect.createPredefined(effectId))
            } else {
                vib.vibrate(VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}

val LocalPureToneHaptics = staticCompositionLocalOf {
    PureToneHaptics(view = null, vibrator = null, enabled = false)
}

@Composable
fun rememberPureToneHaptics(enabled: Boolean): PureToneHaptics {
    val view = LocalView.current
    val context = LocalContext.current
    val vibrator = remember(context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }
    return remember(view, vibrator, enabled) {
        PureToneHaptics(view = view, vibrator = vibrator, enabled = enabled)
    }
}
