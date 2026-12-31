package com.example.data.parser

import com.example.data.model.AltitudeLayer
import com.example.data.model.CloudBand
import com.example.data.model.CloudTypeReference
import com.example.data.model.CriticalAlertRow
import com.example.data.model.DataSourceType
import com.example.data.model.EvaluationRule
import com.example.data.model.FlightSuitability
import com.example.data.model.HourlyCloudProfile
import com.example.data.model.KesanWeatherReport
import com.example.data.model.ModelReliability
import com.example.data.model.NearbyMetarReport
import com.example.data.model.RiskLevel
import com.example.data.model.TechnicalNote
import com.example.data.model.TenHourBandSummary
import java.util.Locale

class SheetParseException(message: String) : Exception(message)

object KesanSheetParser {

    private val REGEX_DATE_TIME = Regex("""\d{2}[./-]\d{2}[./-]\d{4}\s+\d{2}:\d{2}(?:\s*TS[İI])?""")
    private val REGEX_ISO_DATE_TIME = Regex("""\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}(?:\s*TS[İI])?""")
    private val REGEX_META_SPLIT = Regex("""[•|·]""")
    private val REGEX_PARENS = Regex("""\(([^)]+)\)""")
    private val REGEX_ZERO_C = Regex("""^0\s*°?\s*C""", RegexOption.IGNORE_CASE)
    private val REGEX_PLUS_FOUR_C = Regex("""^\+?\s*4\s*°?\s*C""", RegexOption.IGNORE_CASE)
    private val REGEX_WIND_DIR = Regex("""(\d+)\s*°""")
    private val REGEX_WIND_SPEED = Regex("""°\s*([\d,\.]+)\s*kt""")
    private val REGEX_WIND_GUST = Regex("""Hamle\s*([\d,\.]+)\s*kt""", RegexOption.IGNORE_CASE)
    private val REGEX_SUSTAINED_YK = Regex("""Sürekli\s*Y/K:\s*([\d,\.]+)\s*/\s*([\d,\.]+)""", RegexOption.IGNORE_CASE)
    private val REGEX_GUST_YK = Regex("""Hamle\s*Y/K:\s*([\d,\.]+)\s*/\s*([\d,\.]+)""", RegexOption.IGNORE_CASE)
    private val REGEX_BAND_RANGE = Regex("""([\d\.]+)\s*[–\-]\s*([\d\.]+)""")
    private val REGEX_TIMESTAMP_ROW = Regex("""^\d{1,2}:\d{2}""")
    private val REGEX_ALT_FEET = Regex("""([\d\.]+)\s*ft""", RegexOption.IGNORE_CASE)
    private val REGEX_CELL_REF = Regex("""[A-Z]\$?(?:\d+|\{r\}):[A-Z]\$?\d+'d[ae]""", RegexOption.IGNORE_CASE)
    private val REGEX_CARD_REF = Regex("""\s*\(üst kart [A-Z]+\d+\)""", RegexOption.IGNORE_CASE)
    private val REGEX_MULTI_SPACE = Regex("""\s{2,}""")
    private val REGEX_PROFILE_SPAN_S = Regex("""\((\d{1,2})\s*S\b""", RegexOption.IGNORE_CASE)
    private val REGEX_SIDE_TITLE_HOURS = Regex("""\b(\d{1,2})\s+SAATL[İI]K""", RegexOption.IGNORE_CASE)

    fun parse(
        csvContent: String,
        sourceType: DataSourceType = DataSourceType.BUNDLED_SNAPSHOT,
        sourceLabel: String = sourceType.label,
        syncedAtDisplay: String = ""
    ): KesanWeatherReport {
        val cleaned = csvContent.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            throw SheetParseException("E-tablo içeriği boş.")
        }
        val lowerPrefix = cleaned.take(500).lowercase(Locale.ROOT)
        if (lowerPrefix.contains("<!doctype html") || lowerPrefix.contains("<html")) {
            throw SheetParseException(
                "E-tablo HTML döndürdü. Google E-Tablo paylaşım ayarının \"Bağlantıya sahip herkes görüntüleyebilir\" olduğundan emin olun."
            )
        }

        val rows = parseCsvRows(cleaned)
        if (rows.size < 10) {
            throw SheetParseException("E-tablo beklenen Keşan Meteoroloji formatında değil.")
        }

        // Locate title & metadata row dynamically
        val titleIdx = findRowIndex(rows) { row ->
            row.any { it.contains("KEŞAN HAVAALANI", ignoreCase = true) && it.contains("METEOROLOJ", ignoreCase = true) }
        }
        val title = if (titleIdx >= 0) {
            firstNonEmpty(rows[titleIdx])
        } else {
            "KEŞAN HAVAALANI METEOROLOJİ ANALİZİ VE HARMANLANMIŞ TAHMİN PANELİ"
        }

        val metaIdx = findRowIndex(rows, startIndex = (titleIdx + 1).coerceAtLeast(0)) { row ->
            val isKpiOrSectionHeader = row.any {
                it.contains("GÜNLÜK QNH", ignoreCase = true) ||
                    it.contains("İRTİFA BAZLI", ignoreCase = true)
            }
            !isKpiOrSectionHeader && row.any { cell ->
                cell.contains("Güncelleme", ignoreCase = true) ||
                    cell.contains("Pencere", ignoreCase = true) ||
                    cell.contains("Model Ayrışması", ignoreCase = true) ||
                    REGEX_DATE_TIME.containsMatchIn(cell) ||
                    REGEX_ISO_DATE_TIME.containsMatchIn(cell)
            }
        }
        val metaRaw = if (metaIdx >= 0) {
            rows[metaIdx].map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
        } else {
            ""
        }
        val metaParts = metaRaw
            .split(REGEX_META_SPLIT)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val stationSegment = metaParts.firstOrNull().orEmpty()
        val coordinates = REGEX_PARENS.find(stationSegment)?.groupValues?.getOrNull(1)
            ?.substringBefore("—")
            ?.substringBefore("–")
            ?.trim()
            ?.ifEmpty { null }
            ?: "40.787556, 26.606903"
        val stationName = stationSegment.substringBefore("(").trim().ifEmpty { "Keşan Havaalanı" }

        val lastUpdatedFromLabel = metaParts
            .firstOrNull { it.contains("Güncelleme", ignoreCase = true) }
            ?.substringAfter(":", "")
            ?.trim()
            ?.ifEmpty { null }
        val lastUpdatedFromDate = metaParts.firstNotNullOfOrNull { part ->
            REGEX_DATE_TIME.find(part)?.value?.trim() ?: REGEX_ISO_DATE_TIME.find(part)?.value?.trim()
        }
        val lastUpdated = lastUpdatedFromLabel
            ?: lastUpdatedFromDate
            ?: syncedAtDisplay.trim().ifEmpty { "Bilinmiyor" }

        val validityWindow = metaParts
            .firstOrNull { it.contains("Pencere", ignoreCase = true) && it.contains(":") }
            ?.substringAfter(":")?.trim()?.ifEmpty { null }
            ?: metaParts
                .firstOrNull { it.contains("Pencere", ignoreCase = true) }
                ?.substringAfter(":", "")?.trim()?.ifEmpty { null }
            ?: "—"
        val divergenceRaw = metaParts
            .firstOrNull { it.contains("Model Ayrışması", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
            ?: "Düşük"
        val divergenceLabel = divergenceRaw.substringBefore("(").trim().ifEmpty { "Düşük" }
        val divergenceDetail = REGEX_PARENS.find(divergenceRaw)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val divergenceRisk = RiskLevel.fromTurkish(divergenceLabel)
        val profileSpanFromSubtitle = metaParts
            .firstOrNull { it.contains("Profil", ignoreCase = true) }
            ?.let { REGEX_PROFILE_SPAN_S.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }

        // KPI header & value row (resilient to blank spacer rows and renamed risk header)
        val kpiHeaderIdx = findRowIndex(rows) { row ->
            row.any { it.contains("GÜNLÜK QNH", ignoreCase = true) || it.contains("GENEL UÇUŞ ELVERİŞLİLİĞİ", ignoreCase = true) }
        }
        val kpiHeadersRow = if (kpiHeaderIdx >= 0) rows[kpiHeaderIdx] else emptyList()
        val kpiValueIdx = if (kpiHeaderIdx >= 0) {
            findRowIndex(rows, startIndex = kpiHeaderIdx + 1) { row ->
                row.any { it.trim().isNotEmpty() }
            }.takeIf { it in (kpiHeaderIdx + 1)..(kpiHeaderIdx + 3) } ?: -1
        } else {
            -1
        }
        val kpiValuesRow = if (kpiValueIdx >= 0) rows[kpiValueIdx] else emptyList()

        val qnhCol = findColIndex(kpiHeadersRow) { it.contains("QNH", ignoreCase = true) }
        val suitCol = findColIndex(kpiHeadersRow) { it.contains("UÇUŞ ELVERİŞLİLİĞİ", ignoreCase = true) }
        val threeHourRiskCol = findColIndex(kpiHeadersRow) {
            it.contains("RİSK", ignoreCase = true) && it.contains("3 SAAT", ignoreCase = true)
        }
        val riskCol = findColIndex(kpiHeadersRow) {
            !it.contains("3 SAAT", ignoreCase = true) && (
                it.contains("METEOROLOJİK RİSK", ignoreCase = true) ||
                    it.contains("BULUT", ignoreCase = true) ||
                    it.contains("RİSK", ignoreCase = true)
                )
        }.let { found ->
            if (found >= 0) found else findColIndex(kpiHeadersRow) {
                it.contains("METEOROLOJİK RİSK", ignoreCase = true) || it.contains("RİSK", ignoreCase = true)
            }
        }
        val windCol = findColIndex(kpiHeadersRow) {
            it.contains("YER RÜZGARI", ignoreCase = true) || it.contains("YER RÜZGÂRI", ignoreCase = true)
        }
        val reliableCol = findColIndex(kpiHeadersRow) { it.contains("GÜVENİLİR", ignoreCase = true) }
        val freezingCol = findColIndex(kpiHeadersRow) { it.contains("DONMA", ignoreCase = true) }
        val sunCol = findColIndex(kpiHeadersRow) {
            it.contains("GÜN DOĞUMU", ignoreCase = true) || it.contains("BATIMI", ignoreCase = true)
        }

        val dailyQnhRaw = kpiValuesRow.cell(qnhCol).ifEmpty { "1013 hPa" }
        val dailyQnhHpa = parseTurkishDouble(dailyQnhRaw.replace("hPa", "", ignoreCase = true))
            ?.let { kotlin.math.round(it).toInt() }
            ?: 1013

        val generalSuitLabel = if (suitCol >= 0) kpiHeadersRow.cell(suitCol).ifEmpty { "GENEL UÇUŞ ELVERİŞLİLİĞİ" } else "GENEL UÇUŞ ELVERİŞLİLİĞİ"
        val generalSuitRaw = kpiValuesRow.cell(suitCol).ifEmpty { "Uygun" }
        val generalSuit = FlightSuitability.fromTurkish(generalSuitRaw)

        val meteoRiskHeader = kpiHeadersRow.cell(riskCol).ifEmpty { "METEOROLOJİK RİSK" }
        val meteoRiskRaw = kpiValuesRow.cell(riskCol).ifEmpty { "Düşük Risk" }
        val meteoRisk = RiskLevel.fromTurkish(meteoRiskRaw)

        val threeHourRiskHeader = if (threeHourRiskCol >= 0) {
            kpiHeadersRow.cell(threeHourRiskCol).ifEmpty { "METEOROLOJİK RİSK (3 SAAT)" }
        } else {
            "METEOROLOJİK RİSK (3 SAAT)"
        }
        val threeHourRiskRawFromSheet = if (threeHourRiskCol >= 0) kpiValuesRow.cell(threeHourRiskCol) else ""
        val threeHourRiskFromSheet = threeHourRiskRawFromSheet
            .takeIf { it.isNotBlank() }
            ?.let(RiskLevel::fromTurkish)
            ?.takeIf { it != RiskLevel.UNKNOWN }

        val surfaceWindCell = kpiValuesRow.cell(windCol)
        val surfaceWindLines = surfaceWindCell.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val surfaceWindSummary = surfaceWindLines.getOrNull(0).orEmpty().ifEmpty { "—" }
        val surfaceWindComponents = surfaceWindLines.getOrNull(1).orEmpty()

        val reliableCell = kpiValuesRow.cell(reliableCol)
        val reliableLines = reliableCell.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val mostReliableGeneral = reliableLines
            .firstOrNull { it.startsWith("Genel", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
            ?: reliableLines.getOrNull(0).orEmpty()
        val mostReliableSurface = reliableLines
            .firstOrNull { it.startsWith("Yer", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
            ?: reliableLines.getOrNull(1).orEmpty()

        val freezingCell = if (freezingCol >= 0) kpiValuesRow.cell(freezingCol) else ""
        val freezingLines = freezingCell.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val zeroLine = freezingLines.firstOrNull { REGEX_ZERO_C.containsMatchIn(it) }
        val plusFourLine = freezingLines.firstOrNull { REGEX_PLUS_FOUR_C.containsMatchIn(it) }
        val freezingLevelRaw = when {
            zeroLine != null -> zeroLine.substringAfter(":", zeroLine).trim()
            freezingLines.size == 1 && plusFourLine == null -> freezingLines.first()
            else -> ""
        }
        val plusFourLevelRaw = plusFourLine?.substringAfter(":", plusFourLine)?.trim().orEmpty()
        val freezingLevelFt = parseTurkishInt(freezingLevelRaw.replace("~", "").replace("≈", ""))
        val plusFourLevelFt = parseTurkishInt(plusFourLevelRaw.replace("~", "").replace("≈", ""))

        val sunCell = if (sunCol >= 0) kpiValuesRow.cell(sunCol) else ""
        val sunLines = sunCell.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val sunriseRaw = sunLines.firstOrNull { it.contains("Doğum", ignoreCase = true) }
            ?.substringAfter(":", "")?.trim().orEmpty()
        val sunsetRaw = sunLines.firstOrNull { it.contains("Batım", ignoreCase = true) }
            ?.substringAfter(":", "")?.trim().orEmpty()

        // Section 1: Altitude Profile (dynamically locates header and resolves every column by header name)
        val altTitleIdx = findRowIndex(rows) { row ->
            row.any { it.contains("İRTİFA BAZLI HARMANLANMIŞ", ignoreCase = true) }
        }
        val altSubtitle = if (altTitleIdx >= 0) firstNonEmpty(rows[altTitleIdx]) else ""
        val profileSpanFromSideTitle = if (altTitleIdx >= 0) {
            rows[altTitleIdx].firstNotNullOfOrNull { cell ->
                REGEX_SIDE_TITLE_HOURS.find(cell)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
        } else {
            null
        }
        val profileSpanHoursFromSheet = profileSpanFromSubtitle ?: profileSpanFromSideTitle
        val altHeaderIdx = findRowIndex(rows, startIndex = (altTitleIdx + 1).coerceAtLeast(0)) { row ->
            row.any { it.contains("Basınç", ignoreCase = true) || it.contains("QNH", ignoreCase = true) } &&
                row.any {
                    it.contains("Rüzgar Yönü", ignoreCase = true) ||
                        it.contains("Rüzgâr Yönü", ignoreCase = true) ||
                        it.contains("Rüzgar Hızı", ignoreCase = true) ||
                        it.contains("Rüzgâr Hızı", ignoreCase = true)
                }
        }
        val altitudeLayers = parseAltitudeLayers(rows, altHeaderIdx)
        val tenHourBandSummaries = parseTenHourBandSummaries(rows, altHeaderIdx)
        val nearbyMetars = parseNearbyMetars(rows, startIndex = altHeaderIdx.coerceAtLeast(0))

        // Parse wind numbers from surface card or fallback to surface altitude layer
        val parsedWindDir = REGEX_WIND_DIR.find(surfaceWindSummary)?.groupValues?.get(1)?.toIntOrNull()
            ?: altitudeLayers.firstOrNull()?.windDirectionDeg ?: 0
        val parsedWindSpeed = REGEX_WIND_SPEED.find(surfaceWindSummary)?.groupValues?.get(1)
            ?.let(::parseTurkishDouble) ?: altitudeLayers.firstOrNull()?.windSpeedKt ?: 0.0
        val parsedWindGust = REGEX_WIND_GUST
            .find(surfaceWindSummary)?.groupValues?.get(1)?.let(::parseTurkishDouble)
            ?: altitudeLayers.firstOrNull()?.windGustKt ?: parsedWindSpeed

        val sustainedYK = REGEX_SUSTAINED_YK.find(surfaceWindComponents)
        val gustYK = REGEX_GUST_YK.find(surfaceWindComponents)

        val sustainedCross = sustainedYK?.groupValues?.get(1)?.let(::parseTurkishDouble) ?: 0.0
        val sustainedHead = sustainedYK?.groupValues?.get(2)?.let(::parseTurkishDouble) ?: 0.0
        val gustCross = gustYK?.groupValues?.get(1)?.let(::parseTurkishDouble) ?: 0.0
        val gustHead = gustYK?.groupValues?.get(2)?.let(::parseTurkishDouble) ?: 0.0

        // Section 2: Hourly Multi-Layer Cloud Profile
        val hourlyTitleIdx = findRowIndex(rows) { row ->
            row.any { it.contains("SAATLİK ÇOK KATMANLI BULUT", ignoreCase = true) }
        }
        val hourlyHeaderIdx = findRowIndex(rows, startIndex = (hourlyTitleIdx + 1).coerceAtLeast(0)) { row ->
            row.any { it.contains("1. Katman Taban", ignoreCase = true) }
        }
        val hourlyCloudProfile = parseHourlyCloudProfile(rows, hourlyHeaderIdx)

        // Section 3: Hourly Critical Attention Summary (handles blank reserved rows and dynamic cap)
        val alertsTitleIdx = findRowIndex(rows) { row ->
            row.any { it.contains("DİNAMİK DİKKAT", ignoreCase = true) }
        }
        val alertsHeaderIdx = findRowIndex(rows, startIndex = (alertsTitleIdx + 1).coerceAtLeast(0)) { row ->
            row.any { it.contains("İrtifa Seviyesi", ignoreCase = true) }
        }
        val (criticalAlerts, alertsNote) = parseCriticalAlerts(rows, alertsHeaderIdx)

        // Section 4: Active Source Reliability
        val modelTitleIdx = findRowIndex(rows) { row ->
            row.any { it.contains("AKTİF KAYNAK GÜVENİLİRLİK", ignoreCase = true) }
        }
        val modelHeaderIdx = findRowIndex(rows, startIndex = (modelTitleIdx + 1).coerceAtLeast(0)) { row ->
            row.any { it.equals("Model", ignoreCase = true) } &&
                row.any { it.contains("Genel Güvenilirlik", ignoreCase = true) }
        }
        val modelReliabilities = parseModelReliabilities(rows, modelHeaderIdx)

        // Section 5: Reference & Thresholds
        val refTitleIdx = findRowIndex(rows) { row ->
            row.any { it.contains("REFERANS VE DEĞERLENDİRME EŞİKLERİ", ignoreCase = true) }
        }
        val refHeaderIdx = findRowIndex(rows, startIndex = (refTitleIdx + 1).coerceAtLeast(0)) { row ->
            row.any { it.equals("Bulut Tipi", ignoreCase = true) }
        }
        val (cloudRefs, evalRules, techNotes) = parseReferenceSection(rows, refHeaderIdx)

        if (altitudeLayers.isEmpty() && hourlyCloudProfile.isEmpty()) {
            throw SheetParseException("E-tabloda geçerli Keşan meteoroloji verisi bulunamadı.")
        }

        return KesanWeatherReport(
            title = title,
            stationName = stationName,
            coordinates = coordinates,
            lastUpdated = lastUpdated,
            validityWindow = validityWindow,
            modelDivergenceLabel = divergenceLabel,
            modelDivergenceDetail = divergenceDetail,
            modelDivergenceRisk = divergenceRisk,
            dailyQnhHpa = dailyQnhHpa,
            dailyQnhRaw = dailyQnhRaw,
            generalSuitabilityLabel = generalSuitLabel,
            generalSuitabilityRaw = generalSuitRaw,
            generalSuitability = generalSuit,
            meteorologicalRiskLabel = meteoRiskHeader,
            meteorologicalRiskRaw = meteoRiskRaw,
            meteorologicalRisk = meteoRisk,
            threeHourRiskLabel = threeHourRiskHeader,
            threeHourRiskRawFromSheet = threeHourRiskRawFromSheet,
            threeHourRiskFromSheet = threeHourRiskFromSheet,
            surfaceWindSummary = surfaceWindSummary,
            surfaceWindComponents = surfaceWindComponents,
            surfaceWindDirectionDeg = parsedWindDir,
            surfaceWindSpeedKt = parsedWindSpeed,
            surfaceWindGustKt = parsedWindGust,
            sustainedCrosswindKt = sustainedCross,
            sustainedHeadwindKt = sustainedHead,
            gustCrosswindKt = gustCross,
            gustHeadwindKt = gustHead,
            mostReliableGeneral = mostReliableGeneral,
            mostReliableSurface = mostReliableSurface,
            freezingLevelRaw = freezingLevelRaw,
            freezingLevelFt = freezingLevelFt,
            plusFourLevelRaw = plusFourLevelRaw,
            plusFourLevelFt = plusFourLevelFt,
            sunriseRaw = sunriseRaw,
            sunsetRaw = sunsetRaw,
            profileSpanHoursFromSheet = profileSpanHoursFromSheet,
            altitudeProfileSubtitle = altSubtitle,
            altitudeLayers = altitudeLayers,
            tenHourBandSummaries = tenHourBandSummaries,
            nearbyMetars = nearbyMetars,
            hourlyCloudProfile = hourlyCloudProfile,
            criticalAlerts = criticalAlerts,
            criticalAlertsSummaryNote = alertsNote,
            modelReliabilities = modelReliabilities,
            cloudTypeReferences = cloudRefs,
            evaluationRules = evalRules,
            technicalNotes = techNotes,
            sourceType = sourceType,
            sourceLabel = sourceLabel,
            syncedAtDisplay = syncedAtDisplay
        )
    }

    private fun parseAltitudeLayers(rows: List<List<String>>, headerIdx: Int): List<AltitudeLayer> {
        if (headerIdx < 0) return emptyList()
        val fullHeader = rows[headerIdx]
        // Isolate Section 1 columns from any right-hand side panel (e.g. 10-Hour Band Summary starting at "İrtifa Bandı")
        val sidePanelStartCol = findColIndex(fullHeader) { it.contains("İrtifa Bandı", ignoreCase = true) }
        val header = if (sidePanelStartCol > 0) fullHeader.take(sidePanelStartCol) else fullHeader
        val altCol = resolveCol(header, fallback = 1) { it.contains("İrtifa", ignoreCase = true) }
        val pressureCol = resolveCol(header, fallback = altCol + 1) {
            it.contains("Basınç", ignoreCase = true) || it.contains("QNH", ignoreCase = true)
        }
        val cloudPctCol = resolveCol(header, fallback = altCol + 2) { it.contains("Bulut Kapal", ignoreCase = true) || it.contains("Bulut (%", ignoreCase = true) }
        val baseCeilCol = resolveCol(header, fallback = altCol + 3) { it.contains("Taban", ignoreCase = true) }
        val cloudTypeCol = resolveCol(header, fallback = altCol + 4) { it.contains("Bulut Tipi", ignoreCase = true) }
        val cloudRiskCol = resolveCol(header, fallback = altCol + 5) { it.contains("Riskli Bulut", ignoreCase = true) || it.contains("Bulut Risk", ignoreCase = true) }
        val windDirCol = resolveCol(header, fallback = altCol + 6) { it.contains("Rüzgar Yön", ignoreCase = true) || it.contains("Rüzgâr Yön", ignoreCase = true) }
        val windSpeedCol = resolveCol(header, fallback = altCol + 7) { it.contains("Rüzgar Hız", ignoreCase = true) || it.contains("Rüzgâr Hız", ignoreCase = true) || it.contains("Sürekli", ignoreCase = true) }
        val windGustCol = resolveCol(header, fallback = altCol + 8) { it.contains("Hamle", ignoreCase = true) }
        val tempCol = resolveCol(header, fallback = altCol + 9) { it.contains("Sıcaklık", ignoreCase = true) }
        val humidityCol = resolveCol(header, fallback = altCol + 10) { it.contains("Nem", ignoreCase = true) }
        val turbCol = resolveCol(header, fallback = altCol + 11) { it.contains("Türbülans", ignoreCase = true) }
        val icingCol = resolveCol(header, fallback = altCol + 12) { it.contains("Buzlanma", ignoreCase = true) }
        val precipCol = resolveCol(header, fallback = altCol + 13) { it.contains("Yağış", ignoreCase = true) }
        val suitCol = resolveCol(header, fallback = altCol + 14) { it.contains("Uçuş", ignoreCase = true) }

        val result = mutableListOf<AltitudeLayer>()
        for (i in (headerIdx + 1) until rows.size) {
            val row = rows[i]
            val altLabel = row.cell(altCol)
            if (altLabel.isEmpty()) {
                if (result.isNotEmpty()) break else continue
            }
            if (altLabel.contains("SAATLİK", ignoreCase = true) ||
                altLabel.contains("DİNAMİK DİKKAT", ignoreCase = true)
            ) {
                break
            }

            val pressure = parseTurkishDouble(row.cell(pressureCol))?.let { kotlin.math.round(it).toInt() }
            val windSpeedParsed = parseTurkishDouble(row.cell(windSpeedCol))
            val tempParsed = parseTurkishDouble(row.cell(tempCol))
            if (pressure == null && windSpeedParsed == null && tempParsed == null) continue

            val cloudPct = parseTurkishInt(row.cell(cloudPctCol)) ?: 0
            val baseCeilRaw = row.cell(baseCeilCol)
            val (baseFt, ceilFt) = parseBaseCeiling(baseCeilRaw)
            val cloudType = row.cell(cloudTypeCol)
            val cloudRiskRaw = row.cell(cloudRiskCol)
            val windDir = parseTurkishInt(row.cell(windDirCol)) ?: 0
            val windSpeed = windSpeedParsed ?: 0.0
            val windGust = parseTurkishDouble(row.cell(windGustCol))
            val tempC = tempParsed ?: 0.0
            val humidity = parseTurkishInt(row.cell(humidityCol)) ?: 0
            val turbRaw = row.cell(turbCol)
            val icingRaw = row.cell(icingCol)
            val precipRaw = row.cell(precipCol)
            val suitRaw = row.cell(suitCol)

            val altFeet = parseAltitudeFeet(altLabel)
            val isQne = altLabel.contains("QNE", ignoreCase = true)
            val shortLabel = when {
                altLabel.startsWith("Yer", ignoreCase = true) -> "Yer"
                else -> altLabel.substringBefore("ft", altLabel).trim() + " ft"
            }

            result += AltitudeLayer(
                altitudeLabel = altLabel,
                shortLabel = shortLabel,
                altitudeFeet = altFeet,
                isQne = isQne,
                pressureHpa = pressure,
                cloudCoveragePct = cloudPct,
                cloudBaseCeilingRaw = baseCeilRaw,
                cloudBaseFt = baseFt,
                cloudCeilingFt = ceilFt,
                cloudType = cloudType,
                cloudRiskRaw = cloudRiskRaw,
                cloudRisk = RiskLevel.fromTurkish(cloudRiskRaw),
                windDirectionDeg = windDir,
                windSpeedKt = windSpeed,
                windGustKt = windGust,
                temperatureC = tempC,
                humidityPct = humidity,
                turbulenceRaw = turbRaw,
                turbulenceRisk = RiskLevel.fromTurkish(turbRaw),
                icingRaw = icingRaw,
                icingRisk = RiskLevel.fromTurkish(icingRaw),
                precipitationRaw = precipRaw,
                suitabilityRaw = suitRaw,
                suitability = FlightSuitability.fromTurkish(suitRaw)
            )
        }
        return result
    }

    private fun parseTenHourBandSummaries(rows: List<List<String>>, altHeaderIdx: Int): List<TenHourBandSummary> {
        if (altHeaderIdx < 0) return emptyList()
        val header = rows[altHeaderIdx]
        val bandCol = findColIndex(header) { it.contains("İrtifa Bandı", ignoreCase = true) }
        if (bandCol < 0) return emptyList()

        fun resolveSideCol(fallbackOffset: Int, predicate: (String) -> Boolean): Int {
            for (c in bandCol until header.size) {
                if (predicate(header[c].trim())) return c
            }
            return bandCol + fallbackOffset
        }

        val windCol = resolveSideCol(1) {
            (it.contains("Rüzgâr", ignoreCase = true) || it.contains("Rüzgar", ignoreCase = true)) &&
                !it.contains("Pik", ignoreCase = true)
        }
        val gustCol = resolveSideCol(2) { it.contains("Hamle", ignoreCase = true) }
        val tempCol = resolveSideCol(3) {
            it.contains("Sıcaklık", ignoreCase = true) && !it.contains("Hissedilen", ignoreCase = true)
        }
        val feelsCol = resolveSideCol(4) { it.contains("Hissedilen", ignoreCase = true) }
        val peakCol = resolveSideCol(5) { it.contains("Pik", ignoreCase = true) }
        val cloudCol = (bandCol + 1 until header.size).firstOrNull { c ->
            header[c].trim().contains("Maks. Bulut", ignoreCase = true)
        } ?: (bandCol + 1 until header.size).firstOrNull { c ->
            header[c].trim().contains("Bulut", ignoreCase = true)
        } ?: -1
        val suitCol = (bandCol + 1 until header.size).firstOrNull { c ->
            val h = header[c].trim()
            h.contains("En Kötü Durum", ignoreCase = true) ||
                h.contains("Durum", ignoreCase = true) ||
                h.contains("Elveriş", ignoreCase = true)
        } ?: -1

        val result = mutableListOf<TenHourBandSummary>()
        for (i in (altHeaderIdx + 1) until rows.size) {
            val row = rows[i]
            val bandLabel = row.cell(bandCol)
            if (bandLabel.isEmpty()) {
                if (result.isNotEmpty()) break else continue
            }
            if (bandLabel.startsWith("Kaynak", ignoreCase = true) ||
                bandLabel.contains("CANLI GÖRÜŞ", ignoreCase = true) ||
                bandLabel.contains("HAM METAR", ignoreCase = true) ||
                bandLabel.contains("SAATLİK", ignoreCase = true)
            ) {
                break
            }

            val (avgWind, maxWind) = parseSlashPair(row.cell(windCol)) ?: continue
            val maxGust = parseTurkishDouble(row.cell(gustCol)) ?: maxWind
            val (minTemp, maxTemp) = parseSlashPair(row.cell(tempCol)) ?: continue
            val feelsPair = parseSlashPair(row.cell(feelsCol))
            val peakDetail = row.cell(peakCol)
            val maxCloudPct = if (cloudCol >= 0) parseTurkishInt(row.cell(cloudCol)) else null
            val worstSuit = if (suitCol >= 0) {
                row.cell(suitCol)
                    .takeIf { it.isNotBlank() }
                    ?.let(FlightSuitability::fromTurkish)
                    ?.takeIf { it != FlightSuitability.UNKNOWN }
            } else {
                null
            }

            result += TenHourBandSummary(
                bandLabel = bandLabel,
                avgWindKt = avgWind,
                maxWindKt = maxWind,
                maxGustKt = maxGust,
                minTempC = minTemp,
                maxTempC = maxTemp,
                minFeelsLikeC = feelsPair?.first,
                maxFeelsLikeC = feelsPair?.second,
                peakWindDetail = peakDetail,
                maxCloudCoveragePct = maxCloudPct,
                worstSuitability = worstSuit
            )
        }
        return result
    }

    private fun parseNearbyMetars(rows: List<List<String>>, startIndex: Int): List<NearbyMetarReport> {
        val headerIdx = findRowIndex(rows, startIndex = startIndex) { row ->
            row.any {
                it.contains("CANLI GÖRÜŞ", ignoreCase = true) ||
                    it.contains("HAM METAR", ignoreCase = true)
            }
        }
        if (headerIdx < 0) return emptyList()
        val metarCol = findColIndex(rows[headerIdx]) {
            it.contains("CANLI GÖRÜŞ", ignoreCase = true) ||
                it.contains("HAM METAR", ignoreCase = true)
        }
        if (metarCol < 0) return emptyList()

        val result = mutableListOf<NearbyMetarReport>()
        for (i in (headerIdx + 1) until rows.size) {
            val row = rows[i]
            val stationLabel = row.cell(metarCol)
            if (stationLabel.isEmpty()) {
                if (result.isNotEmpty()) break else continue
            }
            if (stationLabel.contains("SAATLİK", ignoreCase = true) ||
                stationLabel.contains("AKTİF KAYNAK", ignoreCase = true)
            ) {
                break
            }
            val payload = row.cell(metarCol + 1)
            if (payload.isEmpty()) continue

            val payloadLines = payload.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val metarBlockLines = mutableListOf<String>()
            val tafLines = mutableListOf<String>()
            var inTafBlock = false
            payloadLines.forEach { line ->
                if (line.startsWith("TAF", ignoreCase = true)) {
                    inTafBlock = true
                    tafLines += line
                } else if (inTafBlock) {
                    tafLines += line
                } else {
                    metarBlockLines += line
                }
            }

            val metarSection = metarBlockLines.joinToString(" ")
            val parts = metarSection.split("|").map { it.trim() }.filter { it.isNotEmpty() }
            val visPart = parts.firstOrNull { it.contains("Görüş", ignoreCase = true) }
                ?.substringAfter(":", "")
                ?.trim()
                ?.ifEmpty { null }
                ?: parts.firstOrNull { !it.startsWith("TAF", ignoreCase = true) && !it.startsWith("METAR", ignoreCase = true) }
                    .orEmpty()
            val rawMetarPart = parts.firstOrNull { it.contains("METAR", ignoreCase = true) || it.contains("SPECI", ignoreCase = true) }
                ?: parts.getOrNull(1)?.takeUnless { it.startsWith("TAF", ignoreCase = true) }.orEmpty()
            val inlineTafPart = parts.firstOrNull { it.startsWith("TAF", ignoreCase = true) }.orEmpty()
            val rawTafPart = if (tafLines.isNotEmpty()) {
                tafLines.joinToString(" ").replace(REGEX_MULTI_SPACE, " ").trim()
            } else {
                inlineTafPart.replace(REGEX_MULTI_SPACE, " ").trim()
            }

            val icaoCode = stationLabel.substringBefore("(").trim().substringBefore(" ").uppercase(Locale.ROOT)
            val cityName = REGEX_PARENS.find(stationLabel)?.groupValues?.getOrNull(1)?.trim().orEmpty()

            result += NearbyMetarReport(
                stationLabel = stationLabel,
                icaoCode = icaoCode,
                cityName = cityName,
                visibilitySummary = visPart,
                rawMetar = rawMetarPart,
                rawTaf = rawTafPart
            )
        }
        return result
    }

    private fun parseSlashPair(raw: String): Pair<Double, Double>? {
        val parts = raw.split("/").map { it.trim() }
        if (parts.size < 2) return null
        val first = parseTurkishDouble(parts[0]) ?: return null
        val second = parseTurkishDouble(parts[1]) ?: return null
        return first to second
    }

    private fun parseHourlyCloudProfile(rows: List<List<String>>, headerIdx: Int): List<HourlyCloudProfile> {
        if (headerIdx < 0) return emptyList()
        val header = rows[headerIdx]
        val hourCol = resolveCol(header, fallback = 1) { it.contains("Saat", ignoreCase = true) }
        val l1BaseCol = resolveCol(header, fallback = hourCol + 1) { it.contains("1. Katman Taban", ignoreCase = true) }
        val l1CeilCol = resolveCol(header, fallback = hourCol + 2) { it.contains("1. Katman Tavan", ignoreCase = true) }
        val l1ThickCol = resolveCol(header, fallback = hourCol + 3) { it.contains("1. Katman Kal", ignoreCase = true) }
        val l2BaseCol = resolveCol(header, fallback = hourCol + 4) { it.contains("2. Katman Taban", ignoreCase = true) }
        val l2CeilCol = resolveCol(header, fallback = hourCol + 5) { it.contains("2. Katman Tavan", ignoreCase = true) }
        val l2ThickCol = resolveCol(header, fallback = hourCol + 6) { it.contains("2. Katman Kal", ignoreCase = true) }
        val l3BaseCol = resolveCol(header, fallback = hourCol + 7) { it.contains("3. Katman Taban", ignoreCase = true) }
        val l3CeilCol = resolveCol(header, fallback = hourCol + 8) { it.contains("3. Katman Tavan", ignoreCase = true) }
        val l3ThickCol = resolveCol(header, fallback = hourCol + 9) { it.contains("3. Katman Kal", ignoreCase = true) }
        val extraCol = resolveCol(header, fallback = hourCol + 10) { it.contains("4+", ignoreCase = true) || it.contains("Ek Katman", ignoreCase = true) }
        val totalCovCol = resolveCol(header, fallback = hourCol + 11) { it.contains("Toplam Kapal", ignoreCase = true) }
        val cloudTypeCol = resolveCol(header, fallback = hourCol + 12) { it.contains("Bulut Tipi", ignoreCase = true) }
        val precipCol = resolveCol(header, fallback = hourCol + 13) { it.contains("Yağış", ignoreCase = true) }
        val riskCol = resolveCol(header, fallback = hourCol + 14) { it.contains("Bulut Risk", ignoreCase = true) }
        val pistDirCol = findColIndex(header) { it.contains("Pist Yön", ignoreCase = true) }
        val pistSusCol = findColIndex(header) { it.contains("Pist Sürekli", ignoreCase = true) }
        val pistGustCol = findColIndex(header) { it.contains("Pist Hamle", ignoreCase = true) }
        val surfTempCol = findColIndex(header) {
            it.contains("Yer Sıcakl", ignoreCase = true) ||
                (it.contains("Sıcaklık", ignoreCase = true) && !it.contains("Hissedilen", ignoreCase = true))
        }
        val feelsLikeCol = findColIndex(header) { it.contains("Hissedilen", ignoreCase = true) }
        val surfHumidityCol = findColIndex(header) {
            it.contains("Yer Nem", ignoreCase = true) || it.contains("Nem", ignoreCase = true)
        }

        val result = mutableListOf<HourlyCloudProfile>()
        for (i in (headerIdx + 1) until rows.size) {
            val row = rows[i]
            val hourLabel = row.cell(hourCol)
            if (hourLabel.isEmpty()) {
                if (result.isNotEmpty()) break else continue
            }
            if (!hourLabel.contains(":")) break

            val l1 = parseBand(row.cell(l1BaseCol), row.cell(l1CeilCol), row.cell(l1ThickCol))
            val l2 = parseBand(row.cell(l2BaseCol), row.cell(l2CeilCol), row.cell(l2ThickCol))
            val l3 = parseBand(row.cell(l3BaseCol), row.cell(l3CeilCol), row.cell(l3ThickCol))
            val extra = row.cell(extraCol)
            val extraBands = parseExtraCloudBands(extra)
            val totalCov = parseTurkishInt(row.cell(totalCovCol)) ?: 0
            val cloudType = row.cell(cloudTypeCol)
            val precip = row.cell(precipCol)
            val riskRaw = row.cell(riskCol)
            val pistDir = if (pistDirCol >= 0) parseTurkishInt(row.cell(pistDirCol)) else null
            val pistSus = if (pistSusCol >= 0) parseTurkishDouble(row.cell(pistSusCol)) else null
            val pistGust = if (pistGustCol >= 0) parseTurkishDouble(row.cell(pistGustCol)) else null
            val surfTemp = if (surfTempCol >= 0) parseTurkishDouble(row.cell(surfTempCol)) else null
            val feelsLike = if (feelsLikeCol >= 0) parseTurkishDouble(row.cell(feelsLikeCol)) else null
            val surfHumidity = if (surfHumidityCol >= 0) parseTurkishInt(row.cell(surfHumidityCol)) else null

            result += HourlyCloudProfile(
                hourLabel = hourLabel,
                shortHour = hourLabel.substringBefore(" ").trim(),
                layer1 = l1,
                layer2 = l2,
                layer3 = l3,
                extraLayersSummary = extra,
                extraBands = extraBands,
                totalCoveragePct = totalCov,
                cloudTypeContent = cloudType,
                precipitation = precip,
                cloudRiskRaw = riskRaw,
                cloudRisk = RiskLevel.fromTurkish(riskRaw),
                runwayWindDirectionDeg = pistDir,
                runwayWindSustainedKt = pistSus,
                runwayWindGustKt = pistGust,
                surfaceTempC = surfTemp,
                feelsLikeTempC = feelsLike,
                surfaceHumidityPct = surfHumidity
            )
        }
        return result
    }

    private fun parseExtraCloudBands(extraRaw: String): List<CloudBand> {
        if (extraRaw.isBlank() || extraRaw.equals("Yok", ignoreCase = true)) return emptyList()
        return REGEX_BAND_RANGE.findAll(extraRaw).mapNotNull { match ->
            val base = parseTurkishInt(match.groupValues[1]) ?: return@mapNotNull null
            val ceil = parseTurkishInt(match.groupValues[2]) ?: return@mapNotNull null
            if (ceil > base) {
                CloudBand(baseFt = base, ceilingFt = ceil, thicknessFt = ceil - base)
            } else {
                null
            }
        }.toList()
    }

    private fun parseCriticalAlerts(
        rows: List<List<String>>,
        headerIdx: Int
    ): Pair<List<CriticalAlertRow>, String> {
        if (headerIdx < 0) return emptyList<CriticalAlertRow>() to ""
        val header = rows[headerIdx]
        val hourCol = resolveCol(header, fallback = 1) { it.contains("Saat", ignoreCase = true) }
        val altCol = resolveCol(header, fallback = hourCol + 1) { it.contains("İrtifa", ignoreCase = true) }
        val cloudPctCol = resolveCol(header, fallback = hourCol + 2) { it.contains("Bulut (%", ignoreCase = true) || it.contains("Bulut Kapal", ignoreCase = true) }
        val baseCeilCol = resolveCol(header, fallback = hourCol + 3) { it.contains("Taban", ignoreCase = true) }
        val cloudTypeCol = resolveCol(header, fallback = hourCol + 4) { it.contains("Bulut Tipi", ignoreCase = true) }
        val cloudRiskCol = resolveCol(header, fallback = hourCol + 5) { it.contains("Bulut Risk", ignoreCase = true) || it.contains("Riskli Bulut", ignoreCase = true) }
        val windDirCol = resolveCol(header, fallback = hourCol + 6) { it.contains("Rüzgar Yön", ignoreCase = true) || it.contains("Rüzgâr Yön", ignoreCase = true) }
        val sustainedCol = resolveCol(header, fallback = hourCol + 7) { it.contains("Sürekli", ignoreCase = true) || it.contains("Rüzgar Hız", ignoreCase = true) || it.contains("Rüzgâr Hız", ignoreCase = true) }
        val gustCol = resolveCol(header, fallback = hourCol + 8) { it.contains("Hamle", ignoreCase = true) }
        val tempCol = resolveCol(header, fallback = hourCol + 9) { it.contains("Sıcaklık", ignoreCase = true) }
        val humidityCol = resolveCol(header, fallback = hourCol + 10) { it.contains("Nem", ignoreCase = true) }
        val turbCol = resolveCol(header, fallback = hourCol + 11) { it.contains("Türbülans", ignoreCase = true) }
        val icingCol = resolveCol(header, fallback = hourCol + 12) { it.contains("Buzlanma", ignoreCase = true) }
        val precipCol = resolveCol(header, fallback = hourCol + 13) { it.contains("Yağış", ignoreCase = true) }
        val suitCol = resolveCol(header, fallback = hourCol + 14) { it.contains("Uçuş", ignoreCase = true) }

        val alerts = mutableListOf<CriticalAlertRow>()
        var summaryNote = ""

        for (i in (headerIdx + 1) until rows.size) {
            val row = rows[i]
            val first = row.cell(hourCol)
            if (first.contains("AKTİF KAYNAK", ignoreCase = true) ||
                first.contains("REFERANS VE DEĞERLENDİRME", ignoreCase = true)
            ) {
                break
            }
            if (first.isEmpty()) continue
            val isTimestampRow = REGEX_TIMESTAMP_ROW.containsMatchIn(first)
            if (!isTimestampRow && (
                first.contains("kayda değer", ignoreCase = true) ||
                    first.contains("kritik", ignoreCase = true) ||
                    first.contains("gösteriliyor", ignoreCase = true) ||
                    first.contains("Önümüzdeki", ignoreCase = true) ||
                    first.contains("tespit edildi", ignoreCase = true) ||
                    first.contains("Saatlik 12s", ignoreCase = true)
                )
            ) {
                summaryNote = first
                break
            }
            if (!isTimestampRow && first.contains("Değerlendirilen saatlik pencerede", ignoreCase = true)) {
                if (summaryNote.isEmpty()) {
                    summaryNote = first
                }
                continue
            }
            if (!isTimestampRow) continue

            val altLevel = row.cell(altCol)
            val cloudPct = parseTurkishInt(row.cell(cloudPctCol)) ?: 0
            val baseCeil = row.cell(baseCeilCol)
            val cloudType = row.cell(cloudTypeCol)
            val cloudRiskRaw = row.cell(cloudRiskCol)
            val windDir = parseTurkishInt(row.cell(windDirCol)) ?: 0
            val windSustained = parseTurkishDouble(row.cell(sustainedCol)) ?: 0.0
            val windGust = parseTurkishDouble(row.cell(gustCol))
            val tempC = parseTurkishDouble(row.cell(tempCol)) ?: 0.0
            val humidity = parseTurkishInt(row.cell(humidityCol)) ?: 0
            val turbRaw = row.cell(turbCol)
            val icingRaw = row.cell(icingCol)
            val precip = row.cell(precipCol)
            val suitRaw = row.cell(suitCol)

            alerts += CriticalAlertRow(
                hourLabel = first,
                shortHour = first.substringBefore(" ").trim(),
                altitudeLevel = altLevel,
                altitudeFeet = parseAltitudeFeet(altLevel),
                cloudCoveragePct = cloudPct,
                baseCeiling = baseCeil,
                cloudType = cloudType,
                cloudRiskRaw = cloudRiskRaw,
                cloudRisk = RiskLevel.fromTurkish(cloudRiskRaw),
                windDirectionDeg = windDir,
                sustainedWindKt = windSustained,
                gustWindKt = windGust,
                temperatureC = tempC,
                humidityPct = humidity,
                turbulenceRaw = turbRaw,
                turbulenceRisk = RiskLevel.fromTurkish(turbRaw),
                icingRaw = icingRaw,
                icingRisk = RiskLevel.fromTurkish(icingRaw),
                precipitation = precip,
                suitabilityRaw = suitRaw,
                suitability = FlightSuitability.fromTurkish(suitRaw)
            )
        }
        return alerts to summaryNote
    }

    private fun parseModelReliabilities(rows: List<List<String>>, headerIdx: Int): List<ModelReliability> {
        if (headerIdx < 0) return emptyList()
        val header = rows[headerIdx]
        val modelCol = resolveCol(header, fallback = 1) { it.equals("Model", ignoreCase = true) }
        val cloudWCol = resolveCol(header, fallback = modelCol + 1) { it.contains("Bulut", ignoreCase = true) }
        val windWCol = resolveCol(header, fallback = modelCol + 2) { it.contains("Rüzgar", ignoreCase = true) || it.contains("Rüzgâr", ignoreCase = true) }
        val precipWCol = resolveCol(header, fallback = modelCol + 3) { it.contains("Yağış", ignoreCase = true) }
        val tempWCol = resolveCol(header, fallback = modelCol + 4) { it.contains("Sıcaklık", ignoreCase = true) }
        val overallCol = resolveCol(header, fallback = modelCol + 5) { it.contains("Genel", ignoreCase = true) }

        val result = mutableListOf<ModelReliability>()
        for (i in (headerIdx + 1) until rows.size) {
            val row = rows[i]
            val name = row.cell(modelCol)
            if (name.isEmpty()) {
                if (result.isNotEmpty()) break else continue
            }
            if (name.contains("REFERANS", ignoreCase = true)) break

            val cloudW = parseTurkishDouble(row.cell(cloudWCol)) ?: continue
            val windW = parseTurkishDouble(row.cell(windWCol)) ?: 0.0
            val precipW = parseTurkishDouble(row.cell(precipWCol)) ?: 0.0
            val tempW = parseTurkishDouble(row.cell(tempWCol)) ?: 0.0
            val overallRaw = row.cell(overallCol)
            val overall = parseTurkishDouble(overallRaw)

            result += ModelReliability(
                modelName = name,
                cloudWeightPct = cloudW,
                windWeightPct = windW,
                precipWeightPct = precipW,
                tempWeightPct = tempW,
                overallReliabilityPct = overall,
                overallReliabilityRaw = overallRaw
            )
        }
        return result
    }

    private fun parseReferenceSection(
        rows: List<List<String>>,
        headerIdx: Int
    ): Triple<List<CloudTypeReference>, List<EvaluationRule>, List<TechnicalNote>> {
        if (headerIdx < 0) return Triple(emptyList(), emptyList(), emptyList())
        val header = rows[headerIdx]
        val cloudTypeCol = resolveCol(header, fallback = 1) { it.equals("Bulut Tipi", ignoreCase = true) }
        val impactCol = resolveCol(header, fallback = 4) { it.contains("Uçuş Etkisi", ignoreCase = true) }
        val categoryCol = resolveCol(header, fallback = 9) { it.contains("Kategori", ignoreCase = true) }
        val ruleCol = resolveCol(header, fallback = 11) { it.contains("Değerlendirme Kuralı", ignoreCase = true) }

        val cloudRefs = mutableListOf<CloudTypeReference>()
        val evalRules = mutableListOf<EvaluationRule>()
        val techNotes = mutableListOf<TechnicalNote>()

        for (i in (headerIdx + 1) until rows.size) {
            val row = rows[i]
            val firstText = row.cell(cloudTypeCol)
            if (firstText.isEmpty()) continue

            if (firstText.contains("Yer/Pist Bulut Sınırı", ignoreCase = true) ||
                firstText.contains("Buzlanma Kuralı", ignoreCase = true) ||
                firstText.lines().size > 1
            ) {
                firstText.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { line ->
                        val colonIdx = line.indexOf(':')
                        if (colonIdx > 0) {
                            techNotes += TechnicalNote(
                                title = line.substring(0, colonIdx).trim(),
                                detail = line.substring(colonIdx + 1).trim()
                            )
                        } else {
                            techNotes += TechnicalNote(title = "Not", detail = line)
                        }
                    }
                continue
            }

            val impactText = row.cell(impactCol)
            if (impactText.isNotEmpty()) {
                cloudRefs += CloudTypeReference(
                    cloudType = firstText,
                    riskImpact = impactText,
                    riskLevel = RiskLevel.fromTurkish(impactText)
                )
            }

            val categoryText = row.cell(categoryCol)
            val ruleText = sanitizeReferenceRuleText(row.cell(ruleCol))
            if (categoryText.isNotEmpty() && ruleText.isNotEmpty()) {
                val severity = when {
                    categoryText.contains("Uygun Değil", ignoreCase = true) -> FlightSuitability.UNSUITABLE
                    categoryText.contains("Sınırlı", ignoreCase = true) -> FlightSuitability.LIMITED
                    else -> FlightSuitability.SUITABLE
                }
                evalRules += EvaluationRule(
                    category = categoryText,
                    ruleText = ruleText,
                    severity = severity
                )
            }
        }

        return Triple(cloudRefs, evalRules, techNotes)
    }

    private fun sanitizeReferenceRuleText(raw: String): String {
        if (raw.isEmpty()) return raw
        return raw
            .replace(REGEX_CELL_REF, "üst seviyelerde")
            .replace(REGEX_CARD_REF, "")
            .replace(REGEX_MULTI_SPACE, " ")
            .trim()
    }

    private fun parseBand(baseRaw: String, ceilRaw: String, thickRaw: String): CloudBand? {
        val base = parseTurkishInt(baseRaw) ?: 0
        val ceil = parseTurkishInt(ceilRaw) ?: 0
        val thick = parseTurkishInt(thickRaw) ?: (ceil - base).coerceAtLeast(0)
        return if (ceil > 0 && (thick > 0 || base > 0)) {
            CloudBand(baseFt = base, ceilingFt = ceil, thicknessFt = thick)
        } else {
            null
        }
    }

    private fun parseBaseCeiling(raw: String): Pair<Int?, Int?> {
        if (raw.isEmpty() || raw.equals("Yok", ignoreCase = true)) return null to null
        val match = REGEX_BAND_RANGE.find(raw) ?: return null to null
        val base = parseTurkishInt(match.groupValues[1])
        val ceil = parseTurkishInt(match.groupValues[2])
        return base to ceil
    }

    private fun parseAltitudeFeet(label: String): Int {
        if (label.contains("Yer", ignoreCase = true) || label.contains("Pist", ignoreCase = true)) return 0
        val match = REGEX_ALT_FEET.find(label)
        return match?.groupValues?.get(1)?.let(::parseTurkishInt) ?: 0
    }

    private fun parseTurkishInt(raw: String): Int? {
        val cleaned = raw
            .replace("\u2212", "-")
            .replace("–", "-")
            .replace("%", "")
            .replace("hPa", "", ignoreCase = true)
            .replace("ft", "", ignoreCase = true)
            .replace("°", "")
            .replace(".", "")
            .trim()
        return cleaned.toIntOrNull()
    }

    private fun parseTurkishDouble(raw: String): Double? {
        val cleaned = raw
            .replace("\u2212", "-")
            .replace("–", "-")
            .replace("%", "")
            .replace("kt", "", ignoreCase = true)
            .replace("°C", "", ignoreCase = true)
            .replace("°", "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return null
        val normalized = if (cleaned.contains(',')) {
            cleaned.replace(".", "").replace(',', '.')
        } else {
            cleaned
        }
        return normalized.toDoubleOrNull()
    }

    private fun findRowIndex(
        rows: List<List<String>>,
        startIndex: Int = 0,
        predicate: (List<String>) -> Boolean
    ): Int {
        for (i in startIndex until rows.size) {
            if (predicate(rows[i])) return i
        }
        return -1
    }

    private fun findColIndex(row: List<String>, predicate: (String) -> Boolean): Int {
        return row.indexOfFirst { predicate(it.trim()) }
    }

    private fun resolveCol(row: List<String>, fallback: Int, predicate: (String) -> Boolean): Int {
        val found = findColIndex(row, predicate)
        return if (found >= 0) found else fallback
    }

    private fun firstNonEmpty(row: List<String>): String {
        return row.firstOrNull { it.trim().isNotEmpty() }?.trim().orEmpty()
    }

    private fun List<String>.cell(index: Int): String {
        return if (index in indices) this[index].trim() else ""
    }

    internal fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val length = input.length

        while (i < length) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < length && input[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < length && input[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
