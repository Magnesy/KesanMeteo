package com.example

import com.example.data.model.AltitudeBand
import com.example.data.model.AppLanguage
import com.example.data.model.CorridorWindowMode
import com.example.data.model.FlightSuitability
import com.example.data.model.RiskLevel
import com.example.data.model.SurfaceWindAdvisoryLevel
import com.example.data.model.evaluateSection2PrecipitationSuitability
import com.example.data.model.isVerticalFalloutPrecipitation
import com.example.data.parser.KesanSheetParser
import com.example.data.repository.WeatherRepository
import com.example.ui.components.MeteoFormat
import com.example.ui.i18n.MeteoI18n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class KesanSheetParserTest {

    @Test
    fun parsesUpdated31DecTwelveHourSpreadsheetWithTafAndThirteenTimestamps() {
        val csvFile = File("src/main/assets/kesan_meteoroloji.csv")
        assertTrue("Bundled CSV must exist", csvFile.exists())
        val report = KesanSheetParser.parse(csvFile.readText(Charsets.UTF_8))

        assertEquals("Keşan Havaalanı", report.stationName)
        assertEquals("40.787556, 26.606903", report.coordinates)
        assertEquals("31.12.2026 13:25 TSİ", report.lastUpdated)
        assertEquals("14:00–17:00 TSİ", report.validityWindow)
        assertEquals(12, report.profileSpanHoursFromSheet)
        assertEquals(12, report.profileSpanHours)
        assertEquals("Düşük", report.modelDivergenceLabel)
        assertEquals("Maks. Yer Rüzgar Farkı: 6,1 kt", report.modelDivergenceDetail)
        assertEquals(RiskLevel.LOW, report.modelDivergenceRisk)
        assertEquals(1022, report.dailyQnhHpa)
        assertEquals("~9.300 ft", report.freezingLevelRaw)
        assertEquals(9300, report.freezingLevelFt)
        assertEquals("~6.000 ft", report.plusFourLevelRaw)
        assertEquals(6000, report.plusFourLevelFt)
        assertEquals("08:37 TSİ", report.sunriseRaw)
        assertEquals("17:55 TSİ", report.sunsetRaw)
        assertEquals("GENEL UÇUŞ ELVERİŞLİLİĞİ (3 SAAT)", report.generalSuitabilityLabel)
        assertEquals(FlightSuitability.SUITABLE, report.generalSuitability)
        assertEquals("Uygun (Tüm Seviyeler)", report.generalSuitabilityRaw)
        assertEquals("METEOROLOJİK RİSK (TÜM SAATLİK PROFİL)", report.meteorologicalRiskLabel)
        assertEquals(RiskLevel.MODERATE, report.meteorologicalRisk)
        // Direct 3-hour risk KPI from spreadsheet
        assertEquals("METEOROLOJİK RİSK (3 SAAT)", report.threeHourRiskLabel)
        assertEquals("Düşük Risk", report.threeHourRiskRawFromSheet)
        assertEquals(RiskLevel.LOW, report.threeHourRiskFromSheet)
        assertEquals(RiskLevel.LOW, report.threeHourRisk)

        assertEquals(206, report.surfaceWindDirectionDeg)
        assertEquals(9.8, report.surfaceWindSpeedKt, 0.01)
        assertEquals(16.0, report.surfaceWindGustKt, 0.01)
        assertEquals(1.0, report.sustainedCrosswindKt, 0.01)
        assertEquals(9.7, report.sustainedHeadwindKt, 0.01)
        assertEquals(1.7, report.gustCrosswindKt, 0.01)
        assertEquals(15.9, report.gustHeadwindKt, 0.01)

        // All 11 altitude levels parsed; QNH only at surface, gust populated at all levels, all SUITABLE in 3h window
        assertEquals(11, report.altitudeLayers.size)
        assertEquals(
            listOf(0, 2500, 3000, 4000, 5000, 8000, 10000, 14000, 18000, 20000, 22000),
            report.altitudeLayers.map { it.altitudeFeet }
        )
        assertEquals(1022, report.altitudeLayers.first().pressureHpa)
        assertEquals(13.0, report.altitudeLayers.first().temperatureC, 0.01)
        assertEquals(72, report.altitudeLayers.first().humidityPct)
        assertTrue(
            "Upper altitudes (2.500–22.000 ft) have empty QNH cells",
            report.altitudeLayers.drop(1).all { it.pressureHpa == null }
        )
        assertTrue(
            "All 11 levels have wind gust values populated",
            report.altitudeLayers.all { it.windGustKt != null }
        )
        assertEquals(0, report.altitudeLayers.count { AltitudeBand.RESTRICTED.matches(it) })

        val layer22k = report.altitudeLayers.first { it.altitudeFeet == 22000 }
        assertEquals(35.6, layer22k.windSpeedKt, 0.01)
        assertEquals(40.9, layer22k.windGustKt ?: -1.0, 0.01)
        assertEquals(-24.1, layer22k.temperatureC, 0.01)
        assertEquals("Stratiform (CI/CS)", layer22k.cloudType)
        assertEquals(FlightSuitability.SUITABLE, layer22k.suitability)

        // Zero-gap altitude band partitioning aligned 1:1 with spreadsheet 12h bands (5 + 3 + 3 = 11)
        assertEquals(11, report.altitudeLayers.count { AltitudeBand.ALL.matches(it.altitudeFeet) })
        assertEquals(5, report.altitudeLayers.count { AltitudeBand.LOW.matches(it.altitudeFeet) })
        assertEquals(3, report.altitudeLayers.count { AltitudeBand.MID.matches(it.altitudeFeet) })
        assertEquals(3, report.altitudeLayers.count { AltitudeBand.HIGH.matches(it.altitudeFeet) })

        // Updated 12-hour altitude band summary side panel (5 rows) including Maks. Bulut (%) & 12S En Kötü Durum
        assertEquals(5, report.tenHourBandSummaries.size)
        val bandSurface = report.tenHourBandSummaries[0]
        assertEquals("Yer / Pist (10 m)", bandSurface.bandLabel)
        assertEquals(8.1, bandSurface.avgWindKt, 0.01)
        assertEquals(9.8, bandSurface.maxWindKt, 0.01)
        assertEquals(16.0, bandSurface.maxGustKt, 0.01)
        assertEquals(7.9, bandSurface.minTempC, 0.01)
        assertEquals(13.3, bandSurface.maxTempC, 0.01)
        assertEquals(5.4, bandSurface.minFeelsLikeC ?: -99.0, 0.01)
        assertEquals(12.4, bandSurface.maxFeelsLikeC ?: -99.0, 0.01)
        assertEquals(50, bandSurface.maxCloudCoveragePct)
        assertEquals(FlightSuitability.LIMITED, bandSurface.worstSuitability)
        assertEquals("15:00 TSİ · 206° (Y/K 1,0/9,7)", bandSurface.peakWindDetail)

        val bandLow = report.tenHourBandSummaries[1]
        assertEquals(29.5, bandLow.maxWindKt, 0.01)
        assertEquals(33.9, bandLow.maxGustKt, 0.01)
        assertEquals(36, bandLow.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, bandLow.worstSuitability)
        assertEquals("02:00 TSİ · 225° · 2.500 ft", bandLow.peakWindDetail)

        val bandOverall = report.overallTenHourBandSummary
        assertNotNull(bandOverall)
        assertEquals(36.2, bandOverall!!.maxWindKt, 0.01)
        assertEquals(41.6, bandOverall.maxGustKt, 0.01)
        assertEquals(-24.2, bandOverall.minTempC, 0.01)
        assertEquals(13.3, bandOverall.maxTempC, 0.01)
        assertEquals(50, bandOverall.maxCloudCoveragePct)
        assertEquals(74, report.overallTenHourTotalCloudPeakPct)
        assertEquals(FlightSuitability.LIMITED, bandOverall.worstSuitability)

        // Corridor evaluations in 3S vs 12S mode (12S uses exact spreadsheet 12h wind, temp, cloud %, AND worst status)
        val low3h = report.evaluateCorridorBand(AltitudeBand.LOW, CorridorWindowMode.THREE_HOUR)
        assertEquals(20.1, low3h.maxWindKt, 0.01)
        assertEquals(23.1, low3h.maxGustKt ?: -1.0, 0.01)
        assertEquals(23, low3h.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, low3h.worstSuitability)
        assertNull(low3h.firstRestrictedHourIndex)

        val low12h = report.evaluateCorridorBand(AltitudeBand.LOW, CorridorWindowMode.TEN_HOUR)
        assertEquals(29.5, low12h.maxWindKt, 0.01)
        assertEquals(33.9, low12h.maxGustKt ?: -1.0, 0.01)
        assertEquals(50, low12h.maxCloudCoveragePct)
        assertEquals(FlightSuitability.LIMITED, low12h.worstSuitability)
        assertEquals(1, low12h.restrictedHourCount)
        assertEquals(12, low12h.firstRestrictedHourIndex) // 02:00 TSİ
        assertEquals(3.9, low12h.minTempC, 0.01)
        assertEquals(13.3, low12h.maxTempC, 0.01)
        assertEquals("02:00 TSİ · 225° · 2.500 ft", low12h.peakWindDetail)

        val mid12h = report.evaluateCorridorBand(AltitudeBand.MID, CorridorWindowMode.TEN_HOUR)
        assertEquals(31.6, mid12h.maxWindKt, 0.01)
        assertEquals(36.3, mid12h.maxGustKt ?: -1.0, 0.01)
        assertEquals(4, mid12h.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, mid12h.worstSuitability)
        assertNull(mid12h.firstRestrictedHourIndex)
        assertEquals(-7.8, mid12h.minTempC, 0.01)
        assertEquals(2.6, mid12h.maxTempC, 0.01)

        val high12h = report.evaluateCorridorBand(AltitudeBand.HIGH, CorridorWindowMode.TEN_HOUR)
        assertEquals(36.2, high12h.maxWindKt, 0.01)
        assertEquals(41.6, high12h.maxGustKt ?: -1.0, 0.01)
        assertEquals(18, high12h.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, high12h.worstSuitability)
        assertNull(high12h.firstRestrictedHourIndex)
        assertEquals(-24.2, high12h.minTempC, 0.01)
        assertEquals(-13.4, high12h.maxTempC, 0.01)

        // Backwards compatibility of persisted preference codes ("10h" & "12h" both map to full-profile mode)
        assertEquals(CorridorWindowMode.TEN_HOUR, CorridorWindowMode.fromCode("10h"))
        assertEquals(CorridorWindowMode.TEN_HOUR, CorridorWindowMode.fromCode("12h"))
        assertEquals(CorridorWindowMode.THREE_HOUR, CorridorWindowMode.fromCode("3h"))

        // Live visibility, raw METAR, AND TAF table (4 nearby airfields)
        assertEquals(4, report.nearbyMetars.size)
        assertEquals(listOf("LGAL", "LTBH", "LTBU", "LTFK"), report.nearbyMetars.map { it.icaoCode })
        assertTrue("All 4 nearby airfields must have TAF parsed cleanly", report.nearbyMetars.all { it.hasTaf })
        assertTrue("rawMetar must NOT contain TAF text", report.nearbyMetars.none { it.rawMetar.contains("TAF", ignoreCase = true) })

        val lgal = report.nearbyMetars[0]
        assertEquals("LGAL (Dedeağaç)", lgal.stationLabel)
        assertEquals("12:50", lgal.obsTimeTrtLabel)
        assertEquals("220° 5 kt", lgal.windSummary(AppLanguage.TR))
        assertEquals("Q1022", lgal.qnhLabel)
        assertEquals(RiskLevel.LOW, lgal.visibilityRisk)
        assertEquals(35L, lgal.ageMinutesRelativeTo(report.lastUpdated))
        assertFalse(lgal.isStale(report.lastUpdated))
        assertEquals("11:00", lgal.tafIssueTimeTrtLabel)
        assertEquals("12–21", lgal.tafValidityTrtLabel)
        assertEquals("12–21 · 190° 13 kt · FEW025", lgal.tafCompactSummary(AppLanguage.TR))
        assertEquals(RiskLevel.LOW, lgal.tafRisk(report.lastUpdated))

        val ltbh = report.nearbyMetars[1]
        assertEquals("12:50", ltbh.obsTimeTrtLabel)
        assertEquals("VRB 2 kt", ltbh.windSummary(AppLanguage.TR))
        assertEquals("Q1022", ltbh.qnhLabel)
        assertEquals("09–09", ltbh.tafValidityTrtLabel)
        // LTBH BECMG 3109/3112 (12–15 TSİ) is still in progress at 13:25 TSİ
        assertEquals("09–09 · 160° 8 kt → 12–15 CAVOK", ltbh.tafCompactSummary(AppLanguage.TR, report.lastUpdated))
        assertEquals(RiskLevel.LOW, ltbh.tafRisk(report.lastUpdated))

        val ltbu = report.nearbyMetars[2]
        assertEquals("12:50", ltbu.obsTimeTrtLabel)
        assertEquals("210° 6 kt", ltbu.windSummary(AppLanguage.TR))
        assertEquals("Q1021", ltbu.qnhLabel)
        assertEquals(RiskLevel.LOW, ltbu.visibilityRisk)
        assertEquals("09–09", ltbu.tafValidityTrtLabel)
        // Without reference timestamp, shows full historical sequence; with report timestamp (13:25 TSİ),
        // BECMG 3106/3109 (09–12 TSİ) already completed so active CAVOK is foregrounded cleanly
        assertEquals("09–09 · VRB 2 kt · 1,2 km Sis → 09–12 CAVOK", ltbu.tafCompactSummary(AppLanguage.TR))
        assertEquals("09–09 · VRB 2 kt · 1.2 km Fog → 09–12 CAVOK", ltbu.tafCompactSummary(AppLanguage.EN))
        assertEquals("09–09 · VRB 2 kt · CAVOK (09–12 sonrası)", ltbu.tafCompactSummary(AppLanguage.TR, report.lastUpdated))
        assertEquals("09–09 · VRB 2 kt · CAVOK (after 09–12)", ltbu.tafCompactSummary(AppLanguage.EN, report.lastUpdated))
        // BECMG 3106/3109 CAVOK already completed by 13:25 TRT (10:25Z), so active TAF risk is LOW
        assertEquals(RiskLevel.LOW, ltbu.tafRisk(report.lastUpdated))

        val ltfk = report.nearbyMetars[3]
        assertEquals("12:50", ltfk.obsTimeTrtLabel)
        assertEquals("200° 8 kt", ltfk.windSummary(AppLanguage.TR))
        assertEquals("Q1022", ltfk.qnhLabel)
        assertFalse(ltfk.isStale(report.lastUpdated))
        assertEquals("12–21 · 190° 8 kt → 15–17 CAVOK", ltfk.tafCompactSummary(AppLanguage.TR, report.lastUpdated))

        // 13 hourly cloud profiles spanning 12 hours (14:00–02:00 TSİ), with Pist 02/20 wind, ground temps, AND hourly humidity (%)
        assertEquals(13, report.hourlyCloudProfile.size)
        assertEquals("14:00", report.hourlyCloudProfile.first().shortHour)
        assertEquals("02:00", report.hourlyCloudProfile.last().shortHour)
        assertTrue("All 13 timestamps must include runway wind", report.hourlyCloudProfile.all { it.hasRunwayWind })
        assertTrue("All 13 timestamps must include ground temps", report.hourlyCloudProfile.all { it.hasSurfaceTemperature })
        assertTrue("All 13 timestamps must include surface humidity", report.hourlyCloudProfile.all { it.surfaceHumidityPct != null })
        assertEquals(13.2, report.hourlyCloudProfile.first().surfaceTempC ?: -99.0, 0.01)
        assertEquals(12.3, report.hourlyCloudProfile.first().feelsLikeTempC ?: -99.0, 0.01)
        assertEquals(70, report.hourlyCloudProfile.first().surfaceHumidityPct)
        assertEquals(9.6, report.hourlyCloudProfile.last().surfaceTempC ?: -99.0, 0.01)
        assertEquals(7.3, report.hourlyCloudProfile.last().feelsLikeTempC ?: -99.0, 0.01)
        assertEquals(77, report.hourlyCloudProfile.last().surfaceHumidityPct)
        assertEquals(1800, report.hourlyCloudProfile[0].layer1?.baseFt)
        assertEquals(2, report.hourlyCloudProfile[0].activeBands.size)
        assertEquals(3, report.hourlyCloudProfile[2].activeBands.size) // 16:00 has 3 layers

        // Separate 3h (14:00–17:00) vs 12h (14:00–02:00) cloud coverage ranges
        val cloud3h = report.threeHourCloudCoverageRange
        assertNotNull(cloud3h)
        assertEquals(52, cloud3h!!.first)
        assertEquals(60, cloud3h.second)

        // Everyday 12-hour ground weather outlook summary
        val outlook = report.groundWeatherOutlook
        assertNotNull(outlook)
        assertTrue(outlook!!.hasTemperatureData)
        assertFalse(outlook.hasWindAdvisory)
        assertEquals(7.9, outlook.minTempC ?: -99.0, 0.01)
        assertEquals(13.3, outlook.maxTempC ?: -99.0, 0.01)
        assertEquals(5.4, outlook.minFeelsLikeC ?: -99.0, 0.01)
        assertEquals(12.4, outlook.maxFeelsLikeC ?: -99.0, 0.01)
        assertEquals(13.2, outlook.currentTempC ?: -99.0, 0.01)
        assertEquals(12.3, outlook.currentFeelsLikeC ?: -99.0, 0.01)
        assertEquals(SurfaceWindAdvisoryLevel.NONE, outlook.windAdvisoryLevel)
        assertEquals(9.8, outlook.peakWindSustainedKt, 0.01)
        assertEquals(16.0, outlook.peakWindGustKt, 0.01)

        // Section 3: 1 critical alert (02:00 TSİ Yer/Pist Sınırlı), summary note captured, NOT truncated
        assertEquals(1, report.criticalAlerts.size)
        assertEquals("02:00", report.criticalAlerts.first().shortHour)
        assertEquals(FlightSuitability.LIMITED, report.criticalAlerts.first().suitability)
        assertFalse("Section 3 is complete and must not be marked truncated", report.isAlertsListTruncated)
        assertTrue(report.criticalAlertsSummaryNote.contains("toplam 1 kritik/buzlanma kaydı"))
        assertEquals(
            "Total 1 critical/icing record detected in the forecast window (all listed above).",
            MeteoI18n.alertsSummaryNote(report.criticalAlertsSummaryNote, AppLanguage.EN)
        )

        // Hourly flight window summary: 14:00–01:00 clear, 02:00 restricted (Pist)
        assertEquals(
            "14:00–01:00 tüm seviyelerde uygun • 02:00 kısmi kısıtlı (Pist)",
            report.flightWindowSummaryText
        )

        // 12-hour Hero summary: 13 timestamps spanning 12h (14:00–02:00)
        val hero12h = report.tenHourHeroSummary
        assertNotNull(hero12h)
        assertEquals(13, hero12h!!.hourCount)
        assertEquals(12, hero12h.spanHours)
        assertEquals("14:00–02:00", hero12h.windowLabel)
        assertEquals(FlightSuitability.LIMITED, hero12h.suitability)
        assertEquals(1, hero12h.restrictedHourCount)
        assertEquals("Pist", hero12h.restrictedAltitudesLabel)
        assertEquals(44, hero12h.minCloudCoveragePct)
        assertEquals(74, hero12h.maxCloudCoveragePct)
        assertEquals("", hero12h.worstPrecipitation)

        // Report age & staleness check (31.12.2026 13:25 TRT = UTC+3)
        val trt = TimeZone.getTimeZone("GMT+3")
        val freshTime = Calendar.getInstance(trt).apply {
            set(2026, Calendar.DECEMBER, 31, 14, 25, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val staleTime = Calendar.getInstance(trt).apply {
            set(2026, Calendar.DECEMBER, 31, 14, 50, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val futureTime = Calendar.getInstance(trt).apply {
            set(2026, Calendar.DECEMBER, 31, 13, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals(60L, report.reportAgeMinutes(freshTime))
        assertFalse(report.isReportStale(thresholdMinutes = 75L, nowMillis = freshTime))
        assertEquals(85L, report.reportAgeMinutes(staleTime))
        assertTrue(report.isReportStale(thresholdMinutes = 75L, nowMillis = staleTime))
        assertNull(report.reportAgeMinutes(futureTime))
        assertFalse(report.isReportStale(thresholdMinutes = 75L, nowMillis = futureTime))

        // Section 4: 6 full-atmosphere models sum to ~100%, 2 surface-only models keep null overallReliabilityPct + raw text
        assertEquals(8, report.modelReliabilities.size)
        assertEquals(100.0, report.modelReliabilities.sumOf { it.cloudWeightPct }, 0.3)
        assertEquals(100.0, report.modelReliabilities.sumOf { it.windWeightPct }, 0.3)
        val fullAtmModels = report.modelReliabilities.filterNot { it.isSurfaceOnly }
        val surfaceOnlyModels = report.modelReliabilities.filter { it.isSurfaceOnly }
        assertEquals(6, fullAtmModels.size)
        assertEquals(100.0, fullAtmModels.sumOf { it.overallReliabilityPct ?: 0.0 }, 0.3)
        assertEquals(2, surfaceOnlyModels.size)
        assertTrue(surfaceOnlyModels.all { it.overallReliabilityPct == null && it.overallReliabilityRaw == "Yalnızca Yer (Böl. 2)" })

        assertEquals("Météo-France ARPEGE-EU (17,0%)", report.mostReliableGeneral)
        assertEquals("MGM / Hezarfen (12,7%)", report.mostReliableSurface)
        assertEquals(5, report.cloudTypeReferences.size)
        assertEquals(5, report.evaluationRules.size)
        assertEquals(5, report.technicalNotes.size)
    }

    @Test
    fun parsesDirectThreeHourRiskAndFullProfileRiskIndependently() {
        val mixedRiskCsv = """
            KEŞAN HAVAALANI METEOROLOJİ ANALİZİ VE HARMANLANMIŞ TAHMİN PANELİ
            Keşan Havaalanı (40.787556, 26.606903 — 5 km) | 30.12.2026 19:40 TSİ | Akşam Penceresi: 20:00–23:00 TSİ | Model Ayrışması: Düşük
            GÜNLÜK QNH (hPa),GENEL UÇUŞ ELVERİŞLİLİĞİ (3 SAAT),METEOROLOJİK RİSK (TÜM SAATLİK PROFİL),YER RÜZGARI (PİST 02/20),EN GÜVENİLİR AKTİF KAYNAK,DONMA SEVİYESİ (0 °C / +4 °C),METEOROLOJİK RİSK (3 SAAT)
            1024 hPa,Uygun (Tüm Seviyeler),Yüksek Risk,167° 4 kt (Hamle 5 kt),Genel: UKMO (16%),0 °C: ~7.200 ft,Düşük Risk

            İRTİFA BAZLI HARMANLANMIŞ METEOROLOJİ PROFİLİ
            İrtifa (10k Altı GNSS / 10k+ QNE),QNH (hPa),Bulut Kapalılığı (%),Bulut Taban–Tavan Aralığı (ft),Bulut Tipi,Riskli Bulut Durumu,Rüzgar Yönü (°),Rüzgar Hızı (kt),Hamle (kt),Sıcaklık (Pencere Ort. °C),Nem (Pencere Ort. %),Türbülans,Buzlanma Riski,Yağış,Uçuş Elverişliliği
            Yer / Pist (10 m),1024,5%,Yok,Bulutsuz,Düşük,167,"4,0","5,0","6,4",85%,Düşük,Düşük,Yok,Uygun

            SAATLİK ÇOK KATMANLI BULUT PROFİLİ
            Saat (TSİ),1. Katman Taban (ft),1. Katman Tavan (ft),1. Katman Kalınlığı (ft),2. Katman Taban (ft),2. Katman Tavan (ft),2. Katman Kalınlığı (ft),3. Katman Taban (ft),3. Katman Tavan (ft),3. Katman Kalınlığı (ft),4+ Ek Katman / Özet,Toplam Kapalılık (%),Bulut Tipi ve İçeriği,Yağış (Tip / mm),Bulut Riski
            20:00 TSİ,,,0,,,0,,,0,Bulutsuz,5%,Bulutsuz,Yok,Düşük
        """.trimIndent()

        val report = KesanSheetParser.parse(mixedRiskCsv)
        assertEquals(RiskLevel.HIGH, report.meteorologicalRisk)
        assertEquals("Yüksek Risk", report.meteorologicalRiskRaw)
        assertEquals(RiskLevel.LOW, report.threeHourRiskFromSheet)
        assertEquals(RiskLevel.LOW, report.threeHourRisk)
        assertEquals("Düşük Risk", report.threeHourRiskRaw)
    }

    @Test
    fun evaluatesEverydaySurfaceWindAdvisoriesAndOfflineEnglishTranslations() {
        val windyCsv = """
            KEŞAN HAVAALANI METEOROLOJİ ANALİZİ VE HARMANLANMIŞ TAHMİN PANELİ
            Keşan Havaalanı (40.787556, 26.606903 — 5 km) | 30.12.2026 17:10 TSİ | İkindi Penceresi: 17:00–20:00 TSİ | Model Ayrışması: Düşük
            GÜNLÜK QNH (hPa),GENEL UÇUŞ ELVERİŞLİLİĞİ (3 SAAT),METEOROLOJİK RİSK (TÜM SAATLİK PROFİL),YER RÜZGARI (PİST 02/20),EN GÜVENİLİR AKTİF KAYNAK
            1015 hPa,Sınırlı (1 Seviye),Yüksek Risk,210° 20 kt (Hamle 36 kt),Genel: UKMO (16%)

            İRTİFA BAZLI HARMANLANMIŞ METEOROLOJİ PROFİLİ
            İrtifa (10k Altı GNSS / 10k+ QNE),QNH (hPa),Bulut Kapalılığı (%),Bulut Taban–Tavan Aralığı (ft),Bulut Tipi,Riskli Bulut Durumu,Rüzgar Yönü (°),Rüzgar Hızı (kt),Hamle (kt),Sıcaklık (°C),Nem (%),Türbülans,Buzlanma Riski,Yağış,Uçuş Elverişliliği
            Yer / Pist (10 m),1015,20%,Yok,Bulutsuz,Düşük,210,"20,0","36,0","10,0",60%,Orta,Düşük,Yok,Uygun Değil

            SAATLİK ÇOK KATMANLI BULUT PROFİLİ
            Saat (TSİ),1. Katman Taban (ft),1. Katman Tavan (ft),1. Katman Kalınlığı (ft),2. Katman Taban (ft),2. Katman Tavan (ft),2. Katman Kalınlığı (ft),3. Katman Taban (ft),3. Katman Tavan (ft),3. Katman Kalınlığı (ft),4+ Ek Katman / Özet,Toplam Kapalılık (%),Bulut Tipi ve İçeriği,Yağış (Tip / mm),Bulut Riski,Pist Yön (°),Pist Sürekli (kt),Pist Hamle (kt),Yer Sıcaklığı (°C),Hissedilen (°C),Yer Nemi (%)
            17:00 TSİ,,,0,,,0,,,0,Bulutsuz,10%,Bulutsuz,Yok,Düşük,210°,"12,0","18,0","12,4","10,1",72%
            18:00 TSİ,,,0,,,0,,,0,Bulutsuz,15%,Bulutsuz,Yok,Düşük,210°,"19,0","26,0","10,2","6,8",75%
            19:00 TSİ,,,0,,,0,,,0,Bulutsuz,20%,Bulutsuz,Yok,Düşük,210°,"28,0","36,0","8,5","4,2",78%
            20:00 TSİ,,,0,,,0,,,0,Bulutsuz,10%,Bulutsuz,Yok,Düşük,210°,"15,0","22,0","7,9","4,9",80%
        """.trimIndent()

        val report = KesanSheetParser.parse(windyCsv)
        assertEquals(SurfaceWindAdvisoryLevel.NONE, report.hourlyCloudProfile[0].surfaceWindAdvisoryLevel)
        assertEquals(SurfaceWindAdvisoryLevel.WINDY, report.hourlyCloudProfile[1].surfaceWindAdvisoryLevel)
        assertEquals(SurfaceWindAdvisoryLevel.STRONG, report.hourlyCloudProfile[2].surfaceWindAdvisoryLevel)
        assertEquals(SurfaceWindAdvisoryLevel.NONE, report.hourlyCloudProfile[3].surfaceWindAdvisoryLevel)
        assertEquals(72, report.hourlyCloudProfile[0].surfaceHumidityPct)
        assertEquals(80, report.hourlyCloudProfile[3].surfaceHumidityPct)

        val outlook = report.groundWeatherOutlook!!
        assertEquals(SurfaceWindAdvisoryLevel.STRONG, outlook.windAdvisoryLevel)
        assertTrue(outlook.hasWindAdvisory)
        assertEquals(4.2, outlook.minFeelsLikeC ?: -99.0, 0.01)
        assertEquals(10.1, outlook.maxFeelsLikeC ?: -99.0, 0.01)
        assertEquals(36.0, outlook.peakWindGustKt, 0.01)
        assertEquals("18:00–19:00", outlook.peakWindHoursLabel)

        // Offline English ICAO/WMO dictionary checks
        assertEquals(
            "High Layer (Cirrus/Cirrostratus)",
            MeteoI18n.cloudType("Yüksek Katman (Sirrüs/Sirrostratüs)", AppLanguage.EN)
        )
        assertEquals(
            "Mid Layer (Altostratus/Altocumulus)",
            MeteoI18n.cloudType("Orta Katman (Altostratüs/Altokümülüs)", AppLanguage.EN)
        )
        assertEquals(
            "Surface / RWY (10 m)",
            MeteoI18n.altitudeLabel("Yer / Pist (10 m)", AppLanguage.EN)
        )
        assertEquals(
            "18,000 ft QNE",
            MeteoI18n.altitudeLabel("18.000 ft QNE", AppLanguage.EN)
        )
        assertEquals(
            "Suitable (All Levels)",
            MeteoI18n.generalSuitabilityRaw("Uygun (Tüm Seviyeler)", AppLanguage.EN)
        )
        assertEquals(
            "Max Surface Wind Spread: 3.4 kt",
            MeteoI18n.divergenceDetail("Maks. Yer Rüzgar Farkı: 3,4 kt", AppLanguage.EN)
        )
        assertEquals("SW", MeteoFormat.cardinal(216, AppLanguage.EN))
        assertEquals("GB", MeteoFormat.cardinal(216, AppLanguage.TR))
        assertEquals("67 km/h", MeteoFormat.windSpeedKmh(36.0, AppLanguage.EN))
        assertEquals("67 km/sa", MeteoFormat.windSpeedKmh(36.0, AppLanguage.TR))
        assertEquals("Météo-France ARPEGE-EU (17.0%)", MeteoI18n.localizeNumbers("Météo-France ARPEGE-EU (17,0%)", AppLanguage.EN))
        assertEquals("Freezing Rain", MeteoI18n.precipitation("Donan Yağmur", AppLanguage.EN))
        assertEquals("Partly Cloudy", MeteoI18n.cloudType("Parçalı Bulutlu", AppLanguage.EN))
        assertEquals("SFC–5k ft", MeteoI18n.bandShortRange(AltitudeBand.LOW, AppLanguage.EN))
        assertEquals("8k–14k ft", MeteoI18n.bandShortRange(AltitudeBand.MID, AppLanguage.EN))
        assertEquals("18k–22k ft", MeteoI18n.bandShortRange(AltitudeBand.HIGH, AppLanguage.EN))
        assertEquals("Vis: ≥10 km (CAVOK)", MeteoI18n.visibilitySummary("Görüş: ≥10 km (CAVOK)", AppLanguage.EN))
        assertEquals("LGAL (Alexandroupoli)", MeteoI18n.nearbyStationLabel("LGAL (Dedeağaç)", AppLanguage.EN))
        assertEquals("20:00 TRT · 318° · 22,000 ft", MeteoI18n.peakWindDetail("20:00 TSİ · 318° · 22.000 ft", AppLanguage.EN))
        assertEquals("23:00 TRT · 167° (XW/HW 2.2/3.4)", MeteoI18n.peakWindDetail("23:00 TSİ · 167° (Y/K 2,2/3,4)", AppLanguage.EN))
    }

    @Test
    fun enforcesUpdatedThreeTierPrecipitationThresholdsAndLightSnowException() {
        // Tier 1: <0,5 mm/sa trace / Yok -> SUITABLE, no vertical fallout
        assertEquals(FlightSuitability.SUITABLE, evaluateSection2PrecipitationSuitability("Yok"))
        assertEquals(FlightSuitability.SUITABLE, evaluateSection2PrecipitationSuitability("Eser Yağış (0,2 mm/sa)"))
        assertEquals(FlightSuitability.SUITABLE, evaluateSection2PrecipitationSuitability("Hafif Yağmur (0,4 mm/sa)"))
        assertFalse(isVerticalFalloutPrecipitation("Eser Yağış (0,3 mm/sa)"))

        // Tier 2: 0,5–0,99 mm/sa or Hafif Yağmur / Hafif Kar -> LIMITED, own level only (no vertical fallout!)
        assertEquals(FlightSuitability.LIMITED, evaluateSection2PrecipitationSuitability("Hafif Yağmur"))
        assertEquals(FlightSuitability.LIMITED, evaluateSection2PrecipitationSuitability("Hafif Yağmur (0,7 mm/sa)"))
        assertEquals(FlightSuitability.LIMITED, evaluateSection2PrecipitationSuitability("Hafif Kar"))
        assertEquals(FlightSuitability.LIMITED, evaluateSection2PrecipitationSuitability("Hafif Kar (0,8 mm/sa)"))
        assertFalse("Hafif Kar must NOT trigger vertical fallout per spreadsheet rule", isVerticalFalloutPrecipitation("Hafif Kar (0,8 mm/sa)"))

        // Tier 3: >=1,0 mm/sa or Orta/Şiddetli/Sağanak/Dolu/non-light Kar -> UNSUITABLE + vertical fallout
        assertEquals(FlightSuitability.UNSUITABLE, evaluateSection2PrecipitationSuitability("Hafif Yağmur (1,1 mm/sa)"))
        assertEquals(FlightSuitability.UNSUITABLE, evaluateSection2PrecipitationSuitability("Orta Yağmur (0,9 mm/sa)"))
        assertEquals(FlightSuitability.UNSUITABLE, evaluateSection2PrecipitationSuitability("Kar"))
        assertEquals(FlightSuitability.UNSUITABLE, evaluateSection2PrecipitationSuitability("Kar (0,8 mm/sa)"))
        assertEquals(FlightSuitability.UNSUITABLE, evaluateSection2PrecipitationSuitability("Sağanak Yağmur"))
        assertEquals(FlightSuitability.UNSUITABLE, evaluateSection2PrecipitationSuitability("Dolu (0,3 mm/sa)"))
        assertTrue(isVerticalFalloutPrecipitation("Hafif Yağmur (1,2 mm/sa)"))
        assertTrue(isVerticalFalloutPrecipitation("Kar"))
    }

    @Test
    fun parsesLegacyBulletMetadataAndReorderedAltitudeColumns() {
        val reorderedCsv = """
            KEŞAN HAVAALANI METEOROLOJİ ANALİZİ VE HARMANLANMIŞ TAHMİN PANELİ
            Keşan Havaalanı (40.787556, 26.606903) • Son Güncelleme: 22.12.2026 10:25 TSİ • Pencere: 11:00–14:00 TSİ • Model Ayrışması: Düşük
            GÜNLÜK QNH (hPa),GENEL UÇUŞ ELVERİŞLİLİĞİ,METEOROLOJİK RİSK,YER RÜZGARI (PİST 02/20),EN GÜVENİLİR AKTİF KAYNAK
            1014 hPa,Uygun,Düşük Risk,200° 5 kt (Hamle 8 kt),Genel (6 Model): UKMO (14%)

            İRTİFA BAZLI HARMANLANMIŞ METEOROLOJİ PROFİLİ
            İrtifa (10k Altı GNSS / 10k+ QNE),Sıcaklık (°C),Rüzgar Hızı (kt),QNH (hPa),Rüzgar Yönü (°),Hamle (kt),Nem (%),Bulut Kapalılığı (%),Bulut Taban–Tavan Aralığı (ft),Bulut Tipi,Riskli Bulut Durumu,Türbülans,Buzlanma Riski,Yağış,Uçuş Elverişliliği
            Yer / Pist (10 m),"13,9","12,4",1014,171,"23,9",86%,74%,1.200–2.400 ft,Stratiform,Orta,Yüksek,Düşük,Hafif Yağmur,Sınırlı
            8.000 ft GNSS,"-0,4","40,6",,206,,94%,54%,7.000–9.500 ft,Altokümülüs,Orta,Düşük,Orta,Yok,Sınırlı

            SAATLİK ÇOK KATMANLI BULUT PROFİLİ
            Saat (TSİ),1. Katman Taban (ft),1. Katman Tavan (ft),1. Katman Kalınlığı (ft),2. Katman Taban (ft),2. Katman Tavan (ft),2. Katman Kalınlığı (ft),3. Katman Taban (ft),3. Katman Tavan (ft),3. Katman Kalınlığı (ft),4+ Ek Katman / Özet,Toplam Kapalılık (%),Bulut Tipi ve İçeriği,Yağış (Tip / mm),Bulut Riski
            11:00 TSİ,0,0,0,0,0,0,0,0,0,Yok,0%,Bulutsuz,Yok,Düşük
        """.trimIndent()

        val report = KesanSheetParser.parse(reorderedCsv)
        assertEquals("22.12.2026 10:25 TSİ", report.lastUpdated)
        assertEquals("11:00–14:00 TSİ", report.validityWindow)
        assertEquals(2, report.altitudeLayers.size)
        val surface = report.altitudeLayers[0]
        assertEquals(0, surface.altitudeFeet)
        assertEquals(1014, surface.pressureHpa)
        assertEquals(13.9, surface.temperatureC, 0.01)
        assertEquals(12.4, surface.windSpeedKt, 0.01)
        assertEquals(23.9, surface.windGustKt ?: -1.0, 0.01)
        assertEquals(171, surface.windDirectionDeg)
        assertEquals(86, surface.humidityPct)
        assertEquals(FlightSuitability.LIMITED, surface.suitability)

        val upper = report.altitudeLayers[1]
        assertEquals(8000, upper.altitudeFeet)
        assertNull(upper.pressureHpa)
        assertNull(upper.windGustKt)
        assertEquals(-0.4, upper.temperatureC, 0.01)
        assertEquals(RiskLevel.MODERATE, upper.icingRisk)
        assertEquals(FlightSuitability.LIMITED, upper.suitability)
    }

    @Test
    fun normalizesGoogleSheetsLinksToDirectCsvExport() {
        val editUrl = "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/edit#gid=123456"
        val normalized = WeatherRepository.normalizeSpreadsheetUrl(editUrl)
        assertEquals(
            "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/export?format=csv&gid=123456",
            normalized
        )

        val defaultNormalized = WeatherRepository.normalizeSpreadsheetUrl(
            "docs.google.com/spreadsheets/d/18dvkK1T95GR3Us0s8ClIcUuZZKU1Skn-GeETAUDMZ5Q/"
        )
        assertEquals(
            "https://docs.google.com/spreadsheets/d/18dvkK1T95GR3Us0s8ClIcUuZZKU1Skn-GeETAUDMZ5Q/export?format=csv",
            defaultNormalized
        )
    }

    @Test
    fun evaluatesTargetCruiseWithTruncationSafetyNetAndOverheadFallout() {
        val csvFile = File("src/main/assets/kesan_meteoroloji.csv")
        val report = KesanSheetParser.parse(csvFile.readText(Charsets.UTF_8))

        // On 31.12.2026 13:25 TSİ: 10.000 ft cruise is SUITABLE, 02:00 Yer/Pist LIMITED affects climb/RWY, 14:00 has 1.8k–3.5k cloud on climb, 16:00 has 9k–13k in-cloud at 10k
        val plan10k = report.evaluateTargetCruise(10_000)
        assertEquals(10_000, plan10k.currentLayer?.altitudeFeet)
        assertEquals(FlightSuitability.SUITABLE, plan10k.worstCruiseSuitability)
        assertEquals(FlightSuitability.LIMITED, plan10k.worstClimbSuitability)
        assertEquals(FlightSuitability.SUITABLE, plan10k.worstOverheadSuitability)
        assertFalse(plan10k.hourlyEvaluations[0].inCloudAtCruise) // 14:00: 1.8k–3.5k + 19k–22k
        assertTrue(plan10k.hourlyEvaluations[0].cloudTransitOnClimb)
        assertTrue(plan10k.hourlyEvaluations[2].inCloudAtCruise) // 16:00: 9k–13k layer includes 10k
        assertTrue(plan10k.hourlyEvaluations[2].cloudTransitOnClimb)

        // Truncated Section 3 + Overhead vertical fallout test (including Hafif Kar non-fallout check)
        val snowAndTruncatedCsv = """
            KEŞAN HAVAALANI METEOROLOJİ ANALİZİ VE HARMANLANMIŞ TAHMİN PANELİ
            Keşan Havaalanı (40.787556, 26.606903 — 5 km) | 29.12.2026 13:30 TSİ | Öğle Penceresi: 14:00–17:00 TSİ | Model Ayrışması: Düşük
            GÜNLÜK QNH (hPa),GENEL UÇUŞ ELVERİŞLİLİĞİ (3 SAAT),METEOROLOJİK RİSK (TÜM SAATLİK PROFİL),YER RÜZGARI (PİST 02/20),EN GÜVENİLİR AKTİF KAYNAK
            1018 hPa,Uygun Değil,Yüksek Risk,200° 8 kt (Hamle 12 kt),Genel: UKMO (14%)

            İRTİFA BAZLI HARMANLANMIŞ METEOROLOJİ PROFİLİ
            İrtifa (10k Altı GNSS / 10k+ QNE),QNH (hPa),Bulut Kapalılığı (%),Bulut Taban–Tavan Aralığı (ft),Bulut Tipi,Riskli Bulut Durumu,Rüzgar Yönü (°),Rüzgar Hızı (kt),Hamle (kt),Sıcaklık (°C),Nem (%),Türbülans,Buzlanma Riski,Yağış,Uçuş Elverişliliği
            10.000 ft QNE,,10%,Yok,Bulutsuz,Düşük,220,20,,-2,40%,Düşük,Düşük,Yok,Uygun
            14.000 ft QNE,,80%,12.000–16.000 ft,Kümülüs (CU),Yüksek,230,25,,-10,92%,Orta,Yüksek,Kar / Sağanak,Uygun Değil

            SAATLİK ÇOK KATMANLI BULUT PROFİLİ
            Saat (TSİ),1. Katman Taban (ft),1. Katman Tavan (ft),1. Katman Kalınlığı (ft),2. Katman Taban (ft),2. Katman Tavan (ft),2. Katman Kalınlığı (ft),3. Katman Taban (ft),3. Katman Tavan (ft),3. Katman Kalınlığı (ft),4+ Ek Katman / Özet,Toplam Kapalılık (%),Bulut Tipi ve İçeriği,Yağış (Tip / mm),Bulut Riski
            12:00 TSİ,12.000,16.000,4.000,0,0,0,0,0,0,Yok,80%,Kümülüs (CU),"Kar (1,4 mm/sa)",Yüksek
            13:00 TSİ,14.000,16.000,2.000,0,0,0,0,0,0,Yok,40%,Stratiform (AC/AS),Yok,Düşük
            19:00 TSİ,1.200,5.000,3.800,0,0,0,0,0,0,Yok,75%,Stratiform (ST/SC),"Hafif Yağmur (0,7 mm/sa)",Orta

            SAATLİK DİNAMİK DİKKAT & EŞİK AŞIMI ÖZETİ
            Saat (TSİ),İrtifa Seviyesi,Bulut (%),Taban–Tavan,Bulut Tipi,Bulut Riski,Rüzgar Yön (°),Sürekli (kt),Hamle (kt),Sıcaklık (°C),Nem (%),Türbülans,Buzlanma,Yağış,Uçuş Durumu
            12:00 TSİ,14.000 ft QNE,80%,12.000–16.000 ft,Kümülüs (CU),Yüksek,230,25,,-10,92%,Orta,Yüksek,"Kar (1,4 mm/sa)",Uygun Değil
            13:00 TSİ,14.000 ft QNE,40%,14.000–16.000 ft,Stratiform (AC/AS),Düşük,230,20,,-9,75%,Düşük,Düşük,"Hafif Kar (0,6 mm/sa)",Sınırlı
            ⚠ Değerlendirilen saatlik pencerede toplam 72 kritik/buzlanma kaydı tespit edildi; en kritik ilk 40 satır yukarıda gösteriliyor (32 ek kayıt sığmadı).
        """.trimIndent()

        val snowReport = KesanSheetParser.parse(snowAndTruncatedCsv)
        assertTrue(snowReport.isAlertsListTruncated)

        val slot19 = snowReport.hourlyFlightSlots.first { it.cloudProfile.shortHour == "19:00" }
        assertEquals(FlightSuitability.LIMITED, slot19.worstSuitability)
        assertEquals("Pist", slot19.restrictedAltitudesLabel)

        val snowPlan10k = snowReport.evaluateTargetCruise(10_000)
        val hour12 = snowPlan10k.hourlyEvaluations[0]
        assertEquals("Snow >=1.0 mm/sa at 14k ft must make 10k ft UNSUITABLE via vertical fallout", FlightSuitability.UNSUITABLE, hour12.overallSuitability)
        assertEquals(FlightSuitability.UNSUITABLE, hour12.overheadFalloutSuitability)
        assertEquals("Üst Yağış", hour12.compactBadge)

        val hour13 = snowPlan10k.hourlyEvaluations[1]
        assertEquals("Light snow 0.6 mm/sa at 14k ft only affects its own level per rule", FlightSuitability.SUITABLE, hour13.overallSuitability)

        val hour19 = snowPlan10k.hourlyEvaluations[2]
        assertEquals(FlightSuitability.LIMITED, hour19.climbDescentSuitability)
        assertEquals("Pist", hour19.compactBadge)

        val snowHero = snowReport.tenHourHeroSummary!!
        assertEquals("12:00–19:00", snowHero.windowLabel)
        assertEquals(FlightSuitability.UNSUITABLE, snowHero.suitability)
        assertEquals(3, snowHero.restrictedHourCount)
        assertEquals("Kar (1,4 mm/sa)", snowHero.worstPrecipitation)
        assertEquals("12:00, 19:00", snowHero.precipitationHoursLabel)
        assertEquals(FlightSuitability.UNSUITABLE, snowHero.precipitationSuitability)
        assertEquals(40, snowHero.minCloudCoveragePct)
        assertEquals(80, snowHero.maxCloudCoveragePct)
    }

    @Test
    fun auditsVisibilityRiskCircumflexHeadersAndFullEnglishTranslations() {
        // Visibility risk edge cases (especially 0,10 km not falsely matching "10 km")
        val denseFog = com.example.data.model.NearbyMetarReport("LTBU", "LTBU", "Çorlu", "Görüş: 0,10 km (Sis)", "METAR LTBU")
        val lowFog = com.example.data.model.NearbyMetarReport("LTBU", "LTBU", "Çorlu", "Görüş: 800 m (Sis)", "METAR LTBU")
        val mist = com.example.data.model.NearbyMetarReport("LTBU", "LTBU", "Çorlu", "Görüş: 3,5 km (Pus)", "METAR LTBU")
        val cavok = com.example.data.model.NearbyMetarReport("LGAL", "LGAL", "Dedeağaç", "≥10 km (CAVOK)", "METAR LGAL")
        assertEquals(RiskLevel.HIGH, denseFog.visibilityRisk)
        assertEquals(RiskLevel.HIGH, lowFog.visibilityRisk)
        assertEquals(RiskLevel.MODERATE, mist.visibilityRisk)
        assertEquals(RiskLevel.LOW, cavok.visibilityRisk)

        // Expanded English translations
        assertEquals("Vis: 0.10 km (Fog)", MeteoI18n.visibilitySummary(denseFog.visibilitySummary, AppLanguage.EN))
        assertEquals("Vis: 3.5 km (Mist)", MeteoI18n.visibilitySummary(mist.visibilitySummary, AppLanguage.EN))
        assertEquals("Limited (RWY)", MeteoI18n.generalSuitabilityRaw("Sınırlı (Pist)", AppLanguage.EN))
        assertEquals("Max Surface Wind Spread: 3.4 kt", MeteoI18n.divergenceDetail("Maks. Yer Rüzgâr Farkı: 3,4 kt", AppLanguage.EN))
        assertEquals("20:00 TRT · 167° · Surface / RWY", MeteoI18n.peakWindDetail("20:00 TSİ · 167° · Yer / Pist", AppLanguage.EN))

        // Full bundled CSV English translation leak check across rules, cloud refs, notes, alerts note
        val csvFile = File("src/main/assets/kesan_meteoroloji.csv")
        val report = KesanSheetParser.parse(csvFile.readText(Charsets.UTF_8))
        val turkishSpecificChars = Regex("[ğĞşŞıİöÖüÜçÇ]")

        report.evaluationRules.forEach { rule ->
            val enCat = MeteoI18n.referenceCategory(rule.category, AppLanguage.EN)
            val enRule = MeteoI18n.referenceRuleText(rule.ruleText, AppLanguage.EN)
            assertFalse("Untranslated Turkish in rule category: $enCat", turkishSpecificChars.containsMatchIn(enCat))
            assertFalse("Untranslated Turkish in rule text: $enRule", turkishSpecificChars.containsMatchIn(enRule))
        }
        report.cloudTypeReferences.forEach { ref ->
            val enType = MeteoI18n.cloudType(ref.cloudType, AppLanguage.EN)
            val enImpact = MeteoI18n.cloudImpactText(ref.riskImpact, AppLanguage.EN)
            assertFalse("Untranslated Turkish in cloud ref type: $enType", turkishSpecificChars.containsMatchIn(enType))
            assertFalse("Untranslated Turkish in cloud ref impact: $enImpact", turkishSpecificChars.containsMatchIn(enImpact))
        }
        report.technicalNotes.forEach { note ->
            val enTitle = MeteoI18n.technicalNoteTitle(note.title, AppLanguage.EN)
            val enDetail = MeteoI18n.technicalNoteDetail(note.detail, AppLanguage.EN)
            assertFalse("Untranslated Turkish in tech note title: $enTitle", turkishSpecificChars.containsMatchIn(enTitle))
            assertFalse("Untranslated Turkish in tech note detail: $enDetail", turkishSpecificChars.containsMatchIn(enDetail))
        }
        val enAlertSummary = MeteoI18n.alertsSummaryNote(report.criticalAlertsSummaryNote, AppLanguage.EN)
        assertFalse("Untranslated Turkish in alerts summary: $enAlertSummary", turkishSpecificChars.containsMatchIn(enAlertSummary))

        // Exhaustive English leak check across ALL live CSV sections (altitude layers, hourly cloud profiles, alerts, bands, METAR/TAF, models, cruise plan)
        val headerEnChecks = listOf(
            MeteoI18n.timestamp(report.lastUpdated, AppLanguage.EN),
            MeteoI18n.timestamp(report.validityWindow, AppLanguage.EN),
            MeteoI18n.generalSuitabilityRaw(report.generalSuitabilityRaw, AppLanguage.EN),
            MeteoI18n.meteorologicalRiskRaw(report.meteorologicalRiskRaw, AppLanguage.EN),
            MeteoI18n.meteorologicalRiskRaw(report.threeHourRiskRaw, AppLanguage.EN),
            MeteoI18n.riskRaw(report.modelDivergenceLabel, AppLanguage.EN),
            MeteoI18n.divergenceDetail(report.modelDivergenceDetail, AppLanguage.EN),
            MeteoI18n.baseCeiling(report.freezingLevelRaw, AppLanguage.EN),
            MeteoI18n.baseCeiling(report.plusFourLevelRaw, AppLanguage.EN),
            MeteoI18n.flightWindowSummary(report.flightWindowSummaryText, AppLanguage.EN)
        )
        headerEnChecks.forEach { text ->
            assertFalse("Untranslated Turkish in header/summary EN text: $text", turkishSpecificChars.containsMatchIn(text))
        }
        report.altitudeLayers.forEach { layer ->
            listOf(
                MeteoI18n.altitudeLabel(layer.altitudeLabel, AppLanguage.EN),
                MeteoI18n.cloudType(layer.cloudType, AppLanguage.EN),
                MeteoI18n.baseCeiling(layer.cloudBaseCeilingRaw, AppLanguage.EN),
                MeteoI18n.riskRaw(layer.cloudRiskRaw, AppLanguage.EN),
                MeteoI18n.riskRaw(layer.turbulenceRaw, AppLanguage.EN),
                MeteoI18n.riskRaw(layer.icingRaw, AppLanguage.EN),
                MeteoI18n.precipitation(layer.precipitationRaw, AppLanguage.EN),
                MeteoI18n.generalSuitabilityRaw(layer.suitabilityRaw, AppLanguage.EN)
            ).forEach { en ->
                assertFalse("Untranslated Turkish in altitude layer EN text: $en", turkishSpecificChars.containsMatchIn(en))
            }
        }
        report.hourlyCloudProfile.forEach { hour ->
            listOf(
                MeteoI18n.timestamp(hour.hourLabel, AppLanguage.EN),
                MeteoI18n.cloudType(hour.cloudTypeContent, AppLanguage.EN),
                MeteoI18n.precipitation(hour.precipitation, AppLanguage.EN),
                MeteoI18n.riskRaw(hour.cloudRiskRaw, AppLanguage.EN)
            ).forEach { en ->
                assertFalse("Untranslated Turkish in hourly cloud EN text: $en", turkishSpecificChars.containsMatchIn(en))
            }
        }
        report.criticalAlerts.forEach { alert ->
            val enItems = mutableListOf(
                MeteoI18n.timestamp(alert.hourLabel, AppLanguage.EN),
                MeteoI18n.altitudeLabel(alert.altitudeLevel, AppLanguage.EN),
                MeteoI18n.cloudType(alert.cloudType, AppLanguage.EN),
                MeteoI18n.baseCeiling(alert.baseCeiling, AppLanguage.EN),
                MeteoI18n.generalSuitabilityRaw(alert.suitabilityRaw, AppLanguage.EN)
            )
            alert.restrictionReasons().forEach { r ->
                enItems += MeteoI18n.restrictionReasonLabel(r.label, AppLanguage.EN)
            }
            enItems.forEach { en ->
                assertFalse("Untranslated Turkish in critical alert EN text: $en", turkishSpecificChars.containsMatchIn(en))
            }
        }
        report.tenHourBandSummaries.forEach { band ->
            val enPeak = MeteoI18n.peakWindDetail(band.peakWindDetail, AppLanguage.EN)
            assertFalse("Untranslated Turkish in peak wind detail EN: $enPeak", turkishSpecificChars.containsMatchIn(enPeak))
        }
        report.nearbyMetars.forEach { metar ->
            listOf(
                MeteoI18n.visibilitySummary(metar.visibilitySummary, AppLanguage.EN),
                metar.windSummary(AppLanguage.EN),
                metar.tafCompactSummary(AppLanguage.EN),
                metar.tafCompactSummary(AppLanguage.EN, report.lastUpdated)
            ).forEach { en ->
                assertFalse("Untranslated Turkish in nearby METAR/TAF EN text: $en", turkishSpecificChars.containsMatchIn(en))
            }
        }
        report.modelReliabilities.forEach { model ->
            val enOverall = MeteoI18n.modelAttribution(model.overallReliabilityRaw, AppLanguage.EN)
            assertFalse("Untranslated Turkish in model reliability EN text: $enOverall", turkishSpecificChars.containsMatchIn(enOverall))
        }
        val enCruisePlan = report.evaluateTargetCruise(10_000)
        assertFalse(
            "Untranslated Turkish in cruise plan EN summary",
            turkishSpecificChars.containsMatchIn(MeteoI18n.cruisePlanSummary(enCruisePlan.summaryText, AppLanguage.EN))
        )
        enCruisePlan.hourlyEvaluations.forEach { eval ->
            val enBadge = MeteoI18n.compactBadge(eval.compactBadge, AppLanguage.EN)
            val enDetail = MeteoI18n.cruiseHourDetailSummary(eval.detailSummary, AppLanguage.EN)
            assertFalse("Untranslated Turkish in cruise badge EN: $enBadge", turkishSpecificChars.containsMatchIn(enBadge))
            assertFalse("Untranslated Turkish in cruise detail EN: $enDetail", turkishSpecificChars.containsMatchIn(enDetail))
        }

        // TAF edge-case checks: NSW/NSC change groups, MPS wind risk, completed BECMG + upcoming TEMPO, and wind-only BECMG
        val nswTaf = com.example.data.model.NearbyMetarReport(
            stationLabel = "LTFM",
            icaoCode = "LTFM",
            cityName = "İstanbul",
            visibilitySummary = "≥10 km",
            rawMetar = "METAR LTFM 310950Z 20010KT 9999 FEW030 14/08 Q1022",
            rawTaf = "TAF LTFM 310800Z 3109/0109 20010KT 4000 BR BKN012 BECMG 3112/3115 9999 NSW"
        )
        assertEquals("12–12 · 200° 10 kt · 4 km Mist BKN012 → 15–18 NSW", nswTaf.tafCompactSummary(AppLanguage.EN))
        assertEquals(RiskLevel.MODERATE, nswTaf.tafRisk("31.12.2026 13:25 TSİ"))

        val mpsWindTaf = com.example.data.model.NearbyMetarReport(
            stationLabel = "TEST",
            icaoCode = "TEST",
            cityName = "Test",
            visibilitySummary = "≥10 km",
            rawMetar = "METAR TEST 310950Z 20005KT CAVOK 14/08 Q1022",
            rawTaf = "TAF TEST 310800Z 3109/3118 22012G15MPS CAVOK"
        )
        assertEquals(RiskLevel.HIGH, mpsWindTaf.tafRisk("31.12.2026 13:25 TSİ"))

        val completedBecmgPlusTempo = com.example.data.model.NearbyMetarReport(
            stationLabel = "LTBU",
            icaoCode = "LTBU",
            cityName = "Çorlu",
            visibilitySummary = "≥10 km",
            rawMetar = "METAR LTBU 310950Z 21006KT CAVOK 10/06 Q1021",
            rawTaf = "TAF LTBU 310440Z 3106/0106 VRB02KT 1200 BCFG NSC BECMG 3106/3109 CAVOK TEMPO 3112/3116 20018G28KT SHRA"
        )
        assertEquals(
            "09–09 · VRB 2 kt · CAVOK (09–12 sonrası) · TEMPO 15–19 200° 18/28 kt Sağanak",
            completedBecmgPlusTempo.tafCompactSummary(AppLanguage.TR, "31.12.2026 13:25 TSİ")
        )
        assertEquals(
            "09–09 · VRB 2 kt · CAVOK (after 09–12) · TEMPO 15–19 200° 18/28 kt Showers",
            completedBecmgPlusTempo.tafCompactSummary(AppLanguage.EN, "31.12.2026 13:25 TSİ")
        )
        assertEquals(RiskLevel.HIGH, completedBecmgPlusTempo.tafRisk("31.12.2026 13:25 TSİ"))

        // Wind-only completed BECMG must preserve still-active low ceiling/fog from initial segment
        val windOnlyBecmg = com.example.data.model.NearbyMetarReport(
            stationLabel = "LTBA",
            icaoCode = "LTBA",
            cityName = "İstanbul",
            visibilitySummary = "3 km",
            rawMetar = "METAR LTBA 310950Z 22014KT 3000 BR BKN008 10/09 Q1021",
            rawTaf = "TAF LTBA 310440Z 3106/0106 VRB02KT 3000 BR BKN008 BECMG 3106/3109 22014KT"
        )
        assertEquals(
            "09–09 · 220° 14 kt · 3 km Pus BKN008 (09–12 sonrası)",
            windOnlyBecmg.tafCompactSummary(AppLanguage.TR, "31.12.2026 13:25 TSİ")
        )
        assertEquals(RiskLevel.MODERATE, windOnlyBecmg.tafRisk("31.12.2026 13:25 TSİ"))

        // Fog-clearing completed BECMG without a wind token must preserve strong prevailing wind & HIGH wind risk
        val strongWindCarriedBecmg = com.example.data.model.NearbyMetarReport(
            stationLabel = "LTFK",
            icaoCode = "LTFK",
            cityName = "Gökçeada",
            visibilitySummary = "≥10 km",
            rawMetar = "METAR LTFK 310950Z 22022G32KT CAVOK 14/06 Q1020",
            rawTaf = "TAF LTFK 310440Z 3106/0106 22022G32KT 1200 BCFG BECMG 3106/3109 CAVOK"
        )
        assertEquals(
            "09–09 · 220° 22/32 kt · CAVOK (after 09–12)",
            strongWindCarriedBecmg.tafCompactSummary(AppLanguage.EN, "31.12.2026 13:25 TSİ")
        )
        assertEquals(RiskLevel.HIGH, strongWindCarriedBecmg.tafRisk("31.12.2026 13:25 TSİ"))
        assertEquals(
            "10,000 ft plan: climb/runway restricted (cruise clear) (14:00–02:00).",
            MeteoI18n.cruisePlanSummary("10.000 ft planı: 14:00–02:00 arası tırmanış/pist kısıtlı (seyir açık).", AppLanguage.EN)
        )

        // Circumflex "Rüzgâr" header resilience check
        val circumflexCsv = """
            KEŞAN HAVAALANI METEOROLOJİ ANALİZİ
            Keşan Havaalanı (40.787556, 26.606903 — 5 km) | 30.12.2026 19:40 TSİ | Akşam Penceresi: 20:00–23:00 TSİ | Model Ayrışması: Düşük
            GÜNLÜK QNH (hPa),GENEL UÇUŞ ELVERİŞLİLİĞİ (3 SAAT),METEOROLOJİK RİSK (TÜM SAATLİK PROFİL),YER RÜZGÂRI (PİST 02/20),EN GÜVENİLİR AKTİF KAYNAK
            1024 hPa,Uygun (Tüm Seviyeler),Düşük Risk,167° 4 kt (Hamle 5 kt),Genel: UKMO (16%)

            İRTİFA BAZLI HARMANLANMIŞ METEOROLOJİ PROFİLİ
            İrtifa (10k Altı GNSS / 10k+ QNE),QNH (hPa),Bulut Kapalılığı (%),Bulut Taban–Tavan Aralığı (ft),Bulut Tipi,Riskli Bulut Durumu,Rüzgâr Yönü (°),Rüzgâr Hızı (kt),Hamle (kt),Sıcaklık (°C),Nem (%),Türbülans,Buzlanma Riski,Yağış,Uçuş Elverişliliği
            Yer / Pist (10 m),1024,5%,Yok,Bulutsuz,Düşük,167,"4,0","5,7","6,4",85%,Düşük,Düşük,Yok,Uygun

            SAATLİK ÇOK KATMANLI BULUT PROFİLİ
            Saat (TSİ),1. Katman Taban (ft),1. Katman Tavan (ft),1. Katman Kalınlığı (ft),2. Katman Taban (ft),2. Katman Tavan (ft),2. Katman Kalınlığı (ft),3. Katman Taban (ft),3. Katman Tavan (ft),3. Katman Kalınlığı (ft),4+ Ek Katman / Özet,Toplam Kapalılık (%),Bulut Tipi ve İçeriği,Yağış (Tip / mm),Bulut Riski
            20:00 TSİ,,,0,,,0,,,0,Bulutsuz,5%,Bulutsuz,Yok,Düşük
        """.trimIndent()
        val circumflexReport = KesanSheetParser.parse(circumflexCsv)
        assertEquals(1, circumflexReport.altitudeLayers.size)
        assertEquals(167, circumflexReport.surfaceWindDirectionDeg)
        assertEquals(4.0, circumflexReport.surfaceWindSpeedKt, 0.01)
    }

    @Test
    fun tenHourHeroSuitabilityRespectsOverallTenHourBandSummaryEvenWithoutSection3Alerts() {
        val overflowCsv = """
            KEŞAN HAVAALANI METEOROLOJİ ANALİZİ
            Keşan Havaalanı (40.787556, 26.606903 — 5 km) | 30.12.2026 22:46 TSİ | Gece Penceresi: 23:00–02:00 TSİ | Model Ayrışması: Düşük
            GÜNLÜK QNH (hPa),GENEL UÇUŞ ELVERİŞLİLİĞİ (3 SAAT),METEOROLOJİK RİSK (TÜM SAATLİK PROFİL),YER RÜZGARI (PİST 02/20),EN GÜVENİLİR AKTİF KAYNAK,DONMA SEVİYESİ (0 °C / +4 °C),METEOROLOJİK RİSK (3 SAAT)
            1024 hPa,Uygun (Tüm Seviyeler),Orta Risk,167° 4 kt (Hamle 5 kt),Genel: UKMO (16%),0 °C: ~7.200 ft,Düşük Risk

            İRTİFA BAZLI HARMANLANMIŞ METEOROLOJİ PROFİLİ
            İrtifa (10k Altı GNSS / 10k+ QNE),QNH (hPa),Bulut Kapalılığı (%),Bulut Taban–Tavan Aralığı (ft),Bulut Tipi,Riskli Bulut Durumu,Rüzgar Yönü (°),Rüzgar Hızı (kt),Hamle (kt),Sıcaklık (Pencere Ort. °C),Nem (Pencere Ort. %),Türbülans,Buzlanma Riski,Yağış,Uçuş Elverişliliği,,İrtifa Bandı,Ort. / Maks. Rüzgâr (kt),Maks. Hamle (kt),Min / Maks Sıcaklık (°C),Min / Maks Hissedilen (°C),Pik Detay (Saat / Yön / İrtifa),Maks. Bulut (%),10S En Kötü Durum
            Yer / Pist (10 m),1024,5%,Yok,Bulutsuz,Düşük,167,"4,0","5,0","6,4",85%,Düşük,Düşük,Yok,Uygun,,Genel (Tüm İrtifalar),"18,0 / 34,0","41,0","-33,0 / 6,0","-48,0 / 4,0",00:00 TSİ · 310° · 22.000 ft,12%,Uygun Değil
            "22.000 ft QNE",1024,10%,Yok,Bulutsuz,Düşük,310,"20,0","24,0","-32,0",45%,Düşük,Düşük,Yok,Uygun,,Yüksek (18k–22k ft),"28,0 / 34,0","41,0","-33,0 / -25,0","-48,0 / -38,0",00:00 TSİ · 310° · 22.000 ft,12%,Uygun Değil

            SAATLİK ÇOK KATMANLI BULUT PROFİLİ
            Saat (TSİ),1. Katman Taban (ft),1. Katman Tavan (ft),1. Katman Kalınlığı (ft),2. Katman Taban (ft),2. Katman Tavan (ft),2. Katman Kalınlığı (ft),3. Katman Taban (ft),3. Katman Tavan (ft),3. Katman Kalınlığı (ft),4+ Ek Katman / Özet,Toplam Kapalılık (%),Bulut Tipi ve İçeriği,Yağış (Tip / mm),Bulut Riski
            23:00 TSİ,,,0,,,0,,,0,Bulutsuz,10%,Bulutsuz,Yok,Düşük
            00:00 TSİ,,,0,,,0,,,0,Bulutsuz,12%,Bulutsuz,Yok,Düşük
        """.trimIndent()

        val report = KesanSheetParser.parse(overflowCsv)
        assertTrue(report.criticalAlerts.isEmpty())
        assertEquals(FlightSuitability.UNSUITABLE, report.overallTenHourBandSummary?.worstSuitability)
        assertEquals(FlightSuitability.UNSUITABLE, report.tenHourHeroSummary?.suitability)
    }
}

