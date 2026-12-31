package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.theme.MeteoIcons
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.CruiseImpactZone
import com.example.data.model.FlightSuitability
import com.example.data.model.HourlyFlightSlot
import com.example.data.model.RestrictionReasonKind
import com.example.data.model.RiskLevel
import com.example.data.model.SurfaceWindAdvisoryLevel
import com.example.data.model.TargetCruiseFlightPlan
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoMonoSmall

/**
 * Interactive 12-Hour Sky Cross-Section Map with smart Target Cruise vertical auto-zoom.
 * Shows cloud slabs, altitude-specific restrictions, hourly runway wind, and zooms into the
 * climb + cruise envelope when a target cruise altitude is selected.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HourlyCloudTimelineCard(
    flightSlots: List<HourlyFlightSlot>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    targetCruisePlan: TargetCruiseFlightPlan? = null,
    freezingLevelFt: Int? = null,
    plusFourLevelFt: Int? = null,
    modifier: Modifier = Modifier
) {
    if (flightSlots.isEmpty()) return

    val lang = LocalAppLanguage.current
    val meteoColors = LocalMeteoColors.current
    val colorScheme = MaterialTheme.colorScheme
    val safeIndex = selectedIndex.coerceIn(0, flightSlots.lastIndex)
    val selectedSlot = flightSlots[safeIndex]
    val selectedEval = targetCruisePlan?.hourlyEvaluations?.getOrNull(safeIndex)
    val selectedHour = selectedSlot.cloudProfile
    val effectiveSuitability = selectedEval?.overallSuitability ?: selectedSlot.worstSuitability
    val selectedSuitColor = meteoColors.suitabilityColor(effectiveSuitability)
    val selectedSuitBg = meteoColors.suitabilityContainerColor(effectiveSuitability)

    // Smart vertical auto-zoom ceiling & 1-tap toggle between zoomed envelope and full 22k view
    val targetAltFt = targetCruisePlan?.targetAltitudeFt
    val canZoom = targetAltFt != null && targetAltFt <= 18_000
    var zoomEnabled by rememberSaveable(targetAltFt) { mutableStateOf(true) }
    val zoomedCeilingFt = when {
        targetAltFt == null -> 24_000f
        targetAltFt <= 3_000 -> 5_000f
        targetAltFt <= 5_000 -> 7_000f
        targetAltFt <= 8_000 -> 10_500f
        targetAltFt <= 10_000 -> 13_000f
        targetAltFt <= 14_000 -> 17_000f
        targetAltFt <= 18_000 -> 21_000f
        else -> 24_000f
    }
    val desiredMaxAltFt = if (canZoom && zoomEnabled) zoomedCeilingFt else 24_000f
    val isZoomed = canZoom && zoomEnabled
    val animatedMaxAltFtState = animateFloatAsState(
        targetValue = desiredMaxAltFt,
        animationSpec = tween(durationMillis = 320),
        label = "cloud_chart_zoom_max_alt"
    )
    val altitudeTicks = when {
        desiredMaxAltFt <= 5_500f -> listOf(0, 1000, 2000, 3000, 4000, 5000)
        desiredMaxAltFt <= 7_500f -> listOf(0, 1000, 2000, 3000, 4000, 5000, 6000)
        desiredMaxAltFt <= 11_000f -> listOf(0, 2000, 4000, 6000, 8000, 10000)
        desiredMaxAltFt <= 13_500f -> listOf(0, 2000, 4000, 6000, 8000, 10000, 12000)
        desiredMaxAltFt <= 17_500f -> listOf(0, 3000, 6000, 9000, 12000, 15000)
        desiredMaxAltFt <= 21_500f -> listOf(0, 4000, 8000, 12000, 16000, 20000)
        else -> listOf(0, 5000, 10000, 14000, 18000, 22000)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, meteoColors.cardBorder),
        shadowElevation = if (meteoColors.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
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
                        imageVector = MeteoIcons.CloudQueue,
                        contentDescription = MeteoI18n.text(lang, "Saatlik bulut ve irtifa haritası", "Hourly cloud and altitude cross-section"),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = MeteoI18n.text(lang, "Saat × İrtifa Bulut & Kısıt Haritası", "Time × Altitude Cloud & Restriction Map"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface
                        )
                        val fullRangeLabel = remember(flightSlots, lang) {
                            val maxBandCeilingFt = flightSlots.flatMap { it.cloudProfile.activeBands }
                                .maxOfOrNull { it.ceilingFt } ?: 22_000
                            val top = if (maxBandCeilingFt > 22_000) 24_000 else 22_000
                            "0–${MeteoFormat.feet(top, lang)}"
                        }
                        Text(
                            text = if (targetCruisePlan != null) {
                                MeteoI18n.text(
                                    lang,
                                    "Hedef: ${targetCruisePlan.targetLabel} • Tırmanış koridoru ve üstten yağış dahil",
                                    "Target: ${MeteoI18n.altitudeLabel(targetCruisePlan.targetLabel, lang)} • Includes climb corridor & overhead fallout"
                                )
                            } else {
                                MeteoI18n.text(
                                    lang,
                                    "Saate dokunun • $fullRangeLabel bulut taban/tavan ve kısıtlar",
                                    "Tap an hour • $fullRangeLabel cloud bases/tops & restrictions"
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (canZoom) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val maxKLabel = if (zoomedCeilingFt.toInt() % 1000 == 0) {
                        "${zoomedCeilingFt.toInt() / 1000}k"
                    } else {
                        "${MeteoFormat.decimal(zoomedCeilingFt / 1000.0, lang)}k"
                    }
                    FilterChip(
                        selected = zoomEnabled,
                        onClick = { zoomEnabled = !zoomEnabled },
                        leadingIcon = {
                            Icon(
                                imageVector = if (zoomEnabled) MeteoIcons.ZoomIn else MeteoIcons.ZoomOut,
                                contentDescription = if (zoomEnabled) {
                                    MeteoI18n.text(lang, "Tüm 22.000 ft görünümüne geç", "Switch to full 22,000 ft view")
                                } else {
                                    MeteoI18n.text(lang, "Hedef irtifa aralığına yakınlaştır", "Zoom into target altitude envelope")
                                },
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (zoomEnabled) "0–$maxKLabel" else MeteoI18n.text(lang, "Tüm 22k", "All 22k"),
                                style = MeteoMonoSmall,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.50f else 0.80f),
                            labelColor = colorScheme.onSurface,
                            iconColor = colorScheme.onSurfaceVariant,
                            selectedContainerColor = colorScheme.primaryContainer,
                            selectedLabelColor = colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("cloud_chart_zoom_toggle")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Concise Legend (wrapping cleanly on narrow screens)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MapLegendDot(color = meteoColors.safe, label = MeteoI18n.suitability(FlightSuitability.SUITABLE, lang))
                MapLegendDot(color = meteoColors.caution, label = MeteoI18n.suitability(FlightSuitability.LIMITED, lang))
                MapLegendDot(color = meteoColors.hazard, label = MeteoI18n.suitability(FlightSuitability.UNSUITABLE, lang))
                MapLegendDot(color = meteoColors.cloudSlab, label = MeteoI18n.text(lang, "Bulut", "Cloud"))
                val hasModerateIcingAdvisory = remember(flightSlots) {
                    flightSlots.any { slot ->
                        slot.alerts.any {
                            it.suitability == FlightSuitability.SUITABLE && it.icingRisk == RiskLevel.MODERATE
                        }
                    }
                }
                if (hasModerateIcingAdvisory) {
                    MapLegendDot(color = meteoColors.frost, label = MeteoI18n.text(lang, "Buzlanma", "Icing"))
                }
                if (targetCruisePlan != null) {
                    MapLegendDot(color = colorScheme.primary, label = MeteoI18n.text(lang, "Hedef", "Target"))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 12-Hour x Auto-Zoomed Altitude Sky Map Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(232.dp)
            ) {
                val primaryColor = colorScheme.primary
                val frostColor = meteoColors.frost
                val cloudSlabColor = meteoColors.cloudSlab
                val onSurfaceVarColor = colorScheme.onSurfaceVariant
                val borderColor = meteoColors.cardBorder

                val isDark = meteoColors.isDark
                val skyBgBrush = remember(primaryColor, isDark) {
                    Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                primaryColor.copy(alpha = 0.11f),
                                primaryColor.copy(alpha = 0.04f),
                                Color.Transparent
                            )
                        } else {
                            listOf(
                                Color(0xFF1E5288).copy(alpha = 0.14f),
                                Color(0xFF428AC2).copy(alpha = 0.08f),
                                Color(0xFFD5DFEA).copy(alpha = 0.30f)
                            )
                        }
                    )
                }
                val gridDash = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f)) }
                val thermalDash = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 5f)) }
                val targetDash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 6f)) }
                val axisPaint = remember(onSurfaceVarColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            205,
                            (onSurfaceVarColor.red * 255).toInt(),
                            (onSurfaceVarColor.green * 255).toInt(),
                            (onSurfaceVarColor.blue * 255).toInt()
                        )
                        isAntiAlias = true
                    }
                }
                val selectedHourPaint = remember(primaryColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            255,
                            (primaryColor.red * 255).toInt(),
                            (primaryColor.green * 255).toInt(),
                            (primaryColor.blue * 255).toInt()
                        )
                        isAntiAlias = true
                        isFakeBoldText = true
                        textAlign = android.graphics.Paint.Align.CENTER
                    }
                }
                val hourPaint = remember(onSurfaceVarColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            210,
                            (onSurfaceVarColor.red * 255).toInt(),
                            (onSurfaceVarColor.green * 255).toInt(),
                            (onSurfaceVarColor.blue * 255).toInt()
                        )
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                    }
                }
                val thermalZeroPaint = remember(frostColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            215,
                            (frostColor.red * 255).toInt(),
                            (frostColor.green * 255).toInt(),
                            (frostColor.blue * 255).toInt()
                        )
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.RIGHT
                    }
                }
                val thermalFourPaint = remember(frostColor) {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(
                            180,
                            (frostColor.red * 255).toInt(),
                            (frostColor.green * 255).toInt(),
                            (frostColor.blue * 255).toInt()
                        )
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.RIGHT
                    }
                }
                val tagPaint = remember {
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.WHITE
                        isAntiAlias = true
                        isFakeBoldText = true
                        textAlign = android.graphics.Paint.Align.CENTER
                    }
                }
                val thermalRefs = remember(freezingLevelFt, plusFourLevelFt) {
                    listOfNotNull(
                        freezingLevelFt?.let { Triple(it, "0°C", 0.36f) },
                        plusFourLevelFt?.let { Triple(it, "+4°C", 0.24f) }
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(flightSlots) {
                            detectTapGestures { offset ->
                                val leftAxisW = 36.dp.toPx()
                                val plotW = (size.width - leftAxisW).coerceAtLeast(1f)
                                val colW = plotW / flightSlots.size
                                val idx = ((offset.x - leftAxisW) / colW).toInt()
                                    .coerceIn(0, flightSlots.lastIndex)
                                onSelectIndex(idx)
                            }
                        }
                ) {
                    val maxAltitudeFt = animatedMaxAltFtState.value.coerceAtLeast(4_000f)
                    val leftAxisW = 36.dp.toPx()
                    val statusRowH = 18.dp.toPx()
                    val topPad = statusRowH + 6.dp.toPx()
                    val bottomAxisH = 22.dp.toPx()
                    val coverageStripH = 22.dp.toPx()
                    val chartBottom = size.height - bottomAxisH - coverageStripH - 8.dp.toPx()
                    val chartHeight = (chartBottom - topPad).coerceAtLeast(80f)
                    val plotW = (size.width - leftAxisW).coerceAtLeast(60f)
                    val colW = plotW / flightSlots.size.coerceAtLeast(1)

                    axisPaint.textSize = 9.dp.toPx()
                    selectedHourPaint.textSize = 9.5.dp.toPx()
                    hourPaint.textSize = 9.dp.toPx()
                    thermalZeroPaint.textSize = 8.dp.toPx()
                    thermalFourPaint.textSize = 8.dp.toPx()
                    tagPaint.textSize = 8.5.dp.toPx()

                    // Sky depth background gradient
                    drawRoundRect(
                        brush = skyBgBrush,
                        topLeft = Offset(leftAxisW, topPad),
                        size = Size(plotW, chartHeight),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )

                    // Subtle climb/cruise envelope shading when target cruise altitude is selected
                    if (targetAltFt != null) {
                        val targetY = chartBottom - (targetAltFt.toFloat().coerceIn(0f, maxAltitudeFt) / maxAltitudeFt) * chartHeight
                        drawRect(
                            color = primaryColor.copy(alpha = 0.08f),
                            topLeft = Offset(leftAxisW, targetY),
                            size = Size(plotW, (chartBottom - targetY).coerceAtLeast(0f))
                        )
                    }

                    // Dynamic operational altitude reference lines adapted to current zoom window
                    for (alt in altitudeTicks) {
                        if (alt > maxAltitudeFt) continue
                        val y = chartBottom - (alt / maxAltitudeFt) * chartHeight
                        drawLine(
                            color = borderColor.copy(alpha = if (alt == 0) 0.55f else 0.35f),
                            start = Offset(leftAxisW, y),
                            end = Offset(size.width, y),
                            strokeWidth = if (alt == 0) 1.2.dp.toPx() else 0.8.dp.toPx(),
                            pathEffect = if (alt == 0) null else gridDash
                        )
                        val label = if (alt == 0) MeteoI18n.text(lang, "Yer", "SFC") else "${alt / 1000}k"
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            2.dp.toPx(),
                            y + 3.dp.toPx(),
                            axisPaint
                        )
                    }

                    // Quiet background 0°C and +4°C thermal reference lines (zero extra space, non-intrusive)
                    thermalRefs.forEach { (altFt, tag, lineAlpha) ->
                        if (altFt <= 0 || altFt > maxAltitudeFt) return@forEach
                        val tooCloseToTarget = targetAltFt != null &&
                            kotlin.math.abs(altFt - targetAltFt) < maxAltitudeFt * 0.04f
                        if (tooCloseToTarget) return@forEach
                        val y = chartBottom - (altFt.toFloat() / maxAltitudeFt) * chartHeight
                        drawLine(
                            color = frostColor.copy(alpha = lineAlpha),
                            start = Offset(leftAxisW, y),
                            end = Offset(size.width, y),
                            strokeWidth = 0.9.dp.toPx(),
                            pathEffect = thermalDash
                        )
                        val tooCloseToZero = tag == "+4°C" && freezingLevelFt != null &&
                            kotlin.math.abs(freezingLevelFt - altFt) < maxAltitudeFt * 0.055f
                        if (!tooCloseToZero) {
                            val textY = (y - 2.5.dp.toPx()).coerceIn(topPad + 9.dp.toPx(), chartBottom - 2.dp.toPx())
                            drawContext.canvas.nativeCanvas.drawText(
                                tag,
                                size.width - 3.dp.toPx(),
                                textY,
                                if (tag == "0°C") thermalZeroPaint else thermalFourPaint
                            )
                        }
                    }

                    flightSlots.forEachIndexed { idx, slot ->
                        val hour = slot.cloudProfile
                        val eval = targetCruisePlan?.hourlyEvaluations?.getOrNull(idx)
                        val colLeft = leftAxisW + idx * colW
                        val colCenter = colLeft + colW / 2f
                        val isSelected = idx == safeIndex
                        val suitColor = meteoColors.suitabilityColor(eval?.overallSuitability ?: slot.worstSuitability)

                        // Selected column vertical highlight
                        if (isSelected) {
                            drawRoundRect(
                                color = primaryColor.copy(alpha = 0.14f),
                                topLeft = Offset(colLeft + 1.dp.toPx(), 0f),
                                size = Size(colW - 2.dp.toPx(), size.height - bottomAxisH),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )
                        }

                        // Top row: Hourly flight suitability indicator pill/dot
                        drawCircle(
                            color = suitColor,
                            radius = if (isSelected) 5.5.dp.toPx() else 4.dp.toPx(),
                            center = Offset(colCenter, statusRowH / 2f)
                        )

                        // Cloud Layer Slabs clipped cleanly to the zoomed altitude window
                        hour.activeBands.forEach { band ->
                            if (band.baseFt >= maxAltitudeFt) return@forEach
                            val topFt = band.ceilingFt.toFloat().coerceIn(0f, maxAltitudeFt)
                            val bottomFt = band.baseFt.toFloat().coerceIn(0f, maxAltitudeFt)
                            if (topFt <= bottomFt) return@forEach
                            val yTopRaw = chartBottom - (topFt / maxAltitudeFt) * chartHeight
                            val yBottomRaw = chartBottom - (bottomFt / maxAltitudeFt) * chartHeight
                            val minSlabH = 8.dp.toPx()
                            val rawH = (yBottomRaw - yTopRaw).coerceAtLeast(0f)
                            val slabH = rawH.coerceAtLeast(minSlabH)
                            val slabTop = if (rawH < minSlabH) {
                                ((yTopRaw + yBottomRaw) / 2f - slabH / 2f).coerceIn(topPad, chartBottom - slabH)
                            } else {
                                yTopRaw
                            }
                            val isRiskTinted = hour.cloudRisk != RiskLevel.LOW
                            val slabColor = if (isRiskTinted) {
                                meteoColors.riskColor(hour.cloudRisk)
                            } else {
                                cloudSlabColor
                            }
                            val slabAlpha = when {
                                isRiskTinted && isSelected -> 0.50f
                                isRiskTinted -> 0.34f
                                isSelected -> 0.78f
                                else -> 0.52f
                            }
                            drawRoundRect(
                                color = slabColor.copy(alpha = slabAlpha),
                                topLeft = Offset(colLeft + 2.5.dp.toPx(), slabTop),
                                size = Size((colW - 5.dp.toPx()).coerceAtLeast(6.dp.toPx()), slabH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        }

                        // Highlight altitude-specific flight restrictions visible within current zoom window
                        slot.alerts
                            .filter { it.suitability == FlightSuitability.LIMITED || it.suitability == FlightSuitability.UNSUITABLE }
                            .forEach { alert ->
                                if (alert.altitudeFeet > maxAltitudeFt) return@forEach
                                val isRelevant = targetAltFt == null ||
                                    alert.altitudeFeet <= targetAltFt ||
                                    eval?.impacts?.any { it.altitudeFeet == alert.altitudeFeet } == true
                                val alertY = chartBottom - (alert.altitudeFeet.toFloat().coerceIn(0f, maxAltitudeFt) / maxAltitudeFt) * chartHeight
                                val alertColor = meteoColors.suitabilityColor(alert.suitability)
                                val alertFill = meteoColors.suitabilityContainerColor(alert.suitability)
                                val boxTop = (alertY - 6.dp.toPx()).coerceIn(topPad, chartBottom - 12.dp.toPx())
                                val boxW = (colW - 4.dp.toPx()).coerceAtLeast(6.dp.toPx())
                                drawRoundRect(
                                    color = alertFill.copy(alpha = if (isRelevant) 0.90f else 0.25f),
                                    topLeft = Offset(colLeft + 2.dp.toPx(), boxTop),
                                    size = Size(boxW, 12.dp.toPx()),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                                drawRoundRect(
                                    color = alertColor.copy(alpha = if (isRelevant) 1f else 0.35f),
                                    topLeft = Offset(colLeft + 2.dp.toPx(), boxTop),
                                    size = Size(boxW, 12.dp.toPx()),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                    style = Stroke(width = 1.6.dp.toPx())
                                )
                            }

                        // Subtle frost-blue marker for moderate icing advisories (still Uygun, e.g., 5.000 ft)
                        slot.alerts
                            .filter { it.suitability == FlightSuitability.SUITABLE && it.icingRisk == RiskLevel.MODERATE }
                            .forEach { alert ->
                                if (alert.altitudeFeet > maxAltitudeFt) return@forEach
                                val isRelevant = targetAltFt == null || alert.altitudeFeet <= targetAltFt
                                val alertY = chartBottom - (alert.altitudeFeet.toFloat().coerceIn(0f, maxAltitudeFt) / maxAltitudeFt) * chartHeight
                                val boxTop = (alertY - 4.5.dp.toPx()).coerceIn(topPad, chartBottom - 9.dp.toPx())
                                val boxW = (colW - 6.dp.toPx()).coerceAtLeast(6.dp.toPx())
                                drawRoundRect(
                                    color = frostColor.copy(alpha = if (isRelevant) 0.24f else 0.10f),
                                    topLeft = Offset(colLeft + 3.dp.toPx(), boxTop),
                                    size = Size(boxW, 9.dp.toPx()),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                                drawRoundRect(
                                    color = frostColor.copy(alpha = if (isRelevant) 0.90f else 0.30f),
                                    topLeft = Offset(colLeft + 3.dp.toPx(), boxTop),
                                    size = Size(boxW, 9.dp.toPx()),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                            }

                        // Overhead vertical fallout safety bar when zoomed in (so storms above zoom ceiling are never hidden)
                        if (eval != null && eval.overheadFalloutSuitability != FlightSuitability.SUITABLE) {
                            val overheadColor = meteoColors.suitabilityColor(eval.overheadFalloutSuitability)
                            drawRoundRect(
                                color = overheadColor,
                                topLeft = Offset(colLeft + 3.dp.toPx(), topPad),
                                size = Size((colW - 6.dp.toPx()).coerceAtLeast(6.dp.toPx()), 4.dp.toPx()),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }

                        // Bottom total cloud coverage bar strip (flat muted baseline when 0%)
                        val covTop = chartBottom + 6.dp.toPx()
                        val isZeroCloud = hour.totalCoveragePct <= 0
                        val barH = if (isZeroCloud) {
                            2.dp.toPx()
                        } else {
                            ((hour.totalCoveragePct / 100f).coerceIn(0.12f, 1f)) * coverageStripH
                        }
                        val barColor = if (isZeroCloud) {
                            borderColor.copy(alpha = if (isSelected) 0.70f else 0.35f)
                        } else {
                            primaryColor.copy(alpha = if (isSelected) 0.95f else 0.42f)
                        }
                        val barInset = if (flightSlots.size > 10) 3.5.dp.toPx() else 5.dp.toPx()
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(colLeft + barInset, covTop + (coverageStripH - barH)),
                            size = Size((colW - barInset * 2f).coerceAtLeast(4.dp.toPx()), barH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )

                        // Hour label
                        drawContext.canvas.nativeCanvas.drawText(
                            hour.shortHour.substringBefore(":"),
                            colCenter,
                            size.height - 5.dp.toPx(),
                            if (isSelected) selectedHourPaint else hourPaint
                        )
                    }

                    // Prominent Target Cruise Altitude horizontal reference line across all 12 hours
                    if (targetAltFt != null) {
                        val targetY = chartBottom - (targetAltFt.toFloat().coerceIn(0f, maxAltitudeFt) / maxAltitudeFt) * chartHeight
                        drawLine(
                            color = primaryColor,
                            start = Offset(leftAxisW, targetY),
                            end = Offset(size.width, targetY),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = targetDash
                        )
                        val tagLabel = if (targetAltFt % 1000 == 0) "${targetAltFt / 1000}k" else "${MeteoFormat.decimal(targetAltFt / 1000.0, lang)}k"
                        val tagW = 30.dp.toPx()
                        val tagH = 14.dp.toPx()
                        val pillTop = (targetY - tagH / 2f).coerceIn(topPad, chartBottom - tagH)
                        drawRoundRect(
                            color = primaryColor,
                            topLeft = Offset(leftAxisW + 2.dp.toPx(), pillTop),
                            size = Size(tagW, tagH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            tagLabel,
                            leftAxisW + 2.dp.toPx() + tagW / 2f,
                            pillTop + tagH - 3.5.dp.toPx(),
                            tagPaint
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Selected Hour Unified Detail Box
            Surface(
                color = colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.55f else 0.82f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, selectedSuitColor.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = MeteoI18n.timestamp(selectedHour.hourLabel, lang),
                            style = MaterialTheme.typography.titleSmall,
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Surface(
                            modifier = Modifier.weight(1f, fill = false),
                            color = selectedSuitBg,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, selectedSuitColor.copy(alpha = 0.5f))
                        ) {
                            val badgeText = when {
                                selectedEval != null ->
                                    "${MeteoI18n.suitability(selectedEval.overallSuitability, lang)} (${MeteoI18n.compactBadge(selectedEval.compactBadge, lang)})"
                                selectedSlot.restrictedAltitudesLabel.isNotEmpty() ->
                                    "${MeteoI18n.suitability(selectedSlot.worstSuitability, lang)} (${MeteoI18n.compactAltitudeRange(selectedSlot.restrictedAltitudesLabel, lang)})"
                                selectedSlot.worstSuitability == FlightSuitability.SUITABLE ->
                                    MeteoI18n.text(lang, "Tüm Seviyeler Uygun", "All Levels Suitable")
                                else ->
                                    MeteoI18n.suitability(selectedSlot.worstSuitability, lang)
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = selectedSuitColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val covPct = if (lang == AppLanguage.EN) "${selectedHour.totalCoveragePct}%" else "%${selectedHour.totalCoveragePct}"
                    Text(
                        text = "${MeteoI18n.text(lang, "Toplam Kapalılık", "Total Cloud")}: $covPct • ${MeteoI18n.text(lang, "Yağış", "Precip")}: ${MeteoI18n.precipitation(selectedHour.precipitation, lang)}",
                        style = MeteoMonoSmall,
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )

                    if (selectedHour.cloudTypeContent.isNotBlank()) {
                        Text(
                            text = MeteoI18n.cloudType(selectedHour.cloudTypeContent, lang),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }

                    // Hourly Ground Temperature, Feels-Like & Surface Humidity (for everyday weather tracking)
                    if (selectedHour.hasSurfaceTemperature || selectedHour.surfaceHumidityPct != null) {
                        val tempLine = buildString {
                            selectedHour.surfaceTempC?.let {
                                append(MeteoI18n.text(lang, "Yer: ", "SFC: "))
                                append(MeteoFormat.temperature(it, lang))
                            }
                            selectedHour.feelsLikeTempC?.let {
                                if (isNotEmpty()) append(" • ")
                                append(MeteoI18n.text(lang, "His: ", "FL: "))
                                append(MeteoFormat.temperature(it, lang))
                            }
                            selectedHour.surfaceHumidityPct?.let { rh ->
                                if (isNotEmpty()) append(" • ")
                                append(if (lang == AppLanguage.EN) "RH: $rh%" else "Nem: %$rh")
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = MeteoIcons.Thermostat,
                                contentDescription = MeteoI18n.text(lang, "Saatlik yer sıcaklığı ve nemi", "Hourly surface temperature and humidity"),
                                tint = if ((selectedHour.feelsLikeTempC ?: selectedHour.surfaceTempC ?: 1.0) <= 0.0) {
                                    meteoColors.frost
                                } else {
                                    meteoColors.warm
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = tempLine,
                                style = MeteoMonoSmall,
                                color = colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Hourly Runway 02/20 Wind from Section 2 (shown for EVERY hour including clear hours!)
                    val rwComp = selectedHour.runwayComponents
                    if (selectedHour.hasRunwayWind && rwComp != null) {
                        val rwColor = meteoColors.suitabilityColor(rwComp.suitability)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = MeteoIcons.Air,
                                contentDescription = MeteoI18n.text(lang, "Saatlik pist rüzgarı", "Hourly runway wind"),
                                tint = rwColor,
                                modifier = Modifier.size(14.dp)
                            )
                            val rwWindText = if (selectedHour.runwayWindGustKt != null) {
                                "${MeteoFormat.decimal(selectedHour.runwayWindSustainedKt ?: 0.0, lang)}/${MeteoFormat.decimal(selectedHour.runwayWindGustKt, lang)} kt"
                            } else {
                                "${MeteoFormat.decimal(selectedHour.runwayWindSustainedKt ?: 0.0, lang)} kt"
                            }
                            val rwPrefix = MeteoI18n.text(lang, "Pist 02/20", "RWY 02/20")
                            val ykPrefix = MeteoI18n.text(lang, "Y/K Hamle", "XW/HW Gust")
                            Text(
                                text = "$rwPrefix: ${MeteoFormat.degrees(selectedHour.runwayWindDirectionDeg ?: 0)} $rwWindText • $ykPrefix: ${MeteoFormat.decimal(rwComp.gustCrosswindKt, lang)}/${MeteoFormat.decimal(rwComp.gustHeadwindKt, lang)} kt",
                                style = MeteoMonoSmall,
                                color = if (rwComp.suitability == FlightSuitability.SUITABLE) colorScheme.onSurface else rwColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Everyday surface wind note if this hour is windy
                    if (selectedHour.surfaceWindAdvisoryLevel != SurfaceWindAdvisoryLevel.NONE) {
                        val peakKt = selectedHour.runwayWindGustKt ?: selectedHour.runwayWindSustainedKt ?: 0.0
                        val isStrong = selectedHour.surfaceWindAdvisoryLevel == SurfaceWindAdvisoryLevel.STRONG
                        val advColor = if (isStrong) meteoColors.hazard else meteoColors.caution
                        Text(
                            text = if (isStrong) {
                                MeteoI18n.text(
                                    lang,
                                    "Yer rüzgar uyarısı: Şiddetli rüzgar (${MeteoFormat.windSpeedKmh(peakKt, lang)})",
                                    "Surface wind warning: Severe gusts (${MeteoFormat.windSpeedKmh(peakKt, lang)})"
                                )
                            } else {
                                MeteoI18n.text(
                                    lang,
                                    "Yer rüzgar uyarısı: Kuvvetli rüzgar (${MeteoFormat.windSpeedKmh(peakKt, lang)})",
                                    "Surface wind advisory: Strong gusts (${MeteoFormat.windSpeedKmh(peakKt, lang)})"
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = advColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Target Cruise 1-line operational summary for this exact hour
                    if (selectedEval != null) {
                        Text(
                            text = MeteoI18n.cruiseHourDetailSummary(selectedEval.detailSummary, lang),
                            style = MaterialTheme.typography.bodySmall,
                            color = selectedSuitColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    val bands = selectedHour.activeBands
                    if (bands.isEmpty()) {
                        Text(
                            text = MeteoI18n.text(
                                lang,
                                "0–22.000 ft arasında belirgin bulut katmanı yok (Açık gökyüzü).",
                                "No significant cloud layers between 0–22,000 ft (Clear sky)."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurface
                        )
                    } else {
                        bands.forEachIndexed { idx, band ->
                            val overlapsTarget = targetCruisePlan != null &&
                                targetCruisePlan.targetAltitudeFt in band.baseFt..band.ceilingFt
                            val aboveZoomNote = if (isZoomed && band.baseFt >= desiredMaxAltFt) {
                                MeteoI18n.text(lang, " (üstte)", " (above)")
                            } else {
                                ""
                            }
                            val suffix = if (overlapsTarget) {
                                MeteoI18n.text(lang, " • HEDEF SEYİR BULUT İÇİ", " • TARGET CRUISE IN CLOUD")
                            } else {
                                aboveZoomNote
                            }
                            val layerPrefix = if (lang == AppLanguage.EN) "Cloud Layer ${idx + 1}" else "${idx + 1}. Bulut Katmanı"
                            val thickLabel = MeteoI18n.text(lang, "Kalınlık", "Thickness")
                            Text(
                                text = "$layerPrefix: ${MeteoFormat.feet(band.baseFt, lang)} – ${MeteoFormat.feet(band.ceilingFt, lang)} ($thickLabel: ${MeteoFormat.feet(band.thicknessFt, lang)})$suffix",
                                style = MeteoMonoSmall,
                                color = when {
                                    overlapsTarget -> meteoColors.caution
                                    aboveZoomNote.isNotEmpty() -> colorScheme.onSurfaceVariant
                                    else -> colorScheme.primary
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Compact 1-line in-cloud icing band callout ONLY when this hour has an actual icing or moderate/high cloud risk signal
                        val hasHourIcingSignal = selectedSlot.alerts.any {
                            it.icingRisk == RiskLevel.MODERATE || it.icingRisk == RiskLevel.HIGH
                        } || selectedHour.cloudRisk == RiskLevel.MODERATE || selectedHour.cloudRisk == RiskLevel.HIGH
                        if (freezingLevelFt != null && hasHourIcingSignal) {
                            val isPureCirrus = selectedHour.cloudTypeContent.contains("Sirüs", ignoreCase = true) ||
                                selectedHour.cloudTypeContent.contains("Sirrüs", ignoreCase = true) ||
                                selectedHour.cloudTypeContent.contains("Cirrus", ignoreCase = true) ||
                                selectedHour.cloudTypeContent.contains("CI/CS", ignoreCase = true)
                            val icingBands = bands.mapNotNull { band ->
                                if (isPureCirrus && band.baseFt >= 16_000) return@mapNotNull null
                                if (band.ceilingFt >= freezingLevelFt) {
                                    val cappedTop = band.ceilingFt.coerceAtMost(18_000)
                                    val fromFt = maxOf(band.baseFt, freezingLevelFt)
                                    if (cappedTop > fromFt) fromFt to cappedTop else null
                                } else {
                                    null
                                }
                            }
                            if (icingBands.isNotEmpty()) {
                                val icingText = icingBands.joinToString(", ") { (fromFt, toFt) ->
                                    "${MeteoFormat.feet(fromFt, lang)}–${MeteoFormat.feet(toFt, lang)}"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = MeteoIcons.AcUnit,
                                        contentDescription = MeteoI18n.text(lang, "Bulut içi buzlanma bandı", "In-cloud icing band"),
                                        tint = meteoColors.frost,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${MeteoI18n.text(lang, "Bulut İçi Buzlanma Bandı", "In-Cloud Icing Band")} (≤0 °C): $icingText",
                                        style = MeteoMonoSmall,
                                        color = meteoColors.frost,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Show altitude-specific restrictions for this selected hour inline with real cause & zone
                    if (selectedEval != null && selectedEval.impacts.isNotEmpty()) {
                        selectedEval.impacts.forEach { impact ->
                            val impactColor = meteoColors.suitabilityColor(impact.suitability)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (impact.zone == CruiseImpactZone.OVERHEAD_FALLOUT) {
                                        MeteoIcons.Grain
                                    } else {
                                        MeteoIcons.WarningAmber
                                    },
                                    contentDescription = null,
                                    tint = impactColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "[${MeteoI18n.zoneLabel(impact.zone, lang)}] ${MeteoI18n.altitudeLabel(impact.altitudeLabel, lang)}: ${MeteoI18n.suitability(impact.suitability, lang)} • ${MeteoI18n.restrictionReasonLabel(impact.reasonSummary, lang)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurface
                                )
                            }
                        }
                    } else if (selectedEval == null) {
                        val restrictedForHour = selectedSlot.alerts.filter {
                            it.suitability != FlightSuitability.SUITABLE
                        }
                        restrictedForHour.forEach { alert ->
                            val reasons = alert.restrictionReasons()
                            val topKind = reasons.firstOrNull()?.kind ?: RestrictionReasonKind.GENERAL
                            val reasonIcon = when (topKind) {
                                RestrictionReasonKind.TURBULENCE -> MeteoIcons.Waves
                                RestrictionReasonKind.ICING -> MeteoIcons.AcUnit
                                RestrictionReasonKind.CLOUD -> MeteoIcons.Cloud
                                RestrictionReasonKind.WIND -> MeteoIcons.Air
                                RestrictionReasonKind.PRECIPITATION -> MeteoIcons.Grain
                                RestrictionReasonKind.GENERAL -> MeteoIcons.WarningAmber
                            }
                            val reasonSummary = reasons
                                .take(2)
                                .joinToString(" • ") { MeteoI18n.restrictionReasonLabel(it.label, lang) }
                                .ifEmpty { MeteoI18n.suitability(alert.suitability, lang) }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = reasonIcon,
                                    contentDescription = null,
                                    tint = meteoColors.suitabilityColor(alert.suitability),
                                    modifier = Modifier.size(14.dp)
                                )
                                val windDetail = if (alert.gustWindKt != null) {
                                    "${MeteoFormat.degrees(alert.windDirectionDeg)} ${MeteoFormat.decimal(alert.sustainedWindKt, lang)}/${MeteoFormat.decimal(alert.gustWindKt, lang)} kt"
                                } else {
                                    "${MeteoFormat.degrees(alert.windDirectionDeg)} ${MeteoFormat.decimal(alert.sustainedWindKt, lang)} kt"
                                }
                                Text(
                                    text = "${MeteoI18n.altitudeLabel(alert.altitudeLevel, lang)}: ${MeteoI18n.suitability(alert.suitability, lang)} • $reasonSummary • $windDetail",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurface
                                )
                            }
                        }

                        // Also show moderate icing advisory rows for the selected hour in calm frost tint
                        val icingAdvisories = selectedSlot.alerts.filter {
                            it.suitability == FlightSuitability.SUITABLE && it.icingRisk == RiskLevel.MODERATE
                        }
                        icingAdvisories.forEach { alert ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = MeteoIcons.AcUnit,
                                    contentDescription = null,
                                    tint = meteoColors.frost,
                                    modifier = Modifier.size(14.dp)
                                )
                                val rhText = if (lang == AppLanguage.EN) "RH ${alert.humidityPct}%" else "Nem %${alert.humidityPct}"
                                Text(
                                    text = "${MeteoI18n.altitudeLabel(alert.altitudeLevel, lang)}: ${MeteoI18n.text(lang, "Buzlanma", "Icing")} ${MeteoI18n.riskRaw(alert.icingRaw, lang)} (${MeteoI18n.suitability(alert.suitability, lang)}) • ${MeteoFormat.temperatureShort(alert.temperatureC, lang)}, $rhText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = meteoColors.frost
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
private fun MapLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape),
            color = color
        ) {}
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MeteoMonoSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
