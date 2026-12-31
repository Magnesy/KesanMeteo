package com.example.ui.i18n

import androidx.compose.runtime.compositionLocalOf
import com.example.data.model.AltitudeBand
import com.example.data.model.AppLanguage
import com.example.data.model.CruiseImpactZone
import com.example.data.model.DataSourceType
import com.example.data.model.FlightSuitability
import com.example.data.model.RiskLevel
import com.example.ui.viewmodel.MainDestination

val LocalAppLanguage = compositionLocalOf { AppLanguage.TR }

/**
 * Offline, zero-latency Turkish <-> English localization and ICAO/WMO aviation meteorology
 * dictionary for Keşan Meteo. Keeps Turkish as default and translates all UI labels as well as
 * all dynamic spreadsheet cells/rules/notes completely in-memory without any online calls.
 */
object MeteoI18n {

    private val REGEX_THOUSANDS_DOT_FT = Regex("""(\d{1,2})\.(\d{3})(?=\s*(?:ft|–|-|,|\)|/|$))""", RegexOption.IGNORE_CASE)
    private val REGEX_DECIMAL_COMMA = Regex("""(\d),(\d)""")
    private val REGEX_LEADING_PCT = Regex("""%(\d+(?:\.\d+)?)""")
    private val REGEX_LEVEL_COUNT = Regex("""\((\d+)\s+Seviye\)""", RegexOption.IGNORE_CASE)
    private val REGEX_HOURS_BADGE = Regex("""(\d+)\s*SAAT""", RegexOption.IGNORE_CASE)
    private val REGEX_WORD_SIS = Regex("""(?<!\p{L})Sis(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val REGEX_WORD_PUS = Regex("""(?<!\p{L})Pus(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val REGEX_WORD_KAR = Regex("""(?<!\p{L})Kar(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val REGEX_WORD_ACIK = Regex("""(?<!\p{L})Açık(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val REGEX_WORD_PIST = Regex("""(?<!\p{L})Pist(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val REGEX_WORD_YER = Regex("""(?<!\p{L})Yer(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val REGEX_TRUNCATED_SUMMARY = Regex(
        """toplam\s+(\d+)\s+kritik(?:/buzlanma)?\s+kaydı\s+tespit\s+edildi;\s*en\s+kritik\s+ilk\s+(\d+)\s+satır\s+yukarıda\s+gösteriliyor\s*\((\d+)\s+ek\s+(?:kayıt|satır)\s+sığmadı\)""",
        RegexOption.IGNORE_CASE
    )
    private val REGEX_ZERO_CRITICAL_SUMMARY = Regex(
        """tüm\s+irtifalar\s+limitler\s+dahilinde.*?(\d+)\s+kritik\s+kayıt""",
        RegexOption.IGNORE_CASE
    )
    private val REGEX_ALL_SHOWN_SUMMARY = Regex(
        """toplam\s+(\d+)\s+kritik(?:/buzlanma)?\s+kaydı\s+tespit\s+edildi\s*\(tamamı\s+yukarıda\s+listeleniyor\)""",
        RegexOption.IGNORE_CASE
    )
    private val REGEX_UPDATED_BANNER = Regex("""^Güncellendi\s*\((.+)\)$""")
    private val REGEX_NEW_DATA_BANNER = Regex("""^E-tablo yeni veriyle güncellendi\s*\((.+)\)$""")
    private val REGEX_CONNECTED_BANNER = Regex("""^Canlı e-tablo bağlandı\s*\((.+)\)$""")
    private val REGEX_CSV_LOADED_BANNER = Regex("""^CSV e-tablosu yüklendi\s*\((.+)\)$""")
    private val REGEX_DEFAULT_CONNECTED_BANNER = Regex("""^Varsayılan canlı Keşan e-tablosu bağlandı\s*\((.+)\)$""")
    private val REGEX_HTTP_ERROR = Regex("""E-tablo indirilemedi \(HTTP (\d+)\)\..*""")
    private val REGEX_WINDOW_ALL_CLEAR = Regex("""^(.+?) arası tüm (?:seviyelerde|irtifalarda) uçuşa uygun\.$""")
    private val REGEX_WINDOW_ALL_RESTRICTED = Regex("""^(.+?) arası tüm saatlerde kısmi kısıtlı(.*)\.$""")
    private val REGEX_WINDOW_MIXED = Regex("""^(.+?) tüm (?:seviyelerde|irtifalarda) uygun • (.+?) kısmi kısıtlı(.*)$""")
    private val REGEX_CRUISE_ALL_CLEAR = Regex("""^(.+?) planı: (.+?) arası tırmanış ve seyir tamamen uygun\.$""")
    private val REGEX_CRUISE_ALL_REST = Regex("""^(.+?) planı: (\d+) saat boyunca (.+)\.$""")
    private val REGEX_CRUISE_ALL_REST_RANGE = Regex("""^(.+?) planı: (.+?) arası (.+)\.$""")
    private val REGEX_CRUISE_MIXED = Regex("""^(.+?): (.+?) tamamen uygun • (.+?) (.+)$""")

    fun text(lang: AppLanguage, tr: String, en: String): String =
        if (lang == AppLanguage.EN) en else tr

    fun localizeNumbers(raw: String, lang: AppLanguage): String =
        if (lang == AppLanguage.EN) convertNumbersToEn(raw) else raw

    fun modelAttribution(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        val translated = raw
            .replace("Yalnızca Yer (Böl. 2)", "Surface Only (Sec. 2)", ignoreCase = true)
            .replace("Yalnızca Yer", "Surface Only", ignoreCase = true)
            .replace("Genel", "Overall", ignoreCase = true)
            .replace("Yer Bandı", "Surface Band", ignoreCase = true)
        return convertNumbersToEn(translated)
    }

    fun suitability(suitability: FlightSuitability, lang: AppLanguage): String = when (lang) {
        AppLanguage.TR -> suitability.displayLabel
        AppLanguage.EN -> when (suitability) {
            FlightSuitability.SUITABLE -> "Suitable"
            FlightSuitability.LIMITED -> "Limited"
            FlightSuitability.UNSUITABLE -> "Unsuitable"
            FlightSuitability.UNKNOWN -> "Unknown"
        }
    }

    fun risk(risk: RiskLevel, lang: AppLanguage): String = when (lang) {
        AppLanguage.TR -> risk.displayLabel
        AppLanguage.EN -> when (risk) {
            RiskLevel.LOW -> "Low"
            RiskLevel.MODERATE -> "Moderate"
            RiskLevel.HIGH -> "High"
            RiskLevel.UNKNOWN -> "Unknown"
        }
    }

    fun destinationLabel(destination: MainDestination, lang: AppLanguage): String = when (lang) {
        AppLanguage.TR -> destination.label
        AppLanguage.EN -> when (destination) {
            MainDestination.OVERVIEW -> "Overview"
            MainDestination.HOURLY_CLOUD -> "Hourly & Cloud"
            MainDestination.ALTITUDE_WIND -> "Altitude & Wind"
        }
    }

    fun bandLabel(band: AltitudeBand, lang: AppLanguage): String = when (lang) {
        AppLanguage.TR -> band.label
        AppLanguage.EN -> when (band) {
            AltitudeBand.ALL -> "All"
            AltitudeBand.RESTRICTED -> "Restricted"
            AltitudeBand.LOW -> "Low"
            AltitudeBand.MID -> "Mid"
            AltitudeBand.HIGH -> "High"
        }
    }

    fun bandShortRange(band: AltitudeBand, lang: AppLanguage): String = when (lang) {
        AppLanguage.TR -> band.shortRange
        AppLanguage.EN -> when (band) {
            AltitudeBand.ALL -> "0–22k ft"
            AltitudeBand.RESTRICTED -> "Limited+"
            AltitudeBand.LOW -> "SFC–5k ft"
            AltitudeBand.MID -> "8k–14k ft"
            AltitudeBand.HIGH -> "18k–22k ft"
        }
    }

    fun visibilitySummary(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var cleaned = raw
            .replace("Düşük Görüş", "Low Visibility", ignoreCase = true)
            .replace("Görüş:", "Vis:", ignoreCase = true)
            .replace("Görüş", "Vis", ignoreCase = true)
            .replace("Bilinmiyor", "Unknown", ignoreCase = true)
            .replace("yer yer sis", "patchy fog", ignoreCase = true)
            .replace("gecikmeli", "delayed", ignoreCase = true)
            .replace("Kuzeyde", "North", ignoreCase = true)
            .replace("Güneyde", "South", ignoreCase = true)
            .replace("Doğuda", "East", ignoreCase = true)
            .replace("Batıda", "West", ignoreCase = true)
            .replace("Kısıtlı", "Restricted", ignoreCase = true)
            .replace("Sınırlı", "Limited", ignoreCase = true)
            .replace("Sağanak", "Showers", ignoreCase = true)
            .replace("Yağmur", "Rain", ignoreCase = true)
        cleaned = REGEX_WORD_SIS.replace(cleaned, "Fog")
        cleaned = REGEX_WORD_PUS.replace(cleaned, "Mist")
        cleaned = REGEX_WORD_KAR.replace(cleaned, "Snow")
        cleaned = REGEX_WORD_ACIK.replace(cleaned, "Clear")
        return convertNumbersToEn(cleaned)
    }

    fun nearbyStationLabel(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return raw.replace("Dedeağaç", "Alexandroupoli", ignoreCase = true)
    }

    fun peakWindDetail(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var translated = raw
            .replace("TSİ", "TRT")
            .replace("Y/K", "XW/HW")
            .replace("Yer / Pist", "Surface / RWY", ignoreCase = true)
        translated = REGEX_WORD_PIST.replace(translated, "RWY")
        translated = REGEX_WORD_YER.replace(translated, "SFC")
        return convertNumbersToEn(translated)
    }

    fun zoneLabel(zone: CruiseImpactZone, lang: AppLanguage): String = when (lang) {
        AppLanguage.TR -> zone.label
        AppLanguage.EN -> when (zone) {
            CruiseImpactZone.CRUISE -> "Cruise"
            CruiseImpactZone.CLIMB_DESCENT -> "Climb/RWY"
            CruiseImpactZone.OVERHEAD_FALLOUT -> "Overhead"
        }
    }

    fun sourceLabel(rawLabel: String, sourceType: DataSourceType, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return rawLabel
        return when (rawLabel) {
            "Keşan Google E-Tablo (Canlı)" -> "Keşan Google Sheet (Live)"
            "Google E-Tablo (Canlı)" -> "Google Sheet (Live)"
            "Keşan E-Tablo Kaydı" -> "Keşan Sheet Snapshot"
            "İçe Aktarılan E-Tablo", "İçe Aktarılan CSV" -> "Imported CSV"
            "Canlı E-Tablo" -> "Live Sheet"
            else -> when (sourceType) {
                DataSourceType.LIVE_GOOGLE_SHEET -> rawLabel
                DataSourceType.IMPORTED_CSV -> rawLabel
                DataSourceType.BUNDLED_SNAPSHOT -> "Keşan Sheet Snapshot"
            }
        }
    }

    fun stationName(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return raw.replace("Havaalanı", "Airfield", ignoreCase = true)
            .replace("Havalimanı", "Airport", ignoreCase = true)
    }

    fun timestamp(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        if (raw.equals("Bilinmiyor", ignoreCase = true)) return "Unknown"
        if (raw.equals("Yerleşik e-tablo verisi", ignoreCase = true)) return "Bundled sheet snapshot"
        return raw.replace("TSİ", "TRT")
    }

    fun generalSuitabilityRaw(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var out = raw
            .replace("Uygun Değil", "Unsuitable", ignoreCase = true)
            .replace("Sınırlı", "Limited", ignoreCase = true)
            .replace("Uygun", "Suitable", ignoreCase = true)
            .replace("Tüm Seviyeler", "All Levels", ignoreCase = true)
            .replace("Tüm İrtifalar", "All Levels", ignoreCase = true)
            .replace("Belirsiz", "Unknown", ignoreCase = true)
            .replace("Yer / Pist", "Surface / RWY", ignoreCase = true)
        out = REGEX_WORD_PIST.replace(out, "RWY")
        out = REGEX_WORD_YER.replace(out, "SFC")
        out = REGEX_LEVEL_COUNT.replace(out) { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 1
            if (n == 1) "(1 Level)" else "($n Levels)"
        }
        return out
    }

    fun suitabilityScope(rawScope: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return rawScope
        return REGEX_HOURS_BADGE.replace(rawScope) { "${it.groupValues[1]}h" }
            .replace("Tüm Saatlik Profil", "Full Hourly Profile", ignoreCase = true)
            .replace("Saat", "h", ignoreCase = true)
    }

    fun meteorologicalRiskRaw(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return raw
            .replace("Düşük Risk", "Low Risk", ignoreCase = true)
            .replace("Orta Risk", "Moderate Risk", ignoreCase = true)
            .replace("Yüksek Risk", "High Risk", ignoreCase = true)
            .replace("Düşük", "Low", ignoreCase = true)
            .replace("Orta", "Moderate", ignoreCase = true)
            .replace("Yüksek", "High", ignoreCase = true)
            .replace("Belirsiz", "Unknown", ignoreCase = true)
    }

    fun divergenceDetail(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return convertNumbersToEn(
            raw.replace("Maks. Yer Rüzgar Farkı:", "Max Surface Wind Spread:", ignoreCase = true)
                .replace("Maks. Yer Rüzgâr Farkı:", "Max Surface Wind Spread:", ignoreCase = true)
                .replace("Maks. Rüzgar Farkı:", "Max Wind Spread:", ignoreCase = true)
                .replace("Maks. Rüzgâr Farkı:", "Max Wind Spread:", ignoreCase = true)
                .replace("Maks.", "Max", ignoreCase = true)
                .replace("Rüzgar Farkı", "Wind Spread", ignoreCase = true)
                .replace("Rüzgâr Farkı", "Wind Spread", ignoreCase = true)
        )
    }

    fun altitudeLabel(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var out = raw
            .replace("Yer / Pist (10 m)", "Surface / RWY (10 m)", ignoreCase = true)
            .replace("Yer / Pist", "Surface / RWY", ignoreCase = true)
            .replace("Üst Katman", "Upper Layer", ignoreCase = true)
        if (out.equals("Yer", ignoreCase = true)) return "SFC"
        if (out.equals("Pist", ignoreCase = true)) return "RWY"
        return convertNumbersToEn(out)
    }

    fun compactAltitudeRange(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return convertNumbersToEn(
            raw.replace("Pist", "RWY")
                .replace("Yer", "SFC")
        )
    }

    fun compactBadge(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return when (raw) {
            "Bulut İçi" -> "In Cloud"
            "Uygun" -> "Suitable"
            "Üst Yağış" -> "Overhead"
            "Tırm.+Sey." -> "Clb+Crs"
            "Seyir" -> "Cruise"
            "Pist" -> "RWY"
            "Tırmanış" -> "Climb"
            else -> compactAltitudeRange(raw, lang)
        }
    }

    fun baseCeiling(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        if (raw.equals("Yok", ignoreCase = true)) return "None"
        return convertNumbersToEn(raw)
    }

    fun cloudType(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        if (raw.isBlank()) return raw
        var out = raw
        CLOUD_REPLACEMENTS.forEach { (trKey, enVal) ->
            out = out.replace(trKey, enVal, ignoreCase = true)
        }
        return convertNumbersToEn(out)
    }

    fun precipitation(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        if (raw.isBlank()) return raw
        var out = raw
        PRECIP_REPLACEMENTS.forEach { (trKey, enVal) ->
            out = out.replace(trKey, enVal, ignoreCase = true)
        }
        return convertNumbersToEn(out)
    }

    fun riskRaw(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return raw
            .replace("Düşük Risk", "Low Risk", ignoreCase = true)
            .replace("Orta Risk", "Moderate Risk", ignoreCase = true)
            .replace("Yüksek Risk", "High Risk", ignoreCase = true)
            .replace("Düşük", "Low", ignoreCase = true)
            .replace("Orta", "Moderate", ignoreCase = true)
            .replace("Yüksek", "High", ignoreCase = true)
            .replace("Yok", "None", ignoreCase = true)
            .replace("Belirsiz", "Unknown", ignoreCase = true)
    }

    fun restrictionReasonLabel(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var out = raw
            .replace("Türbülans ", "Turbulence ")
            .replace("Buzlanma ", "Icing ")
            .replace("Bulut Riski ", "Cloud Risk ")
            .replace("Pist Y/K Hamle ", "RWY XW/HW Gust ")
            .replace("Pist Yan Hamle ", "RWY Crosswind Gust ")
            .replace("Pist Karşı Hamle ", "RWY Headwind Gust ")
            .replace("Rüzgar ", "Wind ")
            .replace("Yüksek Nem ", "High Humidity ")
            .replace("(üstten düşüş)", "(overhead fallout)")
            .replace("(dikey yağış etkisi)", "(vertical precipitation fallout)")
            .replace("konvektif etki", "convective hazard")
        out = precipitation(out, lang)
        out = cloudType(out, lang)
        out = riskRaw(out, lang)
        out = convertNumbersToEn(out)
        return REGEX_LEADING_PCT.replace(out) { "${it.groupValues[1]}%" }
    }

    fun flightWindowSummary(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        REGEX_WINDOW_ALL_CLEAR.matchEntire(raw)?.let { m ->
            return "Suitable across all levels from ${m.groupValues[1]}."
        }
        REGEX_WINDOW_ALL_RESTRICTED.matchEntire(raw)?.let { m ->
            val suffix = compactAltitudeRange(m.groupValues[2], lang)
            return "Partially restricted across all hours ${m.groupValues[1]}$suffix."
        }
        REGEX_WINDOW_MIXED.matchEntire(raw)?.let { m ->
            val suffix = compactAltitudeRange(m.groupValues[3], lang)
            return "${m.groupValues[1]} clear all levels • ${m.groupValues[2]} partial restrictions$suffix"
        }
        return generalSuitabilityRaw(raw, lang)
    }

    fun cruisePlanSummary(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        REGEX_CRUISE_ALL_CLEAR.matchEntire(raw)?.let { m ->
            return "${convertNumbersToEn(m.groupValues[1])} plan: climb & cruise suitable ${m.groupValues[2]}."
        }
        REGEX_CRUISE_ALL_REST.matchEntire(raw)?.let { m ->
            return "${convertNumbersToEn(m.groupValues[1])} plan: ${translateCruiseScopeHint(m.groupValues[3])} across ${m.groupValues[2]}h."
        }
        REGEX_CRUISE_ALL_REST_RANGE.matchEntire(raw)?.let { m ->
            return "${convertNumbersToEn(m.groupValues[1])} plan: ${translateCruiseScopeHint(m.groupValues[3])} (${m.groupValues[2]})."
        }
        REGEX_CRUISE_MIXED.matchEntire(raw)?.let { m ->
            return "${convertNumbersToEn(m.groupValues[1])}: ${m.groupValues[2]} clear • ${m.groupValues[3]} ${translateCruiseScopeHint(m.groupValues[4])}"
        }
        return generalSuitabilityRaw(raw, lang)
    }

    fun cruiseHourDetailSummary(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var out = raw
            .replace("bulut içi (düşük risk), tırmanış uygun", "in cloud (low risk), climb suitable")
            .replace("seyir açık • tırmanışta bulut geçişi", "cruise clear • cloud transit during climb")
            .replace("Tırmanış ve ", "Climb and ")
            .replace("seyir tamamen uygun", "cruise fully suitable")
            .replace("Üstten dikey yağış/konvektif etki", "Overhead vertical precip/convective hazard", ignoreCase = true)
            .replace("seyir kısıtlı", "cruise restricted", ignoreCase = true)
            .replace("tırmanış/pist kısıtlı", "climb/runway restricted", ignoreCase = true)
        out = compactAltitudeRange(out, lang)
        return convertNumbersToEn(out).replaceFirstChar { it.uppercaseChar() }
    }

    fun alertsSummaryNote(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        val cleaned = raw.replace("⚠️", "").replace("⚠", "").trim()
        REGEX_TRUNCATED_SUMMARY.find(cleaned)?.let { m ->
            return "Total ${m.groupValues[1]} critical/icing records detected in the forecast window; top ${m.groupValues[2]} most critical rows shown above (${m.groupValues[3]} additional records omitted)."
        }
        REGEX_ALL_SHOWN_SUMMARY.find(cleaned)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 1
            val noun = if (n == 1) "record" else "records"
            return "Total $n critical/icing $noun detected in the forecast window (all listed above)."
        }
        REGEX_ZERO_CRITICAL_SUMMARY.find(cleaned)?.let { m ->
            return "All altitudes remain within limits with no icing risk across the forecast window (${m.groupValues[1]} critical records)."
        }
        if (cleaned.contains("hiçbir irtifada", ignoreCase = true)) {
            return "No Limited/Unsuitable conditions or icing risk at any altitude in the forecast window (All levels Suitable)."
        }
        return convertNumbersToEn(cleaned)
    }

    fun referenceCategory(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return raw
            .replace("Yer / Pist (Uygun Değil)", "Surface / Runway (Unsuitable)", ignoreCase = true)
            .replace("Yer / Pist (Sınırlı)", "Surface / Runway (Limited)", ignoreCase = true)
            .replace("İrtifa ≤18k ft (Uygun Değil)", "Altitude ≤18k ft (Unsuitable)", ignoreCase = true)
            .replace("İrtifa 20k–22k ft (Uygun Değil)", "Altitude 20k–22k ft (Unsuitable)", ignoreCase = true)
            .replace("Dikey Yağış & QNH Kuralı", "Vertical Precipitation & QNH Rule", ignoreCase = true)
            .replace("Uygun Değil", "Unsuitable", ignoreCase = true)
            .replace("Sınırlı", "Limited", ignoreCase = true)
            .replace("Uygun", "Suitable", ignoreCase = true)
            .replace("İrtifa", "Altitude", ignoreCase = true)
            .replace("Yer / Pist", "Surface / Runway", ignoreCase = true)
    }

    fun referenceRuleText(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var out = raw
        RULE_REPLACEMENTS.forEach { (trKey, enVal) ->
            out = out.replace(trKey, enVal, ignoreCase = true)
        }
        return convertNumbersToEn(out)
    }

    fun cloudImpactText(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var out = raw
        CLOUD_IMPACT_REPLACEMENTS.forEach { (trKey, enVal) ->
            out = out.replace(trKey, enVal, ignoreCase = true)
        }
        return convertNumbersToEn(out)
    }

    fun technicalNoteTitle(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        return when {
            raw.contains("Yer/Pist Bulut Sınırı", ignoreCase = true) -> "Surface/Runway Cloud Ceiling Boundary"
            raw.contains("Buzlanma Kuralı", ignoreCase = true) -> "Icing Rule"
            raw.contains("Rüzgar Kayması", ignoreCase = true) -> "Wind Shear"
            raw.contains("Pencere Pik Kuralı", ignoreCase = true) -> "Window Peak Rule"
            raw.contains("Model Ayrışması", ignoreCase = true) -> "Model Divergence"
            raw.equals("Not", ignoreCase = true) -> "Note"
            else -> raw
        }
    }

    fun technicalNoteDetail(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        var out = raw
        TECH_NOTE_REPLACEMENTS.forEach { (trKey, enVal) ->
            out = out.replace(trKey, enVal, ignoreCase = true)
        }
        return convertNumbersToEn(out)
    }

    fun statusOrErrorMessage(raw: String, lang: AppLanguage): String {
        if (lang == AppLanguage.TR) return raw
        REGEX_UPDATED_BANNER.matchEntire(raw)?.let { return "Updated (${timestamp(it.groupValues[1], lang)})" }
        REGEX_NEW_DATA_BANNER.matchEntire(raw)?.let { return "Sheet updated with new data (${timestamp(it.groupValues[1], lang)})" }
        REGEX_CONNECTED_BANNER.matchEntire(raw)?.let { return "Live sheet connected (${timestamp(it.groupValues[1], lang)})" }
        REGEX_CSV_LOADED_BANNER.matchEntire(raw)?.let { return "CSV sheet loaded (${timestamp(it.groupValues[1], lang)})" }
        REGEX_DEFAULT_CONNECTED_BANNER.matchEntire(raw)?.let { return "Default live Keşan sheet connected (${timestamp(it.groupValues[1], lang)})" }
        REGEX_HTTP_ERROR.matchEntire(raw)?.let {
            return "Failed to download spreadsheet (HTTP ${it.groupValues[1]}). Check the URL and sharing permissions."
        }
        return when {
            raw.contains("Canlı bağlantı kurulamadı") -> "Could not reach live sheet; showing cached data."
            raw.contains("Çevrimdışı yerleşik Keşan") -> "Reverted to offline bundled Keşan snapshot."
            raw.contains("E-tablo yenilenemedi") -> "Could not refresh spreadsheet."
            raw.contains("E-tablo bağlantısı başarısız") -> "Failed to connect spreadsheet."
            raw.contains("CSV dosyası ayrıştırılamadı") -> "Could not parse CSV file."
            raw.contains("Sıfırlama başarısız") -> "Reset failed."
            raw.contains("E-tablo verileri yüklenemedi") -> "Failed to load spreadsheet data."
            raw.contains("Geçerli bir Google E-Tablo") -> "Enter a valid Google Sheets or CSV URL (https://...)."
            raw.contains("E-tablo içeriği boş") -> "Spreadsheet content is empty."
            raw.contains("E-tablo HTML döndürdü") -> "Spreadsheet returned HTML. Ensure sharing is set to \"Anyone with the link can view\"."
            raw.contains("beklenen Keşan Meteoroloji formatında değil") -> "Spreadsheet does not match expected Keşan Meteorology format."
            raw.contains("geçerli Keşan meteoroloji verisi bulunamadı") -> "No valid Keşan meteorological data found in spreadsheet."
            raw.contains("Seçilen dosya çok büyük") -> "Selected file is too large (max 2 MB). Please choose a valid CSV file."
            raw.contains("Seçilen CSV dosyası okunamadı") -> "Could not read selected CSV file."
            else -> raw
        }
    }

    private fun translateCruiseScopeHint(raw: String): String = when {
        raw.contains("üstten yağış", ignoreCase = true) -> "overhead precip/convective hazard"
        raw.contains("tırmanış ve seyir", ignoreCase = true) -> "climb & cruise restricted"
        raw.contains("seyir irtifası", ignoreCase = true) -> "cruise level restricted"
        raw.contains("tırmanış/pist", ignoreCase = true) -> "climb/runway restricted (cruise clear)"
        else -> raw
    }

    private fun convertNumbersToEn(input: String): String {
        val withDots = REGEX_DECIMAL_COMMA.replace(input) { "${it.groupValues[1]}.${it.groupValues[2]}" }
        return REGEX_THOUSANDS_DOT_FT.replace(withDots) { "${it.groupValues[1]},${it.groupValues[2]}" }
    }

    private val CLOUD_REPLACEMENTS = listOf(
        "Yüksek Katman (Sirrüs/Sirrostratüs)" to "High Layer (Cirrus/Cirrostratus)",
        "Yüksek Katman (Sirüs/Sirostratüs)" to "High Layer (Cirrus/Cirrostratus)",
        "Orta Katman (Altostratüs/Altokümülüs)" to "Mid Layer (Altostratus/Altocumulus)",
        "Alçak Katman (Stratüs/Stratokümülüs)" to "Low Layer (Stratus/Stratocumulus)",
        "Kule Kümülüs / CB (TCU/CB)" to "Towering Cumulus / CB (TCU/CB)",
        "Kule Kümülüs (TCU)" to "Towering Cumulus (TCU)",
        "Boş / İnce Stratiform" to "Clear / Thin Stratiform",
        "Yoğun Nemli Stratiform" to "Dense Moist Stratiform",
        "Aşırı Soğumuş / Buzlanma" to "Supercooled / Icing",
        "İnce Stratiform" to "Thin Stratiform",
        "Alçak Stratiform" to "Low Stratiform",
        "Kümülonimbus" to "Cumulonimbus",
        "Nimbostratüs" to "Nimbostratus",
        "Sirrostratüs" to "Cirrostratus",
        "Sirostratüs" to "Cirrostratus",
        "Sirrokümülüs" to "Cirrocumulus",
        "Sirrüs" to "Cirrus",
        "Sirüs" to "Cirrus",
        "Altostratüs" to "Altostratus",
        "Altokümülüs" to "Altocumulus",
        "Stratokümülüs" to "Stratocumulus",
        "Stratüs" to "Stratus",
        "Kümülüs" to "Cumulus",
        "Yüksek Katman" to "High Layer",
        "Orta Katman" to "Mid Layer",
        "Alçak Katman" to "Low Layer",
        "Parçalı Bulutlu" to "Partly Cloudy",
        "Çok Bulutlu" to "Mostly Cloudy",
        "Az Bulutlu" to "Few Clouds",
        "Bulutlu" to "Cloudy",
        "Kapalı" to "Overcast",
        "Bulutsuz" to "Clear",
        "Açık" to "Clear",
        "Yok" to "None"
    )

    private val PRECIP_REPLACEMENTS = listOf(
        "Gök Gürültülü Sağanak" to "Thunderstorm Showers",
        "Karla Karışık Yağmur" to "Sleet / Rain & Snow",
        "Donan Yağmur" to "Freezing Rain",
        "Sulu Kar" to "Sleet",
        "Eser Yağış" to "Trace Precip.",
        "Hafif Çisenti" to "Light Drizzle",
        "Hafif Sağanak" to "Light Showers",
        "Kuvvetli Sağanak" to "Heavy Showers",
        "Kuvvetli Yağmur" to "Heavy Rain",
        "Hafif Yağmur" to "Light Rain",
        "Orta Yağmur" to "Moderate Rain",
        "Şiddetli Yağmur" to "Heavy Rain",
        "Sağanak Yağmur" to "Rain Showers",
        "Hafif Kar" to "Light Snow",
        "Orta Kar" to "Moderate Snow",
        "Şiddetli Kar" to "Heavy Snow",
        "Kar Yağışı" to "Snow",
        "Sağanak" to "Showers",
        "Çisenti" to "Drizzle",
        "Yağmur" to "Rain",
        "Fırtına" to "Thunderstorm",
        "Oraj" to "Thunderstorm",
        "Dolu" to "Hail",
        "Kar" to "Snow",
        "mm/sa" to "mm/h",
        "Yok" to "None"
    )

    private val CLOUD_IMPACT_REPLACEMENTS = listOf(
        "Düşük Risk — Görüş/irtifa sınırlı değil" to "Low Risk — No visibility/altitude restriction",
        "Orta Risk — Görüş düşüşü / hafif buzlanma" to "Moderate Risk — Reduced visibility / light icing",
        "Düşük (<%45) / Orta (≥%45) Risk — Konvektif türbülans" to "Low (<45%) / Moderate (≥45%) Risk — Convective turbulence",
        "Yüksek Risk — Şiddetli türbülans, yıldırım, dolu" to "High Risk — Severe turbulence, lightning, hail",
        "Yüksek Risk — Gövde ve pervane buzlanması" to "High Risk — Airframe & propeller icing",
        "Düşük Risk" to "Low Risk",
        "Orta Risk" to "Moderate Risk",
        "Yüksek Risk" to "High Risk"
    )

    private val RULE_REPLACEMENTS = listOf(
        "Riskli Bulut/Buzlanma = Yüksek" to "Cloud Risk / Icing = High",
        "Riskli Bulut = Orta" to "Cloud Risk = Moderate",
        "Türbülans = Yüksek" to "Turbulence = High",
        "Orta Türbülans, Orta Buzlanma ve <0,5 mm/sa eser yağış Sınırlı yapmaz" to "Moderate Turbulence, Moderate Icing, and <0.5 mm/h trace precip do not trigger Limited",
        "üst/kendi seviyede" to "at/above level",
        "üst seviyelerde" to "at upper levels",
        "Orta/Şiddetli/Sağanak/Dolu/Kar (Hafif Kar hariç)" to "Moderate/Heavy/Showers/Hail/Snow (excl. Light Snow)",
        "(Hafif Yağmur/Hafif Kar)" to "(Light Rain/Light Snow)",
        "(Hafif Yağmur/Kar)" to "(Light Rain/Snow)",
        "Pist 02/20 Sürekli Yan" to "RWY 02/20 Sustained Crosswind",
        "Hamle Yan" to "Gust Crosswind",
        "/ Karşı" to "/ Headwind",
        "Sürekli >" to "Sustained >",
        "Hamle >" to "Gust >",
        "Sınırlı:" to "Limited:",
        "VEYA" to "OR",
        "eser yağış Uygun" to "trace precip is Suitable",
        "yalnız kendi seviyesini Sınırlı yapar" to "makes only its own level Limited",
        "o irtifa ve altını Uygun Değil yapar" to "makes that altitude and all lower levels Unsuitable",
        "Yalnız Yer/Pist satırında canlı METAR öncelikli değer" to "Live METAR-prioritized value on Surface/RWY row only",
        "mm/sa" to "mm/h",
        "veya" to "or"
    )

    private val TECH_NOTE_REPLACEMENTS = listOf(
        "Yalnızca <2.500 ft GNSS altındaki bulut yer katmanında gösterilir (sis/görüş mesafesi değerlendirmeye dahil edilmez); ≥2.500 ft bulutlar kendi irtifa satırına yazılır." to
            "Only clouds below 2,500 ft GNSS appear on the surface layer (fog/visibility is excluded); clouds ≥2,500 ft are listed on their respective altitude rows.",
        "Yalnızca ≤ 0 °C sıcaklıkta görünür nem (bulut içi, yağış veya sis) varsa Orta/Yüksek değerlendirilir; açık/kuru havada Düşük. Orta buzlanma tek başına Uçuş Durumunu Sınırlı yapmaz (Uygun kalır); yalnızca Yüksek buzlanma Uygun Değil yapar." to
            "Evaluated as Moderate/High only when visible moisture (in-cloud, precipitation, or fog) occurs at ≤ 0 °C; Low in clear/dry air. Moderate icing alone does not downgrade flight status (remains Suitable); only High icing triggers Unsuitable.",
        "Türbülans sütunuyla birlikte değerlendirilir (ardışık katmanlar arası ≥ 15 kt/2.500 ft hız farkı veya ≥ 60° yön kayması = en az Orta; ≥ 25 kt = Yüksek). Türbülans yalnızca Yüksek olduğunda Uçuş Durumunu Sınırlı yapar (Uygun Değil yapmaz; Orta türbülans etkilemez)." to
            "Evaluated alongside Turbulence (≥ 15 kt/2,500 ft speed delta or ≥ 60° directional shift between adjacent layers = at least Moderate; ≥ 25 kt = High). Only High turbulence triggers Limited (never Unsuitable; Moderate has no restriction).",
        "Bölüm 1'de rüzgar, hamle, türbülans, buzlanma ve yağış riski için geçerlilik penceresindeki en kötü saat (pik) değeri esas alınır." to
            "Section 1 uses the worst-case (peak) hourly value within the validity window for wind, gust, turbulence, icing, and precipitation risk.",
        "Kaynaklar arası rüzgar makası <12 kt Düşük, 12–15,5 kt Orta, ≥15,6 kt (veya ≥3 kaynak yağış/buzlanma/bulut riskinde ayrışırsa) Yüksek uyarısı verilir." to
            "Inter-model wind spread <12 kt is Low, 12–15.5 kt Moderate, and ≥15.6 kt (or ≥3 models disagreeing on precip/icing/cloud risk) triggers High divergence."
    )
}
