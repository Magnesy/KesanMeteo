package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import com.example.ui.theme.MeteoIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.KesanWeatherReport
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoMonoLarge
import com.example.ui.theme.MeteoMonoMedium
import com.example.ui.theme.MeteoMonoSmall
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Focused surface Runway 02/20 wind compass exclusively for takeoff/landing evaluation.
 * Upper altitude winds are analyzed separately in the Altitude & Wind tab without duplication.
 */
@Composable
fun RunwayWindCompassCard(
    report: KesanWeatherReport,
    onSelectHour: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val meteoColors = LocalMeteoColors.current
    val colorScheme = MaterialTheme.colorScheme
    val lang = LocalAppLanguage.current

    val windDirDeg = report.surfaceWindDirectionDeg
    val windSpeedKt = report.surfaceWindSpeedKt
    val windGustKt = report.surfaceWindGustKt

    val angleToRunwayRad = ((windDirDeg - 20.0) * PI / 180.0)
    val sustainedCross = if (report.sustainedCrosswindKt > 0.0 || report.sustainedHeadwindKt > 0.0) {
        report.sustainedCrosswindKt
    } else {
        abs(windSpeedKt * sin(angleToRunwayRad))
    }
    val sustainedHead = if (report.sustainedCrosswindKt > 0.0 || report.sustainedHeadwindKt > 0.0) {
        report.sustainedHeadwindKt
    } else {
        abs(windSpeedKt * cos(angleToRunwayRad))
    }
    val gustCross = if (report.gustCrosswindKt > 0.0 || report.gustHeadwindKt > 0.0) {
        report.gustCrosswindKt
    } else {
        abs(windGustKt * sin(angleToRunwayRad))
    }
    val gustHead = if (report.gustCrosswindKt > 0.0 || report.gustHeadwindKt > 0.0) {
        report.gustHeadwindKt
    } else {
        abs(windGustKt * cos(angleToRunwayRad))
    }

    // Keep animation states unread during composition; read only inside Canvas draw scope for zero recompositions/sec
    val animatedAngleState = animateFloatAsState(
        targetValue = windDirDeg.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "runway_wind_dir"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "runway_wind_flow")
    val flowDurationMs = (2600 - (windSpeedKt * 45).toInt()).coerceIn(900, 2600)
    val streamPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = flowDurationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wind_stream"
    )
    val gustPulseState = infiniteTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gust_pulse"
    )

    val crossSeverity = when {
        sustainedCross > 15.0 || gustCross > 20.0 -> 2
        sustainedCross > 11.0 || gustCross > 15.0 -> 1
        else -> 0
    }
    val headSeverity = when {
        sustainedHead > 20.0 || gustHead > 25.0 -> 2
        sustainedHead > 15.0 || gustHead > 20.0 -> 1
        else -> 0
    }
    val crossColor = when (crossSeverity) {
        2 -> meteoColors.hazard
        1 -> meteoColors.caution
        else -> colorScheme.primary
    }
    val headColor = when (headSeverity) {
        2 -> meteoColors.hazard
        1 -> meteoColors.caution
        else -> meteoColors.safe
    }
    val runwayWindColor = when (maxOf(crossSeverity, headSeverity)) {
        2 -> meteoColors.hazard
        1 -> meteoColors.caution
        else -> colorScheme.primary
    }
    // Determine active headwind runway end: 020° (Pist 02) vs 200° (Pist 20)
    val diffTo20 = abs(((windDirDeg - 200 + 540) % 360) - 180)
    val activeRunway = if (diffTo20 <= 90) {
        MeteoI18n.text(lang, "Pist 20", "RWY 20")
    } else {
        MeteoI18n.text(lang, "Pist 02", "RWY 02")
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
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
                        imageVector = MeteoIcons.Explore,
                        contentDescription = MeteoI18n.text(lang, "Pist 02/20 rüzgar pusulası", "Runway 02/20 wind compass"),
                        tint = runwayWindColor,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = MeteoI18n.text(lang, "Pist 02/20 Kalkış & İniş Rüzgarı", "Runway 02/20 Takeoff & Landing Wind"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = MeteoI18n.text(
                                lang,
                                "Aktif: $activeRunway • 3S pik yer (10 m)",
                                "Active: $activeRunway • 3H peak surface (10 m)"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    color = colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "${MeteoFormat.degrees(windDirDeg)} ${MeteoFormat.cardinal(windDirDeg, lang)}",
                        style = MeteoMonoMedium,
                        color = colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.88f)
                        .aspectRatio(1f)
                ) {
                    val ringColor = meteoColors.cardBorder
                    val tickColor = colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    val runwayBg = if (meteoColors.isDark) Color(0xFF1E293B) else Color(0xFF334155)
                    val onSurfaceColor = colorScheme.onSurface
                    val innerDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) }
                    val runwayDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) }
                    val arrowHeadPath = remember { Path() }
                    val laneOffsets = remember { floatArrayOf(-0.34f, 0f, 0.34f) }
                    val tickCos = remember {
                        FloatArray(36) { i -> cos((i * 10 - 90) * PI / 180.0).toFloat() }
                    }
                    val tickSin = remember {
                        FloatArray(36) { i -> sin((i * 10 - 90) * PI / 180.0).toFloat() }
                    }
                    val rw20Cos = remember { cos((20 - 90) * PI / 180.0).toFloat() }
                    val rw20Sin = remember { sin((20 - 90) * PI / 180.0).toFloat() }
                    val rw02Cos = remember { cos((200 - 90) * PI / 180.0).toFloat() }
                    val rw02Sin = remember { sin((200 - 90) * PI / 180.0).toFloat() }
                    val textPaint = remember(onSurfaceColor) {
                        android.graphics.Paint().apply {
                            color = android.graphics.Color.argb(
                                230,
                                (onSurfaceColor.red * 255).toInt(),
                                (onSurfaceColor.green * 255).toInt(),
                                (onSurfaceColor.blue * 255).toInt()
                            )
                            textAlign = android.graphics.Paint.Align.CENTER
                            isAntiAlias = true
                            isFakeBoldText = true
                        }
                    }
                    val rwPaint = remember {
                        android.graphics.Paint().apply {
                            color = android.graphics.Color.WHITE
                            textAlign = android.graphics.Paint.Align.CENTER
                            isAntiAlias = true
                            isFakeBoldText = true
                        }
                    }

                    val dialBg = if (meteoColors.isDark) Color.Transparent else colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension * 0.44f
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val animatedAngle = animatedAngleState.value
                        val streamPhase = streamPhaseState.value
                        val gustPulse = gustPulseState.value

                        if (dialBg != Color.Transparent) {
                            drawCircle(
                                color = dialBg,
                                radius = radius,
                                center = center
                            )
                        }
                        drawCircle(
                            color = ringColor.copy(alpha = if (meteoColors.isDark) 0.45f else 0.85f),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = ringColor.copy(alpha = 0.25f),
                            radius = radius * 0.68f,
                            center = center,
                            style = Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = innerDashEffect
                            )
                        )

                        for (i in 0 until 36) {
                            val deg = i * 10
                            val c = tickCos[i]
                            val s = tickSin[i]
                            val isMajor = deg % 90 == 0
                            val innerR = if (isMajor) radius * 0.82f else if (deg % 30 == 0) radius * 0.87f else radius * 0.92f
                            drawLine(
                                color = if (isMajor) onSurfaceColor.copy(alpha = 0.85f) else tickColor,
                                start = Offset(center.x + innerR * c, center.y + innerR * s),
                                end = Offset(center.x + radius * c, center.y + radius * s),
                                strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Runway 02/20 oriented at 020° / 200°
                        rotate(degrees = 20f, pivot = center) {
                            val rwWidth = radius * 0.22f
                            val rwHeight = radius * 1.18f
                            drawRoundRect(
                                color = runwayBg,
                                topLeft = Offset(center.x - rwWidth / 2f, center.y - rwHeight / 2f),
                                size = Size(rwWidth, rwHeight),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                            drawLine(
                                color = Color.White.copy(alpha = 0.8f),
                                start = Offset(center.x, center.y - rwHeight * 0.36f),
                                end = Offset(center.x, center.y + rwHeight * 0.36f),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = runwayDashEffect
                            )
                        }

                        // Wind streamlines + directional arrow
                        rotate(degrees = animatedAngle, pivot = center) {
                            for (lane in laneOffsets) {
                                val laneX = center.x + radius * lane
                                val travel = radius * 1.45f
                                val offsetY = -radius * 0.78f + ((streamPhase + abs(lane)) % 1f) * travel
                                val segLen = radius * 0.24f
                                drawLine(
                                    color = runwayWindColor.copy(alpha = 0.34f),
                                    start = Offset(
                                        laneX,
                                        (center.y + offsetY).coerceIn(center.y - radius * 0.82f, center.y + radius * 0.82f)
                                    ),
                                    end = Offset(
                                        laneX,
                                        (center.y + offsetY + segLen).coerceIn(center.y - radius * 0.82f, center.y + radius * 0.82f)
                                    ),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }

                            val gustSweep = ((windGustKt - windSpeedKt).coerceIn(1.0, 15.0) * 2.5 + 12.0).toFloat()
                            drawArc(
                                color = runwayWindColor.copy(alpha = 0.28f * gustPulse),
                                startAngle = -90f - gustSweep / 2f,
                                sweepAngle = gustSweep,
                                useCenter = false,
                                topLeft = Offset(center.x - radius, center.y - radius),
                                size = Size(radius * 2f, radius * 2f),
                                style = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round)
                            )

                            val arrowTipY = center.y - radius * 0.56f
                            val arrowTailY = center.y - radius * 0.98f
                            drawLine(
                                color = runwayWindColor,
                                start = Offset(center.x, arrowTailY),
                                end = Offset(center.x, arrowTipY),
                                strokeWidth = 3.2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            arrowHeadPath.reset()
                            arrowHeadPath.moveTo(center.x, arrowTipY + 8.dp.toPx())
                            arrowHeadPath.lineTo(center.x - 5.5.dp.toPx(), arrowTipY - 4.dp.toPx())
                            arrowHeadPath.lineTo(center.x + 5.5.dp.toPx(), arrowTipY - 4.dp.toPx())
                            arrowHeadPath.close()
                            drawPath(path = arrowHeadPath, color = runwayWindColor)
                        }

                        textPaint.textSize = 10.5.dp.toPx()
                        rwPaint.textSize = 8.5.dp.toPx()

                        val northLabel = if (lang == AppLanguage.EN) "N" else "K"
                        val southLabel = if (lang == AppLanguage.EN) "S" else "G"
                        val eastLabel = if (lang == AppLanguage.EN) "E" else "D"
                        val westLabel = if (lang == AppLanguage.EN) "W" else "B"

                        drawContext.canvas.nativeCanvas.apply {
                            drawText(northLabel, center.x, center.y - radius - 4.dp.toPx(), textPaint)
                            drawText(southLabel, center.x, center.y + radius + 11.dp.toPx(), textPaint)
                            drawText(eastLabel, center.x + radius + 9.dp.toPx(), center.y + 4.dp.toPx(), textPaint)
                            drawText(westLabel, center.x - radius - 9.dp.toPx(), center.y + 4.dp.toPx(), textPaint)

                            drawText(
                                "20",
                                center.x + radius * 0.44f * rw20Cos,
                                center.y + radius * 0.44f * rw20Sin + 3.dp.toPx(),
                                rwPaint
                            )
                            drawText(
                                "02",
                                center.x + radius * 0.44f * rw02Cos,
                                center.y + radius * 0.44f * rw02Sin + 3.dp.toPx(),
                                rwPaint
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column {
                        Text(
                            text = MeteoI18n.text(lang, "SÜREKLİ / HAMLE", "SUSTAINED / GUST"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = MeteoFormat.decimal(windSpeedKt, lang),
                                style = MeteoMonoLarge,
                                color = colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "kt",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = MeteoIcons.Air,
                                contentDescription = null,
                                tint = runwayWindColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${MeteoI18n.text(lang, "Hamle", "Gust")} ${MeteoFormat.windSpeed(windGustKt, lang)}",
                                style = MeteoMonoSmall,
                                color = runwayWindColor
                            )
                        }
                    }

                    RunwayLimitGauge(
                        label = MeteoI18n.text(lang, "Yan (15/20)", "X-Wind (15/20)"),
                        sustainedKt = sustainedCross,
                        gustKt = gustCross,
                        sustainedLimitKt = 15.0,
                        gustLimitKt = 20.0,
                        barColor = crossColor,
                        lang = lang
                    )

                    RunwayLimitGauge(
                        label = MeteoI18n.text(lang, "Karşı (20/25)", "H-Wind (20/25)"),
                        sustainedKt = sustainedHead,
                        gustKt = gustHead,
                        sustainedLimitKt = 20.0,
                        gustLimitKt = 25.0,
                        barColor = headColor,
                        lang = lang
                    )
                }
            }

            // Hourly Runway 02/20 Wind Trend (tapping any hour jumps directly to Hourly & Cloud)
            val hourlyRunwayWinds = remember(report.hourlyCloudProfile) {
                report.hourlyCloudProfile.mapIndexedNotNull { idx, h ->
                    if (h.hasRunwayWind) idx to h else null
                }
            }
            if (hourlyRunwayWinds.isNotEmpty()) {
                val minGust = hourlyRunwayWinds.minOf { (_, h) -> h.runwayWindGustKt ?: h.runwayWindSustainedKt ?: 0.0 }
                val maxGust = hourlyRunwayWinds.maxOf { (_, h) -> h.runwayWindGustKt ?: h.runwayWindSustainedKt ?: 0.0 }
                val calmest = hourlyRunwayWinds.minByOrNull { (_, h) -> h.runwayWindGustKt ?: h.runwayWindSustainedKt ?: 999.0 }?.second

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = meteoColors.cardBorder.copy(alpha = 0.65f))
                Spacer(modifier = Modifier.height(6.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = MeteoI18n.text(
                            lang,
                            "Pist Rüzgar Seyri",
                            "Runway Wind Trend"
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append("${MeteoI18n.text(lang, "Hamle", "Gust")} ${MeteoFormat.decimal(minGust, lang)}–${MeteoFormat.decimal(maxGust, lang)} kt")
                            if (calmest != null) {
                                append(" • ${MeteoI18n.text(lang, "En sakin", "Calmest")} ${calmest.shortHour}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    hourlyRunwayWinds.forEach { (origIdx, hour) ->
                        val comp = hour.runwayComponents
                        val suit = comp?.suitability ?: com.example.data.model.FlightSuitability.SUITABLE
                        val pillColor = meteoColors.suitabilityColor(suit)
                        val pillBg = meteoColors.suitabilityContainerColor(suit)
                        val windPairText = if (hour.runwayWindGustKt != null) {
                            "${MeteoFormat.decimal(hour.runwayWindSustainedKt ?: 0.0, lang)}/${MeteoFormat.decimal(hour.runwayWindGustKt, lang)}"
                        } else {
                            "${MeteoFormat.decimal(hour.runwayWindSustainedKt ?: 0.0, lang)} kt"
                        }
                        Surface(
                            onClick = { onSelectHour(origIdx) },
                            modifier = Modifier
                                .widthIn(min = 58.dp)
                                .heightIn(min = 48.dp)
                                .testTag("runway_hour_pill_$origIdx"),
                            shape = RoundedCornerShape(12.dp),
                            color = pillBg.copy(alpha = if (meteoColors.isDark) 0.55f else 0.78f),
                            border = BorderStroke(1.dp, pillColor.copy(alpha = if (meteoColors.isDark) 0.35f else 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = hour.shortHour,
                                    style = MeteoMonoSmall,
                                    color = colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = windPairText,
                                    style = MeteoMonoSmall,
                                    color = pillColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = MeteoFormat.degrees(hour.runwayWindDirectionDeg ?: 0),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunwayLimitGauge(
    label: String,
    sustainedKt: Double,
    gustKt: Double,
    sustainedLimitKt: Double,
    gustLimitKt: Double,
    barColor: Color,
    lang: AppLanguage
) {
    val colorScheme = MaterialTheme.colorScheme
    val sustainedFrac = sustainedKt / sustainedLimitKt
    val gustFrac = gustKt / gustLimitKt
    val progress = maxOf(sustainedFrac, gustFrac).toFloat().coerceIn(0.05f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${MeteoFormat.decimal(sustainedKt, lang)}/${MeteoFormat.decimal(gustKt, lang)} kt",
                style = MeteoMonoSmall,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = barColor,
            trackColor = colorScheme.surfaceVariant
        )
    }
}
