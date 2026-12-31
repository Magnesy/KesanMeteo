package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.HourlyCloudProfile
import com.example.data.model.KesanWeatherReport
import com.example.data.model.SurfaceWindAdvisoryLevel
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoIcons
import com.example.ui.theme.MeteoMonoMedium
import com.example.ui.theme.MeteoMonoSmall

private val REPORT_MONTH_REGEX = Regex("""\d{2}[./-](\d{2})[./-]\d{4}""")

/**
 * Everyday 10-hour ground weather outlook card for non-aviation weather tracking:
 * displays 10-hour feels-like min–max range, hourly sky icon, air & feels-like temperatures,
 * and a concise surface wind advisory only when surface winds are high.
 */
@Composable
fun GroundWeatherOutlookCard(
    report: KesanWeatherReport,
    onTapHour: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val outlook = report.groundWeatherOutlook ?: return
    if (!outlook.hasTemperatureData && !outlook.hasWindAdvisory) return

    val lang = LocalAppLanguage.current
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val hours = report.hourlyCloudProfile
    val reportMonth = remember(report.lastUpdated) {
        REPORT_MONTH_REGEX.find(report.lastUpdated)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ground_weather_outlook_card"),
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, meteoColors.cardBorder),
        shadowElevation = if (meteoColors.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = MeteoIcons.Thermostat,
                        contentDescription = MeteoI18n.text(lang, "Yer hava durumu", "Ground weather"),
                        tint = meteoColors.warm,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = MeteoI18n.text(
                            lang,
                            "Yer Hava Durumu",
                            "Ground Weather"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Everyday high surface wind advisory (shown ONLY when 10h surface wind is high)
            if (outlook.hasWindAdvisory) {
                val isStrong = outlook.windAdvisoryLevel == SurfaceWindAdvisoryLevel.STRONG
                val advColor = if (isStrong) meteoColors.hazard else meteoColors.caution
                val advBg = if (isStrong) meteoColors.hazardContainer else meteoColors.cautionContainer
                val peakKmh = MeteoFormat.windSpeedKmh(outlook.peakWindGustKt, lang)
                val peakKt = MeteoFormat.windSpeed(outlook.peakWindGustKt, lang)
                val hoursSuffix = if (outlook.peakWindHoursLabel.isNotBlank()) " (${outlook.peakWindHoursLabel})" else ""
                val advisoryText = if (isStrong) {
                    MeteoI18n.text(
                        lang,
                        "Şiddetli yer rüzgarı$hoursSuffix • hamle $peakKmh ($peakKt)",
                        "Severe surface wind$hoursSuffix • gusts $peakKmh ($peakKt)"
                    )
                } else {
                    MeteoI18n.text(
                        lang,
                        "Kuvvetli yer rüzgarı$hoursSuffix • hamle $peakKmh ($peakKt)",
                        "Strong surface wind$hoursSuffix • gusts $peakKmh ($peakKt)"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ground_wind_advisory_banner"),
                    shape = RoundedCornerShape(12.dp),
                    color = advBg.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, advColor.copy(alpha = 0.50f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isStrong) MeteoIcons.WarningAmber else MeteoIcons.Air,
                            contentDescription = null,
                            tint = advColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = advisoryText,
                            style = MaterialTheme.typography.labelMedium,
                            color = advColor,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (outlook.hasTemperatureData) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    hours.forEachIndexed { idx, hour ->
                        val tempC = hour.surfaceTempC
                        val feelsC = hour.feelsLikeTempC
                        if (tempC == null && feelsC == null) return@forEachIndexed

                        val hourWindAdv = hour.surfaceWindAdvisoryLevel
                        val isDaytime = isKesanDaytimeHour(
                            shortHour = hour.shortHour,
                            month = reportMonth,
                            sunriseRaw = report.sunriseRaw,
                            sunsetRaw = report.sunsetRaw
                        )
                        val borderColor = when (hourWindAdv) {
                            SurfaceWindAdvisoryLevel.STRONG -> meteoColors.hazard.copy(alpha = 0.55f)
                            SurfaceWindAdvisoryLevel.WINDY -> meteoColors.caution.copy(alpha = 0.55f)
                            SurfaceWindAdvisoryLevel.NONE -> meteoColors.cardBorder
                        }
                        val pillBg = when (hourWindAdv) {
                            SurfaceWindAdvisoryLevel.STRONG -> meteoColors.hazardContainer.copy(alpha = if (meteoColors.isDark) 0.45f else 0.72f)
                            SurfaceWindAdvisoryLevel.WINDY -> meteoColors.cautionContainer.copy(alpha = if (meteoColors.isDark) 0.45f else 0.72f)
                            SurfaceWindAdvisoryLevel.NONE -> colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.45f else 0.78f)
                        }
                        val displayTemp = tempC ?: feelsC ?: 0.0
                        val tempTint = if (displayTemp <= 0.0) meteoColors.frost else colorScheme.onSurface

                        Surface(
                            onClick = { onTapHour(idx) },
                            modifier = Modifier
                                .widthIn(min = 74.dp)
                                .heightIn(min = 48.dp)
                                .testTag("ground_hour_pill_$idx"),
                            shape = RoundedCornerShape(16.dp),
                            color = pillBg,
                            border = BorderStroke(1.dp, borderColor)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = hour.shortHour,
                                    style = MeteoMonoSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )

                                HourlySkyConditionIcon(
                                    hour = hour,
                                    isDaytime = isDaytime,
                                    lang = lang
                                )

                                Text(
                                    text = MeteoFormat.temperatureRounded(displayTemp),
                                    style = MeteoMonoMedium,
                                    color = tempTint,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )

                                if (feelsC != null) {
                                    val feelsPrefix = if (lang == AppLanguage.EN) "FL " else "His "
                                    Text(
                                        text = "$feelsPrefix${MeteoFormat.temperatureRounded(feelsC)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (feelsC <= 0.0) meteoColors.frost else colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }

                                val windGustKt = hour.runwayWindGustKt ?: hour.runwayWindSustainedKt
                                when {
                                    hourWindAdv != SurfaceWindAdvisoryLevel.NONE && windGustKt != null -> {
                                        val wColor = if (hourWindAdv == SurfaceWindAdvisoryLevel.STRONG) {
                                            meteoColors.hazard
                                        } else {
                                            meteoColors.caution
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = MeteoIcons.Air,
                                                contentDescription = MeteoI18n.text(lang, "Rüzgar hamlesi", "Wind gust"),
                                                tint = wColor,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = MeteoFormat.windSpeedKmh(windGustKt, lang),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = wColor,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    hour.runwayWindSustainedKt != null -> {
                                        Text(
                                            text = MeteoFormat.windSpeedKmh(hour.runwayWindSustainedKt, lang),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                if (hour.surfaceHumidityPct != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = MeteoIcons.WaterDrop,
                                            contentDescription = MeteoI18n.text(lang, "Yer nemi", "Surface humidity"),
                                            tint = colorScheme.primary.copy(alpha = 0.72f),
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = if (lang == AppLanguage.EN) {
                                                "${hour.surfaceHumidityPct}%"
                                            } else {
                                                "%${hour.surfaceHumidityPct}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val HH_MM_REGEX = Regex("""(\d{1,2}):(\d{2})""")

/**
 * Determines daytime vs nighttime for hourly sky icons using the spreadsheet's exact
 * sunrise/sunset TRT times when available, with seasonal Keşan (40.79°N) fallback.
 */
private fun isKesanDaytimeHour(
    shortHour: String,
    month: Int?,
    sunriseRaw: String = "",
    sunsetRaw: String = ""
): Boolean {
    val hourMin = parseMinutesOfDay(shortHour) ?: return true
    val riseMin = parseMinutesOfDay(sunriseRaw)
    val setMin = parseMinutesOfDay(sunsetRaw)
    if (riseMin != null && setMin != null && setMin > riseMin) {
        return hourMin in riseMin..setMin
    }
    val hourInt = hourMin / 60
    return when (month) {
        11, 12, 1, 2 -> hourInt in 8..17
        5, 6, 7, 8 -> hourInt in 6..20
        else -> hourInt in 7..18
    }
}

private fun parseMinutesOfDay(raw: String): Int? {
    val m = HH_MM_REGEX.find(raw) ?: return null
    val h = m.groupValues[1].toIntOrNull() ?: return null
    val min = m.groupValues[2].toIntOrNull() ?: return null
    if (h !in 0..23 || min !in 0..59) return null
    return h * 60 + min
}

@Composable
private fun HourlySkyConditionIcon(
    hour: HourlyCloudProfile,
    isDaytime: Boolean,
    lang: AppLanguage
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val precipNorm = hour.precipitation.trim().lowercase(java.util.Locale.forLanguageTag("tr-TR"))
    val hasPrecip = precipNorm.isNotEmpty() && precipNorm != "yok" && precipNorm != "-"
    val isSnow = hasPrecip && (precipNorm.contains("kar") || precipNorm.contains("dolu"))
    val cov = hour.totalCoveragePct

    Box(
        modifier = Modifier.size(22.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            isSnow -> {
                Icon(
                    imageVector = MeteoIcons.AcUnit,
                    contentDescription = MeteoI18n.text(lang, "Kar yağışlı", "Snow"),
                    tint = meteoColors.frost,
                    modifier = Modifier.size(18.dp)
                )
            }
            hasPrecip -> {
                Icon(
                    imageVector = MeteoIcons.Cloud,
                    contentDescription = null,
                    tint = meteoColors.cloudSlab,
                    modifier = Modifier
                        .size(15.dp)
                        .align(Alignment.TopCenter)
                )
                Icon(
                    imageVector = MeteoIcons.Grain,
                    contentDescription = MeteoI18n.precipitation(hour.precipitation, lang),
                    tint = colorScheme.primary,
                    modifier = Modifier
                        .size(11.dp)
                        .align(Alignment.BottomCenter)
                )
            }
            cov >= 70 -> {
                Icon(
                    imageVector = MeteoIcons.Cloud,
                    contentDescription = MeteoI18n.text(lang, "Çok bulutlu", "Cloudy"),
                    tint = meteoColors.cloudSlab,
                    modifier = Modifier.size(19.dp)
                )
            }
            cov >= 20 -> {
                Icon(
                    imageVector = if (isDaytime) MeteoIcons.LightMode else MeteoIcons.DarkMode,
                    contentDescription = null,
                    tint = if (isDaytime) meteoColors.warm else meteoColors.frost,
                    modifier = Modifier
                        .size(12.dp)
                        .align(Alignment.TopEnd)
                )
                Icon(
                    imageVector = MeteoIcons.Cloud,
                    contentDescription = MeteoI18n.text(lang, "Parçalı bulutlu", "Partly cloudy"),
                    tint = meteoColors.cloudSlab,
                    modifier = Modifier
                        .size(16.dp)
                        .align(Alignment.BottomStart)
                )
            }
            isDaytime -> {
                Icon(
                    imageVector = MeteoIcons.LightMode,
                    contentDescription = MeteoI18n.text(lang, "Açık", "Clear"),
                    tint = meteoColors.warm,
                    modifier = Modifier.size(18.dp)
                )
            }
            else -> {
                Icon(
                    imageVector = MeteoIcons.DarkMode,
                    contentDescription = MeteoI18n.text(lang, "Açık gece", "Clear night"),
                    tint = meteoColors.frost,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
