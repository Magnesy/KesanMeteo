package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.theme.MeteoIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.CriticalAlertRow
import com.example.data.model.FlightSuitability
import com.example.data.model.KesanWeatherReport
import com.example.data.model.RestrictionReasonKind
import com.example.ui.components.CompactSelectChip
import com.example.ui.components.HourlyCloudTimelineCard
import com.example.ui.components.MeteoFormat
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoMonoSmall

@Composable
fun HourlyAlertsScreen(
    report: KesanWeatherReport,
    selectedHourlyIndex: Int,
    onSelectHourlyIndex: (Int) -> Unit,
    targetCruiseAltitudeFt: Int?,
    onSelectTargetCruiseAltitude: (Int?) -> Unit,
    filterAlertsToSelectedHour: Boolean,
    onToggleFilterAlertsToSelectedHour: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    val flightSlots = report.hourlyFlightSlots
    val safeHourIdx = selectedHourlyIndex.coerceIn(0, (flightSlots.size - 1).coerceAtLeast(0))
    val selectedShortHour = flightSlots.getOrNull(safeHourIdx)?.cloudProfile?.shortHour

    val cruiseOptions = androidx.compose.runtime.remember(report.altitudeLayers) {
        report.altitudeLayers.filter { it.altitudeFeet > 0 }
    }
    val targetCruisePlan = androidx.compose.runtime.remember(report, targetCruiseAltitudeFt) {
        targetCruiseAltitudeFt?.let { report.evaluateTargetCruise(it) }
    }

    val (restrictedAlerts, advisoryAlerts) = androidx.compose.runtime.remember(
        report,
        targetCruiseAltitudeFt,
        filterAlertsToSelectedHour,
        selectedShortHour
    ) {
        val indexedRelevant = report.criticalAlerts.mapIndexedNotNull { origIdx, alert ->
            if (targetCruiseAltitudeFt == null || report.isAlertRelevantToCruise(alert, targetCruiseAltitudeFt)) {
                origIdx to alert
            } else {
                null
            }
        }
        val orderedByHour = when {
            filterAlertsToSelectedHour && selectedShortHour != null ->
                indexedRelevant.filter { it.second.shortHour == selectedShortHour }
            selectedShortHour != null -> {
                val (forSelectedHour, others) = indexedRelevant.partition { it.second.shortHour == selectedShortHour }
                forSelectedHour + others
            }
            else -> indexedRelevant
        }
        orderedByHour.partition { (_, alert) ->
            alert.suitability == FlightSuitability.UNSUITABLE || alert.suitability == FlightSuitability.LIMITED
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("hourly_alerts_list"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 0. Synced Target Cruise Altitude Bar (compact horizontal chips)
        if (cruiseOptions.isNotEmpty()) {
            item(key = "hourly_cruise_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactSelectChip(
                        selected = targetCruiseAltitudeFt == null,
                        onClick = { onSelectTargetCruiseAltitude(null) },
                        label = MeteoI18n.text(lang, "Tümü", "All"),
                        useMonoFont = false,
                        modifier = Modifier.testTag("hourly_cruise_all")
                    )
                    cruiseOptions.forEach { layer ->
                        val isSelected = targetCruiseAltitudeFt == layer.altitudeFeet
                        val label = if (layer.altitudeFeet % 1000 == 0) {
                            "${layer.altitudeFeet / 1000}k"
                        } else {
                            "${MeteoFormat.decimal(layer.altitudeFeet / 1000.0, lang)}k"
                        }
                        CompactSelectChip(
                            selected = isSelected,
                            onClick = { onSelectTargetCruiseAltitude(layer.altitudeFeet) },
                            label = label,
                            modifier = Modifier.testTag("hourly_cruise_${layer.altitudeFeet}")
                        )
                    }
                }
            }
        }

        // 1. Hero 12-Hour x 22.000 ft Sky Cloud & Restriction Cross-Section Map
        item(key = "hourly_chart") {
            HourlyCloudTimelineCard(
                flightSlots = flightSlots,
                selectedIndex = safeHourIdx,
                onSelectIndex = onSelectHourlyIndex,
                targetCruisePlan = targetCruisePlan,
                freezingLevelFt = report.freezingLevelFt,
                plusFourLevelFt = report.plusFourLevelFt,
                modifier = Modifier.widthIn(max = 720.dp)
            )
        }

        // 2. Clean Compact Hour Selector Chips (hour + status dot only — zero cloud % clutter)
        if (flightSlots.isNotEmpty()) {
            item(key = "hourly_chips") {
                val chipListState = rememberLazyListState()
                LaunchedEffect(safeHourIdx) {
                    chipListState.animateScrollToItem(safeHourIdx)
                }
                LazyRow(
                    state = chipListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    itemsIndexed(
                        items = flightSlots,
                        key = { idx, slot -> "chip_${idx}_${slot.cloudProfile.shortHour}" }
                    ) { idx, slot ->
                        val eval = targetCruisePlan?.hourlyEvaluations?.getOrNull(idx)
                        val isSelected = idx == safeHourIdx
                        val suitColor = meteoColors.suitabilityColor(eval?.overallSuitability ?: slot.worstSuitability)
                        CompactSelectChip(
                            selected = isSelected,
                            onClick = { onSelectHourlyIndex(idx) },
                            label = slot.cloudProfile.shortHour,
                            leadingDotColor = suitColor,
                            selectedContainerColor = suitColor.copy(alpha = 0.20f),
                            selectedContentColor = suitColor,
                            selectedBorderColor = suitColor.copy(alpha = 0.65f),
                            modifier = Modifier.testTag("hourly_chip_$idx")
                        )
                    }
                }
            }
        }

        // 3. Restricted Hours & Altitudes (Sınırlı / Uygun Değil) with 1-tap Selected Hour Filter
        item(key = "alerts_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (restrictedAlerts.isEmpty()) MeteoIcons.CheckCircle else MeteoIcons.WarningAmber,
                        contentDescription = null,
                        tint = if (restrictedAlerts.isEmpty()) meteoColors.safe else meteoColors.caution,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (restrictedAlerts.isEmpty()) {
                            MeteoI18n.text(lang, "Kısıt Bulunmuyor", "No Restrictions")
                        } else {
                            MeteoI18n.text(
                                lang,
                                "Kısıtlar (${restrictedAlerts.size})",
                                "Restrictions (${restrictedAlerts.size})"
                            )
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onBackground
                    )
                }

                if (selectedShortHour != null) {
                    CompactSelectChip(
                        selected = filterAlertsToSelectedHour,
                        onClick = onToggleFilterAlertsToSelectedHour,
                        label = if (filterAlertsToSelectedHour) {
                            MeteoI18n.text(lang, "Saat: $selectedShortHour", "Hour: $selectedShortHour")
                        } else {
                            MeteoI18n.text(lang, "Tüm ${report.profileSpanHours}S", "All ${report.profileSpanHours}H")
                        },
                        useMonoFont = false,
                        modifier = Modifier.testTag("hourly_filter_selected_hour_chip")
                    )
                }
            }
        }

        if (restrictedAlerts.isEmpty()) {
            item(key = "no_restrictions") {
                val clearMsg = when {
                    filterAlertsToSelectedHour && selectedShortHour != null && targetCruiseAltitudeFt != null ->
                        MeteoI18n.text(
                            lang,
                            "$selectedShortHour saatinde ${MeteoFormat.feet(targetCruiseAltitudeFt, lang)} hedef planı (tırmanış ve üstten yağış dahil) için kısıt bulunmuyor.",
                            "No restrictions at $selectedShortHour for the ${MeteoFormat.feet(targetCruiseAltitudeFt, lang)} cruise plan (including climb and overhead precip)."
                        )
                    filterAlertsToSelectedHour && selectedShortHour != null ->
                        MeteoI18n.text(
                            lang,
                            "$selectedShortHour saatinde Sınırlı veya Uygun Değil uyarısı bulunmuyor.",
                            "No Limited or Unsuitable alerts at $selectedShortHour."
                        )
                    targetCruiseAltitudeFt != null ->
                        MeteoI18n.text(
                            lang,
                            "Önümüzdeki ${report.profileSpanHours} saatte ${MeteoFormat.feet(targetCruiseAltitudeFt, lang)} hedef seyir planı için Sınırlı veya Uygun Değil uyarısı bulunmuyor.",
                            "No Limited or Unsuitable alerts in the next ${report.profileSpanHours} hours for the ${MeteoFormat.feet(targetCruiseAltitudeFt, lang)} cruise plan."
                        )
                    else ->
                        MeteoI18n.text(
                            lang,
                            "Önümüzdeki ${report.profileSpanHours} saatte tüm seviyelerde Sınırlı veya Uygun Değil uyarısı bulunmuyor.",
                            "No Limited or Unsuitable alerts across any level in the next ${report.profileSpanHours} hours."
                        )
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = meteoColors.safeContainer,
                    border = BorderStroke(1.dp, meteoColors.safe.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = clearMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            itemsIndexed(
                items = restrictedAlerts,
                key = { _, (origIdx, item) -> "rest_${origIdx}_${item.hourLabel}_${item.altitudeLevel}" }
            ) { idx, (_, alert) ->
                val zoneTag = targetCruiseAltitudeFt?.let { targetFt ->
                    when {
                        alert.altitudeFeet == targetFt -> MeteoI18n.text(lang, "Seyir", "Cruise")
                        alert.altitudeFeet < targetFt -> MeteoI18n.text(lang, "Tırmanış/Pist", "Climb/RWY")
                        else -> MeteoI18n.text(lang, "Üstten Etki", "Overhead")
                    }
                }
                val isSelectedHour = selectedShortHour != null && alert.shortHour == selectedShortHour
                CompactAlertCard(
                    alert = alert,
                    zoneLabel = zoneTag,
                    isSelectedHour = isSelectedHour && !filterAlertsToSelectedHour,
                    modifier = Modifier
                        .animateItem()
                        .widthIn(max = 720.dp)
                        .testTag("critical_alert_card_$idx")
                )
            }
        }

        // 4. Secondary Advisory Notes (e.g., high humidity or moderate icing while still Suitable)
        if (advisoryAlerts.isNotEmpty()) {
            item(key = "advisory_header") {
                Text(
                    text = MeteoI18n.text(
                        lang,
                        "Diğer Kayda Değer Saatler (${advisoryAlerts.size})",
                        "Other Notable Hours (${advisoryAlerts.size})"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(top = 4.dp)
                )
            }

            itemsIndexed(
                items = advisoryAlerts,
                key = { _, (origIdx, item) -> "adv_${origIdx}_${item.hourLabel}_${item.altitudeLevel}" }
            ) { _, (_, alert) ->
                val zoneTag = targetCruiseAltitudeFt?.let { targetFt ->
                    when {
                        alert.altitudeFeet == targetFt -> MeteoI18n.text(lang, "Seyir", "Cruise")
                        alert.altitudeFeet < targetFt -> MeteoI18n.text(lang, "Tırmanış/Pist", "Climb/RWY")
                        else -> MeteoI18n.text(lang, "Üstten Etki", "Overhead")
                    }
                }
                val isSelectedHour = selectedShortHour != null && alert.shortHour == selectedShortHour
                CompactAlertCard(
                    alert = alert,
                    zoneLabel = zoneTag,
                    isSelectedHour = isSelectedHour && !filterAlertsToSelectedHour,
                    modifier = Modifier
                        .animateItem()
                        .widthIn(max = 720.dp)
                )
            }
        }

        // 5. Spreadsheet truncation / coverage note (highlighted when row cap is reached)
        if (report.criticalAlertsSummaryNote.isNotEmpty()) {
            item(key = "alerts_note") {
                val isTruncatedWarning = report.isAlertsListTruncated
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isTruncatedWarning) {
                        meteoColors.cautionContainer.copy(alpha = if (meteoColors.isDark) 0.72f else 0.90f)
                    } else if (meteoColors.isDark) {
                        colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    } else {
                        colorScheme.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isTruncatedWarning) meteoColors.caution.copy(alpha = 0.50f) else meteoColors.cardBorder
                    ),
                    shadowElevation = if (meteoColors.isDark) 0.dp else 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isTruncatedWarning) MeteoIcons.WarningAmber else MeteoIcons.Info,
                            contentDescription = null,
                            tint = if (isTruncatedWarning) meteoColors.caution else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = MeteoI18n.alertsSummaryNote(report.criticalAlertsSummaryNote, lang)
                                .replace("⚠️", "")
                                .replace("⚠", "")
                                .trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurface
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(2.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactAlertCard(
    alert: CriticalAlertRow,
    zoneLabel: String? = null,
    isSelectedHour: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    val suitColor = meteoColors.suitabilityColor(alert.suitability)
    val suitBg = meteoColors.suitabilityContainerColor(alert.suitability)
    val reasons = alert.restrictionReasons()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (isSelectedHour) {
            colorScheme.primaryContainer.copy(alpha = if (meteoColors.isDark) 0.24f else 0.55f)
        } else {
            colorScheme.surface
        },
        border = BorderStroke(
            width = if (isSelectedHour) 1.5.dp else 1.dp,
            color = if (isSelectedHour) colorScheme.primary.copy(alpha = 0.72f) else suitColor.copy(alpha = 0.45f)
        ),
        shadowElevation = if (meteoColors.isDark) 0.dp else 1.5.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = if (isSelectedHour) colorScheme.primary else colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = alert.shortHour,
                            style = MeteoMonoSmall,
                            color = if (isSelectedHour) colorScheme.onPrimary else colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = MeteoI18n.altitudeLabel(alert.altitudeLevel, lang),
                            style = MaterialTheme.typography.titleSmall,
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val cloudText = MeteoI18n.cloudType(alert.cloudType, lang)
                        val pctText = if (lang == AppLanguage.EN) "${alert.cloudCoveragePct}%" else "%${alert.cloudCoveragePct}"
                        Text(
                            text = if (alert.baseCeiling.equals("Yok", ignoreCase = true)) {
                                "$cloudText ($pctText)"
                            } else {
                                "$cloudText ($pctText) • ${MeteoI18n.baseCeiling(alert.baseCeiling, lang)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    color = suitBg,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, suitColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = MeteoI18n.suitability(alert.suitability, lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = suitColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Explicit Zone + Trigger / Cause Badges (Turbulence, Cloud Risk, Wind, Icing, Precip)
            if (!zoneLabel.isNullOrBlank() || reasons.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!zoneLabel.isNullOrBlank()) {
                        Surface(
                            color = colorScheme.secondaryContainer.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = zoneLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    reasons.forEach { reason ->
                        val badgeColor = meteoColors.riskColor(reason.severity)
                        val badgeBg = meteoColors.riskContainerColor(reason.severity)
                        val badgeIcon = when (reason.kind) {
                            RestrictionReasonKind.TURBULENCE -> MeteoIcons.Waves
                            RestrictionReasonKind.ICING -> MeteoIcons.AcUnit
                            RestrictionReasonKind.CLOUD -> MeteoIcons.Cloud
                            RestrictionReasonKind.WIND -> MeteoIcons.Air
                            RestrictionReasonKind.PRECIPITATION -> MeteoIcons.Grain
                            RestrictionReasonKind.GENERAL -> MeteoIcons.Info
                        }
                        Surface(
                            color = badgeBg.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = badgeIcon,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = MeteoI18n.restrictionReasonLabel(reason.label, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Single scannable telemetry strip (Wind, Temp, Humidity)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val alertWindText = if (alert.gustWindKt != null) {
                    "${MeteoFormat.degrees(alert.windDirectionDeg)} ${MeteoFormat.decimal(alert.sustainedWindKt, lang)}/${MeteoFormat.decimal(alert.gustWindKt, lang)} kt"
                } else {
                    "${MeteoFormat.degrees(alert.windDirectionDeg)} ${MeteoFormat.decimal(alert.sustainedWindKt, lang)} kt"
                }
                SmallTelemetryPill(
                    icon = MeteoIcons.Air,
                    text = alertWindText,
                    tint = colorScheme.primary,
                    modifier = Modifier.weight(1.5f)
                )
                SmallTelemetryPill(
                    icon = MeteoIcons.Thermostat,
                    text = MeteoFormat.temperatureShort(alert.temperatureC, lang),
                    tint = if (alert.temperatureC <= 0.0) meteoColors.frost else meteoColors.warm,
                    modifier = Modifier.weight(0.75f)
                )
                SmallTelemetryPill(
                    icon = MeteoIcons.WaterDrop,
                    text = if (lang == AppLanguage.EN) "${alert.humidityPct}%" else "%${alert.humidityPct}",
                    tint = colorScheme.primary,
                    modifier = Modifier.weight(0.70f)
                )
            }
        }
    }
}

@Composable
private fun SmallTelemetryPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    Surface(
        modifier = modifier,
        color = colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.45f else 0.80f),
        shape = RoundedCornerShape(9.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = text,
                style = MeteoMonoSmall,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
