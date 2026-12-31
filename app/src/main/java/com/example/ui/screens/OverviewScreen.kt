package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.theme.MeteoIcons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AltitudeBand
import com.example.data.model.AppLanguage
import com.example.data.model.CorridorWindowMode
import com.example.data.model.FlightSuitability
import com.example.data.model.KesanWeatherReport
import com.example.data.model.NearbyMetarReport
import com.example.data.model.RiskLevel
import com.example.ui.components.CompactSelectChip
import com.example.ui.components.DynamicSkyHeroCard
import com.example.ui.components.GroundWeatherOutlookCard
import com.example.ui.components.MeteoFormat
import com.example.ui.components.RunwayWindCompassCard
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoMonoSmall

private val OVERVIEW_TR_LOCALE: java.util.Locale = java.util.Locale.forLanguageTag("tr-TR")

@Composable
fun OverviewScreen(
    report: KesanWeatherReport,
    targetCruiseAltitudeFt: Int?,
    corridorWindowMode: CorridorWindowMode,
    onSelectCorridorWindowMode: (CorridorWindowMode) -> Unit,
    onSelectTargetCruiseAltitude: (Int?) -> Unit,
    onSelectHour: (Int) -> Unit,
    onOpenHourlyTab: () -> Unit,
    onSelectCorridorBand: (AltitudeBand, CorridorWindowMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val lang = LocalAppLanguage.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("overview_list"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Instant Go/No-Go Dynamic Atmospheric Hero
        item(key = "hero") {
            DynamicSkyHeroCard(
                report = report,
                modifier = Modifier.widthIn(max = 720.dp)
            )
        }

        // 1b. Everyday 10-Hour Ground Temperature, Feels-Like Min-Max & Surface Wind Advisory
        if (report.groundWeatherOutlook != null) {
            item(key = "ground_weather_outlook") {
                GroundWeatherOutlookCard(
                    report = report,
                    onTapHour = onSelectHour,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        }

        // 2. 3-Band Flight Corridor Quick Status (Yer–5k / 8k–14k / 18k–22k ft — Zero Gaps)
        if (report.altitudeLayers.isNotEmpty()) {
            item(key = "corridor_quick_view") {
                val onSelectBandForMode = remember(onSelectCorridorBand, corridorWindowMode) {
                    { band: AltitudeBand -> onSelectCorridorBand(band, corridorWindowMode) }
                }
                FlightCorridorSummaryCard(
                    report = report,
                    windowMode = corridorWindowMode,
                    onSelectWindowMode = onSelectCorridorWindowMode,
                    onSelectBand = onSelectBandForMode,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        }

        // 3. 10-Hour Flight Suitability Strip + Target Cruise Altitude Selector
        if (report.hourlyFlightSlots.isNotEmpty()) {
            item(key = "flight_window_strip") {
                FlightWindowStripCard(
                    report = report,
                    targetCruiseAltitudeFt = targetCruiseAltitudeFt,
                    onSelectTargetCruiseAltitude = onSelectTargetCruiseAltitude,
                    onTapHour = onSelectHour,
                    onViewAll = onOpenHourlyTab,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        }

        // 4. Dedicated Runway 02/20 Takeoff & Landing Wind Compass
        item(key = "runway_compass") {
            RunwayWindCompassCard(
                report = report,
                onSelectHour = onSelectHour,
                modifier = Modifier.widthIn(max = 720.dp)
            )
        }

        // 4b. Collapsible Live Visibility & Raw METAR for Surrounding Airfields
        if (report.nearbyMetars.isNotEmpty()) {
            item(key = "nearby_metars") {
                NearbyMetarCard(
                    metars = report.nearbyMetars,
                    reportLastUpdated = report.lastUpdated,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        }

        // 5. Minimal 1-Line Model Attribution Footnote (No separate Models tab!)
        item(key = "model_footnote") {
            val dominantInfo = remember(report, lang) {
                buildString {
                    if (report.mostReliableGeneral.isNotBlank()) {
                        append(MeteoI18n.text(lang, "Ağırlıklı kaynak: ", "Primary source: "))
                        append(MeteoI18n.modelAttribution(report.mostReliableGeneral, lang))
                    }
                    if (report.mostReliableSurface.isNotBlank() &&
                        report.mostReliableSurface != report.mostReliableGeneral
                    ) {
                        if (isNotEmpty()) append(" • ")
                        append(MeteoI18n.text(lang, "Yer: ", "Surface: "))
                        append(MeteoI18n.modelAttribution(report.mostReliableSurface, lang))
                    }
                    if (report.modelDivergenceDetail.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(MeteoI18n.divergenceDetail(report.modelDivergenceDetail, lang))
                    }
                }.ifEmpty {
                    "${MeteoI18n.text(lang, "Kaynak", "Source")}: ${MeteoI18n.sourceLabel(report.sourceLabel, report.sourceType, lang)}"
                }
            }

            Text(
                text = dominantInfo,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("overview_model_footnote")
            )
        }
    }
}

@Composable
private fun FlightWindowStripCard(
    report: KesanWeatherReport,
    targetCruiseAltitudeFt: Int?,
    onSelectTargetCruiseAltitude: (Int?) -> Unit,
    onTapHour: (Int) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    val slots = report.hourlyFlightSlots
    val cruiseOptions = remember(report.altitudeLayers) {
        report.altitudeLayers.filter { it.altitudeFeet > 0 }
    }
    val cruisePlan = remember(report, targetCruiseAltitudeFt) {
        targetCruiseAltitudeFt?.let { report.evaluateTargetCruise(it) }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, meteoColors.cardBorder),
        shadowElevation = if (meteoColors.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp)) {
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
                        imageVector = MeteoIcons.Schedule,
                        contentDescription = MeteoI18n.text(lang, "Saatlik uçuş elverişliliği", "Hourly flight suitability"),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = MeteoI18n.text(
                            lang,
                            "Uçuş Penceresi",
                            "Flight Window"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = onViewAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("overview_open_cloud_map")
                ) {
                    Text(
                        text = MeteoI18n.text(lang, "Bulut Haritası", "Cloud Map"),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = MeteoIcons.AutoMirroredArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Target Cruise Altitude Selector (includes climb/descent below + vertical fallout above)
            if (cruiseOptions.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = MeteoIcons.FlightTakeoff,
                        contentDescription = MeteoI18n.text(lang, "Hedef seyir irtifası", "Target cruise altitude"),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = MeteoI18n.text(
                            lang,
                            "Hedef Seyir İrtifası (tırmanış ve üstten yağış dahil):",
                            "Target Cruise Altitude (incl. climb & overhead precip):"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    CompactSelectChip(
                        selected = targetCruiseAltitudeFt == null,
                        onClick = { onSelectTargetCruiseAltitude(null) },
                        label = MeteoI18n.text(lang, "Tümü", "All"),
                        useMonoFont = false,
                        modifier = Modifier.testTag("cruise_chip_all")
                    )
                    cruiseOptions.forEach { layer ->
                        val isSelected = targetCruiseAltitudeFt == layer.altitudeFeet
                        val chipLabel = if (layer.altitudeFeet % 1000 == 0) {
                            "${layer.altitudeFeet / 1000}k"
                        } else {
                            "${MeteoFormat.decimal(layer.altitudeFeet / 1000.0, lang)}k"
                        }
                        CompactSelectChip(
                            selected = isSelected,
                            onClick = { onSelectTargetCruiseAltitude(layer.altitudeFeet) },
                            label = chipLabel,
                            modifier = Modifier.testTag("cruise_chip_${layer.altitudeFeet}")
                        )
                    }
                }
            }

            if (cruisePlan != null) {
                Spacer(modifier = Modifier.height(6.dp))
                TargetCruiseEnvelopeCard(
                    plan = cruisePlan,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = MeteoI18n.flightWindowSummary(report.flightWindowSummaryText, lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Interactive Horizontal 12-Hour Readiness Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (cruisePlan != null) {
                    cruisePlan.hourlyEvaluations.forEachIndexed { idx, eval ->
                        val slot = eval.slot
                        val suitColor = meteoColors.suitabilityColor(eval.overallSuitability)
                        val suitBg = meteoColors.suitabilityContainerColor(eval.overallSuitability)
                        val hasCloud = slot.cloudProfile.activeBands.isNotEmpty()

                        Surface(
                            onClick = { onTapHour(idx) },
                            modifier = Modifier
                                .widthIn(min = 68.dp)
                                .heightIn(min = 48.dp)
                                .testTag("flight_hour_pill_$idx"),
                            shape = RoundedCornerShape(16.dp),
                            color = suitBg.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, suitColor.copy(alpha = 0.50f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = slot.cloudProfile.shortHour,
                                    style = MeteoMonoSmall,
                                    color = colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )

                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(suitColor)
                                )

                                Text(
                                    text = MeteoI18n.compactBadge(eval.compactBadge, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = suitColor,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = MeteoIcons.Cloud,
                                        contentDescription = null,
                                        tint = when {
                                            eval.inCloudAtCruise -> colorScheme.primary
                                            hasCloud -> meteoColors.cloudSlab
                                            else -> colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                        },
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    val cloudPctText = if (lang == AppLanguage.EN) {
                                        "${slot.cloudProfile.totalCoveragePct}%"
                                    } else {
                                        "%${slot.cloudProfile.totalCoveragePct}"
                                    }
                                    Text(
                                        text = if (eval.inCloudAtCruise) MeteoI18n.text(lang, "İçi", "In") else cloudPctText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (eval.inCloudAtCruise) colorScheme.primary else colorScheme.onSurfaceVariant,
                                        fontWeight = if (eval.inCloudAtCruise) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                } else {
                    slots.forEachIndexed { idx, slot ->
                        val suitColor = meteoColors.suitabilityColor(slot.worstSuitability)
                        val suitBg = meteoColors.suitabilityContainerColor(slot.worstSuitability)
                        val hasCloud = slot.cloudProfile.activeBands.isNotEmpty()

                        Surface(
                            onClick = { onTapHour(idx) },
                            modifier = Modifier
                                .widthIn(min = 68.dp)
                                .heightIn(min = 48.dp)
                                .testTag("flight_hour_pill_$idx"),
                            shape = RoundedCornerShape(16.dp),
                            color = suitBg.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, suitColor.copy(alpha = 0.50f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = slot.cloudProfile.shortHour,
                                    style = MeteoMonoSmall,
                                    color = colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )

                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(suitColor)
                                )

                                Text(
                                    text = when {
                                        slot.restrictedAltitudesLabel.isNotEmpty() ->
                                            MeteoI18n.compactAltitudeRange(slot.restrictedAltitudesLabel, lang)
                                        slot.worstSuitability == FlightSuitability.SUITABLE ->
                                            MeteoI18n.suitability(FlightSuitability.SUITABLE, lang)
                                        else -> MeteoI18n.suitability(slot.worstSuitability, lang)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = suitColor,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = MeteoIcons.Cloud,
                                        contentDescription = null,
                                        tint = if (hasCloud) meteoColors.cloudSlab else colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = if (lang == AppLanguage.EN) {
                                            "${slot.cloudProfile.totalCoveragePct}%"
                                        } else {
                                            "%${slot.cloudProfile.totalCoveragePct}"
                                        },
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
}

@Composable
private fun TargetCruiseEnvelopeCard(
    plan: com.example.data.model.TargetCruiseFlightPlan,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    val targetShort = if (plan.targetAltitudeFt % 1000 == 0) {
        "${plan.targetAltitudeFt / 1000}k"
    } else {
        "${MeteoFormat.decimal(plan.targetAltitudeFt / 1000.0, lang)}k"
    }

    Surface(
        modifier = modifier.testTag("target_cruise_envelope_card"),
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.45f else 0.80f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Current wind/temp telemetry at chosen cruise level
            plan.currentLayer?.let { layer ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = MeteoI18n.altitudeLabel(layer.altitudeLabel, lang),
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val windStr = if (layer.windGustKt != null) {
                        "${MeteoFormat.decimal(layer.windSpeedKt, lang)}/${MeteoFormat.decimal(layer.windGustKt, lang)} kt"
                    } else {
                        "${MeteoFormat.decimal(layer.windSpeedKt, lang)} kt"
                    }
                    Text(
                        text = "${MeteoFormat.degrees(layer.windDirectionDeg)} $windStr • ${MeteoFormat.temperatureShort(layer.temperatureC, lang)}",
                        style = MeteoMonoSmall,
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // 3-Zone operational impact breakdown: Climb/Runway (<T), Cruise (=T), Overhead Fallout (>T)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CruiseZoneMiniBadge(
                    title = MeteoI18n.text(lang, "Tırmanış (<$targetShort)", "Climb (<$targetShort)"),
                    suitability = plan.worstClimbSuitability,
                    clearText = MeteoI18n.text(lang, "Uygun", "Clear"),
                    modifier = Modifier.weight(1f)
                )
                CruiseZoneMiniBadge(
                    title = MeteoI18n.text(lang, "Seyir ($targetShort)", "Cruise ($targetShort)"),
                    suitability = plan.worstCruiseSuitability,
                    clearText = MeteoI18n.text(lang, "Uygun", "Clear"),
                    modifier = Modifier.weight(1f)
                )
                CruiseZoneMiniBadge(
                    title = MeteoI18n.text(lang, "Üst Yağış (>$targetShort)", "Overhead (>$targetShort)"),
                    suitability = plan.worstOverheadSuitability,
                    clearText = MeteoI18n.text(lang, "Yok", "None"),
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = MeteoI18n.cruisePlanSummary(plan.summaryText, lang),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CruiseZoneMiniBadge(
    title: String,
    suitability: FlightSuitability,
    clearText: String,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    val toneColor = meteoColors.suitabilityColor(suitability)
    val toneBg = meteoColors.suitabilityContainerColor(suitability)
    val statusText = if (suitability == FlightSuitability.SUITABLE) clearText else MeteoI18n.suitability(suitability, lang)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = toneBg.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, toneColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = toneColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FlightCorridorSummaryCard(
    report: KesanWeatherReport,
    windowMode: CorridorWindowMode,
    onSelectWindowMode: (CorridorWindowMode) -> Unit,
    onSelectBand: (AltitudeBand) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current

    val bands = listOf(AltitudeBand.LOW, AltitudeBand.MID, AltitudeBand.HIGH)
    val bandSummaries = remember(report, windowMode) {
        bands.map { report.evaluateCorridorBand(it, windowMode) }
    }
    val tenHour = report.tenHourHeroSummary
    val subtitleText = if (windowMode == CorridorWindowMode.TEN_HOUR && tenHour != null) {
        MeteoI18n.text(
            lang,
            "${tenHour.spanHours} Saatlik Profil: ${tenHour.windowLabel} TSİ",
            "${tenHour.spanHours}h Profile: ${tenHour.windowLabel} TRT"
        )
    } else {
        "${MeteoI18n.text(lang, "Geçerlilik", "Valid")}: ${MeteoI18n.timestamp(report.validityWindow.substringBefore("(").trim(), lang)}"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, meteoColors.cardBorder),
        shadowElevation = if (meteoColors.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp)) {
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
                        imageVector = MeteoIcons.Flight,
                        contentDescription = MeteoI18n.text(lang, "Uçuş irtifa koridorları", "Flight altitude corridors"),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = MeteoI18n.text(lang, "Uçuş İrtifa Koridorları", "Altitude Corridors"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    CompactSelectChip(
                        selected = windowMode == CorridorWindowMode.THREE_HOUR,
                        onClick = { onSelectWindowMode(CorridorWindowMode.THREE_HOUR) },
                        label = MeteoI18n.text(lang, "3S", "3H"),
                        modifier = Modifier.testTag("corridor_mode_3h")
                    )
                    CompactSelectChip(
                        selected = windowMode == CorridorWindowMode.TEN_HOUR,
                        onClick = { onSelectWindowMode(CorridorWindowMode.TEN_HOUR) },
                        label = MeteoI18n.text(lang, "${report.profileSpanHours}S", "${report.profileSpanHours}H"),
                        modifier = Modifier.testTag("corridor_mode_10h")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bandSummaries.forEach { summary ->
                    val band = summary.band
                    val worstSuit = summary.worstSuitability
                    val maxWind = summary.maxWindKt
                    val maxCloud = summary.maxCloudCoveragePct
                    val minTemp = summary.minTempC
                    val maxTemp = summary.maxTempC
                    val suitColor = meteoColors.suitabilityColor(worstSuit)
                    val suitBg = meteoColors.suitabilityContainerColor(worstSuit)

                    Surface(
                        onClick = { onSelectBand(band) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("corridor_tile_${band.name.lowercase()}"),
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.45f else 0.78f),
                        border = BorderStroke(1.dp, suitColor.copy(alpha = if (meteoColors.isDark) 0.40f else 0.48f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = MeteoI18n.bandLabel(band, lang),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (windowMode == CorridorWindowMode.TEN_HOUR && summary.restrictedHourCount > 0) {
                                        Text(
                                            text = if (lang == AppLanguage.EN) {
                                                "${summary.restrictedHourCount}h"
                                            } else {
                                                "${summary.restrictedHourCount}s"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = suitColor,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(suitColor)
                                    )
                                }
                            }

                            Text(
                                text = "${MeteoI18n.bandShortRange(band, lang)} • ${summary.levelCount} ${MeteoI18n.text(lang, "kat", "lvl")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Surface(
                                color = suitBg,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = MeteoI18n.suitability(worstSuit, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = suitColor,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = MeteoIcons.Air,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "≤ ${MeteoFormat.decimal(maxWind, lang)} kt",
                                    style = MeteoMonoSmall,
                                    color = colorScheme.onSurface
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = MeteoIcons.Cloud,
                                    contentDescription = null,
                                    tint = if (maxCloud > 0) meteoColors.cloudSlab else colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (maxCloud > 0) {
                                        MeteoI18n.text(lang, "Bulut %$maxCloud", "Cloud $maxCloud%")
                                    } else {
                                        MeteoI18n.text(lang, "Açık", "Clear")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val minInt = kotlin.math.round(minTemp).toInt()
                            val maxInt = kotlin.math.round(maxTemp).toInt()
                            val tempRange = if (minInt == maxInt) {
                                "${minInt}°C"
                            } else {
                                "${minInt}°..${maxInt}°C"
                            }
                            Text(
                                text = tempRange,
                                style = MeteoMonoSmall,
                                color = if (minTemp <= 0.0) meteoColors.frost else meteoColors.warm,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (windowMode == CorridorWindowMode.TEN_HOUR) {
                val overall10h = report.overallTenHourBandSummary
                val totalSkyCloudPeak = report.overallTenHourTotalCloudPeakPct
                val maxBandCloud = bandSummaries.maxOfOrNull { it.maxCloudCoveragePct } ?: 0
                val showTotalSkyHint = totalSkyCloudPeak != null && totalSkyCloudPeak > maxBandCloud
                val showPeakWind = overall10h != null && overall10h.peakWindDetail.isNotBlank()

                if (showPeakWind || showTotalSkyHint) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (showPeakWind) {
                            val peakLine = buildString {
                                append(MeteoI18n.text(lang, "${report.profileSpanHours}S Pik: ", "${report.profileSpanHours}H Peak: "))
                                append("${MeteoFormat.decimal(overall10h.maxWindKt, lang)} kt")
                                if (overall10h.maxGustKt > overall10h.maxWindKt) {
                                    append(" (${MeteoI18n.text(lang, "H", "G")}:${MeteoFormat.decimal(overall10h.maxGustKt, lang)})")
                                }
                                append(" • ")
                                append(MeteoI18n.peakWindDetail(overall10h.peakWindDetail, lang))
                            }
                            Text(
                                text = peakLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("corridor_10h_peak_caption")
                            )
                        }
                        if (showTotalSkyHint) {
                            Text(
                                text = MeteoI18n.text(
                                    lang,
                                    "Toplam gökyüzü: ≤ %$totalSkyCloudPeak (kutular bant içi pik)",
                                    "Total sky: ≤ $totalSkyCloudPeak% (tiles show per-band peak)"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.86f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("corridor_10h_total_sky_hint")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyMetarCard(
    metars: List<NearbyMetarReport>,
    reportLastUpdated: String,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    var expanded by rememberSaveable { mutableStateOf(false) }

    val anyHasTaf = remember(metars) { metars.any { it.hasTaf } }

    Surface(
        onClick = { expanded = !expanded },
        modifier = modifier
            .fillMaxWidth()
            .testTag("nearby_metar_card"),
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
                        contentDescription = MeteoI18n.text(
                            lang,
                            if (anyHasTaf) "Çevre meydan METAR ve TAF" else "Çevre meydan görüş ve METAR",
                            if (anyHasTaf) "Nearby airfield METAR and TAF" else "Nearby airfield visibility and METAR"
                        ),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (anyHasTaf) {
                            MeteoI18n.text(
                                lang,
                                "Çevre Meydanlar • METAR & TAF",
                                "Nearby Airfields • METAR & TAF"
                            )
                        } else {
                            MeteoI18n.text(
                                lang,
                                "Çevre Meydanlar • Görüş & METAR",
                                "Nearby Airfields • Visibility & METAR"
                            )
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) MeteoIcons.ExpandLess else MeteoIcons.ExpandMore,
                    contentDescription = if (expanded) {
                        MeteoI18n.text(lang, "METAR ve TAF detaylarını gizle", "Hide METAR and TAF details")
                    } else {
                        MeteoI18n.text(lang, "Ham METAR ve TAF detaylarını göster", "Show raw METAR and TAF details")
                    },
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(7.dp))

            // Compact 1-glance rows with Obs Time + Wind / QNH + Visibility + >2h Stale Highlight
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                metars.forEach { item ->
                    val isStale = remember(item.rawMetar, item.visibilitySummary, reportLastUpdated) {
                        item.isStale(reportLastUpdated, thresholdMinutes = 120L)
                    }
                    val ageMin = remember(item.rawMetar, reportLastUpdated) {
                        item.ageMinutesRelativeTo(reportLastUpdated)
                    }
                    val obsTime = item.obsTimeTrtLabel
                    val windText = item.windSummary(lang)
                    val qnhText = item.qnhLabel
                    val metSummary = listOfNotNull(
                        windText.takeIf { it.isNotBlank() },
                        qnhText
                    ).joinToString(" · ")

                    val toneColor = meteoColors.riskColor(item.visibilityRisk)
                    val toneBg = meteoColors.riskContainerColor(item.visibilityRisk)
                    val baseVis = MeteoI18n.visibilitySummary(
                        item.visibilitySummary.substringBefore("(").trim().ifEmpty { item.visibilitySummary },
                        lang
                    )
                    val lowerSummary = item.visibilitySummary.lowercase(OVERVIEW_TR_LOCALE)
                    val lowerBaseVis = baseVis.lowercase(OVERVIEW_TR_LOCALE)
                    val compactVis = when {
                        item.visibilityRisk != RiskLevel.LOW &&
                            (lowerSummary.contains("sis") || lowerSummary.contains("fg")) &&
                            !lowerBaseVis.contains("sis") && !lowerBaseVis.contains("fog") ->
                            "$baseVis · ${MeteoI18n.text(lang, "sis", "fog")}"
                        item.visibilityRisk != RiskLevel.LOW &&
                            (lowerSummary.contains("pus") || lowerSummary.contains("br")) &&
                            !lowerBaseVis.contains("pus") && !lowerBaseVis.contains("mist") ->
                            "$baseVis · ${MeteoI18n.text(lang, "pus", "mist")}"
                        else -> baseVis
                    }
                    val staleAgeBadge = if (isStale) {
                        val hrs = ageMin?.let { kotlin.math.round(it / 60.0).toInt().coerceAtLeast(2) }
                        if (hrs != null) {
                            MeteoI18n.text(lang, "${hrs}s", "${hrs}h")
                        } else {
                            MeteoI18n.text(lang, ">2s", ">2h")
                        }
                    } else {
                        ""
                    }

                    val rowBg = when {
                        isStale -> meteoColors.cautionContainer.copy(alpha = if (meteoColors.isDark) 0.26f else 0.45f)
                        else -> colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.34f else 0.52f)
                    }
                    val rowBorder = when {
                        isStale -> meteoColors.caution.copy(alpha = if (meteoColors.isDark) 0.52f else 0.62f)
                        else -> meteoColors.cardBorder.copy(alpha = 0.60f)
                    }
                    val contentAlpha = if (isStale) 0.78f else 1f

                    val tafSummary = remember(item.rawTaf, lang, reportLastUpdated) {
                        item.tafCompactSummary(lang, reportLastUpdated)
                    }
                    val tafRisk = remember(item.rawTaf, reportLastUpdated) { item.tafRisk(reportLastUpdated) }
                    val tafBadgeColor = when (tafRisk) {
                        RiskLevel.HIGH -> meteoColors.hazard
                        RiskLevel.MODERATE -> meteoColors.caution
                        else -> colorScheme.primary
                    }
                    val tafBadgeBg = when (tafRisk) {
                        RiskLevel.HIGH -> meteoColors.hazardContainer
                        RiskLevel.MODERATE -> meteoColors.cautionContainer
                        else -> colorScheme.primaryContainer.copy(alpha = if (meteoColors.isDark) 0.45f else 0.72f)
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(11.dp),
                        color = rowBg,
                        border = BorderStroke(if (isStale) 1.dp else 0.75.dp, rowBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                // Left: ICAO + Observation Time (or Stale Amber Pill)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = item.icaoCode,
                                        style = MeteoMonoSmall,
                                        color = colorScheme.onSurface.copy(alpha = contentAlpha),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (obsTime.isNotEmpty()) {
                                        if (isStale) {
                                            Surface(
                                                color = meteoColors.caution.copy(alpha = if (meteoColors.isDark) 0.22f else 0.16f),
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(0.75.dp, meteoColors.caution.copy(alpha = 0.55f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = MeteoIcons.Schedule,
                                                        contentDescription = MeteoI18n.text(lang, "Gecikmeli METAR", "Delayed METAR"),
                                                        tint = meteoColors.caution,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                    Text(
                                                        text = "$obsTime·$staleAgeBadge",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = meteoColors.caution,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = obsTime,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                // Middle: Wind + QNH Summary
                                Text(
                                    text = metSummary.ifEmpty { "—" },
                                    style = MeteoMonoSmall.copy(fontSize = 11.sp),
                                    color = colorScheme.onSurface.copy(alpha = if (isStale) 0.70f else 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                // Right: Visibility Status Pill
                                Surface(
                                    color = toneBg.copy(alpha = if (meteoColors.isDark) 0.58f else 0.82f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.85.dp, toneColor.copy(alpha = 0.42f))
                                ) {
                                    Text(
                                        text = compactVis,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = toneColor.copy(alpha = contentAlpha),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            // Slim Decoded TAF Forecast Strip (wraps cleanly to 2 lines on narrow phones so late BECMG/TEMPO trends never clip)
                            if (item.hasTaf && tafSummary.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.padding(top = 1.dp),
                                        color = tafBadgeBg,
                                        shape = RoundedCornerShape(5.dp),
                                        border = BorderStroke(0.65.dp, tafBadgeColor.copy(alpha = 0.40f))
                                    ) {
                                        Text(
                                            text = "TAF",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                            color = tafBadgeColor,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                                        )
                                    }
                                    Text(
                                        text = tafSummary,
                                        style = MeteoMonoSmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                                        color = if (tafRisk != RiskLevel.LOW) tafBadgeColor else colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = meteoColors.cardBorder.copy(alpha = 0.6f))
                    metars.forEach { item ->
                        val isStale = item.isStale(reportLastUpdated, thresholdMinutes = 120L)
                        val toneColor = meteoColors.riskColor(item.visibilityRisk)
                        val tafRisk = item.tafRisk(reportLastUpdated)
                        val tafAccent = when (tafRisk) {
                            RiskLevel.HIGH -> meteoColors.hazard
                            RiskLevel.MODERATE -> meteoColors.caution
                            else -> colorScheme.primary
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.42f else 0.75f),
                            border = BorderStroke(
                                if (isStale) 1.dp else 0.75.dp,
                                if (isStale) meteoColors.caution.copy(alpha = 0.55f) else meteoColors.cardBorder.copy(alpha = 0.7f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = MeteoI18n.nearbyStationLabel(item.stationLabel, lang),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (isStale && item.obsTimeTrtLabel.isNotEmpty()) {
                                        Text(
                                            text = "${item.obsTimeTrtLabel} ${MeteoI18n.text(lang, "TSİ (eski)", "TRT (stale)")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = meteoColors.caution,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Text(
                                    text = MeteoI18n.visibilitySummary(item.visibilitySummary, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = toneColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (item.rawMetar.isNotBlank()) {
                                    Text(
                                        text = item.rawMetar,
                                        style = MeteoMonoSmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.hasTaf) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 2.dp),
                                        color = meteoColors.cardBorder.copy(alpha = 0.45f)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (item.tafValidityTrtLabel.isNotEmpty()) {
                                                "TAF (${item.tafValidityTrtLabel} ${MeteoI18n.text(lang, "TSİ", "TRT")})"
                                            } else {
                                                "TAF"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tafAccent,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (item.tafIssueTimeTrtLabel.isNotEmpty()) {
                                            Text(
                                                text = "• ${MeteoI18n.text(lang, "Yayın", "Issued")} ${item.tafIssueTimeTrtLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = item.rawTaf,
                                        style = MeteoMonoSmall,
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
}
