package com.example.data.model

import androidx.compose.runtime.Immutable
import java.util.Locale

private val MODEL_TR_LOCALE: Locale = Locale.forLanguageTag("tr-TR")
private val TZ_UTC: java.util.TimeZone = java.util.TimeZone.getTimeZone("UTC")
private val TZ_TRT: java.util.TimeZone = java.util.TimeZone.getTimeZone("GMT+3")
private val REGEX_TRUNCATED_ROW = Regex("""ilk\s+\d+\s+satır""")
private val REGEX_PRECIP_MM = Regex("""(\d+(?:[.,]\d+)?)\s*mm""", RegexOption.IGNORE_CASE)

enum class AppLanguage(val code: String, val nativeLabel: String) {
    TR("tr", "Türkçe"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: TR
    }
}

enum class SurfaceWindAdvisoryLevel {
    NONE,
    WINDY,
    STRONG
}

@Immutable
data class GroundWeatherOutlook(
    val minTempC: Double?,
    val maxTempC: Double?,
    val minFeelsLikeC: Double?,
    val maxFeelsLikeC: Double?,
    val currentTempC: Double?,
    val currentFeelsLikeC: Double?,
    val windAdvisoryLevel: SurfaceWindAdvisoryLevel,
    val peakWindSustainedKt: Double,
    val peakWindGustKt: Double,
    val peakWindHoursLabel: String
) {
    val hasTemperatureData: Boolean
        get() = minTempC != null || minFeelsLikeC != null

    val hasWindAdvisory: Boolean
        get() = windAdvisoryLevel != SurfaceWindAdvisoryLevel.NONE
}

@Immutable
data class TenHourHeroSummary(
    val hourCount: Int,
    val spanHours: Int = hourCount,
    val windowLabel: String,
    val suitability: FlightSuitability,
    val restrictedHourCount: Int,
    val restrictedAltitudesLabel: String,
    val minCloudCoveragePct: Int,
    val maxCloudCoveragePct: Int,
    val worstPrecipitation: String,
    val precipitationHoursLabel: String,
    val precipitationSuitability: FlightSuitability
)

enum class RiskLevel(val displayLabel: String) {
    LOW("Düşük"),
    MODERATE("Orta"),
    HIGH("Yüksek"),
    UNKNOWN("Belirsiz");

    companion object {
        fun fromTurkish(raw: String): RiskLevel {
            val normalized = raw.trim().lowercase()
            return when {
                normalized.contains("yüksek") || normalized.contains("yuksek") -> HIGH
                normalized.contains("orta") -> MODERATE
                normalized.contains("düşük") || normalized.contains("dusuk") -> LOW
                else -> UNKNOWN
            }
        }
    }
}

enum class FlightSuitability(val displayLabel: String, val severityRank: Int) {
    SUITABLE("Uygun", 0),
    LIMITED("Sınırlı", 1),
    UNSUITABLE("Uygun Değil", 2),
    UNKNOWN("Belirsiz", 0);

    companion object {
        fun fromTurkish(raw: String): FlightSuitability {
            val normalized = raw.trim().lowercase()
            return when {
                normalized.contains("uygun değil") || normalized.contains("uygun degil") -> UNSUITABLE
                normalized.contains("sınırlı") || normalized.contains("sinirli") -> LIMITED
                normalized.contains("uygun") -> SUITABLE
                else -> UNKNOWN
            }
        }
    }
}

enum class DataSourceType(val label: String) {
    LIVE_GOOGLE_SHEET("Canlı E-Tablo"),
    IMPORTED_CSV("İçe Aktarılan CSV"),
    BUNDLED_SNAPSHOT("Keşan E-Tablo Kaydı")
}

/**
 * Aviation altitude bands aligned 1-to-1 with Keşan spreadsheet's 11 levels and
 * 10-Hour Band Summary (Yer–5k ft / 8k–14k ft / 18k–22k ft) with zero gaps.
 */
enum class AltitudeBand(val label: String, val shortRange: String) {
    ALL("Tümü", "0–22k ft"),
    RESTRICTED("Kısıtlı", "Sınırlı+"),
    LOW("Alçak", "Yer–5k ft"),
    MID("Orta", "8k–14k ft"),
    HIGH("Yüksek", "18k–22k ft");

    fun matches(altitudeFeet: Int): Boolean = when (this) {
        ALL, RESTRICTED -> true
        LOW -> altitudeFeet <= 5_000
        MID -> altitudeFeet in 5_001..14_000
        HIGH -> altitudeFeet > 14_000
    }

    fun matches(layer: AltitudeLayer): Boolean = when (this) {
        RESTRICTED -> layer.suitability == FlightSuitability.LIMITED ||
            layer.suitability == FlightSuitability.UNSUITABLE
        else -> matches(layer.altitudeFeet)
    }
}

enum class CorridorWindowMode(val code: String) {
    THREE_HOUR("3h"),
    TEN_HOUR("12h");

    companion object {
        fun fromCode(code: String?): CorridorWindowMode = when {
            code.equals("12h", ignoreCase = true) || code.equals("10h", ignoreCase = true) -> TEN_HOUR
            code.equals("3h", ignoreCase = true) -> THREE_HOUR
            else -> THREE_HOUR
        }
    }
}

@Immutable
data class TenHourBandSummary(
    val bandLabel: String,
    val avgWindKt: Double,
    val maxWindKt: Double,
    val maxGustKt: Double,
    val minTempC: Double,
    val maxTempC: Double,
    val minFeelsLikeC: Double? = null,
    val maxFeelsLikeC: Double? = null,
    val peakWindDetail: String = "",
    val maxCloudCoveragePct: Int? = null,
    val worstSuitability: FlightSuitability? = null
)

@Immutable
data class NearbyMetarReport(
    val stationLabel: String,
    val icaoCode: String,
    val cityName: String,
    val visibilitySummary: String,
    val rawMetar: String,
    val rawTaf: String = ""
) {
    val hasTaf: Boolean
        get() = rawTaf.isNotBlank()
    val visibilityRisk: RiskLevel
        get() {
            val norm = visibilitySummary.lowercase(MODEL_TR_LOCALE)
            val kmValues = REGEX_VIS_KM.findAll(norm)
                .mapNotNull { it.groupValues[1].replace(',', '.').toDoubleOrNull() }
                .toList()
            val mValues = REGEX_VIS_M.findAll(norm)
                .mapNotNull { it.groupValues[1].toDoubleOrNull()?.div(1000.0) }
                .toList()
            val minVisKm = (kmValues + mValues).minOrNull()
            return when {
                minVisKm != null && minVisKm < 1.5 -> RiskLevel.HIGH
                minVisKm != null && minVisKm < 5.0 -> RiskLevel.MODERATE
                minVisKm != null -> RiskLevel.LOW
                norm.contains("cavok") || norm.contains("≥10") || norm.contains("≥ 10") ||
                    norm.contains(">=10") || norm.contains(">= 10") -> RiskLevel.LOW
                else -> RiskLevel.LOW
            }
        }

    /** Observation time converted from METAR UTC (DDHHMMZ) to TRT (UTC+3), e.g. "22:20". */
    val obsTimeTrtLabel: String
        get() {
            val m = REGEX_METAR_OBS_TIME.find(rawMetar) ?: return ""
            val utcHour = m.groupValues[2].toIntOrNull() ?: return ""
            val utcMin = m.groupValues[3].toIntOrNull() ?: return ""
            val trtHour = (utcHour + 3) % 24
            return String.format(Locale.US, "%02d:%02d", trtHour, utcMin)
        }

    /** Compact wind summary parsed from raw METAR (e.g. "Sakin", "040° 4 kt", "VRB 1 kt", "210° 12/22 kt"). */
    fun windSummary(lang: AppLanguage): String {
        val m = REGEX_METAR_WIND.find(rawMetar) ?: return ""
        val dirRaw = m.groupValues[1].uppercase(Locale.US)
        val spdRaw = m.groupValues[2].toIntOrNull() ?: return ""
        val gustRaw = m.groupValues[3].toIntOrNull()
        val unit = m.groupValues[4].uppercase(Locale.US)
        val spdKt = if (unit == "MPS") kotlin.math.round(spdRaw * 1.94384).toInt() else spdRaw
        val gustKt = gustRaw?.let { if (unit == "MPS") kotlin.math.round(it * 1.94384).toInt() else it }

        if (dirRaw == "000" && spdKt == 0) {
            return if (lang == AppLanguage.EN) "Calm" else "Sakin"
        }
        val speedPart = if (gustKt != null && gustKt > spdKt) "$spdKt/$gustKt kt" else "$spdKt kt"
        return if (dirRaw == "VRB") "VRB $speedPart" else "$dirRaw° $speedPart"
    }

    /** QNH parsed from raw METAR (e.g. "Q1024"). */
    val qnhLabel: String?
        get() {
            REGEX_METAR_QNH_HPA.find(rawMetar)?.let { return "Q${it.groupValues[1]}" }
            REGEX_METAR_QNH_INHG.find(rawMetar)?.let { m ->
                val inhg = m.groupValues[1].toIntOrNull()?.div(100.0) ?: return null
                val hpa = kotlin.math.round(inhg * 33.8639).toInt()
                return "Q$hpa"
            }
            return null
        }

    /**
     * Observation age in minutes relative to the report's [referenceTrtTimestamp] (or [fallbackNowMillis]).
     * Handles day and month rollovers cleanly.
     */
    fun ageMinutesRelativeTo(
        referenceTrtTimestamp: String,
        fallbackNowMillis: Long = System.currentTimeMillis()
    ): Long? {
        val m = REGEX_METAR_OBS_TIME.find(rawMetar) ?: return null
        val obsDay = m.groupValues[1].toIntOrNull() ?: return null
        val obsHourUtc = m.groupValues[2].toIntOrNull() ?: return null
        val obsMinUtc = m.groupValues[3].toIntOrNull() ?: return null

        val refMillis = parseTrtTimestampMillis(referenceTrtTimestamp) ?: fallbackNowMillis
        val refCal = java.util.Calendar.getInstance(TZ_UTC).apply { timeInMillis = refMillis }
        val obsCal = java.util.Calendar.getInstance(TZ_UTC).apply {
            timeInMillis = refMillis
            set(java.util.Calendar.DAY_OF_MONTH, obsDay.coerceIn(1, getActualMaximum(java.util.Calendar.DAY_OF_MONTH)))
            set(java.util.Calendar.HOUR_OF_DAY, obsHourUtc)
            set(java.util.Calendar.MINUTE, obsMinUtc)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        // If obsDay > refDay + 1 (month rollover, e.g., ref is 1st and METAR is 31st), step back 1 month
        if (obsCal.timeInMillis > refCal.timeInMillis + 36L * 3_600_000L) {
            obsCal.add(java.util.Calendar.MONTH, -1)
            obsCal.set(
                java.util.Calendar.DAY_OF_MONTH,
                obsDay.coerceIn(1, obsCal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
            )
        }
        val diffMin = (refMillis - obsCal.timeInMillis) / 60_000L
        return if (diffMin >= 0L) diffMin else 0L
    }

    fun isStale(
        referenceTrtTimestamp: String,
        thresholdMinutes: Long = 120L,
        fallbackNowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (visibilitySummary.contains("gecikmeli", ignoreCase = true) ||
            visibilitySummary.contains("delayed", ignoreCase = true)
        ) {
            return true
        }
        val age = ageMinutesRelativeTo(referenceTrtTimestamp, fallbackNowMillis) ?: return false
        return age >= thresholdMinutes
    }

    /** TAF issuance time converted from UTC (DDHHMMZ) to TRT (UTC+3), e.g. "11:00". */
    val tafIssueTimeTrtLabel: String
        get() {
            if (rawTaf.isBlank()) return ""
            val m = REGEX_METAR_OBS_TIME.find(rawTaf) ?: return ""
            val utcHour = m.groupValues[2].toIntOrNull() ?: return ""
            val utcMin = m.groupValues[3].toIntOrNull() ?: return ""
            val trtHour = (utcHour + 3) % 24
            return String.format(Locale.US, "%02d:%02d", trtHour, utcMin)
        }

    /** TAF validity window converted from UTC (DDHH/DDHH) to TRT hours, e.g. "12–21" or "09–09". */
    val tafValidityTrtLabel: String
        get() {
            if (rawTaf.isBlank()) return ""
            val m = REGEX_TAF_VALIDITY.find(rawTaf) ?: return ""
            val startUtc = m.groupValues[2].toIntOrNull() ?: return ""
            val endUtc = m.groupValues[4].toIntOrNull() ?: return ""
            val startTrt = (startUtc + 3) % 24
            val endTrt = (endUtc + 3) % 24
            return String.format(Locale.US, "%02d–%02d", startTrt, endTrt)
        }

    /**
     * Concise, pilot-scannable TAF briefing decoded into TRT hours, wind, hazards, and BECMG/TEMPO trends.
     * When [referenceTrtTimestamp] is provided and a leading BECMG/FM transition has already completed,
     * foregrounds the active post-transition condition (e.g., "09–09 · CAVOK (09–12 sonrası)") while
     * keeping the full historical raw TAF accessible on card expansion.
     */
    fun tafCompactSummary(lang: AppLanguage, referenceTrtTimestamp: String = ""): String {
        if (rawTaf.isBlank()) return ""
        val validRange = tafValidityTrtLabel
        val bodyStart = REGEX_TAF_VALIDITY.find(rawTaf)?.range?.last?.plus(1) ?: 0
        val body = rawTaf.substring(bodyStart).trim()
        if (body.isEmpty()) return validRange

        val changeMatches = REGEX_TAF_CHANGE_GROUP.findAll(body).toList()
        val initialSeg = if (changeMatches.isNotEmpty()) {
            body.substring(0, changeMatches.first().range.first).trim()
        } else {
            body
        }

        val refMillis = parseTrtTimestampMillis(referenceTrtTimestamp)
        val completedIdx = findLastCompletedPermanentChangeIndex(body, changeMatches, refMillis)

        if (completedIdx >= 0) {
            val completedEnd = changeMatches.getOrNull(completedIdx + 1)?.range?.first ?: body.length
            val completedSeg = body.substring(changeMatches[completedIdx].range.first, completedEnd).trim()
            val completedUpper = completedSeg.uppercase(Locale.US)
            val isFm = completedUpper.startsWith("FM")
            val timeLabel = extractTafChangeTimeLabel(completedUpper)
            val remainder = extractTafChangeRemainder(completedSeg, completedUpper)
            val completedWind = formatIcaoWindToken(remainder, lang)
            val completedCond = summarizeTafSegmentCondition(remainder, lang, includeMinorClouds = true)

            // Under ICAO Annex 3, FM replaces all elements while BECMG replaces only stated elements.
            // Preserve active prevailing wind when BECMG changes only weather/ceiling, and preserve
            // active weather/ceiling when BECMG changes only wind.
            val carriedWind = if (!isFm && completedWind.isEmpty()) {
                findPrevailingTafWindBefore(initialSeg, body, changeMatches, completedIdx, lang)
            } else {
                ""
            }
            val carriedCond = if (!isFm && completedCond.isEmpty()) {
                summarizeTafSegmentCondition(initialSeg, lang, includeMinorClouds = false)
            } else {
                ""
            }

            val parts = mutableListOf<String>()
            if (validRange.isNotEmpty()) parts += validRange
            val activeWind = completedWind.ifEmpty { carriedWind }
            if (activeWind.isNotEmpty()) parts += activeWind
            val activeCond = completedCond.ifEmpty { carriedCond }
            val afterSuffix = if (timeLabel.isNotEmpty()) {
                if (lang == AppLanguage.EN) " (after $timeLabel)" else " ($timeLabel sonrası)"
            } else {
                ""
            }
            if (activeCond.isNotEmpty()) {
                parts += "$activeCond$afterSuffix"
            } else if (parts.size > 1 && afterSuffix.isNotEmpty()) {
                parts[parts.lastIndex] = "${parts.last()}$afterSuffix"
            }

            val baseSummary = parts.joinToString(" · ")
            val upcomingChanges = ((completedIdx + 1) until changeMatches.size).mapNotNull { idx ->
                val segEnd = changeMatches.getOrNull(idx + 1)?.range?.first ?: body.length
                val segText = body.substring(changeMatches[idx].range.first, segEnd).trim()
                formatTafChangeGroup(segText, lang).takeIf { it.isNotEmpty() }
            }
            return buildString {
                append(baseSummary)
                upcomingChanges.forEach { change ->
                    if (isNotEmpty()) {
                        append(if (change.startsWith("→")) " " else " · ")
                    }
                    append(change)
                }
            }
        }

        val parts = mutableListOf<String>()
        if (validRange.isNotEmpty()) parts += validRange

        val baseWind = formatIcaoWindToken(initialSeg, lang)
        if (baseWind.isNotEmpty()) parts += baseWind

        val baseCondition = summarizeTafSegmentCondition(initialSeg, lang, includeMinorClouds = changeMatches.isEmpty())
        if (baseCondition.isNotEmpty()) parts += baseCondition

        val baseSummary = parts.joinToString(" · ")
        val changes = changeMatches.mapIndexedNotNull { idx, match ->
            val segEnd = changeMatches.getOrNull(idx + 1)?.range?.first ?: body.length
            val segText = body.substring(match.range.first, segEnd).trim()
            formatTafChangeGroup(segText, lang).takeIf { it.isNotEmpty() }
        }
        return buildString {
            append(baseSummary)
            changes.forEach { change ->
                if (isNotEmpty()) {
                    append(if (change.startsWith("→")) " " else " · ")
                }
                append(change)
            }
        }
    }

    /**
     * Evaluates operational TAF risk over active/upcoming forecast segments relative to [referenceTrtTimestamp].
     * Avoids false alarms when a morning fog/low-vis segment already transitioned via completed BECMG/FM to CAVOK.
     */
    fun tafRisk(referenceTrtTimestamp: String = ""): RiskLevel {
        if (rawTaf.isBlank()) return RiskLevel.LOW
        val bodyStart = REGEX_TAF_VALIDITY.find(rawTaf)?.range?.last?.plus(1) ?: 0
        val body = rawTaf.substring(bodyStart).trim()
        if (body.isEmpty()) return RiskLevel.LOW

        val refMillis = parseTrtTimestampMillis(referenceTrtTimestamp)
        val changeMatches = REGEX_TAF_CHANGE_GROUP.findAll(body).toList()
        val initialSeg = if (changeMatches.isNotEmpty()) {
            body.substring(0, changeMatches.first().range.first).trim()
        } else {
            body
        }

        val completedIdx = findLastCompletedPermanentChangeIndex(body, changeMatches, refMillis)
        val activeSegments = buildList {
            if (completedIdx < 0) {
                add(initialSeg)
                changeMatches.forEachIndexed { idx, match ->
                    val segEnd = changeMatches.getOrNull(idx + 1)?.range?.first ?: body.length
                    add(body.substring(match.range.first, segEnd).trim())
                }
            } else {
                val completedEnd = changeMatches.getOrNull(completedIdx + 1)?.range?.first ?: body.length
                val completedSeg = body.substring(changeMatches[completedIdx].range.first, completedEnd).trim()
                val completedUpper = completedSeg.uppercase(Locale.US)
                val completedRem = extractTafChangeRemainder(completedSeg, completedUpper)
                val isFm = completedUpper.startsWith("FM")
                val replacesCondition = isFm ||
                    summarizeTafSegmentCondition(completedRem, AppLanguage.EN, includeMinorClouds = true).isNotEmpty()
                if (!replacesCondition) {
                    add(initialSeg)
                }
                if (!isFm && !REGEX_METAR_WIND.containsMatchIn(completedRem)) {
                    findPrevailingTafWindRawBefore(initialSeg, body, changeMatches, completedIdx)?.let { add(it) }
                }
                for (idx in completedIdx until changeMatches.size) {
                    val segEnd = changeMatches.getOrNull(idx + 1)?.range?.first ?: body.length
                    add(body.substring(changeMatches[idx].range.first, segEnd).trim())
                }
            }
        }

        return activeSegments.maxOfOrNull(::evaluateTafSegmentRisk) ?: RiskLevel.LOW
    }
}

@Immutable
data class CorridorBandSummary(
    val band: AltitudeBand,
    val levelCount: Int,
    val worstSuitability: FlightSuitability,
    val maxWindKt: Double,
    val maxGustKt: Double? = null,
    val maxCloudCoveragePct: Int,
    val minTempC: Double,
    val maxTempC: Double,
    val restrictedHourCount: Int = 0,
    val totalHourCount: Int = 0,
    val peakWindDetail: String = "",
    val firstRestrictedHourIndex: Int? = null
)

@Immutable
data class AltitudeLayer(
    val altitudeLabel: String,
    val shortLabel: String,
    val altitudeFeet: Int,
    val isQne: Boolean,
    val pressureHpa: Int? = null,
    val cloudCoveragePct: Int,
    val cloudBaseCeilingRaw: String,
    val cloudBaseFt: Int?,
    val cloudCeilingFt: Int?,
    val cloudType: String,
    val cloudRiskRaw: String,
    val cloudRisk: RiskLevel,
    val windDirectionDeg: Int,
    val windSpeedKt: Double,
    val windGustKt: Double? = null,
    val temperatureC: Double,
    val humidityPct: Int,
    val turbulenceRaw: String,
    val turbulenceRisk: RiskLevel,
    val icingRaw: String,
    val icingRisk: RiskLevel,
    val precipitationRaw: String,
    val suitabilityRaw: String,
    val suitability: FlightSuitability
)

@Immutable
data class CloudBand(
    val baseFt: Int,
    val ceilingFt: Int,
    val thicknessFt: Int
)

@Immutable
data class HourlyCloudProfile(
    val hourLabel: String,
    val shortHour: String,
    val layer1: CloudBand?,
    val layer2: CloudBand?,
    val layer3: CloudBand?,
    val extraLayersSummary: String,
    val extraBands: List<CloudBand> = emptyList(),
    val totalCoveragePct: Int,
    val cloudTypeContent: String,
    val precipitation: String,
    val cloudRiskRaw: String,
    val cloudRisk: RiskLevel,
    val runwayWindDirectionDeg: Int? = null,
    val runwayWindSustainedKt: Double? = null,
    val runwayWindGustKt: Double? = null,
    val surfaceTempC: Double? = null,
    val feelsLikeTempC: Double? = null,
    val surfaceHumidityPct: Int? = null
) {
    val activeBands: List<CloudBand>
        get() = (listOfNotNull(layer1, layer2, layer3) + extraBands)
            .distinctBy { it.baseFt to it.ceilingFt }
            .sortedBy { it.baseFt }

    val hasRunwayWind: Boolean
        get() = runwayWindDirectionDeg != null && runwayWindSustainedKt != null

    val hasSurfaceTemperature: Boolean
        get() = surfaceTempC != null || feelsLikeTempC != null

    val surfaceWindAdvisoryLevel: SurfaceWindAdvisoryLevel
        get() {
            val sus = runwayWindSustainedKt ?: 0.0
            val gust = runwayWindGustKt ?: sus
            return when {
                sus >= 27.0 || gust >= 34.0 -> SurfaceWindAdvisoryLevel.STRONG
                sus >= 18.0 || gust >= 24.0 -> SurfaceWindAdvisoryLevel.WINDY
                else -> SurfaceWindAdvisoryLevel.NONE
            }
        }

    val runwayComponents: RunwayWindComponents?
        get() {
            val dir = runwayWindDirectionDeg ?: return null
            val sus = runwayWindSustainedKt ?: return null
            val gust = runwayWindGustKt ?: sus
            return computeRunway0220Components(dir, sus, gust)
        }
}

@Immutable
data class RunwayWindComponents(
    val sustainedCrosswindKt: Double,
    val sustainedHeadwindKt: Double,
    val gustCrosswindKt: Double,
    val gustHeadwindKt: Double,
    val suitability: FlightSuitability
)

/**
 * Computes exact Runway 02/20 (020° / 200°) crosswind and headwind components and
 * evaluates them against the spreadsheet's surface wind limits:
 * - Sınırlı: Sürekli Yan > 11 / Karşı > 15 kt OR Hamle Yan > 15 / Karşı > 20 kt
 * - Uygun Değil: Sürekli Yan > 15 / Karşı > 20 kt OR Hamle Yan > 20 / Karşı > 25 kt
 */
fun computeRunway0220Components(
    windDirectionDeg: Int,
    sustainedKt: Double,
    gustKt: Double
): RunwayWindComponents {
    val rad = Math.toRadians((windDirectionDeg - 200).toDouble())
    val sinA = kotlin.math.abs(kotlin.math.sin(rad))
    val cosA = kotlin.math.abs(kotlin.math.cos(rad))
    val susCross = sustainedKt * sinA
    val susHead = sustainedKt * cosA
    val gustCross = gustKt * sinA
    val gustHead = gustKt * cosA

    val suit = when {
        susCross > 15.0 || susHead > 20.0 || gustCross > 20.0 || gustHead > 25.0 -> FlightSuitability.UNSUITABLE
        susCross > 11.0 || susHead > 15.0 || gustCross > 15.0 || gustHead > 20.0 -> FlightSuitability.LIMITED
        else -> FlightSuitability.SUITABLE
    }
    return RunwayWindComponents(
        sustainedCrosswindKt = susCross,
        sustainedHeadwindKt = susHead,
        gustCrosswindKt = gustCross,
        gustHeadwindKt = gustHead,
        suitability = suit
    )
}

enum class RestrictionReasonKind {
    TURBULENCE,
    ICING,
    CLOUD,
    WIND,
    PRECIPITATION,
    GENERAL
}

@Immutable
data class RestrictionReason(
    val kind: RestrictionReasonKind,
    val label: String,
    val severity: RiskLevel
)

@Immutable
data class CriticalAlertRow(
    val hourLabel: String,
    val shortHour: String,
    val altitudeLevel: String,
    val altitudeFeet: Int,
    val cloudCoveragePct: Int,
    val baseCeiling: String,
    val cloudType: String,
    val cloudRiskRaw: String,
    val cloudRisk: RiskLevel,
    val windDirectionDeg: Int,
    val sustainedWindKt: Double,
    val gustWindKt: Double? = null,
    val temperatureC: Double,
    val humidityPct: Int,
    val turbulenceRaw: String,
    val turbulenceRisk: RiskLevel,
    val icingRaw: String,
    val icingRisk: RiskLevel,
    val precipitation: String,
    val suitabilityRaw: String,
    val suitability: FlightSuitability
) {
    /**
     * Accurately identifies the actual meteorological trigger(s) for this alert row
     * matching the spreadsheet's evaluation rules (Türbülans Yüksek, Bulut Riski Orta/Yüksek,
     * Buzlanma, Yağış, Pist/İrtifa Rüzgar limitleri).
     */
    fun restrictionReasons(): List<RestrictionReason> {
        val reasons = mutableListOf<RestrictionReason>()
        if (turbulenceRisk == RiskLevel.HIGH) {
            reasons += RestrictionReason(
                kind = RestrictionReasonKind.TURBULENCE,
                label = "Türbülans ${turbulenceRaw}",
                severity = RiskLevel.HIGH
            )
        }
        if (icingRisk == RiskLevel.HIGH) {
            reasons += RestrictionReason(
                kind = RestrictionReasonKind.ICING,
                label = "Buzlanma ${icingRaw}",
                severity = RiskLevel.HIGH
            )
        }
        if (cloudRisk == RiskLevel.HIGH || cloudRisk == RiskLevel.MODERATE) {
            reasons += RestrictionReason(
                kind = RestrictionReasonKind.CLOUD,
                label = "Bulut Riski ${cloudRiskRaw}",
                severity = cloudRisk
            )
        }
        val precipSuit = evaluateSection2PrecipitationSuitability(precipitation)
        if (precipSuit != FlightSuitability.SUITABLE) {
            reasons += RestrictionReason(
                kind = RestrictionReasonKind.PRECIPITATION,
                label = precipitation,
                severity = if (precipSuit == FlightSuitability.UNSUITABLE) RiskLevel.HIGH else RiskLevel.MODERATE
            )
        }

        // Check wind threshold exceedance according to exact Runway 02/20 components & altitude tier
        val effectiveGust = gustWindKt ?: sustainedWindKt
        if (altitudeFeet == 0) {
            val rw = computeRunway0220Components(windDirectionDeg, sustainedWindKt, effectiveGust)
            if (rw.suitability != FlightSuitability.SUITABLE) {
                val isSevere = rw.suitability == FlightSuitability.UNSUITABLE
                val crossTriggered = rw.sustainedCrosswindKt > 11.0 || rw.gustCrosswindKt > 15.0
                val windLabel = when {
                    crossTriggered && (rw.sustainedHeadwindKt > 15.0 || rw.gustHeadwindKt > 20.0) ->
                        "Pist Y/K Hamle ${formatDecimalTr(rw.gustCrosswindKt)}/${formatDecimalTr(rw.gustHeadwindKt)} kt"
                    crossTriggered ->
                        "Pist Yan Hamle ${formatDecimalTr(rw.gustCrosswindKt)} kt"
                    else ->
                        "Pist Karşı Hamle ${formatDecimalTr(rw.gustHeadwindKt)} kt"
                }
                reasons += RestrictionReason(
                    kind = RestrictionReasonKind.WIND,
                    label = windLabel,
                    severity = if (isSevere) RiskLevel.HIGH else RiskLevel.MODERATE
                )
            }
        } else {
            val isMidWindTrigger = altitudeFeet in 1..18_000 && (sustainedWindKt > 45.0 || effectiveGust > 50.0)
            val isHighWindTrigger = altitudeFeet > 18_000 && (sustainedWindKt > 75.0 || effectiveGust > 80.0)
            if (isMidWindTrigger || isHighWindTrigger) {
                val isSevereWind = (altitudeFeet in 1..18_000 && (sustainedWindKt > 60.0 || effectiveGust > 65.0)) ||
                    (altitudeFeet > 18_000 && (sustainedWindKt > 100.0 || effectiveGust > 105.0))
                if (suitability != FlightSuitability.SUITABLE || reasons.isEmpty()) {
                    val windText = if (gustWindKt != null) {
                        "Rüzgar ${formatDecimalTr(sustainedWindKt)}/${formatDecimalTr(gustWindKt)} kt"
                    } else {
                        "Rüzgar ${formatDecimalTr(sustainedWindKt)} kt"
                    }
                    reasons += RestrictionReason(
                        kind = RestrictionReasonKind.WIND,
                        label = windText,
                        severity = if (isSevereWind) RiskLevel.HIGH else RiskLevel.MODERATE
                    )
                }
            }
        }

        // Secondary advisory factors (when moderate icing/turbulence or high humidity is present)
        if (icingRisk == RiskLevel.MODERATE) {
            reasons += RestrictionReason(
                kind = RestrictionReasonKind.ICING,
                label = "Buzlanma ${icingRaw}",
                severity = RiskLevel.MODERATE
            )
        }
        if (turbulenceRisk == RiskLevel.MODERATE &&
            suitability == FlightSuitability.SUITABLE &&
            reasons.none { it.kind == RestrictionReasonKind.TURBULENCE }
        ) {
            reasons += RestrictionReason(
                kind = RestrictionReasonKind.TURBULENCE,
                label = "Türbülans ${turbulenceRaw}",
                severity = RiskLevel.MODERATE
            )
        }
        if (reasons.isEmpty() && humidityPct >= 85) {
            reasons += RestrictionReason(
                kind = RestrictionReasonKind.GENERAL,
                label = "Yüksek Nem (%$humidityPct)",
                severity = RiskLevel.LOW
            )
        }
        return reasons
    }
}

/**
 * Synthesized per-hour flight readiness combining the hourly cloud profile
 * and any altitude-specific restrictions from the 12-hour critical table.
 */
@Immutable
data class HourlyFlightSlot(
    val cloudProfile: HourlyCloudProfile,
    val alerts: List<CriticalAlertRow>,
    val worstSuitability: FlightSuitability,
    val restrictedAltitudesLabel: String,
    val primaryReason: String
)

enum class CruiseImpactZone(val label: String) {
    CRUISE("Seyir"),
    CLIMB_DESCENT("Tırmanış/Pist"),
    OVERHEAD_FALLOUT("Üstten Etki")
}

@Immutable
data class CruiseImpactItem(
    val zone: CruiseImpactZone,
    val altitudeLabel: String,
    val altitudeFeet: Int,
    val suitability: FlightSuitability,
    val reasonSummary: String
)

@Immutable
data class TargetCruiseHourEvaluation(
    val slot: HourlyFlightSlot,
    val targetAltitudeFt: Int,
    val overallSuitability: FlightSuitability,
    val cruiseLevelSuitability: FlightSuitability,
    val climbDescentSuitability: FlightSuitability,
    val overheadFalloutSuitability: FlightSuitability,
    val inCloudAtCruise: Boolean,
    val cloudTransitOnClimb: Boolean,
    val impacts: List<CruiseImpactItem>,
    val compactBadge: String,
    val detailSummary: String
)

@Immutable
data class TargetCruiseFlightPlan(
    val targetAltitudeFt: Int,
    val targetLabel: String,
    val currentLayer: AltitudeLayer?,
    val hourlyEvaluations: List<TargetCruiseHourEvaluation>,
    val worstCruiseSuitability: FlightSuitability,
    val worstClimbSuitability: FlightSuitability,
    val worstOverheadSuitability: FlightSuitability,
    val summaryText: String
)

@Immutable
data class ModelReliability(
    val modelName: String,
    val cloudWeightPct: Double,
    val windWeightPct: Double,
    val precipWeightPct: Double,
    val tempWeightPct: Double,
    val overallReliabilityPct: Double?,
    val overallReliabilityRaw: String = ""
) {
    val isSurfaceOnly: Boolean
        get() = overallReliabilityPct == null
}

@Immutable
data class CloudTypeReference(
    val cloudType: String,
    val riskImpact: String,
    val riskLevel: RiskLevel
)

@Immutable
data class EvaluationRule(
    val category: String,
    val ruleText: String,
    val severity: FlightSuitability
)

@Immutable
data class TechnicalNote(
    val title: String,
    val detail: String
)

@Immutable
data class KesanWeatherReport(
    val title: String,
    val stationName: String,
    val coordinates: String,
    val lastUpdated: String,
    val validityWindow: String,
    val modelDivergenceLabel: String,
    val modelDivergenceDetail: String,
    val modelDivergenceRisk: RiskLevel,
    val dailyQnhHpa: Int,
    val dailyQnhRaw: String,
    val generalSuitabilityLabel: String = "GENEL UÇUŞ ELVERİŞLİLİĞİ",
    val generalSuitabilityRaw: String,
    val generalSuitability: FlightSuitability,
    val meteorologicalRiskLabel: String,
    val meteorologicalRiskRaw: String,
    val meteorologicalRisk: RiskLevel,
    val threeHourRiskLabel: String = "METEOROLOJİK RİSK (3 SAAT)",
    val threeHourRiskRawFromSheet: String = "",
    val threeHourRiskFromSheet: RiskLevel? = null,
    val surfaceWindSummary: String,
    val surfaceWindComponents: String,
    val surfaceWindDirectionDeg: Int,
    val surfaceWindSpeedKt: Double,
    val surfaceWindGustKt: Double,
    val sustainedCrosswindKt: Double,
    val sustainedHeadwindKt: Double,
    val gustCrosswindKt: Double,
    val gustHeadwindKt: Double,
    val mostReliableGeneral: String,
    val mostReliableSurface: String,
    val freezingLevelRaw: String = "",
    val freezingLevelFt: Int? = null,
    val plusFourLevelRaw: String = "",
    val plusFourLevelFt: Int? = null,
    val sunriseRaw: String = "",
    val sunsetRaw: String = "",
    val profileSpanHoursFromSheet: Int? = null,
    val altitudeProfileSubtitle: String,
    val altitudeLayers: List<AltitudeLayer>,
    val tenHourBandSummaries: List<TenHourBandSummary> = emptyList(),
    val nearbyMetars: List<NearbyMetarReport> = emptyList(),
    val hourlyCloudProfile: List<HourlyCloudProfile>,
    val criticalAlerts: List<CriticalAlertRow>,
    val criticalAlertsSummaryNote: String,
    val modelReliabilities: List<ModelReliability>,
    val cloudTypeReferences: List<CloudTypeReference>,
    val evaluationRules: List<EvaluationRule>,
    val technicalNotes: List<TechnicalNote>,
    val sourceType: DataSourceType = DataSourceType.BUNDLED_SNAPSHOT,
    val sourceLabel: String = "Keşan E-Tablo Kaydı",
    val syncedAtDisplay: String = ""
) {
    /**
     * Operational forecast span in hours (e.g. 12 for 12S / 13 hourly timestamps like 14:00–02:00).
     * Prefers explicit sheet span metadata, then falls back cleanly from timestamp count.
     */
    val profileSpanHours: Int
        get() = profileSpanHoursFromSheet?.takeIf { it > 0 }
            ?: when {
                hourlyCloudProfile.size >= 13 -> hourlyCloudProfile.size - 1
                hourlyCloudProfile.isNotEmpty() -> hourlyCloudProfile.size
                else -> 12
            }

    val surfaceLayer: AltitudeLayer?
        get() = altitudeLayers.firstOrNull()

    val maxWindLayer: AltitudeLayer?
        get() = altitudeLayers.maxByOrNull { it.windSpeedKt }

    val minTemperatureC: Double
        get() = altitudeLayers.minOfOrNull { it.temperatureC } ?: 0.0

    val maxTemperatureC: Double
        get() = altitudeLayers.maxOfOrNull { it.temperatureC } ?: 0.0

    val hasSurfaceInversion: Boolean
        get() = altitudeLayers.size >= 2 && altitudeLayers[1].temperatureC > altitudeLayers[0].temperatureC + 1.0

    val isAlertsListTruncated: Boolean
        get() {
            val note = criticalAlertsSummaryNote.lowercase(MODEL_TR_LOCALE)
            return note.contains("ek kayıt") ||
                note.contains("ek satır") ||
                note.contains("sığmadı") ||
                note.contains("⚠") ||
                REGEX_TRUNCATED_ROW.containsMatchIn(note)
        }

    /**
     * Uses the spreadsheet's direct `METEOROLOJİK RİSK (3 SAAT)` KPI cell when present;
     * falls back to deriving 3-hour risk from Section 1's suitability & altitude layers for older CSVs.
     */
    val threeHourRisk: RiskLevel by lazy {
        threeHourRiskFromSheet?.takeIf { it != RiskLevel.UNKNOWN }?.let { return@lazy it }
        val hasHighLayerRisk = altitudeLayers.any { layer ->
            layer.suitability == FlightSuitability.UNSUITABLE ||
                layer.cloudRisk == RiskLevel.HIGH ||
                layer.icingRisk == RiskLevel.HIGH ||
                evaluateSection2PrecipitationSuitability(layer.precipitationRaw) == FlightSuitability.UNSUITABLE
        }
        val hasModerateLayerRisk = altitudeLayers.any { layer ->
            layer.suitability == FlightSuitability.LIMITED ||
                layer.cloudRisk == RiskLevel.MODERATE ||
                layer.turbulenceRisk == RiskLevel.HIGH ||
                evaluateSection2PrecipitationSuitability(layer.precipitationRaw) == FlightSuitability.LIMITED
        }
        when {
            generalSuitability == FlightSuitability.UNSUITABLE || hasHighLayerRisk -> RiskLevel.HIGH
            generalSuitability == FlightSuitability.LIMITED || hasModerateLayerRisk -> RiskLevel.MODERATE
            altitudeLayers.isNotEmpty() || generalSuitability == FlightSuitability.SUITABLE -> RiskLevel.LOW
            else -> RiskLevel.UNKNOWN
        }
    }

    val threeHourRiskRaw: String
        get() = threeHourRiskRawFromSheet.ifBlank {
            when (threeHourRisk) {
                RiskLevel.LOW -> "Düşük Risk"
                RiskLevel.MODERATE -> "Orta Risk"
                RiskLevel.HIGH -> "Yüksek Risk"
                RiskLevel.UNKNOWN -> "Belirsiz"
            }
        }

    val overallTenHourBandSummary: TenHourBandSummary?
        get() = tenHourBandSummaries.firstOrNull {
            it.bandLabel.contains("Genel", ignoreCase = true) ||
                it.bandLabel.contains("Tüm", ignoreCase = true)
        }

    /**
     * Harmonized peak total-sky cloud coverage (%) across the full hourly profile, ensuring
     * the overall figure aligns with Section 2's multi-layer total sky peak even when the
     * spreadsheet's overall band row summarizes single-band maxima.
     */
    val overallTenHourTotalCloudPeakPct: Int?
        get() {
            val hourlyPeak = hourlyCloudProfile.maxOfOrNull { it.totalCoveragePct }
            val sheetOverallPeak = overallTenHourBandSummary?.maxCloudCoveragePct
            return listOfNotNull(hourlyPeak, sheetOverallPeak).maxOrNull()
        }

    /**
     * Cloud coverage range (min..max %) over the 3-hour operational window (4 timestamps, e.g. 20:00–23:00).
     */
    val threeHourCloudCoverageRange: Pair<Int, Int>? by lazy {
        val hours = hourlyCloudProfile
        if (hours.isEmpty()) return@lazy null
        val slice = selectThreeHourWindowSlice(hours, validityWindow)
        if (slice.isEmpty()) return@lazy null
        slice.minOf { it.totalCoveragePct } to slice.maxOf { it.totalCoveragePct }
    }

    /**
     * Computes report age in minutes from [lastUpdated] (interpreted in TRT / GMT+3) relative to [nowMillis].
     * Returns null if timestamp cannot be parsed or appears to be in the future.
     */
    fun reportAgeMinutes(nowMillis: Long = System.currentTimeMillis()): Long? {
        val updatedMillis = parseTrtTimestampMillis(lastUpdated) ?: return null
        val diffMin = (nowMillis - updatedMillis) / 60_000L
        return if (diffMin >= 0L) diffMin else null
    }

    fun isReportStale(thresholdMinutes: Long = 75L, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val age = reportAgeMinutes(nowMillis) ?: return false
        return age >= thresholdMinutes
    }

    /**
     * Synthesizes a 10-hour everyday ground weather summary (surface temperature, feels-like min/max,
     * and high surface wind advisory for general users).
     */
    val groundWeatherOutlook: GroundWeatherOutlook? by lazy {
        if (hourlyCloudProfile.isEmpty()) return@lazy null
        val temps = hourlyCloudProfile.mapNotNull { it.surfaceTempC }
        val feels = hourlyCloudProfile.mapNotNull { it.feelsLikeTempC }
        val winds = hourlyCloudProfile.filter { it.hasRunwayWind }
        if (temps.isEmpty() && feels.isEmpty() && winds.isEmpty()) return@lazy null

        val maxSus = winds.maxOfOrNull { it.runwayWindSustainedKt ?: 0.0 } ?: surfaceWindSpeedKt
        val maxGust = winds.maxOfOrNull { it.runwayWindGustKt ?: it.runwayWindSustainedKt ?: 0.0 } ?: surfaceWindGustKt
        val advisoryLevel = when {
            maxSus >= 27.0 || maxGust >= 34.0 -> SurfaceWindAdvisoryLevel.STRONG
            maxSus >= 18.0 || maxGust >= 24.0 -> SurfaceWindAdvisoryLevel.WINDY
            else -> SurfaceWindAdvisoryLevel.NONE
        }
        val windyIndices = hourlyCloudProfile.indices.filter { idx ->
            hourlyCloudProfile[idx].surfaceWindAdvisoryLevel != SurfaceWindAdvisoryLevel.NONE
        }
        val peakHoursLabel = if (windyIndices.isNotEmpty()) {
            formatContiguousProfileHourRuns(hourlyCloudProfile, windyIndices)
        } else {
            ""
        }

        GroundWeatherOutlook(
            minTempC = temps.minOrNull(),
            maxTempC = temps.maxOrNull(),
            minFeelsLikeC = feels.minOrNull(),
            maxFeelsLikeC = feels.maxOrNull(),
            currentTempC = hourlyCloudProfile.firstOrNull()?.surfaceTempC,
            currentFeelsLikeC = hourlyCloudProfile.firstOrNull()?.feelsLikeTempC,
            windAdvisoryLevel = advisoryLevel,
            peakWindSustainedKt = maxSus,
            peakWindGustKt = maxGust,
            peakWindHoursLabel = peakHoursLabel
        )
    }

    /**
     * Synthesizes a 10–12 hour flight readiness timeline combining hourly clouds + critical alerts.
     */
    val hourlyFlightSlots: List<HourlyFlightSlot> by lazy {
        val alertsByHour = criticalAlerts.groupBy { it.shortHour }
        val truncated = isAlertsListTruncated
        hourlyCloudProfile.map { hour ->
            val hourAlerts = alertsByHour[hour.shortHour].orEmpty()
            val restrictedAlerts = hourAlerts.filter {
                it.suitability == FlightSuitability.UNSUITABLE || it.suitability == FlightSuitability.LIMITED
            }
            val worstFromAlerts = hourAlerts.maxByOrNull { it.suitability.severityRank }?.suitability
                ?: FlightSuitability.SUITABLE
            val worstFromCloud = when (hour.cloudRisk) {
                RiskLevel.HIGH -> FlightSuitability.UNSUITABLE
                RiskLevel.MODERATE -> if (truncated && hourAlerts.isEmpty()) {
                    FlightSuitability.LIMITED
                } else {
                    FlightSuitability.SUITABLE
                }
                else -> FlightSuitability.SUITABLE
            }
            val worstFromRunwayWind = hour.runwayComponents?.suitability ?: FlightSuitability.SUITABLE
            val worstFromPrecip = evaluateSection2PrecipitationSuitability(hour.precipitation)
            val worst = listOf(worstFromAlerts, worstFromCloud, worstFromRunwayWind, worstFromPrecip)
                .maxBy { it.severityRank }

            val restrictedFeet = restrictedAlerts.map { it.altitudeFeet }.toMutableList()
            if ((worstFromRunwayWind != FlightSuitability.SUITABLE || worstFromPrecip != FlightSuitability.SUITABLE) &&
                0 !in restrictedFeet
            ) {
                restrictedFeet += 0
            }
            val restrictedAltLabel = formatAltitudeRangeCompact(restrictedFeet)

            val primaryReason = when {
                restrictedAlerts.isNotEmpty() -> {
                    val top = restrictedAlerts.maxBy { it.suitability.severityRank }
                    top.restrictionReasons()
                        .take(2)
                        .joinToString(" • ") { it.label }
                        .ifEmpty { "${top.altitudeLevel}: ${top.suitabilityRaw}" }
                }
                worstFromPrecip != FlightSuitability.SUITABLE -> "Yer / Pist: ${hour.precipitation}"
                worstFromRunwayWind != FlightSuitability.SUITABLE -> "Pist 02/20 rüzgar limiti"
                worstFromCloud != FlightSuitability.SUITABLE ->
                    "Bulut Riski: ${hour.cloudRiskRaw} (${hour.cloudTypeContent})"
                hour.activeBands.isNotEmpty() -> {
                    val b = hour.activeBands.first()
                    "${hour.cloudTypeContent} (${b.baseFt}–${b.ceilingFt} ft)"
                }
                else -> "Tüm irtifalarda açık ve uygun"
            }

            HourlyFlightSlot(
                cloudProfile = hour,
                alerts = hourAlerts,
                worstSuitability = worst,
                restrictedAltitudesLabel = restrictedAltLabel,
                primaryReason = primaryReason
            )
        }
    }

    /**
     * Generates a crisp, contradiction-free Turkish flight window summary from the hourly slots,
     * grouping consecutive clear and restricted hours into exact contiguous intervals.
     */
    val flightWindowSummaryText: String by lazy {
        val slots = hourlyFlightSlots
        if (slots.isEmpty()) return@lazy generalSuitabilityRaw
        val fullClearIndices = slots.indices.filter { slots[it].worstSuitability == FlightSuitability.SUITABLE }
        val restrictedIndices = slots.indices.filter { slots[it].worstSuitability != FlightSuitability.SUITABLE }

        fun restrictedFeetFor(slot: HourlyFlightSlot): List<Int> {
            val fromAlerts = slot.alerts
                .filter { it.suitability != FlightSuitability.SUITABLE }
                .map { it.altitudeFeet }
            val surfaceFallback = (slot.cloudProfile.runwayComponents?.suitability != null &&
                slot.cloudProfile.runwayComponents?.suitability != FlightSuitability.SUITABLE) ||
                evaluateSection2PrecipitationSuitability(slot.cloudProfile.precipitation) != FlightSuitability.SUITABLE
            return if (surfaceFallback && 0 !in fromAlerts) fromAlerts + 0 else fromAlerts
        }

        when {
            restrictedIndices.isEmpty() ->
                "${slots.first().cloudProfile.shortHour}–${slots.last().cloudProfile.shortHour} arası tüm seviyelerde uçuşa uygun."
            fullClearIndices.isEmpty() -> {
                val allRestrictedFeet = slots.flatMap(::restrictedFeetFor)
                val altRange = formatAltitudeRangeCompact(allRestrictedFeet)
                val suffix = when {
                    altRange.isEmpty() -> ""
                    altRange == "Pist" -> " (Pist)"
                    else -> " ($altRange ft)"
                }
                "${slots.first().cloudProfile.shortHour}–${slots.last().cloudProfile.shortHour} arası tüm saatlerde kısmi kısıtlı$suffix."
            }
            else -> {
                val clearRuns = formatContiguousHourRuns(slots, fullClearIndices)
                val restRuns = formatContiguousHourRuns(slots, restrictedIndices)
                val allRestrictedFeet = restrictedIndices.flatMap { restrictedFeetFor(slots[it]) }
                val compactRange = formatAltitudeRangeCompact(allRestrictedFeet)
                val altSuffix = when {
                    compactRange.isEmpty() -> ""
                    compactRange == "Pist" -> " (Pist)"
                    else -> " ($compactRange ft)"
                }
                "$clearRuns tüm seviyelerde uygun • $restRuns kısmi kısıtlı$altSuffix"
            }
        }
    }

    /**
     * Synthesizes a 10-hour (full hourly profile) overview summary for the Hero card so window span,
     * flight suitability, cloud coverage range, and precipitation are all evaluated on the same 10-hour scope.
     */
    val tenHourHeroSummary: TenHourHeroSummary? by lazy {
        val hours = hourlyCloudProfile
        if (hours.isEmpty()) return@lazy null
        val slots = hourlyFlightSlots
        val windowLabel = if (hours.size >= 2) {
            "${hours.first().shortHour}–${hours.last().shortHour}"
        } else {
            hours.first().shortHour
        }

        val worstSlotSuit = slots.maxByOrNull { it.worstSuitability.severityRank }?.worstSuitability
            ?: FlightSuitability.SUITABLE
        val sheetTenHourWorst = overallTenHourBandSummary?.worstSuitability
            ?: tenHourBandSummaries.mapNotNull { it.worstSuitability }.maxByOrNull { it.severityRank }
        val effectiveSuit = listOfNotNull(generalSuitability, worstSlotSuit, sheetTenHourWorst)
            .maxBy { it.severityRank }

        val restrictedSlots = slots.filter { it.worstSuitability != FlightSuitability.SUITABLE }
        val restrictedFeet = restrictedSlots.flatMap { slot ->
            val fromAlerts = slot.alerts
                .filter { it.suitability != FlightSuitability.SUITABLE }
                .map { it.altitudeFeet }
            val surfaceFallback = (slot.cloudProfile.runwayComponents?.suitability != null &&
                slot.cloudProfile.runwayComponents?.suitability != FlightSuitability.SUITABLE) ||
                evaluateSection2PrecipitationSuitability(slot.cloudProfile.precipitation) != FlightSuitability.SUITABLE
            if (surfaceFallback && 0 !in fromAlerts) fromAlerts + 0 else fromAlerts
        }
        val restrictedAltLabel = formatAltitudeRangeCompact(restrictedFeet)

        val minCloud = hours.minOf { it.totalCoveragePct }
        val maxCloud = hours.maxOf { it.totalCoveragePct }

        val precipIndices = hours.indices.filter { idx ->
            val p = hours[idx].precipitation.trim()
            p.isNotEmpty() && !p.equals("Yok", ignoreCase = true) && p != "-"
        }
        val worstPrecip = precipIndices
            .map { hours[it].precipitation.trim() }
            .maxWithOrNull(
                compareBy<String> { evaluateSection2PrecipitationSuitability(it).severityRank }
                    .thenBy { parsePrecipitationMmPerHour(it) ?: 0.0 }
            )
            .orEmpty()
        val precipHoursLabel = if (precipIndices.isNotEmpty()) {
            formatContiguousProfileHourRuns(hours, precipIndices)
        } else {
            ""
        }
        val precipSuit = if (worstPrecip.isNotEmpty()) {
            evaluateSection2PrecipitationSuitability(worstPrecip)
        } else {
            FlightSuitability.SUITABLE
        }

        TenHourHeroSummary(
            hourCount = hours.size,
            spanHours = profileSpanHours,
            windowLabel = windowLabel,
            suitability = effectiveSuit,
            restrictedHourCount = restrictedSlots.size,
            restrictedAltitudesLabel = restrictedAltLabel,
            minCloudCoveragePct = minCloud,
            maxCloudCoveragePct = maxCloud,
            worstPrecipitation = worstPrecip,
            precipitationHoursLabel = precipHoursLabel,
            precipitationSuitability = precipSuit
        )
    }

    /**
     * Evaluates a flight altitude corridor band ([AltitudeBand.LOW], [AltitudeBand.MID], [AltitudeBand.HIGH])
     * either on the 3-hour operational profile ([CorridorWindowMode.THREE_HOUR]) or across the full
     * 10-hour profile ([CorridorWindowMode.TEN_HOUR]).
     * In 10-hour mode, uses the spreadsheet's direct `10 SAATLİK İRTİFA BANDI ÖZETİ` wind/gust/temp
     * summary when available, falling back to derived layer/alert calculations for older CSVs.
     */
    fun evaluateCorridorBand(
        band: AltitudeBand,
        mode: CorridorWindowMode
    ): CorridorBandSummary {
        val bandLayers = altitudeLayers.filter { band.matches(it.altitudeFeet) }
        val baseSuit = bandLayers.maxByOrNull { it.suitability.severityRank }?.suitability
            ?: FlightSuitability.SUITABLE
        val baseMaxWind = bandLayers.maxOfOrNull { it.windSpeedKt } ?: 0.0
        val baseMaxGust = bandLayers.mapNotNull { it.windGustKt }.maxOrNull()
        val baseMaxCloud = bandLayers.maxOfOrNull { it.cloudCoveragePct } ?: 0
        val baseMinTemp = bandLayers.minOfOrNull { it.temperatureC } ?: 0.0
        val baseMaxTemp = bandLayers.maxOfOrNull { it.temperatureC } ?: 0.0

        val slots = hourlyFlightSlots
        if (mode == CorridorWindowMode.THREE_HOUR || slots.isEmpty()) {
            return CorridorBandSummary(
                band = band,
                levelCount = bandLayers.size,
                worstSuitability = baseSuit,
                maxWindKt = baseMaxWind,
                maxGustKt = baseMaxGust,
                maxCloudCoveragePct = baseMaxCloud,
                minTempC = baseMinTemp,
                maxTempC = baseMaxTemp
            )
        }

        // Cloud slab overlap boundaries aligned with sheet bands (Low: 0–6.5k, Mid: 6.5k–16.5k, High: 16.5k–50k)
        val bandMinFt = when (band) {
            AltitudeBand.LOW -> 0
            AltitudeBand.MID -> 6_500
            AltitudeBand.HIGH -> 16_500
            else -> 0
        }
        val bandMaxFt = when (band) {
            AltitudeBand.LOW -> 6_500
            AltitudeBand.MID -> 16_500
            AltitudeBand.HIGH -> 50_000
            else -> 50_000
        }
        fun overlapsBand(cb: CloudBand): Boolean = cb.ceilingFt > bandMinFt && cb.baseFt < bandMaxFt

        val truncated = isAlertsListTruncated
        var worstSuit = baseSuit
        var restrictedHours = 0
        var maxCloud = baseMaxCloud
        var firstWorstHourIdx: Int? = null
        var firstWorstHourRank = 0

        slots.forEachIndexed { idx, slot ->
            val hourBandAlerts = slot.alerts.filter { band.matches(it.altitudeFeet) }
            val alertSuit = hourBandAlerts.maxByOrNull { it.suitability.severityRank }?.suitability
                ?: FlightSuitability.SUITABLE
            val hasCloudInBand = slot.cloudProfile.activeBands.any(::overlapsBand)
            if (hasCloudInBand) {
                maxCloud = maxOf(maxCloud, slot.cloudProfile.totalCoveragePct)
            }
            val cloudSuit = when {
                !hasCloudInBand -> FlightSuitability.SUITABLE
                slot.cloudProfile.cloudRisk == RiskLevel.HIGH -> FlightSuitability.UNSUITABLE
                slot.cloudProfile.cloudRisk == RiskLevel.MODERATE && truncated && hourBandAlerts.isEmpty() ->
                    FlightSuitability.LIMITED
                else -> FlightSuitability.SUITABLE
            }
            val surfaceSuit = if (band == AltitudeBand.LOW) {
                val rwySuit = slot.cloudProfile.runwayComponents?.suitability ?: FlightSuitability.SUITABLE
                val precipSuit = evaluateSection2PrecipitationSuitability(slot.cloudProfile.precipitation)
                listOf(rwySuit, precipSuit).maxBy { it.severityRank }
            } else {
                FlightSuitability.SUITABLE
            }
            val hourSuit = listOf(alertSuit, cloudSuit, surfaceSuit).maxBy { it.severityRank }
            if (hourSuit != FlightSuitability.SUITABLE) {
                restrictedHours += 1
                if (hourSuit.severityRank > firstWorstHourRank) {
                    firstWorstHourRank = hourSuit.severityRank
                    firstWorstHourIdx = idx
                }
            }
            if (hourSuit.severityRank > worstSuit.severityRank) {
                worstSuit = hourSuit
            }
        }

        val bandAlerts = criticalAlerts.filter { band.matches(it.altitudeFeet) }
        val alertMaxCloud = bandAlerts.maxOfOrNull { it.cloudCoveragePct } ?: 0
        maxCloud = maxOf(maxCloud, alertMaxCloud)

        // Prefer exact 10/12-hour band summary rows from the spreadsheet when available
        val matchingSheetBands = findMatchingTenHourSheetBands(band)
        val maxWind: Double
        val maxGust: Double?
        val minTemp: Double
        val maxTemp: Double
        val peakDetail: String

        if (matchingSheetBands.isNotEmpty()) {
            maxWind = matchingSheetBands.maxOf { it.maxWindKt }
            maxGust = matchingSheetBands.maxOf { it.maxGustKt }
            minTemp = matchingSheetBands.minOf { it.minTempC }
            maxTemp = matchingSheetBands.maxOf { it.maxTempC }
            peakDetail = matchingSheetBands.maxByOrNull { it.maxWindKt }?.peakWindDetail.orEmpty()
            matchingSheetBands.mapNotNull { it.maxCloudCoveragePct }.maxOrNull()?.let { sheetCloud ->
                maxCloud = sheetCloud
            }
            matchingSheetBands.mapNotNull { it.worstSuitability }.maxByOrNull { it.severityRank }?.let { sheetSuit ->
                worstSuit = sheetSuit
            }
        } else {
            val alertMaxWind = bandAlerts.maxOfOrNull { it.sustainedWindKt } ?: 0.0
            val surfaceMaxWind = if (band == AltitudeBand.LOW) {
                hourlyCloudProfile.mapNotNull { it.runwayWindSustainedKt }.maxOrNull() ?: 0.0
            } else {
                0.0
            }
            maxWind = maxOf(baseMaxWind, alertMaxWind, surfaceMaxWind)
            maxGust = listOfNotNull(
                baseMaxGust,
                bandAlerts.mapNotNull { it.gustWindKt }.maxOrNull(),
                if (band == AltitudeBand.LOW) hourlyCloudProfile.mapNotNull { it.runwayWindGustKt }.maxOrNull() else null
            ).maxOrNull()
            val temps = buildList {
                bandLayers.forEach { add(it.temperatureC) }
                bandAlerts.forEach { add(it.temperatureC) }
                if (band == AltitudeBand.LOW) {
                    hourlyCloudProfile.mapNotNull { it.surfaceTempC }.forEach { add(it) }
                }
            }
            minTemp = temps.minOrNull() ?: baseMinTemp
            maxTemp = temps.maxOrNull() ?: baseMaxTemp
            peakDetail = ""
        }

        if (worstSuit != FlightSuitability.SUITABLE && firstWorstHourIdx == null) {
            firstWorstHourIdx = slots.indices
                .filter { slots[it].worstSuitability != FlightSuitability.SUITABLE }
                .maxByOrNull { slots[it].worstSuitability.severityRank }
        }

        return CorridorBandSummary(
            band = band,
            levelCount = bandLayers.size,
            worstSuitability = worstSuit,
            maxWindKt = maxWind,
            maxGustKt = maxGust,
            maxCloudCoveragePct = maxCloud,
            minTempC = minTemp,
            maxTempC = maxTemp,
            restrictedHourCount = restrictedHours,
            totalHourCount = slots.size,
            peakWindDetail = peakDetail,
            firstRestrictedHourIndex = firstWorstHourIdx
        )
    }

    private fun findMatchingTenHourSheetBands(band: AltitudeBand): List<TenHourBandSummary> {
        if (tenHourBandSummaries.isEmpty()) return emptyList()
        return when (band) {
            AltitudeBand.LOW -> tenHourBandSummaries.filter {
                val lbl = it.bandLabel.lowercase(MODEL_TR_LOCALE)
                lbl.contains("yer") || lbl.contains("pist") || lbl.contains("alçak") || lbl.contains("alcak")
            }
            AltitudeBand.MID -> tenHourBandSummaries.filter {
                it.bandLabel.lowercase(MODEL_TR_LOCALE).contains("orta")
            }
            AltitudeBand.HIGH -> tenHourBandSummaries.filter {
                val lbl = it.bandLabel.lowercase(MODEL_TR_LOCALE)
                lbl.contains("yüksek") || lbl.contains("yuksek")
            }
            else -> emptyList()
        }
    }

    /**
     * Evaluates a 12-hour flight plan for a chosen target cruise altitude [targetFeet].
     * Accounts for:
     * 1) Cruise level (= targetFeet): direct alerts + cloud immersion (Bulut İçi)
     * 2) Climb/Descent & Runway corridor (0 .. < targetFeet): surface/takeoff & climb-through hazards
     * 3) Overhead vertical fallout (> targetFeet): severe precipitation (Sağanak/Kar/Dolu/Fırtına)
     *    or deep convective CB/TCU hazards above cruise that fall down into lower altitudes.
     */
    fun evaluateTargetCruise(targetFeet: Int): TargetCruiseFlightPlan {
        val currentLayer = altitudeLayers.firstOrNull { it.altitudeFeet == targetFeet }
        val targetLabel = currentLayer?.altitudeLabel ?: "${formatFeetSpaced(targetFeet)} ft"

        val evaluations = hourlyFlightSlots.map { slot ->
            val cruiseAlerts = slot.alerts.filter { it.altitudeFeet == targetFeet }
            val climbAlerts = slot.alerts.filter { it.altitudeFeet < targetFeet }
            val overheadAlerts = slot.alerts.filter {
                it.altitudeFeet > targetFeet &&
                    (isVerticalFalloutPrecipitation(it.precipitation) || isConvectiveHazardAbove(it))
            }

            val cruiseRestricted = cruiseAlerts.filter { it.suitability != FlightSuitability.SUITABLE }
            val climbRestricted = climbAlerts.filter { it.suitability != FlightSuitability.SUITABLE }

            val cruiseSuit = cruiseRestricted.maxByOrNull { it.suitability.severityRank }?.suitability
                ?: FlightSuitability.SUITABLE
            val runwayComp = slot.cloudProfile.runwayComponents
            val runwayWindSuit = if (targetFeet > 0) {
                runwayComp?.suitability ?: FlightSuitability.SUITABLE
            } else {
                FlightSuitability.SUITABLE
            }
            val surfacePrecipSuit = if (targetFeet > 0) {
                val pSuit = evaluateSection2PrecipitationSuitability(slot.cloudProfile.precipitation)
                // Only treat non-vertical light precipitation as surface climb-corridor fallback; severe precip is handled as vertical fallout below
                if (pSuit == FlightSuitability.LIMITED) pSuit else FlightSuitability.SUITABLE
            } else {
                FlightSuitability.SUITABLE
            }
            val climbFromAlerts = climbRestricted.maxByOrNull { it.suitability.severityRank }?.suitability
                ?: FlightSuitability.SUITABLE
            val climbSuit = listOf(climbFromAlerts, runwayWindSuit, surfacePrecipSuit)
                .maxBy { it.severityRank }

            val impacts = mutableListOf<CruiseImpactItem>()

            // 1. Overhead vertical precipitation / convective fallout (> targetFeet)
            var overheadSuit = FlightSuitability.SUITABLE
            overheadAlerts.forEach { alert ->
                val isSevereFallout = isVerticalFalloutPrecipitation(alert.precipitation)
                val effectiveSuit = when {
                    isSevereFallout -> FlightSuitability.UNSUITABLE
                    alert.suitability.severityRank >= FlightSuitability.LIMITED.severityRank -> alert.suitability
                    else -> FlightSuitability.LIMITED
                }
                if (effectiveSuit.severityRank > overheadSuit.severityRank) {
                    overheadSuit = effectiveSuit
                }
                val reason = if (isSevereFallout) {
                    "${alert.precipitation} (üstten düşüş)"
                } else {
                    alert.restrictionReasons().take(2).joinToString(" • ") { it.label }
                        .ifEmpty { "${alert.cloudType} konvektif etki" }
                }
                impacts += CruiseImpactItem(
                    zone = CruiseImpactZone.OVERHEAD_FALLOUT,
                    altitudeLabel = alert.altitudeLevel,
                    altitudeFeet = alert.altitudeFeet,
                    suitability = effectiveSuit,
                    reasonSummary = reason
                )
            }

            // Fallback: check Section 2 hourly precipitation if severe fallout isn't already represented
            val hourPrecip = slot.cloudProfile.precipitation
            if (isVerticalFalloutPrecipitation(hourPrecip) &&
                overheadAlerts.isEmpty() &&
                cruiseAlerts.none { isVerticalFalloutPrecipitation(it.precipitation) } &&
                climbAlerts.none { isVerticalFalloutPrecipitation(it.precipitation) }
            ) {
                overheadSuit = FlightSuitability.UNSUITABLE
                impacts += CruiseImpactItem(
                    zone = CruiseImpactZone.OVERHEAD_FALLOUT,
                    altitudeLabel = "Üst Katman",
                    altitudeFeet = targetFeet + 2000,
                    suitability = FlightSuitability.UNSUITABLE,
                    reasonSummary = "$hourPrecip (dikey yağış etkisi)"
                )
            }

            // 2. Cruise level restrictions (= targetFeet)
            cruiseRestricted.forEach { alert ->
                impacts += CruiseImpactItem(
                    zone = CruiseImpactZone.CRUISE,
                    altitudeLabel = alert.altitudeLevel,
                    altitudeFeet = alert.altitudeFeet,
                    suitability = alert.suitability,
                    reasonSummary = alert.restrictionReasons().take(2).joinToString(" • ") { it.label }
                        .ifEmpty { alert.suitabilityRaw }
                )
            }

            // 3. Climb / descent & surface restrictions (< targetFeet)
            climbRestricted.forEach { alert ->
                impacts += CruiseImpactItem(
                    zone = CruiseImpactZone.CLIMB_DESCENT,
                    altitudeLabel = alert.altitudeLevel,
                    altitudeFeet = alert.altitudeFeet,
                    suitability = alert.suitability,
                    reasonSummary = alert.restrictionReasons().take(2).joinToString(" • ") { it.label }
                        .ifEmpty { alert.suitabilityRaw }
                )
            }

            // Truncation safety net: if Section 2 Pist wind or surface light rain is active and Section 3 omitted surface row
            if (climbRestricted.none { it.altitudeFeet == 0 }) {
                if (runwayWindSuit != FlightSuitability.SUITABLE && runwayComp != null) {
                    impacts += CruiseImpactItem(
                        zone = CruiseImpactZone.CLIMB_DESCENT,
                        altitudeLabel = "Yer / Pist (10 m)",
                        altitudeFeet = 0,
                        suitability = runwayWindSuit,
                        reasonSummary = "Pist Y/K Hamle ${formatDecimalTr(runwayComp.gustCrosswindKt)}/${formatDecimalTr(runwayComp.gustHeadwindKt)} kt"
                    )
                } else if (surfacePrecipSuit != FlightSuitability.SUITABLE) {
                    impacts += CruiseImpactItem(
                        zone = CruiseImpactZone.CLIMB_DESCENT,
                        altitudeLabel = "Yer / Pist (10 m)",
                        altitudeFeet = 0,
                        suitability = surfacePrecipSuit,
                        reasonSummary = slot.cloudProfile.precipitation
                    )
                }
            }

            val overallSuit = listOf(cruiseSuit, climbSuit, overheadSuit)
                .maxBy { it.severityRank }

            val inCloudAtCruise = slot.cloudProfile.activeBands.any { band ->
                targetFeet in band.baseFt..band.ceilingFt
            }
            val cloudTransitOnClimb = slot.cloudProfile.activeBands.any { band ->
                band.ceilingFt < targetFeet || (band.baseFt < targetFeet && band.ceilingFt >= targetFeet)
            }

            val climbImpactFeet = impacts
                .filter { it.zone == CruiseImpactZone.CLIMB_DESCENT }
                .map { it.altitudeFeet }
            val onlySurfaceRestricted = climbImpactFeet.isNotEmpty() && climbImpactFeet.all { it == 0 }
            val compactBadge = when {
                overallSuit == FlightSuitability.SUITABLE -> if (inCloudAtCruise) "Bulut İçi" else "Uygun"
                overheadSuit != FlightSuitability.SUITABLE -> "Üst Yağış"
                cruiseSuit != FlightSuitability.SUITABLE && climbSuit != FlightSuitability.SUITABLE -> "Tırm.+Sey."
                cruiseSuit != FlightSuitability.SUITABLE -> "Seyir"
                onlySurfaceRestricted -> "Pist"
                else -> "Tırmanış"
            }

            val detailSummary = when {
                overallSuit == FlightSuitability.SUITABLE -> when {
                    inCloudAtCruise -> "${formatCompactFeet(targetFeet)} ft bulut içi (düşük risk), tırmanış uygun"
                    cloudTransitOnClimb -> "${formatCompactFeet(targetFeet)} ft seyir açık • tırmanışta bulut geçişi"
                    else -> "Tırmanış ve ${formatCompactFeet(targetFeet)} ft seyir tamamen uygun"
                }
                else -> {
                    val parts = mutableListOf<String>()
                    if (overheadSuit != FlightSuitability.SUITABLE) parts += "üstten dikey yağış/konvektif etki"
                    if (cruiseSuit != FlightSuitability.SUITABLE) parts += "${formatCompactFeet(targetFeet)} ft seyir kısıtlı"
                    if (climbSuit != FlightSuitability.SUITABLE) {
                        val climbRange = formatAltitudeRangeCompact(climbImpactFeet)
                        parts += "tırmanış/pist kısıtlı ($climbRange)"
                    }
                    parts.joinToString(" • ").replaceFirstChar { it.uppercase(MODEL_TR_LOCALE) }
                }
            }

            TargetCruiseHourEvaluation(
                slot = slot,
                targetAltitudeFt = targetFeet,
                overallSuitability = overallSuit,
                cruiseLevelSuitability = cruiseSuit,
                climbDescentSuitability = climbSuit,
                overheadFalloutSuitability = overheadSuit,
                inCloudAtCruise = inCloudAtCruise,
                cloudTransitOnClimb = cloudTransitOnClimb,
                impacts = impacts.sortedWith(
                    compareByDescending<CruiseImpactItem> { it.suitability.severityRank }
                        .thenBy { it.zone.ordinal }
                        .thenBy { it.altitudeFeet }
                ),
                compactBadge = compactBadge,
                detailSummary = detailSummary
            )
        }

        val worstCruise = evaluations.maxByOrNull { it.cruiseLevelSuitability.severityRank }?.cruiseLevelSuitability
            ?: FlightSuitability.SUITABLE
        val worstClimb = evaluations.maxByOrNull { it.climbDescentSuitability.severityRank }?.climbDescentSuitability
            ?: FlightSuitability.SUITABLE
        val worstOverhead = evaluations.maxByOrNull { it.overheadFalloutSuitability.severityRank }?.overheadFalloutSuitability
            ?: FlightSuitability.SUITABLE

        val clearIndices = evaluations.indices.filter { evaluations[it].overallSuitability == FlightSuitability.SUITABLE }
        val restrictedIndices = evaluations.indices.filter { evaluations[it].overallSuitability != FlightSuitability.SUITABLE }
        val targetShort = "${formatFeetSpaced(targetFeet)} ft"

        val summaryText = when {
            evaluations.isEmpty() -> generalSuitabilityRaw
            restrictedIndices.isEmpty() ->
                "$targetShort planı: ${evaluations.first().slot.cloudProfile.shortHour}–${evaluations.last().slot.cloudProfile.shortHour} arası tırmanış ve seyir tamamen uygun."
            clearIndices.isEmpty() -> {
                val scopeNote = buildCruiseScopeHint(worstCruise, worstClimb, worstOverhead)
                "$targetShort planı: ${evaluations.first().slot.cloudProfile.shortHour}–${evaluations.last().slot.cloudProfile.shortHour} arası $scopeNote."
            }
            else -> {
                val clearRuns = formatContiguousHourRuns(hourlyFlightSlots, clearIndices)
                val restRuns = formatContiguousHourRuns(hourlyFlightSlots, restrictedIndices)
                val scopeNote = buildCruiseScopeHint(worstCruise, worstClimb, worstOverhead)
                "$targetShort: $clearRuns tamamen uygun • $restRuns $scopeNote"
            }
        }

        return TargetCruiseFlightPlan(
            targetAltitudeFt = targetFeet,
            targetLabel = targetLabel,
            currentLayer = currentLayer,
            hourlyEvaluations = evaluations,
            worstCruiseSuitability = worstCruise,
            worstClimbSuitability = worstClimb,
            worstOverheadSuitability = worstOverhead,
            summaryText = summaryText
        )
    }

    /**
     * Checks whether a given alert row is operationally relevant to a [targetFeet] mission:
     * surface/climb levels (<= targetFeet) OR overhead vertical precipitation/convective hazards (> targetFeet).
     */
    fun isAlertRelevantToCruise(alert: CriticalAlertRow, targetFeet: Int): Boolean {
        if (alert.altitudeFeet <= targetFeet) return true
        return isVerticalFalloutPrecipitation(alert.precipitation) || isConvectiveHazardAbove(alert)
    }
}

private fun buildCruiseScopeHint(
    worstCruise: FlightSuitability,
    worstClimb: FlightSuitability,
    worstOverhead: FlightSuitability
): String = when {
    worstOverhead != FlightSuitability.SUITABLE -> "üstten yağış/konvektif etki"
    worstCruise != FlightSuitability.SUITABLE && worstClimb != FlightSuitability.SUITABLE -> "tırmanış ve seyir kısıtlı"
    worstCruise != FlightSuitability.SUITABLE -> "seyir irtifası kısıtlı"
    else -> "tırmanış/pist kısıtlı (seyir açık)"
}

internal fun parsePrecipitationMmPerHour(raw: String): Double? {
    val match = REGEX_PRECIP_MM.find(raw) ?: return null
    return match.groupValues[1].replace(',', '.').toDoubleOrNull()
}

/**
 * Evaluates precipitation against the spreadsheet's 3-tier threshold rules:
 * - <0,5 mm/sa (eser yağış) or "Yok": SUITABLE
 * - 0,5–0,99 mm/sa or Hafif Yağmur / Hafif Kar (own level only): LIMITED
 * - ≥1,0 mm/sa or Orta/Şiddetli/Sağanak/Dolu/non-light Kar/non-light Yağmur (vertical fallout): UNSUITABLE
 */
internal fun evaluateSection2PrecipitationSuitability(precipitation: String): FlightSuitability {
    val norm = precipitation.trim().lowercase(MODEL_TR_LOCALE)
    if (norm.isEmpty() || norm == "yok" || norm == "-") return FlightSuitability.SUITABLE

    // Severe convective hail / thunderstorm hazards are always UNSUITABLE regardless of rate
    if (norm.contains("dolu") ||
        norm.contains("fırtına") || norm.contains("firtina") ||
        norm.contains("oraj") ||
        norm.contains("gök gürült") || norm.contains("gok gurult")
    ) {
        return FlightSuitability.UNSUITABLE
    }

    val isLight = norm.contains("hafif")
    val isSevereKeyword = norm.contains("sağanak") || norm.contains("saganak") ||
        norm.contains("şiddetli") || norm.contains("siddetli") ||
        norm.contains("orta") ||
        (norm.contains("kar") && !isLight)

    val mmPerHour = parsePrecipitationMmPerHour(norm)
    if (mmPerHour != null) {
        return when {
            mmPerHour < 0.5 -> FlightSuitability.SUITABLE
            mmPerHour >= 1.0 || isSevereKeyword -> FlightSuitability.UNSUITABLE
            else -> FlightSuitability.LIMITED
        }
    }

    if (norm.contains("eser") || norm.contains("çisenti") || norm.contains("cisenti")) {
        return FlightSuitability.SUITABLE
    }
    if (isSevereKeyword) {
        return FlightSuitability.UNSUITABLE
    }
    if ((norm.contains("yağmur") || norm.contains("yagmur")) && !isLight) {
        return FlightSuitability.UNSUITABLE
    }
    return FlightSuitability.LIMITED
}

internal fun isVerticalFalloutPrecipitation(precipitation: String): Boolean {
    return evaluateSection2PrecipitationSuitability(precipitation) == FlightSuitability.UNSUITABLE
}

internal fun isConvectiveHazardAbove(alert: CriticalAlertRow): Boolean {
    val typeUpper = alert.cloudType.uppercase(Locale.ROOT)
    val isDeepConvective = typeUpper.contains("CB") || typeUpper.contains("TCU")
    return isDeepConvective && alert.cloudRisk == RiskLevel.HIGH
}

private fun formatFeetSpaced(ft: Int): String =
    String.format(MODEL_TR_LOCALE, "%,d", ft)

private fun formatContiguousHourRuns(slots: List<HourlyFlightSlot>, indices: List<Int>): String {
    if (indices.isEmpty()) return ""
    val runs = mutableListOf<Pair<Int, Int>>()
    var start = indices.first()
    var prev = start
    for (i in 1 until indices.size) {
        val curr = indices[i]
        if (curr == prev + 1) {
            prev = curr
        } else {
            runs += start to prev
            start = curr
            prev = curr
        }
    }
    runs += start to prev
    return runs.joinToString(", ") { (s, e) ->
        if (s == e) {
            slots[s].cloudProfile.shortHour
        } else {
            "${slots[s].cloudProfile.shortHour}–${slots[e].cloudProfile.shortHour}"
        }
    }
}

private fun formatContiguousProfileHourRuns(hours: List<HourlyCloudProfile>, indices: List<Int>): String {
    if (indices.isEmpty()) return ""
    val runs = mutableListOf<Pair<Int, Int>>()
    var start = indices.first()
    var prev = start
    for (i in 1 until indices.size) {
        val curr = indices[i]
        if (curr == prev + 1) {
            prev = curr
        } else {
            runs += start to prev
            start = curr
            prev = curr
        }
    }
    runs += start to prev
    return runs.joinToString(", ") { (s, e) ->
        if (s == e) {
            hours[s].shortHour
        } else {
            "${hours[s].shortHour}–${hours[e].shortHour}"
        }
    }
}

/**
 * Formats altitude feet cleanly without falsely merging across wide open cruise corridors.
 * Example: [0, 2500, 20000] -> "Yer–2,5k, 20k" (clearly indicating 4k–18k is open!).
 */
private fun formatAltitudeRangeCompact(feetList: List<Int>): String {
    if (feetList.isEmpty()) return ""
    val sorted = feetList.distinct().sorted()
    val clusters = mutableListOf<MutableList<Int>>()
    for (ft in sorted) {
        val lastCluster = clusters.lastOrNull()
        if (lastCluster == null || ft - lastCluster.last() > 4_000) {
            clusters += mutableListOf(ft)
        } else {
            lastCluster += ft
        }
    }
    return clusters.joinToString(", ") { cluster ->
        val minFt = cluster.first()
        val maxFt = cluster.last()
        when {
            minFt == 0 && maxFt == 0 -> "Pist"
            minFt == 0 -> "Yer–${formatCompactFeet(maxFt)}"
            minFt == maxFt -> formatCompactFeet(minFt)
            else -> "${formatCompactFeet(minFt)}–${formatCompactFeet(maxFt)}"
        }
    }
}

private fun formatCompactFeet(ft: Int): String = when {
    ft == 0 -> "Yer"
    ft % 1000 == 0 -> "${ft / 1000}k"
    else -> String.format(MODEL_TR_LOCALE, "%.1fk", ft / 1000.0)
}

private fun formatDecimalTr(value: Double): String =
    String.format(MODEL_TR_LOCALE, "%.1f", value)

private val REGEX_WINDOW_HOURS = Regex("""(\d{1,2}:\d{2})\s*[–\-]\s*(\d{1,2}:\d{2})""")
private val REGEX_DMY_TS = Regex("""(\d{2})[./-](\d{2})[./-](\d{4})\s+(\d{2}):(\d{2})""")
private val REGEX_ISO_TS = Regex("""(\d{4})-(\d{2})-(\d{2})\s+(\d{2}):(\d{2})""")
private val REGEX_VIS_KM = Regex("""(\d+(?:[.,]\d+)?)\s*km""", RegexOption.IGNORE_CASE)
private val REGEX_VIS_M = Regex("""(\d+)\s*m\b""", RegexOption.IGNORE_CASE)
private val REGEX_METAR_OBS_TIME = Regex("""\b(\d{2})(\d{2})(\d{2})Z\b""")
private val REGEX_METAR_WIND = Regex("""\b(VRB|\d{3})(\d{2,3})(?:G(\d{2,3}))?(KT|MPS)\b""", RegexOption.IGNORE_CASE)
private val REGEX_METAR_QNH_HPA = Regex("""\bQ(\d{4})\b""")
private val REGEX_METAR_QNH_INHG = Regex("""\bA(\d{4})\b""")
private val REGEX_TAF_VALIDITY = Regex("""\b(\d{2})(\d{2})/(\d{2})(\d{2})\b""")
private val REGEX_TAF_CHANGE_GROUP = Regex("""\b(?:PROB[34]0\s+TEMPO|PROB[34]0|BECMG|TEMPO|FM\d{6})\b""", RegexOption.IGNORE_CASE)
private val REGEX_TAF_VIS_4DIGIT = Regex("""(?<!/)\b(\d{4})\b(?!/)""")
private val REGEX_TAF_CLOUD = Regex("""\b(FEW|SCT|BKN|OVC|VV)(\d{3})(CB|TCU)?\b""")
private val REGEX_TAF_FM = Regex("""^FM(\d{2})(\d{2})(\d{2})\b""", RegexOption.IGNORE_CASE)
private val REGEX_TAF_TS = Regex("""\b[+-]?TS\b""")
private val REGEX_TAF_FG = Regex("""\bFG\b""")
private val REGEX_TAF_BR = Regex("""\bBR\b""")
private val REGEX_TAF_SN = Regex("""\b[+-]?SN\b""")
private val REGEX_TAF_RA = Regex("""\b[+-]?RA\b""")

private fun formatIcaoWindToken(segment: String, lang: AppLanguage): String {
    val m = REGEX_METAR_WIND.find(segment) ?: return ""
    val dirRaw = m.groupValues[1].uppercase(Locale.US)
    val spdRaw = m.groupValues[2].toIntOrNull() ?: return ""
    val gustRaw = m.groupValues[3].toIntOrNull()
    val unit = m.groupValues[4].uppercase(Locale.US)
    val spdKt = if (unit == "MPS") kotlin.math.round(spdRaw * 1.94384).toInt() else spdRaw
    val gustKt = gustRaw?.let { if (unit == "MPS") kotlin.math.round(it * 1.94384).toInt() else it }
    if (dirRaw == "000" && spdKt == 0) {
        return if (lang == AppLanguage.EN) "Calm" else "Sakin"
    }
    val speedPart = if (gustKt != null && gustKt > spdKt) "$spdKt/$gustKt kt" else "$spdKt kt"
    return if (dirRaw == "VRB") "VRB $speedPart" else "$dirRaw° $speedPart"
}

private fun summarizeTafSegmentCondition(
    segment: String,
    lang: AppLanguage,
    includeMinorClouds: Boolean
): String {
    val upper = segment.uppercase(Locale.US)
    if (upper.contains("CAVOK")) return "CAVOK"

    val tokens = mutableListOf<String>()
    val visMatch = REGEX_TAF_VIS_4DIGIT.find(upper)
    val visM = visMatch?.groupValues?.get(1)?.toIntOrNull()
    if (visM != null && visM < 9999) {
        val visLabel = when {
            visM < 1000 -> "${visM} m"
            visM % 1000 == 0 -> "${visM / 1000} km"
            else -> {
                val km = visM / 1000.0
                if (lang == AppLanguage.EN) {
                    String.format(Locale.US, "%.1f km", km)
                } else {
                    String.format(MODEL_TR_LOCALE, "%.1f km", km)
                }
            }
        }
        tokens += visLabel
    }

    val wxLabel = when {
        upper.contains("TSRA") || upper.contains("TSGR") || REGEX_TAF_TS.containsMatchIn(upper) ->
            if (lang == AppLanguage.EN) "TS" else "Oraj"
        upper.contains("FZRA") || upper.contains("FZDZ") ->
            if (lang == AppLanguage.EN) "FZRA" else "Donan Yağ."
        upper.contains("BCFG") || upper.contains("MIFG") || upper.contains("PRFG") || REGEX_TAF_FG.containsMatchIn(upper) ->
            if (lang == AppLanguage.EN) "Fog" else "Sis"
        REGEX_TAF_BR.containsMatchIn(upper) ->
            if (lang == AppLanguage.EN) "Mist" else "Pus"
        upper.contains("SHRA") || upper.contains("SHSN") ->
            if (lang == AppLanguage.EN) "Showers" else "Sağanak"
        REGEX_TAF_SN.containsMatchIn(upper) ->
            if (lang == AppLanguage.EN) "Snow" else "Kar"
        REGEX_TAF_RA.containsMatchIn(upper) ->
            if (lang == AppLanguage.EN) "Rain" else "Yağmur"
        else -> ""
    }
    if (wxLabel.isNotEmpty()) tokens += wxLabel

    val clouds = REGEX_TAF_CLOUD.findAll(upper).toList()
    val sigCloud = clouds.firstOrNull { m ->
        val cov = m.groupValues[1]
        val cb = m.groupValues[3]
        cb.isNotEmpty() || cov == "BKN" || cov == "OVC" || cov == "VV"
    } ?: if (includeMinorClouds) clouds.firstOrNull() else null
    if (sigCloud != null) {
        tokens += sigCloud.value
    }

    if (tokens.isEmpty() && includeMinorClouds) {
        when {
            REGEX_TAF_NSW.containsMatchIn(upper) -> tokens += "NSW"
            REGEX_TAF_NSC_SKC.containsMatchIn(upper) -> tokens += "NSC"
            visM == 9999 -> tokens += "≥10 km"
        }
    }

    return tokens.joinToString(" ")
}

private fun extractTafChangeTimeLabel(upperSeg: String): String {
    return REGEX_TAF_VALIDITY.find(upperSeg)?.let { m ->
        val s = (m.groupValues[2].toIntOrNull()?.plus(3)?.rem(24)) ?: return@let ""
        val e = (m.groupValues[4].toIntOrNull()?.plus(3)?.rem(24)) ?: return@let ""
        String.format(Locale.US, "%02d–%02d", s, e)
    } ?: REGEX_TAF_FM.find(upperSeg)?.let { m ->
        val h = (m.groupValues[2].toIntOrNull()?.plus(3)?.rem(24)) ?: return@let ""
        val min = m.groupValues[3].toIntOrNull() ?: 0
        String.format(Locale.US, "%02d:%02d", h, min)
    }.orEmpty()
}

private fun extractTafChangeRemainder(segText: String, upperSeg: String): String {
    val remainderStart = REGEX_TAF_VALIDITY.find(upperSeg)?.range?.last?.plus(1)
        ?: REGEX_TAF_FM.find(upperSeg)?.range?.last?.plus(1)
        ?: 0
    return segText.substring(remainderStart.coerceAtMost(segText.length)).trim()
}

private fun findPrevailingTafWindRawBefore(
    initialSeg: String,
    body: String,
    changeMatches: List<MatchResult>,
    beforeIdx: Int
): String? {
    for (idx in (beforeIdx - 1) downTo 0) {
        val segEnd = changeMatches.getOrNull(idx + 1)?.range?.first ?: body.length
        val segText = body.substring(changeMatches[idx].range.first, segEnd).trim()
        val upper = segText.uppercase(Locale.US)
        if (!upper.startsWith("BECMG") && !upper.startsWith("FM")) continue
        val rem = extractTafChangeRemainder(segText, upper)
        val windMatch = REGEX_METAR_WIND.find(rem)
        if (windMatch != null) return windMatch.value
        if (upper.startsWith("FM")) return null
    }
    return REGEX_METAR_WIND.find(initialSeg)?.value
}

private fun findPrevailingTafWindBefore(
    initialSeg: String,
    body: String,
    changeMatches: List<MatchResult>,
    beforeIdx: Int,
    lang: AppLanguage
): String {
    val rawToken = findPrevailingTafWindRawBefore(initialSeg, body, changeMatches, beforeIdx) ?: return ""
    return formatIcaoWindToken(rawToken, lang)
}

/**
 * Finds the index of the last leading permanent TAF transition (BECMG or FM) that has
 * already completed/taken effect at or before [refMillis]. Returns -1 if none have completed.
 */
private fun findLastCompletedPermanentChangeIndex(
    body: String,
    changeMatches: List<MatchResult>,
    refMillis: Long?
): Int {
    if (refMillis == null || changeMatches.isEmpty()) return -1
    var lastCompletedIdx = -1
    for (idx in changeMatches.indices) {
        val segEnd = changeMatches.getOrNull(idx + 1)?.range?.first ?: body.length
        val segText = body.substring(changeMatches[idx].range.first, segEnd).trim()
        val upper = segText.uppercase(Locale.US)
        when {
            upper.startsWith("BECMG") -> {
                val periodMatch = REGEX_TAF_VALIDITY.find(upper) ?: break
                val endDay = periodMatch.groupValues[3].toIntOrNull() ?: break
                val endHourUtc = periodMatch.groupValues[4].toIntOrNull() ?: break
                val endMillis = resolveUtcDayHourMillis(refMillis, endDay, endHourUtc) ?: break
                if (refMillis >= endMillis) {
                    lastCompletedIdx = idx
                } else {
                    break
                }
            }
            upper.startsWith("FM") -> {
                val fmMatch = REGEX_TAF_FM.find(upper) ?: break
                val fmDay = fmMatch.groupValues[1].toIntOrNull() ?: break
                val fmHourUtc = fmMatch.groupValues[2].toIntOrNull() ?: break
                val fmMinUtc = fmMatch.groupValues[3].toIntOrNull() ?: 0
                val fmMillis = resolveUtcDayHourMillis(refMillis, fmDay, fmHourUtc, fmMinUtc) ?: break
                if (refMillis >= fmMillis) {
                    lastCompletedIdx = idx
                } else {
                    break
                }
            }
            else -> {
                // TEMPO / PROB: only skip past it if its validity window has already completely ended
                val periodMatch = REGEX_TAF_VALIDITY.find(upper) ?: break
                val endDay = periodMatch.groupValues[3].toIntOrNull() ?: break
                val endHourUtc = periodMatch.groupValues[4].toIntOrNull() ?: break
                val endMillis = resolveUtcDayHourMillis(refMillis, endDay, endHourUtc) ?: break
                if (refMillis < endMillis) break
            }
        }
    }
    return lastCompletedIdx
}

private fun formatTafChangeGroup(segText: String, lang: AppLanguage): String {
    val upper = segText.uppercase(Locale.US)
    val prefix = when {
        upper.startsWith("BECMG") -> "→"
        upper.startsWith("PROB30 TEMPO") -> "P30 TEMPO"
        upper.startsWith("PROB40 TEMPO") -> "P40 TEMPO"
        upper.startsWith("PROB30") -> "P30"
        upper.startsWith("PROB40") -> "P40"
        upper.startsWith("TEMPO") -> "TEMPO"
        upper.startsWith("FM") -> "→"
        else -> "→"
    }
    val timeLabel = extractTafChangeTimeLabel(upper)
    val remainder = extractTafChangeRemainder(segText, upper)
    val wind = formatIcaoWindToken(remainder, lang)
    val cond = summarizeTafSegmentCondition(remainder, lang, includeMinorClouds = true)
    val detail = listOf(wind, cond).filter { it.isNotEmpty() }.joinToString(" ")
    if (detail.isEmpty() && timeLabel.isEmpty()) return ""
    return listOf(prefix, timeLabel, detail).filter { it.isNotEmpty() }.joinToString(" ")
}

private val REGEX_TAF_NSW = Regex("""\bNSW\b""")
private val REGEX_TAF_NSC_SKC = Regex("""\b(?:NSC|SKC|CLR|NCD)\b""")
private val REGEX_TAF_SEVERE_WX = Regex(
    """\b(?:[+-]?(?:VC)?(?:TS\w*|FZ(?:RA|DZ)|SH(?:GR|GS|SN)|GR|GS|SQ|FC|DS|SS|BLSN|BLDU|BLSA)|\+?(?:SN|SG|PL))\b"""
)
private val REGEX_TAF_MODERATE_WX = Regex(
    """\b(?:[+-]?(?:VC)?(?:(?:MI|BC|PR)?FG|BR|SHRA|RA|DZ|HZ|FU|DU|SA)|-SN)\b"""
)

private fun evaluateTafSegmentRisk(segment: String): RiskLevel {
    val upper = segment.uppercase(Locale.US)
    val windMatch = REGEX_METAR_WIND.find(upper)
    val unit = windMatch?.groupValues?.get(4)?.uppercase(Locale.US) ?: "KT"
    val rawSpd = windMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0
    val rawGust = windMatch?.groupValues?.get(3)?.toIntOrNull() ?: 0
    val spdKt = if (unit == "MPS") kotlin.math.round(rawSpd * 1.94384).toInt() else rawSpd
    val gustKt = if (unit == "MPS") kotlin.math.round(rawGust * 1.94384).toInt() else rawGust
    val visM = REGEX_TAF_VIS_4DIGIT.find(upper)?.groupValues?.get(1)?.toIntOrNull()
    val cloudMatches = REGEX_TAF_CLOUD.findAll(upper).toList()
    val hasCb = cloudMatches.any { it.groupValues[3] == "CB" }
    val hasTcu = cloudMatches.any { it.groupValues[3] == "TCU" }
    val hasSevereWx = hasCb || REGEX_TAF_SEVERE_WX.containsMatchIn(upper)
    val hasModerateWx = hasTcu || REGEX_TAF_MODERATE_WX.containsMatchIn(upper)
    val lowCeiling = cloudMatches.any { m ->
        val cov = m.groupValues[1]
        val hgt = m.groupValues[2].toIntOrNull() ?: 999
        (cov == "BKN" || cov == "OVC" || cov == "VV") && hgt <= 10
    }
    return when {
        hasSevereWx || gustKt >= 25 || spdKt >= 20 || (visM != null && visM < 1500) -> RiskLevel.HIGH
        hasModerateWx || lowCeiling || gustKt >= 18 || spdKt >= 15 || (visM != null && visM < 5000) -> RiskLevel.MODERATE
        else -> RiskLevel.LOW
    }
}

private fun resolveUtcDayHourMillis(
    refMillis: Long,
    utcDay: Int,
    utcHour: Int,
    utcMinute: Int = 0
): Long? {
    val cal = java.util.Calendar.getInstance(TZ_UTC).apply {
        timeInMillis = refMillis
        set(java.util.Calendar.DAY_OF_MONTH, utcDay.coerceIn(1, getActualMaximum(java.util.Calendar.DAY_OF_MONTH)))
        if (utcHour == 24) {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            add(java.util.Calendar.DAY_OF_MONTH, 1)
        } else {
            set(java.util.Calendar.HOUR_OF_DAY, utcHour.coerceIn(0, 23))
            set(java.util.Calendar.MINUTE, utcMinute.coerceIn(0, 59))
        }
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }
    // Month rollover forward (e.g. ref is 31st and TAF end is 01st next month)
    if (cal.timeInMillis < refMillis - 15L * 86_400_000L) {
        cal.add(java.util.Calendar.MONTH, 1)
        cal.set(java.util.Calendar.DAY_OF_MONTH, utcDay.coerceIn(1, cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)))
        if (utcHour == 24) cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
    } else if (cal.timeInMillis > refMillis + 15L * 86_400_000L) {
        cal.add(java.util.Calendar.MONTH, -1)
        cal.set(java.util.Calendar.DAY_OF_MONTH, utcDay.coerceIn(1, cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)))
        if (utcHour == 24) cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
    }
    return cal.timeInMillis
}

internal fun selectThreeHourWindowSlice(
    hours: List<HourlyCloudProfile>,
    validityWindow: String
): List<HourlyCloudProfile> {
    if (hours.isEmpty()) return emptyList()
    val match = REGEX_WINDOW_HOURS.find(validityWindow)
    if (match != null) {
        val startH = match.groupValues[1].padStart(5, '0')
        val endH = match.groupValues[2].padStart(5, '0')
        val startIdx = hours.indexOfFirst { it.shortHour.padStart(5, '0') == startH }
        val endIdx = hours.indexOfFirst { it.shortHour.padStart(5, '0') == endH }
        if (startIdx >= 0 && endIdx >= startIdx) {
            return hours.subList(startIdx, endIdx + 1)
        }
    }
    return hours.take(4)
}

internal fun parseTrtTimestampMillis(raw: String): Long? {
    val cal = java.util.Calendar.getInstance(TZ_TRT).apply { isLenient = false }
    REGEX_DMY_TS.find(raw)?.let { m ->
        return runCatching {
            cal.clear()
            cal.set(
                m.groupValues[3].toInt(),
                m.groupValues[2].toInt() - 1,
                m.groupValues[1].toInt(),
                m.groupValues[4].toInt(),
                m.groupValues[5].toInt(),
                0
            )
            cal.timeInMillis
        }.getOrNull()
    }
    REGEX_ISO_TS.find(raw)?.let { m ->
        return runCatching {
            cal.clear()
            cal.set(
                m.groupValues[1].toInt(),
                m.groupValues[2].toInt() - 1,
                m.groupValues[3].toInt(),
                m.groupValues[4].toInt(),
                m.groupValues[5].toInt(),
                0
            )
            cal.timeInMillis
        }.getOrNull()
    }
    return null
}
