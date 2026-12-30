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
    fun parsesUpdated30DecSpreadsheetWithTenHourBandsMetarsHourlyHumidityAndThreeHourRiskKpi() {
        val csvFile = File("src/main/assets/kesan_meteoroloji.csv")
        assertTrue("Bundled CSV must exist", csvFile.exists())
        val report = KesanSheetParser.parse(csvFile.readText(Charsets.UTF_8))

        assertEquals("Keşan Havaalanı", report.stationName)
        assertEquals("40.787556, 26.606903", report.coordinates)
        assertEquals("30.12.2026 22:46 TSİ", report.lastUpdated)
        assertEquals("23:00–02:00 TSİ", report.validityWindow)
        assertEquals("Düşük", report.modelDivergenceLabel)
        assertEquals("Maks. Yer Rüzgar Farkı: 3,4 kt", report.modelDivergenceDetail)
        assertEquals(RiskLevel.LOW, report.modelDivergenceRisk)
        assertEquals(1024, report.dailyQnhHpa)
        assertEquals("~7.500 ft", report.freezingLevelRaw)
        assertEquals(7500, report.freezingLevelFt)
        assertEquals("~5.100 ft", report.plusFourLevelRaw)
        assertEquals(5100, report.plusFourLevelFt)
        assertEquals("08:37 TSİ", report.sunriseRaw)
        assertEquals("17:54 TSİ", report.sunsetRaw)
        assertEquals("GENEL UÇUŞ ELVERİŞLİLİĞİ (3 SAAT)", report.generalSuitabilityLabel)
        assertEquals(FlightSuitability.SUITABLE, report.generalSuitability)
        assertEquals("Uygun (Tüm Seviyeler)", report.generalSuitabilityRaw)
        assertEquals("METEOROLOJİK RİSK (TÜM SAATLİK PROFİL)", report.meteorologicalRiskLabel)
        assertEquals(RiskLevel.LOW, report.meteorologicalRisk)
        // Direct 3-hour risk KPI from spreadsheet
        assertEquals("METEOROLOJİK RİSK (3 SAAT)", report.threeHourRiskLabel)
        assertEquals("Düşük Risk", report.threeHourRiskRawFromSheet)
        assertEquals(RiskLevel.LOW, report.threeHourRiskFromSheet)
        assertEquals(RiskLevel.LOW, report.threeHourRisk)

        assertEquals(169, report.surfaceWindDirectionDeg)
        assertEquals(4.1, report.surfaceWindSpeedKt, 0.01)
        assertEquals(5.7, report.surfaceWindGustKt, 0.01)
        assertEquals(2.1, report.sustainedCrosswindKt, 0.01)
        assertEquals(3.5, report.sustainedHeadwindKt, 0.01)
        assertEquals(2.9, report.gustCrosswindKt, 0.01)
        assertEquals(4.9, report.gustHeadwindKt, 0.01)

        // All 11 altitude levels parsed; QNH only at surface, gust populated at all levels, all SUITABLE
        assertEquals(11, report.altitudeLayers.size)
        assertEquals(
            listOf(0, 2500, 3000, 4000, 5000, 8000, 10000, 14000, 18000, 20000, 22000),
            report.altitudeLayers.map { it.altitudeFeet }
        )
        assertEquals(1024, report.altitudeLayers.first().pressureHpa)
        assertEquals(5.6, report.altitudeLayers.first().temperatureC, 0.01)
        assertEquals(88, report.altitudeLayers.first().humidityPct)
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
        assertEquals(45.0, layer22k.windSpeedKt, 0.01)
        assertEquals(46.5, layer22k.windGustKt ?: -1.0, 0.01)
        assertEquals(-28.3, layer22k.temperatureC, 0.01)
        assertEquals("Yüksek Katman (Sirrüs/Sirrostratüs)", layer22k.cloudType)
        assertEquals(FlightSuitability.SUITABLE, layer22k.suitability)

        // Zero-gap altitude band partitioning aligned 1:1 with spreadsheet 10h bands (5 + 3 + 3 = 11)
        assertEquals(11, report.altitudeLayers.count { AltitudeBand.ALL.matches(it.altitudeFeet) })
        assertEquals(5, report.altitudeLayers.count { AltitudeBand.LOW.matches(it.altitudeFeet) })
        assertEquals(3, report.altitudeLayers.count { AltitudeBand.MID.matches(it.altitudeFeet) })
        assertEquals(3, report.altitudeLayers.count { AltitudeBand.HIGH.matches(it.altitudeFeet) })

        // Updated 10-hour altitude band summary side panel (5 rows) including Maks. Bulut (%) & 10S En Kötü Durum
        assertEquals(5, report.tenHourBandSummaries.size)
        val bandSurface = report.tenHourBandSummaries[0]
        assertEquals("Yer / Pist (10 m)", bandSurface.bandLabel)
        assertEquals(3.9, bandSurface.avgWindKt, 0.01)
        assertEquals(4.1, bandSurface.maxWindKt, 0.01)
        assertEquals(5.7, bandSurface.maxGustKt, 0.01)
        assertEquals(4.6, bandSurface.minTempC, 0.01)
        assertEquals(6.0, bandSurface.maxTempC, 0.01)
        assertEquals(1.7, bandSurface.minFeelsLikeC ?: -99.0, 0.01)
        assertEquals(3.2, bandSurface.maxFeelsLikeC ?: -99.0, 0.01)
        assertEquals(5, bandSurface.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, bandSurface.worstSuitability)
        assertEquals("23:00 TSİ · 169° (Y/K 2,1/3,5)", bandSurface.peakWindDetail)

        val bandLow = report.tenHourBandSummaries[1]
        assertEquals(17.3, bandLow.maxWindKt, 0.01)
        assertEquals(18.8, bandLow.maxGustKt, 0.01)
        assertEquals(14, bandLow.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, bandLow.worstSuitability)
        assertEquals("02:00 TSİ · 237° · 2.500 ft", bandLow.peakWindDetail)

        val bandOverall = report.overallTenHourBandSummary
        assertNotNull(bandOverall)
        assertEquals(45.0, bandOverall!!.maxWindKt, 0.01)
        assertEquals(46.5, bandOverall.maxGustKt, 0.01)
        assertEquals(-28.7, bandOverall.minTempC, 0.01)
        assertEquals(6.0, bandOverall.maxTempC, 0.01)
        assertEquals(21, bandOverall.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, bandOverall.worstSuitability)

        // Corridor evaluations in 3S vs 10S mode (10S uses exact spreadsheet 10h wind, temp, cloud %, AND worst status)
        val low3h = report.evaluateCorridorBand(AltitudeBand.LOW, CorridorWindowMode.THREE_HOUR)
        assertEquals(17.3, low3h.maxWindKt, 0.01)
        assertEquals(18.8, low3h.maxGustKt ?: -1.0, 0.01)
        assertEquals(7, low3h.maxCloudCoveragePct)
        assertEquals(4.1, low3h.minTempC, 0.01)
        assertEquals(5.6, low3h.maxTempC, 0.01)

        val low10h = report.evaluateCorridorBand(AltitudeBand.LOW, CorridorWindowMode.TEN_HOUR)
        assertEquals(17.3, low10h.maxWindKt, 0.01)
        assertEquals(18.8, low10h.maxGustKt ?: -1.0, 0.01)
        assertEquals(14, low10h.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, low10h.worstSuitability)
        assertEquals(4.0, low10h.minTempC, 0.01)
        assertEquals(6.0, low10h.maxTempC, 0.01)
        assertEquals("02:00 TSİ · 237° · 2.500 ft", low10h.peakWindDetail)

        val mid10h = report.evaluateCorridorBand(AltitudeBand.MID, CorridorWindowMode.TEN_HOUR)
        assertEquals(28.1, mid10h.maxWindKt, 0.01)
        assertEquals(29.6, mid10h.maxGustKt ?: -1.0, 0.01)
        assertEquals(0, mid10h.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, mid10h.worstSuitability)
        assertEquals(-12.2, mid10h.minTempC, 0.01)
        assertEquals(-0.1, mid10h.maxTempC, 0.01)

        val high10h = report.evaluateCorridorBand(AltitudeBand.HIGH, CorridorWindowMode.TEN_HOUR)
        assertEquals(45.0, high10h.maxWindKt, 0.01)
        assertEquals(46.5, high10h.maxGustKt ?: -1.0, 0.01)
        assertEquals(21, high10h.maxCloudCoveragePct)
        assertEquals(FlightSuitability.SUITABLE, high10h.worstSuitability)
        assertEquals(-28.7, high10h.minTempC, 0.01)
        assertEquals(-18.1, high10h.maxTempC, 0.01)

        // Live visibility & raw METAR table (4 nearby airfields) + obs time, wind, QNH, >2h staleness
        assertEquals(4, report.nearbyMetars.size)
        assertEquals(listOf("LGAL", "LTBH", "LTBU", "LTFK"), report.nearbyMetars.map { it.icaoCode })

        val lgal = report.nearbyMetars[0]
        assertEquals("LGAL (Dedeağaç)", lgal.stationLabel)
        assertEquals("22:20", lgal.obsTimeTrtLabel)
        assertEquals("Sakin", lgal.windSummary(AppLanguage.TR))
        assertEquals("Calm", lgal.windSummary(AppLanguage.EN))
        assertEquals("Q1024", lgal.qnhLabel)
        assertEquals(RiskLevel.LOW, lgal.visibilityRisk)
        assertEquals(26L, lgal.ageMinutesRelativeTo(report.lastUpdated))
        assertFalse(lgal.isStale(report.lastUpdated))

        val ltbh = report.nearbyMetars[1]
        assertEquals("21:50", ltbh.obsTimeTrtLabel)
        assertEquals("040° 4 kt", ltbh.windSummary(AppLanguage.TR))
        assertEquals("Q1025", ltbh.qnhLabel)
        assertFalse(ltbh.isStale(report.lastUpdated))

        val ltbu = report.nearbyMetars[2]
        assertEquals("22:20", ltbu.obsTimeTrtLabel)
        assertEquals("VRB 1 kt", ltbu.windSummary(AppLanguage.TR))
        assertEquals("Q1024", ltbu.qnhLabel)
        assertEquals("2 km patchy fog in North must flag MODERATE risk", RiskLevel.MODERATE, ltbu.visibilityRisk)
        assertFalse(ltbu.isStale(report.lastUpdated))
        assertEquals(
            "6 km (North 2 km patchy fog / BCFG)",
            MeteoI18n.visibilitySummary(ltbu.visibilitySummary, AppLanguage.EN)
        )

        val ltfk = report.nearbyMetars[3]
        assertEquals("15:50", ltfk.obsTimeTrtLabel)
        assertEquals("210° 6 kt", ltfk.windSummary(AppLanguage.TR))
        assertEquals("Q1025", ltfk.qnhLabel)
        assertEquals(416L, ltfk.ageMinutesRelativeTo(report.lastUpdated))
        assertTrue("LTFK 1250Z is ~7h old and must be flagged stale (>2h)", ltfk.isStale(report.lastUpdated))
        assertEquals(
            "≥10 km (CAVOK — delayed 1250Z)",
            MeteoI18n.visibilitySummary(ltfk.visibilitySummary, AppLanguage.EN)
        )

        // 10 hourly cloud profiles (23:00–08:00 TSİ), with Pist 02/20 wind, ground temps, AND hourly humidity (%)
        assertEquals(10, report.hourlyCloudProfile.size)
        assertEquals("23:00", report.hourlyCloudProfile.first().shortHour)
        assertEquals("08:00", report.hourlyCloudProfile.last().shortHour)
        assertTrue("All 10 hours must include runway wind", report.hourlyCloudProfile.all { it.hasRunwayWind })
        assertTrue("All 10 hours must include ground temps", report.hourlyCloudProfile.all { it.hasSurfaceTemperature })
        assertTrue("All 10 hours must include surface humidity", report.hourlyCloudProfile.all { it.surfaceHumidityPct != null })
        assertEquals(6.0, report.hourlyCloudProfile.first().surfaceTempC ?: -99.0, 0.01)
        assertEquals(3.2, report.hourlyCloudProfile.first().feelsLikeTempC ?: -99.0, 0.01)
        assertEquals(86, report.hourlyCloudProfile.first().surfaceHumidityPct)
        assertEquals(4.6, report.hourlyCloudProfile.last().surfaceTempC ?: -99.0, 0.01)
        assertEquals(1.7, report.hourlyCloudProfile.last().feelsLikeTempC ?: -99.0, 0.01)
        assertEquals(89, report.hourlyCloudProfile.last().surfaceHumidityPct)
        assertEquals(18000, report.hourlyCloudProfile[0].layer1?.baseFt)
        assertEquals(1, report.hourlyCloudProfile[0].activeBands.size)
        assertNull(report.hourlyCloudProfile[2].layer1) // 01:00 clear
        assertEquals(2500, report.hourlyCloudProfile[4].layer1?.baseFt) // 03:00 low cloud 2.5k–5k

        // Separate 3h vs 10h cloud coverage ranges
        val cloud3h = report.threeHourCloudCoverageRange
        assertNotNull(cloud3h)
        assertEquals(7, cloud3h!!.first)
        assertEquals(21, cloud3h.second)

        // Everyday 10-hour ground weather outlook summary
        val outlook = report.groundWeatherOutlook
        assertNotNull(outlook)
        assertTrue(outlook!!.hasTemperatureData)
        assertFalse(outlook.hasWindAdvisory)
        assertEquals(4.6, outlook.minTempC ?: -99.0, 0.01)
        assertEquals(6.0, outlook.maxTempC ?: -99.0, 0.01)
        assertEquals(1.7, outlook.minFeelsLikeC ?: -99.0, 0.01)
        assertEquals(3.2, outlook.maxFeelsLikeC ?: -99.0, 0.01)
        assertEquals(6.0, outlook.currentTempC ?: -99.0, 0.01)
        assertEquals(3.2, outlook.currentFeelsLikeC ?: -99.0, 0.01)
        assertEquals(SurfaceWindAdvisoryLevel.NONE, outlook.windAdvisoryLevel)
        assertEquals(4.1, outlook.peakWindSustainedKt, 0.01)
        assertEquals(5.7, outlook.peakWindGustKt, 0.01)

        // Section 3: 0 critical alerts, summary note captured, NOT truncated
        assertTrue(report.criticalAlerts.isEmpty())
        assertFalse("Section 3 is complete and must not be marked truncated", report.isAlertsListTruncated)
        assertTrue(report.criticalAlertsSummaryNote.contains("0 kritik kayıt"))

        // Hourly flight window summary: all clear 23:00–08:00
        assertEquals(
            "23:00–08:00 arası tüm seviyelerde uçuşa uygun.",
            report.flightWindowSummaryText
        )

        // 10-hour Hero summary: matches full 23:00–08:00 hourly profile
        val hero10h = report.tenHourHeroSummary
        assertNotNull(hero10h)
        assertEquals(10, hero10h!!.hourCount)
        assertEquals("23:00–08:00", hero10h.windowLabel)
        assertEquals(FlightSuitability.SUITABLE, hero10h.suitability)
        assertEquals(0, hero10h.restrictedHourCount)
        assertEquals(2, hero10h.minCloudCoveragePct)
        assertEquals(21, hero10h.maxCloudCoveragePct)
        assertEquals("", hero10h.worstPrecipitation)

        // Report age & staleness check (30.12.2026 22:46 TRT = UTC+3)
        val trt = TimeZone.getTimeZone("GMT+3")
        val freshTime = Calendar.getInstance(trt).apply {
            set(2026, Calendar.DECEMBER, 30, 23, 46, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val staleTime = Calendar.getInstance(trt).apply {
            set(2026, Calendar.DECEMBER, 31, 0, 11, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val futureTime = Calendar.getInstance(trt).apply {
            set(2026, Calendar.DECEMBER, 30, 22, 10, 0)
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

        // On 30.12.2026 22:46 TSİ: 10.000 ft cruise is clear all 10 hours; 03:00–06:00 (idx 4..7) has low cloud 2.5k–5k (cloudTransitOnClimb)
        val plan10k = report.evaluateTargetCruise(10_000)
        assertEquals(10_000, plan10k.currentLayer?.altitudeFeet)
        assertEquals(FlightSuitability.SUITABLE, plan10k.worstCruiseSuitability)
        assertEquals(FlightSuitability.SUITABLE, plan10k.worstClimbSuitability)
        assertEquals(FlightSuitability.SUITABLE, plan10k.worstOverheadSuitability)
        assertFalse(plan10k.hourlyEvaluations[0].inCloudAtCruise) // 23:00 high cloud only (18k-22k)
        assertFalse(plan10k.hourlyEvaluations[0].cloudTransitOnClimb)
        assertFalse(plan10k.hourlyEvaluations[4].inCloudAtCruise) // 03:00 low cloud (2.5k-5k)
        assertTrue(plan10k.hourlyEvaluations[4].cloudTransitOnClimb)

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

