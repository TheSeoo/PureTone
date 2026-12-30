package com.puretone.music.ui.player

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.puretone.music.data.prefs.MonochromeCoverMode
import kotlin.math.max
import kotlin.math.min

data class PlayerPalette(
    val color1: Color,
    val color2: Color,
    val color3: Color,
    val color4: Color,
    val isLightBackground: Boolean,
    val onBackgroundPrimary: Color,
    val onBackgroundSecondary: Color,
    val scrimColor: Color,
    val isMonochromeDetected: Boolean,
)

/**
 * Extracts visually faithful, vibrant fluid background colors from album art.
 *
 * Key improvement: white-paper illustrations with colorful focal subjects (e.g. coral/peach
 * on white background) are NOT misclassified as monochrome gray — colorful pixels are sampled
 * directly and prioritized over white/gray margins, with gentle lightness clamping so backgrounds
 * stay luminous and true to the artwork instead of turning harsh dark charcoal.
 */
object ArtworkColorExtractor {

    fun defaultDarkPalette(): PlayerPalette = PlayerPalette(
        color1 = Color(0xFF283040),
        color2 = Color(0xFF141821),
        color3 = Color(0xFF212B3B),
        color4 = Color(0xFF344056),
        isLightBackground = false,
        onBackgroundPrimary = Color(0xFFFAFAFC),
        onBackgroundSecondary = Color(0xC2FFFFFF),
        scrimColor = Color.Black,
        isMonochromeDetected = true,
    )

    fun extract(bitmap: Bitmap?, monochromeMode: MonochromeCoverMode): PlayerPalette {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
            return defaultDarkPalette()
        }
        val softwareBmp = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return defaultDarkPalette()
        } else bitmap

        val scaled = if (softwareBmp.width > 64 || softwareBmp.height > 64) {
            Bitmap.createScaledBitmap(softwareBmp, 64, 64, true)
        } else softwareBmp

        val stats = computeStats(scaled)
        val palette = Palette.from(scaled).maximumColorCount(12).generate()
        if (scaled !== bitmap && scaled !== softwareBmp) {
            runCatching { scaled.recycle() }
        }
        if (softwareBmp !== bitmap) {
            runCatching { softwareBmp.recycle() }
        }

        // Prefer genuinely colorful swatches, filtering out washed-out white/gray paper margins
        val paletteSwatches = listOfNotNull(
            palette.vibrantSwatch?.rgb,
            palette.lightVibrantSwatch?.rgb,
            palette.darkVibrantSwatch?.rgb,
            palette.mutedSwatch?.rgb,
            palette.darkMutedSwatch?.rgb,
            palette.dominantSwatch?.rgb,
        ).distinct()

        val colorfulPaletteSwatches = paletteSwatches.filter { rgb ->
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(rgb, hsv)
            hsv[1] >= 0.16f && hsv[2] in 0.16f..0.98f
        }

        val chosenRgb = (colorfulPaletteSwatches + stats.topColorfulBuckets + paletteSwatches).distinct()

        return buildPaletteFromStats(
            rawRgbList = chosenRgb,
            meanLuminance = stats.meanLuminance,
            meanSaturation = stats.meanSaturation,
            monochromeMode = monochromeMode,
            colorfulRatio = stats.colorfulRatio,
        )
    }

    /**
     * Pure JVM-testable palette builder.
     */
    fun buildPaletteFromStats(
        rawRgbList: List<Int>,
        meanLuminance: Float,
        meanSaturation: Float,
        monochromeMode: MonochromeCoverMode,
        colorfulRatio: Float = if (meanSaturation >= 0.14f) 0.25f else 0f,
    ): PlayerPalette {
        val isMonochrome = colorfulRatio < 0.025f &&
            (meanSaturation < 0.14f || (meanLuminance > 0.78f && meanSaturation < 0.22f) || meanLuminance < 0.10f)

        if (isMonochrome) {
            return when (monochromeMode) {
                MonochromeCoverMode.AUTO_LIGHT_THEME -> {
                    if (meanLuminance > 0.65f) {
                        PlayerPalette(
                            color1 = Color(0xFFF6F6F8),
                            color2 = Color(0xFFECEEF2),
                            color3 = Color(0xFFFDFDFE),
                            color4 = Color(0xFFE4E7EC),
                            isLightBackground = true,
                            onBackgroundPrimary = Color(0xFF141418),
                            onBackgroundSecondary = Color(0xFF4B5563),
                            scrimColor = Color.White,
                            isMonochromeDetected = true,
                        )
                    } else {
                        PlayerPalette(
                            color1 = Color(0xFF232833),
                            color2 = Color(0xFF11141A),
                            color3 = Color(0xFF2A3140),
                            color4 = Color(0xFF171B24),
                            isLightBackground = false,
                            onBackgroundPrimary = Color(0xFFFAFAFC),
                            onBackgroundSecondary = Color(0xC2FFFFFF),
                            scrimColor = Color.Black,
                            isMonochromeDetected = true,
                        )
                    }
                }
                MonochromeCoverMode.OLED_BLACK -> PlayerPalette(
                    color1 = Color.Black,
                    color2 = Color.Black,
                    color3 = Color(0xFF09090B),
                    color4 = Color.Black,
                    isLightBackground = false,
                    onBackgroundPrimary = Color(0xFFFAFAFC),
                    onBackgroundSecondary = Color(0xB0FFFFFF),
                    scrimColor = Color.Black,
                    isMonochromeDetected = true,
                )
                MonochromeCoverMode.DEEP_CHARCOAL -> PlayerPalette(
                    color1 = Color(0xFF262B36),
                    color2 = Color(0xFF0D0F14),
                    color3 = Color(0xFF1D2430),
                    color4 = Color(0xFF313949),
                    isLightBackground = false,
                    onBackgroundPrimary = Color(0xFFFAFAFC),
                    onBackgroundSecondary = Color(0xC4FFFFFF),
                    scrimColor = Color.Black,
                    isMonochromeDetected = true,
                )
            }
        }

        // Colorful artwork (including bright/white-margin covers with colorful subjects):
        // Preserve actual hue faithfully and keep lightness bright & airy rather than muddy dark.
        val seeds = rawRgbList.toMutableList()
        val primarySeed = seeds.firstOrNull() ?: 0xFFE06D53.toInt()
        while (seeds.size < 4) {
            val shift = when (seeds.size) {
                1 -> 26f
                2 -> -24f
                else -> 48f
            }
            seeds += shiftHueRgb(primarySeed, shift)
        }

        val c1 = clampHsl(seeds[0], satMin = 0.45f, satMax = 0.82f, lightMin = 0.28f, lightMax = 0.46f)
        val c2 = clampHsl(seeds[1], satMin = 0.30f, satMax = 0.62f, lightMin = 0.16f, lightMax = 0.28f)
        val c3 = clampHsl(seeds[2], satMin = 0.42f, satMax = 0.80f, lightMin = 0.25f, lightMax = 0.44f)
        val c4 = clampHsl(seeds[3], satMin = 0.48f, satMax = 0.85f, lightMin = 0.34f, lightMax = 0.52f)

        return PlayerPalette(
            color1 = c1,
            color2 = c2,
            color3 = c3,
            color4 = c4,
            isLightBackground = false,
            onBackgroundPrimary = Color(0xFFFAFAFC),
            onBackgroundSecondary = Color(0xD4FFFFFF),
            scrimColor = Color.Black,
            isMonochromeDetected = false,
        )
    }

    fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = fg.luminance().toDouble()
        val l2 = bg.luminance().toDouble()
        val bright = max(l1, l2)
        val dark = min(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    private fun clampHsl(
        rgb: Int,
        satMin: Float,
        satMax: Float,
        lightMin: Float,
        lightMax: Float,
    ): Color {
        val hsl = rgbToHslPure(rgb)
        hsl[1] = hsl[1].coerceIn(satMin, satMax)
        hsl[2] = hsl[2].coerceIn(lightMin, lightMax)
        return Color(hslToRgbPure(hsl[0], hsl[1], hsl[2]))
    }

    private fun shiftHueRgb(rgb: Int, degrees: Float): Int {
        val hsl = rgbToHslPure(rgb)
        hsl[0] = (hsl[0] + degrees + 360f) % 360f
        return hslToRgbPure(hsl[0], hsl[1], hsl[2])
    }

    private fun rgbToHslPure(rgb: Int): FloatArray {
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - kotlin.math.abs(2f * l - 1f))
        val h = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    private fun hslToRgbPure(h: Float, s: Float, l: Float): Int {
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val x = c * (1f - kotlin.math.abs(((h / 60f) % 2f) - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).toInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).toInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private data class BitmapStats(
        val meanLuminance: Float,
        val meanSaturation: Float,
        val colorfulRatio: Float,
        val topColorfulBuckets: List<Int>,
    )

    private fun computeStats(bitmap: Bitmap): BitmapStats {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var sumLum = 0.0
        var sumSat = 0.0
        val hsv = FloatArray(3)
        var count = 0
        var colorfulCount = 0

        // Coarse hue histogram (12 bins of 30 degrees) to catch colorful accents even on huge white backgrounds
        val binCounts = IntArray(12)
        val binSumR = LongArray(12)
        val binSumG = LongArray(12)
        val binSumB = LongArray(12)

        for (px in pixels) {
            if (AndroidColor.alpha(px) < 128) continue
            AndroidColor.colorToHSV(px, hsv)
            sumLum += ColorUtils.calculateLuminance(px)
            sumSat += hsv[1]
            count++
            if (hsv[1] >= 0.20f && hsv[2] in 0.16f..0.95f) {
                colorfulCount++
                val bin = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                binCounts[bin]++
                binSumR[bin] += AndroidColor.red(px)
                binSumG[bin] += AndroidColor.green(px)
                binSumB[bin] += AndroidColor.blue(px)
            }
        }
        if (count == 0) return BitmapStats(0.1f, 0f, 0f, emptyList())

        val topBuckets = binCounts.indices
            .filter { binCounts[it] > 0 }
            .sortedByDescending { binCounts[it] }
            .take(4)
            .map { bin ->
                val c = binCounts[bin]
                AndroidColor.rgb(
                    (binSumR[bin] / c).toInt(),
                    (binSumG[bin] / c).toInt(),
                    (binSumB[bin] / c).toInt(),
                )
            }

        return BitmapStats(
            meanLuminance = (sumLum / count).toFloat(),
            meanSaturation = (sumSat / count).toFloat(),
            colorfulRatio = colorfulCount.toFloat() / count.toFloat(),
            topColorfulBuckets = topBuckets,
        )
    }
}
