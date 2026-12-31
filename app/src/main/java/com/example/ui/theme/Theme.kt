package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.model.FlightSuitability
import com.example.data.model.RiskLevel

@Immutable
data class MeteoExtendedColors(
    val safe: Color,
    val safeContainer: Color,
    val caution: Color,
    val cautionContainer: Color,
    val hazard: Color,
    val hazardContainer: Color,
    val frost: Color,
    val warm: Color,
    val cloudSlab: Color,
    val cardBorder: Color,
    val surfaceGlass: Color,
    val chromeSurface: Color,
    val isDark: Boolean
) {
    fun riskColor(risk: RiskLevel): Color = when (risk) {
        RiskLevel.LOW -> safe
        RiskLevel.MODERATE -> caution
        RiskLevel.HIGH -> hazard
        RiskLevel.UNKNOWN -> frost
    }

    fun riskContainerColor(risk: RiskLevel): Color = when (risk) {
        RiskLevel.LOW -> safeContainer
        RiskLevel.MODERATE -> cautionContainer
        RiskLevel.HIGH -> hazardContainer
        RiskLevel.UNKNOWN -> surfaceGlass
    }

    fun suitabilityColor(suitability: FlightSuitability): Color = when (suitability) {
        FlightSuitability.SUITABLE -> safe
        FlightSuitability.LIMITED -> caution
        FlightSuitability.UNSUITABLE -> hazard
        FlightSuitability.UNKNOWN -> frost
    }

    fun suitabilityContainerColor(suitability: FlightSuitability): Color = when (suitability) {
        FlightSuitability.SUITABLE -> safeContainer
        FlightSuitability.LIMITED -> cautionContainer
        FlightSuitability.UNSUITABLE -> hazardContainer
        FlightSuitability.UNKNOWN -> surfaceGlass
    }
}

private val DarkMeteoExtended = MeteoExtendedColors(
    safe = EmeraldSafeDark,
    safeContainer = EmeraldSafeBgDark,
    caution = AmberCautionDark,
    cautionContainer = AmberCautionBgDark,
    hazard = CrimsonHazardDark,
    hazardContainer = CrimsonHazardBgDark,
    frost = FrostBlueDark,
    warm = WarmTempDark,
    cloudSlab = CloudSlabDark,
    cardBorder = StratosphereBorder,
    surfaceGlass = Color(0xCC0D1E36),
    chromeSurface = StratosphereSurface,
    isDark = true
)

private val LightMeteoExtended = MeteoExtendedColors(
    safe = EmeraldSafeLight,
    safeContainer = EmeraldSafeBgLight,
    caution = AmberCautionLight,
    cautionContainer = AmberCautionBgLight,
    hazard = CrimsonHazardLight,
    hazardContainer = CrimsonHazardBgLight,
    frost = FrostBlueLight,
    warm = WarmTempLight,
    cloudSlab = CloudSlabLight,
    cardBorder = CockpitLightBorder,
    surfaceGlass = Color(0xF0F3F6FA),
    chromeSurface = CockpitLightChrome,
    isDark = false
)

val LocalMeteoColors = staticCompositionLocalOf { DarkMeteoExtended }

private val DarkColorScheme = darkColorScheme(
    primary = SkyCyan,
    onPrimary = StratosphereBg,
    primaryContainer = StratosphereSurfaceHigh,
    onPrimaryContainer = SkyIce,
    secondary = EmeraldSafeDark,
    onSecondary = StratosphereBg,
    secondaryContainer = EmeraldSafeBgDark,
    onSecondaryContainer = EmeraldSafeDark,
    tertiary = AmberCautionDark,
    onTertiary = StratosphereBg,
    background = StratosphereBg,
    onBackground = InkMoonlight,
    surface = StratosphereSurface,
    onSurface = InkMoonlight,
    surfaceVariant = StratosphereSurfaceHigh,
    onSurfaceVariant = InkSlate,
    outline = StratosphereBorder,
    error = CrimsonHazardDark,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = AviationBlue,
    onPrimary = Color.White,
    primaryContainer = CockpitLightPrimaryContainer,
    onPrimaryContainer = AviationDeepBlue,
    secondary = EmeraldSafeLight,
    onSecondary = Color.White,
    secondaryContainer = EmeraldSafeBgLight,
    onSecondaryContainer = EmeraldSafeLight,
    tertiary = AmberCautionLight,
    onTertiary = Color.White,
    background = CockpitLightBg,
    onBackground = InkObsidian,
    surface = CockpitLightSurface,
    onSurface = InkObsidian,
    surfaceVariant = CockpitLightSurfaceHigh,
    onSurfaceVariant = InkSteel,
    outline = CockpitLightBorder,
    error = CrimsonHazardLight,
    onError = Color.White
)

@Composable
fun KesanMeteoTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = if (darkTheme) DarkMeteoExtended else LightMeteoExtended

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalMeteoColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
