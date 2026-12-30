package com.example.ui.components

import com.example.data.model.AppLanguage
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt

object MeteoFormat {
    private val trLocale: Locale = Locale.forLanguageTag("tr-TR")
    private val enLocale: Locale = Locale.US

    private val oneDecimalTr = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat =
            DecimalFormat("0.0", DecimalFormatSymbols(trLocale))
    }

    private val oneDecimalEn = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat =
            DecimalFormat("0.0", DecimalFormatSymbols(enLocale))
    }

    private val intGroupedTr = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat =
            DecimalFormat("#,##0", DecimalFormatSymbols(trLocale))
    }

    private val intGroupedEn = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat =
            DecimalFormat("#,##0", DecimalFormatSymbols(enLocale))
    }

    private fun safeOneDecimal(value: Double): Double =
        if (kotlin.math.abs(value) < 0.05) 0.0 else value

    private fun decFormat(lang: AppLanguage): DecimalFormat =
        if (lang == AppLanguage.EN) oneDecimalEn.get()!! else oneDecimalTr.get()!!

    private fun intFormat(lang: AppLanguage): DecimalFormat =
        if (lang == AppLanguage.EN) intGroupedEn.get()!! else intGroupedTr.get()!!

    fun decimal(value: Double, lang: AppLanguage = AppLanguage.TR): String =
        decFormat(lang).format(safeOneDecimal(value))

    fun temperature(value: Double, lang: AppLanguage = AppLanguage.TR): String =
        "${decFormat(lang).format(safeOneDecimal(value))}°C"

    fun temperatureShort(value: Double, lang: AppLanguage = AppLanguage.TR): String =
        "${decFormat(lang).format(safeOneDecimal(value))}°"

    fun temperatureRounded(value: Double): String {
        val rounded = value.roundToInt()
        val safe = if (rounded == 0) 0 else rounded
        return "${safe}°"
    }

    fun windSpeed(value: Double, lang: AppLanguage = AppLanguage.TR): String =
        "${decFormat(lang).format(safeOneDecimal(value))} kt"

    fun knotsToKmhInt(kt: Double): Int = (kt * 1.852).roundToInt()

    fun windSpeedKmh(kt: Double, lang: AppLanguage = AppLanguage.TR): String {
        val kmh = knotsToKmhInt(kt)
        return if (lang == AppLanguage.EN) "$kmh km/h" else "$kmh km/sa"
    }

    fun degrees(deg: Int): String = "${deg.toString().padStart(3, '0')}°"

    fun feet(ft: Int, lang: AppLanguage = AppLanguage.TR): String =
        "${intFormat(lang).format(ft)} ft"

    fun cardinalTurkish(deg: Int): String = cardinal(deg, AppLanguage.TR)

    fun cardinal(deg: Int, lang: AppLanguage = AppLanguage.TR): String {
        val norm = ((deg % 360) + 360) % 360
        return if (lang == AppLanguage.EN) {
            when {
                norm < 23 || norm >= 338 -> "N"
                norm < 68 -> "NE"
                norm < 113 -> "E"
                norm < 158 -> "SE"
                norm < 203 -> "S"
                norm < 248 -> "SW"
                norm < 293 -> "W"
                else -> "NW"
            }
        } else {
            when {
                norm < 23 || norm >= 338 -> "K"
                norm < 68 -> "KD"
                norm < 113 -> "D"
                norm < 158 -> "GD"
                norm < 203 -> "G"
                norm < 248 -> "GB"
                norm < 293 -> "B"
                else -> "KB"
            }
        }
    }
}
