package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.theme.MeteoIcons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AltitudeBand
import com.example.data.model.AltitudeLayer
import com.example.data.model.AppLanguage
import com.example.data.model.KesanWeatherReport
import com.example.ui.components.AtmosphericProfileChartCard
import com.example.ui.components.CompactSelectChip
import com.example.ui.components.MeteoFormat
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoMonoMedium
import com.example.ui.theme.MeteoMonoSmall

@Composable
fun AltitudeScreen(
    report: KesanWeatherReport,
    selectedBand: AltitudeBand,
    selectedIndex: Int,
    expandedIndex: Int? = null,
    focusNonce: Int,
    targetCruiseAltitudeFt: Int? = null,
    onSelectTargetCruiseAltitude: (Int?) -> Unit = {},
    onSelectBand: (AltitudeBand) -> Unit,
    onSelectIndex: (Int) -> Unit,
    onToggleRow: (Int) -> Unit = onSelectIndex,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    val allLayers = report.altitudeLayers
    val cruiseOptions = androidx.compose.runtime.remember(allLayers) {
        allLayers.filter { it.altitudeFeet > 0 }
    }
    val safeSelectedIdx = selectedIndex.coerceIn(0, (allLayers.size - 1).coerceAtLeast(0))
    val hasRestrictedLayers = androidx.compose.runtime.remember(allLayers) {
        allLayers.any { AltitudeBand.RESTRICTED.matches(it) }
    }
    val effectiveBand = if (selectedBand == AltitudeBand.RESTRICTED && !hasRestrictedLayers) {
        AltitudeBand.ALL
    } else {
        selectedBand
    }
    val filteredIndexedLayers = androidx.compose.runtime.remember(allLayers, effectiveBand) {
        allLayers.mapIndexedNotNull { origIdx, layer ->
            if (effectiveBand.matches(layer)) origIdx to layer else null
        }
    }
    val orderedLayers = androidx.compose.runtime.remember(filteredIndexedLayers, expandedIndex) {
        if (expandedIndex == null) {
            filteredIndexedLayers
        } else {
            val promoted = filteredIndexedLayers.firstOrNull { it.first == expandedIndex }
            if (promoted == null) {
                filteredIndexedLayers
            } else {
                buildList(filteredIndexedLayers.size) {
                    add(promoted)
                    filteredIndexedLayers.forEach { entry ->
                        if (entry.first != expandedIndex) add(entry)
                    }
                }
            }
        }
    }
    var showLimitsReference by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val stackHeaderIndex = 2

    // When user jumps here from an Overview corridor tile, bring the stack header + promoted card into view
    LaunchedEffect(focusNonce) {
        if (focusNonce > 0 && orderedLayers.isNotEmpty()) {
            listState.animateScrollToItem(index = stackHeaderIndex)
        }
    }

    // If user tapped a lower card while scrolled deep down the list, reveal the promoted open card at top of stack
    LaunchedEffect(expandedIndex) {
        if (expandedIndex != null && listState.firstVisibleItemIndex > stackHeaderIndex) {
            listState.animateScrollToItem(index = stackHeaderIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("altitude_list"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 0 & 1. Tightly grouped Target Cruise Altitude Bar + Band Filter Bar
        item(key = "altitude_filters_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (cruiseOptions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactSelectChip(
                            selected = targetCruiseAltitudeFt == null,
                            onClick = { onSelectTargetCruiseAltitude(null) },
                            label = MeteoI18n.text(lang, "Tümü", "All"),
                            useMonoFont = false,
                            modifier = Modifier.testTag("altitude_cruise_all")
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
                                modifier = Modifier.testTag("altitude_cruise_${layer.altitudeFeet}")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    AltitudeBand.entries.forEach { band ->
                        val count = allLayers.count { band.matches(it) }
                        if (band == AltitudeBand.RESTRICTED && count == 0) return@forEach
                        val bandText = MeteoI18n.bandLabel(band, lang)
                        val chipText = "$bandText ($count)"
                        val isRestrictedChip = band == AltitudeBand.RESTRICTED
                        CompactSelectChip(
                            selected = band == effectiveBand,
                            onClick = { onSelectBand(band) },
                            label = chipText,
                            useMonoFont = false,
                            selectedContainerColor = if (isRestrictedChip) {
                                meteoColors.cautionContainer
                            } else {
                                colorScheme.primaryContainer
                            },
                            selectedContentColor = if (isRestrictedChip) meteoColors.caution else colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("band_chip_${band.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // 2. Interactive Vertical Atmospheric Cross-Section Canvas (All 11 levels: Temp + 0°C + Wind + Status)
        item(key = "alt_chart") {
            AtmosphericProfileChartCard(
                layers = allLayers,
                selectedIndex = safeSelectedIdx,
                freezingLevelRaw = report.freezingLevelRaw,
                plusFourLevelRaw = report.plusFourLevelRaw,
                targetCruiseAltitudeFt = targetCruiseAltitudeFt,
                onSelectIndex = onSelectIndex,
                modifier = Modifier.widthIn(max = 720.dp)
            )
        }

        // 3. Unified Expandable Altitude Stack (All levels visible by default, tap any row to inspect inline)
        item(key = "alt_stack_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (effectiveBand == AltitudeBand.ALL) {
                            MeteoI18n.text(
                                lang,
                                "Tüm İrtifa Katmanları (${filteredIndexedLayers.size})",
                                "All Altitude Layers (${filteredIndexedLayers.size})"
                            )
                        } else {
                            MeteoI18n.text(
                                lang,
                                "${effectiveBand.label} İrtifa Katmanları (${filteredIndexedLayers.size}/${allLayers.size})",
                                "${MeteoI18n.bandLabel(effectiveBand, lang)} Layers (${filteredIndexedLayers.size}/${allLayers.size})"
                            )
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = MeteoI18n.timestamp(report.validityWindow.substringBefore("(").trim(), lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Text(
                    text = MeteoI18n.text(
                        lang,
                        "Pencere piki rüzgar/risk • pencere ort. sıcaklık/nem",
                        "Window peak wind/risk • window avg temp/RH"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        itemsIndexed(
            items = orderedLayers,
            key = { _, pair -> "${pair.first}_${pair.second.altitudeLabel}" }
        ) { _, (origIdx, layer) ->
            ExpandableAltitudeLayerCard(
                layer = layer,
                isExpanded = expandedIndex == origIdx,
                isTargetCruise = targetCruiseAltitudeFt != null && layer.altitudeFeet == targetCruiseAltitudeFt,
                onClick = { onToggleRow(origIdx) },
                modifier = Modifier
                    .animateItem()
                    .widthIn(max = 720.dp)
                    .testTag("altitude_row_$origIdx")
            )
        }

        // 4. Collapsible Flight Suitability Thresholds Reference (Hidden until tapped)
        if (report.evaluationRules.isNotEmpty() || report.technicalNotes.isNotEmpty()) {
            item(key = "limits_accordion") {
                Surface(
                    onClick = { showLimitsReference = !showLimitsReference },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(top = 2.dp)
                        .testTag("limits_reference_toggle"),
                    shape = RoundedCornerShape(18.dp),
                    color = if (meteoColors.isDark) colorScheme.surfaceVariant.copy(alpha = 0.45f) else colorScheme.surface,
                    border = BorderStroke(1.dp, meteoColors.cardBorder),
                    shadowElevation = if (meteoColors.isDark) 0.dp else 1.5.dp
                ) {
                    Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp)) {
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
                                    imageVector = MeteoIcons.Gavel,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = MeteoI18n.text(
                                        lang,
                                        "Değerlendirme Eşikleri & Uçuş Limitleri",
                                        "Thresholds & Flight Limits"
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (showLimitsReference) MeteoIcons.ExpandLess else MeteoIcons.ExpandMore,
                                contentDescription = if (showLimitsReference) {
                                    MeteoI18n.text(lang, "Kapat", "Collapse")
                                } else {
                                    MeteoI18n.text(lang, "Aç", "Expand")
                                },
                                tint = colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = showLimitsReference,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                report.evaluationRules.forEach { rule ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = MeteoI18n.referenceCategory(rule.category, lang),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = meteoColors.suitabilityColor(rule.severity),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = MeteoI18n.referenceRuleText(rule.ruleText, lang),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (report.cloudTypeReferences.isNotEmpty()) {
                                    HorizontalDivider(color = meteoColors.cardBorder)
                                    Text(
                                        text = MeteoI18n.text(
                                            lang,
                                            "Bulut Tipleri & Uçuş Etkisi",
                                            "Cloud Types & Flight Impact"
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    report.cloudTypeReferences.forEach { ref ->
                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(
                                                text = MeteoI18n.cloudType(ref.cloudType, lang),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = meteoColors.riskColor(ref.riskLevel),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = MeteoI18n.cloudImpactText(ref.riskImpact, lang),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (report.technicalNotes.isNotEmpty()) {
                                    HorizontalDivider(color = meteoColors.cardBorder)
                                    report.technicalNotes.forEach { note ->
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = MeteoI18n.technicalNoteTitle(note.title, lang),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = MeteoI18n.technicalNoteDetail(note.detail, lang),
                                                style = MaterialTheme.typography.bodySmall,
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

        item { Spacer(modifier = Modifier.height(2.dp)) }
    }
}

@Composable
private fun ExpandableAltitudeLayerCard(
    layer: AltitudeLayer,
    isExpanded: Boolean,
    isTargetCruise: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    val suitColor = meteoColors.suitabilityColor(layer.suitability)
    val suitBg = meteoColors.suitabilityContainerColor(layer.suitability)

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (isExpanded) {
            colorScheme.primaryContainer.copy(alpha = if (meteoColors.isDark) 0.36f else 0.58f)
        } else {
            colorScheme.surface
        },
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = when {
                isExpanded -> colorScheme.primary
                isTargetCruise -> colorScheme.primary.copy(alpha = 0.42f)
                else -> meteoColors.cardBorder
            }
        ),
        shadowElevation = if (meteoColors.isDark) 0.dp else 1.5.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Altitude + Pressure & Cloud Quick Glance
                Column(modifier = Modifier.weight(1.20f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = MeteoI18n.altitudeLabel(layer.altitudeLabel, lang),
                            style = MaterialTheme.typography.titleSmall,
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isTargetCruise) {
                            Surface(
                                color = colorScheme.primaryContainer.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = MeteoI18n.text(lang, "Hedef", "Target"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    val icingHint = if (layer.icingRisk == com.example.data.model.RiskLevel.MODERATE ||
                        layer.icingRisk == com.example.data.model.RiskLevel.HIGH
                    ) {
                        " • ${MeteoI18n.text(lang, "Buz", "Ice")}: ${MeteoI18n.riskRaw(layer.icingRaw, lang)}"
                    } else {
                        ""
                    }
                    val cloudName = MeteoI18n.cloudType(layer.cloudType, lang)
                    val cloudPct = if (lang == AppLanguage.EN) "${layer.cloudCoveragePct}%" else "%${layer.cloudCoveragePct}"
                    val subtitleText = if (layer.pressureHpa != null) {
                        "QNH ${layer.pressureHpa} hPa • $cloudName ($cloudPct)$icingHint"
                    } else {
                        "$cloudName ($cloudPct)$icingHint"
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (icingHint.isNotEmpty()) meteoColors.frost else colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Wind Direction Arrow + Speed / Gust
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(0.90f)
                ) {
                    Icon(
                        imageVector = MeteoIcons.Navigation,
                        contentDescription = MeteoI18n.text(
                            lang,
                            "Rüzgar yönü ${layer.windDirectionDeg} derece",
                            "Wind direction ${layer.windDirectionDeg} degrees"
                        ),
                        tint = colorScheme.primary,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(((layer.windDirectionDeg + 180) % 360).toFloat())
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Column {
                        Text(
                            text = "${MeteoFormat.decimal(layer.windSpeedKt, lang)} kt",
                            style = MeteoMonoSmall,
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val gustText = layer.windGustKt?.let {
                            "${MeteoI18n.text(lang, "H", "G")}:${MeteoFormat.decimal(it, lang)}"
                        } ?: MeteoFormat.cardinal(layer.windDirectionDeg, lang)
                        Text(
                            text = "${MeteoFormat.degrees(layer.windDirectionDeg)} $gustText",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Temp + Suitability Pill + Expand Chevron
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.weight(1.17f)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = MeteoFormat.temperature(layer.temperatureC, lang),
                            style = MeteoMonoMedium,
                            color = if (layer.temperatureC <= 0.0) meteoColors.frost else meteoColors.warm,
                            maxLines = 1
                        )
                        Surface(
                            color = suitBg,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = MeteoI18n.suitability(layer.suitability, lang),
                                style = MaterialTheme.typography.labelSmall,
                                color = suitColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (isExpanded) MeteoIcons.ExpandLess else MeteoIcons.ExpandMore,
                        contentDescription = if (isExpanded) {
                            MeteoI18n.text(lang, "Detayı gizle", "Hide details")
                        } else {
                            MeteoI18n.text(lang, "Detayı göster", "Show details")
                        },
                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Expanded Inline Telemetry (only shown for selected altitude — zero duplication!)
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = meteoColors.cardBorder.copy(alpha = 0.6f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (layer.pressureHpa != null) {
                            InlineMetricBox(
                                icon = MeteoIcons.Speed,
                                label = "QNH",
                                value = "${layer.pressureHpa} hPa",
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            InlineMetricBox(
                                icon = MeteoIcons.Cloud,
                                label = MeteoI18n.text(lang, "Bulut Riski", "Cloud Risk"),
                                value = MeteoI18n.riskRaw(layer.cloudRiskRaw, lang),
                                valueColor = meteoColors.riskColor(layer.cloudRisk),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        InlineMetricBox(
                            icon = MeteoIcons.WaterDrop,
                            label = MeteoI18n.text(lang, "Nem", "Humidity"),
                            value = if (lang == AppLanguage.EN) "${layer.humidityPct}%" else "%${layer.humidityPct}",
                            modifier = Modifier.weight(1f)
                        )
                        InlineMetricBox(
                            icon = MeteoIcons.Cloud,
                            label = MeteoI18n.text(lang, "Taban–Tavan", "Base–Top"),
                            value = MeteoI18n.baseCeiling(layer.cloudBaseCeilingRaw, lang),
                            modifier = Modifier.weight(1.25f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InlineMetricBox(
                            icon = MeteoIcons.Waves,
                            label = MeteoI18n.text(lang, "Türbülans", "Turbulence"),
                            value = MeteoI18n.riskRaw(layer.turbulenceRaw, lang),
                            valueColor = meteoColors.riskColor(layer.turbulenceRisk),
                            modifier = Modifier.weight(1f)
                        )
                        InlineMetricBox(
                            icon = MeteoIcons.AcUnit,
                            label = MeteoI18n.text(lang, "Buzlanma", "Icing"),
                            value = MeteoI18n.riskRaw(layer.icingRaw, lang),
                            valueColor = meteoColors.riskColor(layer.icingRisk),
                            modifier = Modifier.weight(1f)
                        )
                        val precipSuit = com.example.data.model.evaluateSection2PrecipitationSuitability(layer.precipitationRaw)
                        val precipColor = if (precipSuit != com.example.data.model.FlightSuitability.SUITABLE) {
                            meteoColors.suitabilityColor(precipSuit)
                        } else {
                            colorScheme.onSurface
                        }
                        InlineMetricBox(
                            icon = MeteoIcons.Grain,
                            label = MeteoI18n.text(lang, "Yağış", "Precip"),
                            value = MeteoI18n.precipitation(layer.precipitationRaw, lang),
                            valueColor = precipColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineMetricBox(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    Surface(
        modifier = modifier,
        color = colorScheme.surface.copy(alpha = if (meteoColors.isDark) 0.78f else 0.92f),
        shape = RoundedCornerShape(12.dp),
        border = if (meteoColors.isDark) null else BorderStroke(0.75.dp, meteoColors.cardBorder.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MeteoMonoSmall,
                color = valueColor,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
