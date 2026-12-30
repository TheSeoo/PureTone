package com.puretone.music.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.puretone.music.R
import com.puretone.music.data.prefs.AppFontMode
import com.puretone.music.ui.LocalPureToneHaptics
import com.puretone.music.ui.rememberPureToneHaptics

private val FallbackDark = darkColorScheme(
    primary = Color(0xFF93C5FD),
    onPrimary = Color(0xFF0A192F),
    secondary = Color(0xFFCBD5E1),
    background = Color(0xFF0F1014),
    surface = Color(0xFF0F1014),
    surfaceContainer = Color(0xFF1A1C22),
    surfaceContainerHigh = Color(0xFF23262E),
    onBackground = Color(0xFFF4F4F5),
    onSurface = Color(0xFFF4F4F5),
    onSurfaceVariant = Color(0xFFA1A1AA),
)

private val FallbackLight = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF475569),
    background = Color(0xFFFAFAFC),
    surface = Color(0xFFFAFAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    onBackground = Color(0xFF18181B),
    onSurface = Color(0xFF18181B),
    onSurfaceVariant = Color(0xFF52525B),
)

@OptIn(ExperimentalTextApi::class)
private fun gyeolFlexVariant(
    weight: FontWeight,
    style: FontStyle = FontStyle.Normal,
    opsz: Float = 18f,
) = Font(
    resId = R.font.gyeol_flex,
    weight = weight,
    style = style,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight),
        FontVariation.width(100f),
        FontVariation.slant(if (style == FontStyle.Italic) -10f else 0f),
        FontVariation.Setting("opsz", opsz),
        FontVariation.Setting("ROND", 0f),
    ),
)

/**
 * Embedded Gyeol Flex variable font (SIL OFL 1.1) mapped cleanly across every standard weight
 * (100–900) and slant (-10..0) so Android never falls back to Roboto or applies fake-bold distortion.
 */
val GyeolFlexFontFamily = FontFamily(
    gyeolFlexVariant(FontWeight.Thin),
    gyeolFlexVariant(FontWeight.ExtraLight),
    gyeolFlexVariant(FontWeight.Light),
    gyeolFlexVariant(FontWeight.Normal),
    gyeolFlexVariant(FontWeight.Medium),
    gyeolFlexVariant(FontWeight.SemiBold),
    gyeolFlexVariant(FontWeight.Bold),
    gyeolFlexVariant(FontWeight.ExtraBold),
    gyeolFlexVariant(FontWeight.Black),
    gyeolFlexVariant(FontWeight.Normal, FontStyle.Italic),
    gyeolFlexVariant(FontWeight.Medium, FontStyle.Italic),
    gyeolFlexVariant(FontWeight.SemiBold, FontStyle.Italic),
    gyeolFlexVariant(FontWeight.Bold, FontStyle.Italic),
)

private fun buildTypography(family: FontFamily): Typography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = family),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family),
        headlineSmall = base.headlineSmall.copy(fontFamily = family),
        titleLarge = base.titleLarge.copy(fontFamily = family),
        titleMedium = base.titleMedium.copy(fontFamily = family),
        titleSmall = base.titleSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.copy(fontFamily = family),
        bodyMedium = base.bodyMedium.copy(fontFamily = family),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family),
        labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = base.labelSmall.copy(fontFamily = family),
    )
}

private val GyeolFlexTypography = buildTypography(GyeolFlexFontFamily)
private val SystemDefaultTypography = buildTypography(FontFamily.Default)

@Composable
fun PureToneTheme(
    appFontMode: AppFontMode = AppFontMode.GYEOL_FLEX,
    enableHaptics: Boolean = true,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberPureToneHaptics(enabled = enableHaptics)
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDark
        else -> FallbackLight
    }
    val typography = when (appFontMode) {
        AppFontMode.GYEOL_FLEX -> GyeolFlexTypography
        AppFontMode.SYSTEM_DEFAULT -> SystemDefaultTypography
    }
    CompositionLocalProvider(LocalPureToneHaptics provides haptics) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
