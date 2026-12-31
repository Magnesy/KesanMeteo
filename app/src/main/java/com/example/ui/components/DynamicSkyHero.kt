package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.theme.MeteoIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.FlightSuitability
import com.example.data.model.KesanWeatherReport
import com.example.data.model.RiskLevel
import com.example.data.model.SurfaceWindAdvisoryLevel
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.AmberCautionDark
import com.example.ui.theme.CrimsonHazardDark
import com.example.ui.theme.EmeraldSafeDark
import com.example.ui.theme.FrostBlueDark
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoMonoHero
import com.example.ui.theme.MeteoMonoMedium
import com.example.ui.theme.MeteoMonoSmall
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private val HERO_TR_LOCALE: java.util.Locale = java.util.Locale.forLanguageTag("tr-TR")
private val HERO_EN_LOCALE: java.util.Locale = java.util.Locale.US

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DynamicSkyHeroCard(
    report: KesanWeatherReport,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val activeLocale = if (lang == AppLanguage.EN) HERO_EN_LOCALE else HERO_TR_LOCALE
    val meteoColors = LocalMeteoColors.current
    val surface = report.surfaceLayer
    val outlook = report.groundWeatherOutlook
    val tenHour = report.tenHourHeroSummary
    val heroSuitability = tenHour?.suitability ?: report.generalSuitability
    val cloudCoverage = report.hourlyCloudProfile.firstOrNull()?.totalCoveragePct
        ?: surface?.cloudCoveragePct
        ?: 0
    val tempC = outlook?.currentTempC ?: surface?.temperatureC ?: 0.0
    val currentFeelsC = outlook?.currentFeelsLikeC
    val humidity = surface?.humidityPct ?: 0
    val precipText = tenHour?.worstPrecipitation?.ifBlank { null } ?: surface?.precipitationRaw.orEmpty()
    val hasRain = precipText.contains("yağmur", ignoreCase = true) ||
        precipText.contains("sağanak", ignoreCase = true) ||
        precipText.contains("çisenti", ignoreCase = true)
    val hasSnow = precipText.contains("kar", ignoreCase = true) ||
        precipText.contains("dolu", ignoreCase = true)

    val infiniteTransition = rememberInfiniteTransition(label = "sky_atmosphere")
    val driftDurationMs = (16000 - (report.surfaceWindSpeedKt * 300).toInt()).coerceIn(6000, 18000)
    // Keep as State<Float> and read ONLY inside Canvas draw scope to avoid 60–120fps recompositions
    val cloudPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = driftDurationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cloud_drift"
    )
    val pulsePhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "horizon_pulse"
    )
    val precipPhaseState = if (hasRain || hasSnow) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (hasSnow) 2800 else 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "precip_fall"
        )
    } else {
        null
    }

    val isDark = meteoColors.isDark
    val skyTopColor = if (isDark) {
        when {
            heroSuitability == FlightSuitability.UNSUITABLE -> Color(0xFF1A1025)
            report.meteorologicalRisk == RiskLevel.HIGH -> Color(0xFF1D2436)
            hasRain || hasSnow -> Color(0xFF132238)
            tempC <= 2.0 -> Color(0xFF071A34)
            else -> Color(0xFF082242)
        }
    } else {
        when {
            heroSuitability == FlightSuitability.UNSUITABLE -> Color(0xFF4B2D45)
            report.meteorologicalRisk == RiskLevel.HIGH -> Color(0xFF33475E)
            hasRain || hasSnow || cloudCoverage > 50 -> Color(0xFF2F4A68)
            tempC <= 2.0 -> Color(0xFF1F4D7D)
            else -> Color(0xFF1E5288)
        }
    }
    val skyMidColor = if (isDark) {
        when {
            heroSuitability == FlightSuitability.UNSUITABLE -> Color(0xFF331B38)
            hasRain || hasSnow -> Color(0xFF1E3755)
            cloudCoverage > 50 -> Color(0xFF19365A)
            tempC <= 2.0 -> Color(0xFF0F3560)
            else -> Color(0xFF0F4170)
        }
    } else {
        when {
            heroSuitability == FlightSuitability.UNSUITABLE -> Color(0xFF663D55)
            hasRain || hasSnow || cloudCoverage > 50 -> Color(0xFF426285)
            tempC <= 2.0 -> Color(0xFF2C6A9F)
            else -> Color(0xFF2A6FA8)
        }
    }
    val skyHorizonColor = if (isDark) {
        when {
            heroSuitability == FlightSuitability.UNSUITABLE -> Color(0xFF472533)
            heroSuitability == FlightSuitability.LIMITED -> Color(0xFF3B3022)
            tempC <= 2.0 -> Color(0xFF1A4E7A)
            else -> Color(0xFF1B5D8E)
        }
    } else {
        when {
            heroSuitability == FlightSuitability.UNSUITABLE -> Color(0xFF7D4F60)
            heroSuitability == FlightSuitability.LIMITED -> Color(0xFF566E87)
            tempC <= 2.0 -> Color(0xFF4587BC)
            else -> Color(0xFF428AC2)
        }
    }

    val primaryTextColor = Color.White
    val secondaryTextColor = if (isDark) Color(0xFFBAE6FD).copy(alpha = 0.88f) else Color(0xFFE0F2FE).copy(alpha = 0.92f)
    val feelsTextColor = if (isDark) Color(0xFFBAE6FD) else Color(0xFFE0F2FE)
    val heroAccentColor = if (isDark) Color(0xFF7DD3FC) else Color(0xFFBAE6FD)
    val heroFrostAccent = if (isDark) FrostBlueDark else Color(0xFFBAE6FD)
    val heroWarmAccent = Color(0xFFFDE047)
    val heroCautionAccent = AmberCautionDark
    val heroHazardAccent = CrimsonHazardDark

    val suitColor = meteoColors.suitabilityColor(heroSuitability)
    val suitBg = meteoColors.suitabilityContainerColor(heroSuitability)
    fun skyColorForSuitability(suit: FlightSuitability): Color = when (suit) {
        FlightSuitability.SUITABLE -> if (isDark) EmeraldSafeDark else Color(0xFF86EFAC)
        FlightSuitability.LIMITED -> if (isDark) AmberCautionDark else Color(0xFFFDE047)
        FlightSuitability.UNSUITABLE -> if (isDark) CrimsonHazardDark else Color(0xFFFCA5A5)
        FlightSuitability.UNKNOWN -> Color(0xFFBAE6FD)
    }
    val skyThreeHourSuitColor = skyColorForSuitability(report.generalSuitability)
    val skyTenHourSuitColor = skyColorForSuitability(tenHour?.suitability ?: report.generalSuitability)
    fun skyColorForRisk(level: RiskLevel): Color = when (level) {
        RiskLevel.LOW -> if (isDark) EmeraldSafeDark else Color(0xFF86EFAC)
        RiskLevel.MODERATE -> if (isDark) AmberCautionDark else Color(0xFFFDE047)
        RiskLevel.HIGH -> if (isDark) CrimsonHazardDark else Color(0xFFFCA5A5)
        RiskLevel.UNKNOWN -> Color(0xFFBAE6FD)
    }
    val skyThreeHourRiskColor = skyColorForRisk(report.threeHourRisk)
    val skyRiskColor = skyColorForRisk(report.meteorologicalRisk)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp)),
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(
            1.dp,
            if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF1E5288).copy(alpha = 0.25f)
        ),
        shadowElevation = if (isDark) 6.dp else 4.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            val skyGradientBrush = remember(skyTopColor, skyMidColor, skyHorizonColor) {
                Brush.verticalGradient(colors = listOf(skyTopColor, skyMidColor, skyHorizonColor))
            }
            val glowColors = remember(isDark) {
                if (isDark) {
                    listOf(
                        Color(0xFF7DD3FC),
                        Color(0xFF38BDF8).copy(alpha = 0.45f),
                        Color.Transparent
                    )
                } else {
                    listOf(
                        Color(0xFFE0F2FE),
                        Color(0xFF7DD3FC).copy(alpha = 0.45f),
                        Color.Transparent
                    )
                }
            }
            val windLineAlpha = (0.08f + (report.surfaceWindSpeedKt.toFloat() / 60f)).coerceIn(0.08f, 0.22f)
            val windStreakColors = remember(isDark, windLineAlpha) {
                val windLineColor = if (isDark) Color(0xFF7DD3FC) else Color(0xFFE0F2FE)
                listOf(
                    Color.Transparent,
                    windLineColor.copy(alpha = windLineAlpha),
                    Color.Transparent
                )
            }
            val ridgeColor = if (isDark) Color(0xFF040D1A).copy(alpha = 0.42f) else Color(0xFF102A49).copy(alpha = 0.28f)
            val cloudCount = when {
                cloudCoverage <= 0 -> 1
                cloudCoverage <= 25 -> 3
                cloudCoverage <= 60 -> 5
                else -> 7
            }
            val baseCloudAlpha = if (isDark) {
                (0.08f + (cloudCoverage / 100f) * 0.26f).coerceIn(0.08f, 0.34f)
            } else {
                (0.14f + (cloudCoverage / 100f) * 0.24f).coerceIn(0.14f, 0.38f)
            }
            val cloudColor = Color.White.copy(alpha = baseCloudAlpha)
            val snowColor = Color.White.copy(alpha = if (isDark) 0.65f else 0.78f)
            val rainColor = Color(0xFFBAE6FD).copy(alpha = 0.45f)

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val w = size.width
                        val h = size.height
                        val glowCenter = Offset(w * 0.85f, h * 0.20f)
                        val glowRadius = (w * 0.50f).coerceAtLeast(1f)
                        val glowBrush = Brush.radialGradient(
                            colors = glowColors,
                            center = glowCenter,
                            radius = glowRadius
                        )
                        val streakLen = (w * 0.30f).coerceAtLeast(1f)
                        val windStreakBrush = Brush.horizontalGradient(
                            colors = windStreakColors,
                            startX = 0f,
                            endX = streakLen
                        )
                        val ridgePath = Path().apply {
                            moveTo(0f, h)
                            lineTo(0f, h * 0.85f)
                            cubicTo(w * 0.22f, h * 0.78f, w * 0.42f, h * 0.87f, w * 0.65f, h * 0.81f)
                            cubicTo(w * 0.82f, h * 0.76f, w * 0.92f, h * 0.83f, w, h * 0.79f)
                            lineTo(w, h)
                            close()
                        }

                        onDrawBehind {
                            val cloudPhase = cloudPhaseState.value
                            val pulsePhase = pulsePhaseState.value
                            val precipPhase = precipPhaseState?.value ?: 0f

                            drawRect(brush = skyGradientBrush)

                            val glowAlpha = if (cloudCoverage > 60) {
                                0.14f
                            } else {
                                ((0.28f + 0.08f * pulsePhase) * if (isDark) 1f else 1.15f).coerceAtMost(1f)
                            }
                            drawCircle(
                                brush = glowBrush,
                                radius = glowRadius,
                                center = glowCenter,
                                alpha = glowAlpha
                            )

                            drawPath(path = ridgePath, color = ridgeColor)

                            for (i in 0 until cloudCount) {
                                val speedFactor = 0.7f + (i % 3) * 0.3f
                                val rawX = ((cloudPhase * speedFactor + i * 0.29f) % 1.4f) - 0.2f
                                val cx = rawX * w
                                val cy = h * (0.18f + (i % 4) * 0.14f)
                                val cloudW = w * (0.26f + (i % 3) * 0.08f)
                                val cloudH = h * (0.07f + (i % 2) * 0.03f)

                                drawRoundRect(
                                    color = cloudColor,
                                    topLeft = Offset(cx - cloudW * 0.5f, cy),
                                    size = Size(cloudW, cloudH),
                                    cornerRadius = CornerRadius(cloudH, cloudH)
                                )
                            }

                            for (i in 0..2) {
                                val phase = (cloudPhase * 1.6f + i * 0.33f) % 1f
                                val startX = -w * 0.2f + phase * w * 1.4f
                                val y = h * (0.28f + i * 0.18f)
                                translate(left = startX) {
                                    drawLine(
                                        brush = windStreakBrush,
                                        start = Offset(0f, y),
                                        end = Offset(streakLen, y),
                                        strokeWidth = 2f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            if (hasRain || hasSnow) {
                                for (i in 0 until 24) {
                                    val x = ((i * 0.173f) % 1f) * w
                                    val y = ((precipPhase + i * 0.11f) % 1f) * h
                                    if (hasSnow) {
                                        val sway = sin(precipPhase * 2 * PI + i).toFloat() * 8f
                                        drawCircle(snowColor, 3f, Offset(x + sway, y))
                                    } else {
                                        drawLine(
                                            color = rainColor,
                                            start = Offset(x, y),
                                            end = Offset(x - 6f, y + 18f),
                                            strokeWidth = 2f,
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                        }
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // Header: Station + Instant UAV Flight Decision Pill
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
                            imageVector = MeteoIcons.LocationOn,
                            contentDescription = MeteoI18n.text(lang, "İstasyon konumu", "Station location"),
                            tint = heroAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        var ageMinuteTick by remember(report.lastUpdated, report.syncedAtDisplay) {
                            mutableIntStateOf(0)
                        }
                        LaunchedEffect(report.lastUpdated, report.syncedAtDisplay) {
                            while (true) {
                                delay(60_000L)
                                ageMinuteTick++
                            }
                        }
                        val reportAgeMin = remember(report.lastUpdated, report.syncedAtDisplay, ageMinuteTick) {
                            report.reportAgeMinutes()
                        }
                        val isStaleReport = reportAgeMin != null && reportAgeMin >= 75L
                        val subtleStaleColor = Color(0xFFFDE68A).copy(alpha = 0.95f)
                        Column {
                            Text(
                                text = MeteoI18n.stationName(report.stationName, lang).uppercase(activeLocale),
                                style = MaterialTheme.typography.labelLarge,
                                color = primaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isStaleReport) {
                                    Icon(
                                        imageVector = MeteoIcons.Schedule,
                                        contentDescription = MeteoI18n.text(lang, "Eski veri uyarısı", "Stale data notice"),
                                        tint = subtleStaleColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                                Text(
                                    text = "${MeteoI18n.text(lang, "Güncelleme", "Updated")}: ${MeteoI18n.timestamp(report.lastUpdated, lang)}",
                                    style = MeteoMonoSmall,
                                    color = if (isStaleReport) subtleStaleColor else secondaryTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val heroBadgeScope = if (tenHour != null) {
                        if (lang == AppLanguage.EN) "${tenHour.spanHours}H" else "${tenHour.spanHours}S"
                    } else {
                        if (lang == AppLanguage.EN) "3H" else "3S"
                    }
                    Surface(
                        color = suitBg.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.2.dp, suitColor.copy(alpha = 0.75f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(suitColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$heroBadgeScope · ${MeteoI18n.suitability(heroSuitability, lang).uppercase(activeLocale)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = suitColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Compact 2-Column Cockpit Layout: Temp + Suitability (Left) | Right-Aligned Telemetry Panel (Right)
                val threeHourCloudRange = report.threeHourCloudCoverageRange
                val cloud3hValue = when {
                    threeHourCloudRange == null -> null
                    threeHourCloudRange.second <= 0 -> MeteoI18n.text(lang, "Açık (%0)", "Clear (0%)")
                    threeHourCloudRange.first == threeHourCloudRange.second ->
                        if (lang == AppLanguage.EN) "${threeHourCloudRange.second}%" else "%${threeHourCloudRange.second}"
                    else ->
                        if (lang == AppLanguage.EN) {
                            "${threeHourCloudRange.first}–${threeHourCloudRange.second}%"
                        } else {
                            "%${threeHourCloudRange.first}–%${threeHourCloudRange.second}"
                        }
                }
                val cloud10hLabel = if (tenHour != null) {
                    MeteoI18n.text(lang, "${tenHour.spanHours}S Bulut", "${tenHour.spanHours}H Cloud")
                } else {
                    MeteoI18n.text(lang, "Bulut", "Cloud")
                }
                val cloud10hValue = if (tenHour != null) {
                    when {
                        tenHour.maxCloudCoveragePct <= 0 -> MeteoI18n.text(lang, "Açık (%0)", "Clear (0%)")
                        tenHour.minCloudCoveragePct == tenHour.maxCloudCoveragePct ->
                            if (lang == AppLanguage.EN) "${tenHour.maxCloudCoveragePct}%" else "%${tenHour.maxCloudCoveragePct}"
                        else ->
                            if (lang == AppLanguage.EN) {
                                "${tenHour.minCloudCoveragePct}–${tenHour.maxCloudCoveragePct}%"
                            } else {
                                "%${tenHour.minCloudCoveragePct}–%${tenHour.maxCloudCoveragePct}"
                            }
                    }
                } else {
                    if (lang == AppLanguage.EN) "$cloudCoverage%" else "%$cloudCoverage"
                }

                val threeHourSuitLine = remember(report.generalSuitabilityRaw, lang) {
                    val localizedRaw = MeteoI18n.generalSuitabilityRaw(report.generalSuitabilityRaw, lang)
                    "${MeteoI18n.text(lang, "3S", "3H")}: $localizedRaw"
                }
                val tenHourSuitLine = remember(tenHour, lang) {
                    if (tenHour == null) {
                        null
                    } else {
                        val hPrefix = if (lang == AppLanguage.EN) "${tenHour.spanHours}H" else "${tenHour.spanHours}S"
                        if (tenHour.suitability == FlightSuitability.SUITABLE) {
                            MeteoI18n.text(
                                lang,
                                "$hPrefix: Uygun (Tüm Seviyeler)",
                                "$hPrefix: Suitable (All Levels)"
                            )
                        } else {
                            val suitLabel = MeteoI18n.suitability(tenHour.suitability, lang)
                            val altSuffix = when {
                                tenHour.restrictedAltitudesLabel.isEmpty() -> ""
                                tenHour.restrictedAltitudesLabel == "Pist" ->
                                    " • ${MeteoI18n.text(lang, "Pist", "RWY")}"
                                else ->
                                    " • ${MeteoI18n.compactAltitudeRange(tenHour.restrictedAltitudesLabel, lang)} ft"
                            }
                            if (tenHour.restrictedHourCount > 0) {
                                MeteoI18n.text(
                                    lang,
                                    "$hPrefix: $suitLabel (${tenHour.restrictedHourCount} saat)$altSuffix",
                                    "$hPrefix: $suitLabel (${tenHour.restrictedHourCount}h)$altSuffix"
                                )
                            } else {
                                "$hPrefix: $suitLabel"
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Compact Temperature + Feels-Like Stack (zero clipping even at -15°)
                    Column(modifier = Modifier.weight(0.84f)) {
                        Text(
                            text = MeteoFormat.temperatureRounded(tempC),
                            style = MeteoMonoHero.copy(fontSize = 42.sp, lineHeight = 44.sp),
                            color = primaryTextColor,
                            maxLines = 1
                        )
                        if (currentFeelsC != null) {
                            val firstHourTag = report.hourlyCloudProfile.firstOrNull()?.shortHour.orEmpty()
                            val hoursN = report.profileSpanHours
                            val flRange = if (outlook.minFeelsLikeC != null && outlook.maxFeelsLikeC != null) {
                                val minFl = MeteoFormat.temperatureRounded(outlook.minFeelsLikeC)
                                val maxFl = MeteoFormat.temperatureRounded(outlook.maxFeelsLikeC)
                                val span = if (minFl == maxFl) minFl else "$minFl–$maxFl"
                                if (lang == AppLanguage.EN) "${hoursN}h Feels $span" else "${hoursN}s His. $span"
                            } else {
                                null
                            }
                            Text(
                                text = if (firstHourTag.isNotEmpty()) {
                                    "${MeteoI18n.text(lang, "His.", "Feels")} ${MeteoFormat.temperatureRounded(currentFeelsC)} • $firstHourTag"
                                } else {
                                    "${MeteoI18n.text(lang, "His.", "Feels")} ${MeteoFormat.temperatureRounded(currentFeelsC)}"
                                },
                                style = MeteoMonoSmall,
                                color = feelsTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (flRange != null) {
                                Text(
                                    text = flRange,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = secondaryTextColor.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Right: Wide Right-Aligned Telemetry Glass Panel (3S Cloud, 10S Cloud, 3S Avg Humidity, Spread)
                    val panelBg = if (isDark) Color(0xFF061428).copy(alpha = 0.56f) else Color(0xFF0F2D52).copy(alpha = 0.34f)
                    val panelBorder = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.22f)
                    val divAccent = when (report.modelDivergenceRisk) {
                        RiskLevel.HIGH -> if (isDark) CrimsonHazardDark else Color(0xFFFCA5A5)
                        RiskLevel.MODERATE -> if (isDark) AmberCautionDark else Color(0xFFFDE68A)
                        else -> primaryTextColor
                    }
                    val divEmphasize = report.modelDivergenceRisk == RiskLevel.MODERATE ||
                        report.modelDivergenceRisk == RiskLevel.HIGH

                    Surface(
                        modifier = Modifier.weight(1.16f),
                        color = panelBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, panelBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (cloud3hValue != null) {
                                HeroTelemetryRow(
                                    icon = MeteoIcons.Cloud,
                                    label = MeteoI18n.text(lang, "3S Bulut", "3H Cloud"),
                                    value = cloud3hValue,
                                    iconTint = heroAccentColor,
                                    labelColor = secondaryTextColor,
                                    valueColor = primaryTextColor
                                )
                            }
                            HeroTelemetryRow(
                                icon = MeteoIcons.Cloud,
                                label = cloud10hLabel,
                                value = cloud10hValue,
                                iconTint = heroAccentColor,
                                labelColor = secondaryTextColor,
                                valueColor = primaryTextColor
                            )
                            HeroTelemetryRow(
                                icon = MeteoIcons.WaterDrop,
                                label = MeteoI18n.text(lang, "Nem (3S Ort.)", "RH (3H Avg)"),
                                value = if (lang == AppLanguage.EN) "$humidity%" else "%$humidity",
                                iconTint = heroAccentColor,
                                labelColor = secondaryTextColor,
                                valueColor = primaryTextColor
                            )
                            HeroTelemetryRow(
                                icon = MeteoIcons.Air,
                                label = MeteoI18n.text(lang, "Ayrışma", "Spread"),
                                value = MeteoI18n.riskRaw(report.modelDivergenceLabel, lang),
                                iconTint = if (divEmphasize) divAccent else heroAccentColor,
                                labelColor = secondaryTextColor,
                                valueColor = divAccent,
                                emphasizeValue = divEmphasize
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Full-width 3S & 10S Suitability Lines (unified 'Seviye' / 'Level' terminology, zero clipping)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = MeteoIcons.FlightTakeoff,
                            contentDescription = null,
                            tint = skyThreeHourSuitColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = threeHourSuitLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = primaryTextColor,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (tenHourSuitLine != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = MeteoIcons.Schedule,
                                contentDescription = null,
                                tint = skyTenHourSuitColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = tenHourSuitLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = primaryTextColor.copy(alpha = 0.94f),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Slim Context Strip: Freezing Levels + Sunrise/Sunset + Conditional Wind/Precip Alerts
                val hasThermal = report.freezingLevelRaw.isNotBlank() || report.plusFourLevelRaw.isNotBlank()
                val hasSun = report.sunriseRaw.isNotBlank() && report.sunsetRaw.isNotBlank()
                val hasWindAdv = outlook != null && outlook.hasWindAdvisory
                val hasActivePrecip = precipText.isNotBlank() &&
                    !precipText.equals("Yok", ignoreCase = true) &&
                    precipText != "-"

                if (hasThermal || hasSun || hasWindAdv || hasActivePrecip) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (hasThermal) {
                            val zeroRaw = MeteoI18n.baseCeiling(report.freezingLevelRaw, lang)
                            val fourRaw = MeteoI18n.baseCeiling(report.plusFourLevelRaw, lang)
                            val thermalText = buildString {
                                if (zeroRaw.isNotBlank()) {
                                    append("0°C ")
                                    append(
                                        if (fourRaw.isNotBlank()) {
                                            zeroRaw.removeSuffix(" ft").trim()
                                        } else {
                                            zeroRaw
                                        }
                                    )
                                }
                                if (fourRaw.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append("+4°C ")
                                    append(fourRaw)
                                }
                            }
                            HeroMiniChip(
                                icon = MeteoIcons.AcUnit,
                                text = thermalText,
                                accentColor = heroFrostAccent,
                                isDark = isDark
                            )
                        }
                        if (hasSun) {
                            val rise = report.sunriseRaw.substringBefore(" ").trim()
                            val set = report.sunsetRaw.substringBefore(" ").trim()
                            HeroMiniChip(
                                icon = MeteoIcons.LightMode,
                                text = "$rise / $set",
                                accentColor = heroWarmAccent,
                                isDark = isDark
                            )
                        }
                        if (hasWindAdv) {
                            val isStrong = outlook.windAdvisoryLevel == SurfaceWindAdvisoryLevel.STRONG
                            val windAccent = if (isStrong) heroHazardAccent else heroCautionAccent
                            val peakKmh = MeteoFormat.windSpeedKmh(outlook.peakWindGustKt, lang)
                            val windChipText = if (isStrong) {
                                MeteoI18n.text(lang, "Şiddetli Rüzgar $peakKmh", "Severe Wind $peakKmh")
                            } else {
                                MeteoI18n.text(lang, "Rüzgarlı $peakKmh", "Windy $peakKmh")
                            }
                            HeroMiniChip(
                                icon = MeteoIcons.Air,
                                text = windChipText,
                                accentColor = windAccent,
                                emphasize = true,
                                isDark = isDark
                            )
                        }
                        if (hasActivePrecip) {
                            val precipSuit = tenHour?.precipitationSuitability
                                ?: com.example.data.model.evaluateSection2PrecipitationSuitability(precipText)
                            val precipAccent = when (precipSuit) {
                                FlightSuitability.UNSUITABLE -> heroHazardAccent
                                FlightSuitability.LIMITED -> heroCautionAccent
                                else -> heroAccentColor
                            }
                            val precipHours = tenHour?.precipitationHoursLabel.orEmpty()
                            val precipLabel = if (precipHours.isNotBlank()) {
                                "${MeteoI18n.precipitation(precipText, lang)} ($precipHours)"
                            } else {
                                MeteoI18n.precipitation(precipText, lang)
                            }
                            HeroMiniChip(
                                icon = MeteoIcons.Grain,
                                text = precipLabel,
                                accentColor = precipAccent,
                                emphasize = precipSuit != FlightSuitability.SUITABLE,
                                isDark = isDark
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                // 3-Column Instant Instrument Bar
                val barBgColor = if (isDark) Color(0xFF040E1D).copy(alpha = 0.58f) else Color(0xFF0F2D52).copy(alpha = 0.36f)
                val barBorderColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.22f)
                val barDividerColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.22f)
                Surface(
                    color = barBgColor,
                    shape = RoundedCornerShape(15.dp),
                    border = BorderStroke(1.dp, barBorderColor)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeroStatCell(
                            label = "QNH",
                            value = MeteoI18n.localizeNumbers(report.dailyQnhRaw, lang),
                            icon = MeteoIcons.Speed,
                            isDark = isDark,
                            valueColor = primaryTextColor,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(barDividerColor)
                        )
                        HeroStatCell(
                            label = MeteoI18n.text(lang, "RİSK (3 SAAT)", "RISK (3H)"),
                            value = MeteoI18n.meteorologicalRiskRaw(report.threeHourRiskRaw, lang),
                            icon = MeteoIcons.Shield,
                            isDark = isDark,
                            valueColor = skyThreeHourRiskColor,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(barDividerColor)
                        )
                        val riskCellLabel = if (
                            report.meteorologicalRiskLabel.contains("TÜM", ignoreCase = true) ||
                            report.meteorologicalRiskLabel.contains("SAATLİK", ignoreCase = true)
                        ) {
                            if (report.hourlyCloudProfile.isNotEmpty()) {
                                MeteoI18n.text(
                                    lang,
                                    "RİSK (${report.profileSpanHours} SAAT)",
                                    "RISK (${report.profileSpanHours}H)"
                                )
                            } else {
                                MeteoI18n.text(lang, "RİSK (TÜM)", "RISK (ALL)")
                            }
                        } else {
                            MeteoI18n.text(lang, "MET. RİSK", "MET. RISK")
                        }
                        HeroStatCell(
                            label = riskCellLabel,
                            value = MeteoI18n.meteorologicalRiskRaw(report.meteorologicalRiskRaw, lang),
                            icon = MeteoIcons.Shield,
                            isDark = isDark,
                            valueColor = skyRiskColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroTelemetryRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    iconTint: Color,
    labelColor: Color,
    valueColor: Color,
    emphasizeValue: Boolean = false
) {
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
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = value,
            style = MeteoMonoSmall,
            color = valueColor,
            fontWeight = if (emphasizeValue) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun HeroMiniChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    accentColor: Color = Color(0xFF7DD3FC),
    emphasize: Boolean = false,
    isDark: Boolean = true
) {
    val emphasizedTextColor = when (accentColor) {
        CrimsonHazardDark -> Color(0xFFFCA5A5)
        AmberCautionDark -> Color(0xFFFDE68A)
        else -> accentColor
    }
    val containerColor = if (isDark) {
        if (emphasize) accentColor.copy(alpha = 0.24f) else Color(0xFF07162B).copy(alpha = 0.58f)
    } else {
        if (emphasize) Color(0xFF0C2240).copy(alpha = 0.52f) else Color(0xFF102E54).copy(alpha = 0.36f)
    }
    val borderColor = if (isDark) {
        if (emphasize) accentColor.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.16f)
    } else {
        if (emphasize) emphasizedTextColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f)
    }
    val effectiveIconTint = if (emphasize) emphasizedTextColor else accentColor

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(width = 1.dp, color = borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = effectiveIconTint,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = MeteoMonoSmall,
                color = if (emphasize) emphasizedTextColor else Color.White,
                fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeroStatCell(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    isDark: Boolean = true,
    valueColor: Color = Color.White
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDark) Color(0xFF7DD3FC) else Color(0xFFBAE6FD),
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isDark) Color(0xFF93C5FD) else Color(0xFFDBEAFE),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MeteoMonoMedium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
