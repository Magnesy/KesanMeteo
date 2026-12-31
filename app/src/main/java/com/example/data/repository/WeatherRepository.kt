package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.CorridorWindowMode
import com.example.data.model.DataSourceType
import com.example.data.model.KesanWeatherReport
import com.example.data.parser.KesanSheetParser
import com.example.data.parser.SheetParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Context.meteoDataStore: DataStore<Preferences> by preferencesDataStore(name = "kesan_meteo_prefs")

@Immutable
data class SheetSourceConfig(
    val sheetUrl: String = WeatherRepository.DEFAULT_SHEET_URL,
    val sourceType: DataSourceType = DataSourceType.LIVE_GOOGLE_SHEET,
    val sourceLabel: String = WeatherRepository.DEFAULT_SOURCE_LABEL,
    val lastSyncedAt: String = "",
    val isDarkTheme: Boolean = true,
    val autoRefreshMinutes: Int = WeatherRepository.DEFAULT_AUTO_REFRESH_MINUTES,
    val language: AppLanguage = AppLanguage.TR,
    val corridorWindowMode: CorridorWindowMode = CorridorWindowMode.THREE_HOUR
)

class WeatherRepository(private val context: Context) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val cachedCsvFile: File
        get() = File(context.filesDir, "kesan_cached_sheet.csv")

    val configFlow: Flow<SheetSourceConfig> = context.meteoDataStore.data.map { prefs ->
        val rawUrl = prefs[KEY_SHEET_URL]
        val rawType = prefs[KEY_SOURCE_TYPE]
        val effectiveUrl = rawUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_SHEET_URL
        val parsedType = rawType?.let { runCatching { DataSourceType.valueOf(it) }.getOrNull() }
        val effectiveType = when {
            parsedType == DataSourceType.IMPORTED_CSV -> DataSourceType.IMPORTED_CSV
            else -> DataSourceType.LIVE_GOOGLE_SHEET
        }
        val effectiveLabel = prefs[KEY_SOURCE_LABEL]?.takeIf { it.isNotBlank() }
            ?: if (effectiveType == DataSourceType.LIVE_GOOGLE_SHEET) DEFAULT_SOURCE_LABEL else effectiveType.label

        val effectiveAutoRefresh = when (val stored = prefs[KEY_AUTO_REFRESH_MIN]) {
            null, 1, 5 -> DEFAULT_AUTO_REFRESH_MINUTES
            15 -> 30
            0, 10, 30 -> stored
            else -> DEFAULT_AUTO_REFRESH_MINUTES
        }

        SheetSourceConfig(
            sheetUrl = effectiveUrl,
            sourceType = effectiveType,
            sourceLabel = effectiveLabel,
            lastSyncedAt = prefs[KEY_LAST_SYNCED_AT].orEmpty(),
            isDarkTheme = prefs[KEY_DARK_THEME] ?: true,
            autoRefreshMinutes = effectiveAutoRefresh,
            language = AppLanguage.fromCode(prefs[KEY_APP_LANGUAGE]),
            corridorWindowMode = CorridorWindowMode.fromCode(prefs[KEY_CORRIDOR_WINDOW_MODE])
        )
    }

    /**
     * Loads the last synced local cache immediately (<50ms) so the cockpit renders instantly on launch
     * while fresh live data is fetched concurrently in the background.
     */
    suspend fun loadCachedReportFast(): KesanWeatherReport? = withContext(Dispatchers.IO) {
        if (!cachedCsvFile.exists()) return@withContext null
        val config = configFlow.first()
        val cachedText = runCatching { cachedCsvFile.readText(Charsets.UTF_8) }.getOrNull()
        if (cachedText.isNullOrBlank()) return@withContext null
        runCatching {
            KesanSheetParser.parse(
                csvContent = cachedText,
                sourceType = config.sourceType,
                sourceLabel = config.sourceLabel,
                syncedAtDisplay = config.lastSyncedAt
            )
        }.getOrNull()
    }

    suspend fun loadInitialReport(skipCacheFallback: Boolean = false): Result<KesanWeatherReport> = withContext(Dispatchers.IO) {
        val config = configFlow.first()

        // If a live Google Sheet URL is saved, try fetching fresh data first; fallback to cached CSV if offline
        if (config.sheetUrl.isNotBlank() && config.sourceType == DataSourceType.LIVE_GOOGLE_SHEET) {
            val liveResult = fetchFromSpreadsheetUrl(config.sheetUrl, persistConfig = true)
            if (liveResult.isSuccess || skipCacheFallback) return@withContext liveResult
        }

        // Load locally cached CSV if available (from prior live sync or local CSV import)
        val cached = loadCachedReportFast()
        if (cached != null) return@withContext Result.success(cached)

        // Default: parse the bundled Keşan Havaalanı spreadsheet snapshot directly
        loadBundledSnapshot()
    }

    suspend fun loadBundledSnapshot(): Result<KesanWeatherReport> = withContext(Dispatchers.IO) {
        runCatching {
            val csv = context.assets.open(BUNDLED_ASSET_NAME)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            KesanSheetParser.parse(
                csvContent = csv,
                sourceType = DataSourceType.BUNDLED_SNAPSHOT,
                sourceLabel = "Keşan E-Tablo Kaydı",
                syncedAtDisplay = "Yerleşik e-tablo verisi"
            )
        }
    }

    suspend fun resetToBundledSnapshot(): Result<KesanWeatherReport> = withContext(Dispatchers.IO) {
        context.meteoDataStore.edit { prefs ->
            prefs[KEY_SHEET_URL] = DEFAULT_SHEET_URL
            prefs[KEY_SOURCE_TYPE] = DataSourceType.LIVE_GOOGLE_SHEET.name
            prefs[KEY_SOURCE_LABEL] = DEFAULT_SOURCE_LABEL
        }
        val liveResult = fetchFromSpreadsheetUrl(DEFAULT_SHEET_URL, persistConfig = true)
        if (liveResult.isSuccess) return@withContext liveResult
        loadBundledSnapshot()
    }

    suspend fun fetchFromSpreadsheetUrl(
        rawInputUrl: String,
        persistConfig: Boolean = true
    ): Result<KesanWeatherReport> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = normalizeSpreadsheetUrl(rawInputUrl)
                ?: throw SheetParseException("Geçerli bir Google E-Tablo veya CSV bağlantısı (https://...) girin.")

            // Append cache-buster timestamp so Google Sheets always serves the latest cells
            val baseUrl = normalizedUrl.substringBefore("#")
            val separator = if (baseUrl.contains("?")) "&" else "?"
            val liveUrl = "${baseUrl}${separator}_ts=${System.currentTimeMillis()}"

            val request = Request.Builder()
                .url(liveUrl)
                .cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache, no-store, must-revalidate")
                .header("Pragma", "no-cache")
                .header("Accept", "text/csv,text/plain;q=0.9,*/*;q=0.8")
                .header("User-Agent", "KesanMeteoAndroid/1.0")
                .get()
                .build()

            val bodyText = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw SheetParseException("E-tablo indirilemedi (HTTP ${response.code}). Bağlantıyı ve paylaşım iznini kontrol edin.")
                }
                response.body?.string().orEmpty()
            }

            val nowDisplay = formatNowTimestamp()
            val label = if (normalizedUrl == DEFAULT_NORMALIZED_URL) {
                DEFAULT_SOURCE_LABEL
            } else {
                "Google E-Tablo (Canlı)"
            }
            val report = KesanSheetParser.parse(
                csvContent = bodyText,
                sourceType = DataSourceType.LIVE_GOOGLE_SHEET,
                sourceLabel = label,
                syncedAtDisplay = nowDisplay
            )

            if (persistConfig) {
                writeCacheAtomically(bodyText)
                context.meteoDataStore.edit { prefs ->
                    prefs[KEY_SHEET_URL] = rawInputUrl.trim()
                    prefs[KEY_SOURCE_TYPE] = DataSourceType.LIVE_GOOGLE_SHEET.name
                    prefs[KEY_SOURCE_LABEL] = label
                    prefs[KEY_LAST_SYNCED_AT] = nowDisplay
                }
            }
            report
        }
    }

    suspend fun importLocalCsv(uri: Uri, displayName: String? = null): Result<KesanWeatherReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val csvText = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var totalBytes = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        if (totalBytes > MAX_CSV_BYTES) {
                            throw SheetParseException("Seçilen dosya çok büyük (maks. 2 MB). Geçerli bir CSV dosyası seçin.")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                } ?: throw SheetParseException("Seçilen CSV dosyası okunamadı.")

                val nowDisplay = formatNowTimestamp()
                val label = displayName?.takeIf { it.isNotBlank() } ?: "İçe Aktarılan E-Tablo"
                val report = KesanSheetParser.parse(
                    csvContent = csvText,
                    sourceType = DataSourceType.IMPORTED_CSV,
                    sourceLabel = label,
                    syncedAtDisplay = nowDisplay
                )

                writeCacheAtomically(csvText)
                context.meteoDataStore.edit { prefs ->
                    prefs[KEY_SOURCE_TYPE] = DataSourceType.IMPORTED_CSV.name
                    prefs[KEY_SOURCE_LABEL] = label
                    prefs[KEY_LAST_SYNCED_AT] = nowDisplay
                }
                report
            }
        }

    suspend fun setDarkTheme(isDark: Boolean) {
        context.meteoDataStore.edit { prefs ->
            prefs[KEY_DARK_THEME] = isDark
        }
    }

    suspend fun setAutoRefreshMinutes(minutes: Int) {
        context.meteoDataStore.edit { prefs ->
            prefs[KEY_AUTO_REFRESH_MIN] = minutes
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.meteoDataStore.edit { prefs ->
            prefs[KEY_APP_LANGUAGE] = language.code
        }
    }

    suspend fun setCorridorWindowMode(mode: CorridorWindowMode) {
        context.meteoDataStore.edit { prefs ->
            prefs[KEY_CORRIDOR_WINDOW_MODE] = mode.code
        }
    }

    private fun writeCacheAtomically(content: String) {
        val tmpFile = File(context.filesDir, "kesan_cached_sheet.csv.tmp")
        runCatching {
            tmpFile.writeText(content, Charsets.UTF_8)
            if (!tmpFile.renameTo(cachedCsvFile)) {
                cachedCsvFile.writeText(content, Charsets.UTF_8)
                tmpFile.delete()
            }
        }.onFailure {
            runCatching { tmpFile.delete() }
            cachedCsvFile.writeText(content, Charsets.UTF_8)
        }
    }

    private fun formatNowTimestamp(): String =
        TIMESTAMP_FORMATTER.get()!!.format(Date())

    companion object {
        const val DEFAULT_SHEET_URL =
            "https://docs.google.com/spreadsheets/d/18dvkK1T95GR3Us0s8ClIcUuZZKU1Skn-GeETAUDMZ5Q/"
        const val DEFAULT_SOURCE_LABEL = "Keşan Google E-Tablo (Canlı)"
        const val DEFAULT_AUTO_REFRESH_MINUTES = 10
        private const val BUNDLED_ASSET_NAME = "kesan_meteoroloji.csv"
        private const val MAX_CSV_BYTES = 2 * 1024 * 1024
        private val TR_LOCALE: Locale = Locale.forLanguageTag("tr-TR")
        private val TIMESTAMP_FORMATTER: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", TR_LOCALE)
        }
        private val REGEX_SHEET_ID = Regex("""docs\.google\.com/spreadsheets/d/([a-zA-Z0-9_-]+)""")
        private val REGEX_GID = Regex("""[#&?]gid=(\d+)""")
        private val DEFAULT_NORMALIZED_URL: String? = normalizeSpreadsheetUrl(DEFAULT_SHEET_URL)
        private val KEY_SHEET_URL = stringPreferencesKey("sheet_url")
        private val KEY_SOURCE_TYPE = stringPreferencesKey("source_type")
        private val KEY_SOURCE_LABEL = stringPreferencesKey("source_label")
        private val KEY_LAST_SYNCED_AT = stringPreferencesKey("last_synced_at")
        private val KEY_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        private val KEY_AUTO_REFRESH_MIN = intPreferencesKey("auto_refresh_minutes")
        private val KEY_APP_LANGUAGE = stringPreferencesKey("app_language")
        private val KEY_CORRIDOR_WINDOW_MODE = stringPreferencesKey("corridor_window_mode")

        /**
         * Normalizes any Google Sheets link (edit, view, pubhtml, export) or direct CSV URL
         * into a direct CSV download URL without connecting to any third-party weather APIs.
         */
        fun normalizeSpreadsheetUrl(rawUrl: String): String? {
            val rawTrimmed = rawUrl.trim()
            if (rawTrimmed.isEmpty()) return null
            val trimmed = if (rawTrimmed.startsWith("docs.google.com/", ignoreCase = true)) {
                "https://$rawTrimmed"
            } else {
                rawTrimmed
            }
            if (!trimmed.startsWith("https://", ignoreCase = true) &&
                !trimmed.startsWith("http://", ignoreCase = true)
            ) {
                return null
            }

            // Published Google Sheet URL (/d/e/{ID}/pubhtml -> /pub?output=csv)
            if (trimmed.contains("docs.google.com/spreadsheets/d/e/", ignoreCase = true)) {
                if (trimmed.contains("output=csv", ignoreCase = true)) return trimmed
                return trimmed.replace("/pubhtml", "/pub")
                    .let { base ->
                        if (base.contains("?")) "$base&output=csv" else "$base?output=csv"
                    }
            }

            // Standard Google Sheets URL (/d/{SHEET_ID}/...)
            val match = REGEX_SHEET_ID.find(trimmed)
            if (match != null) {
                if (trimmed.contains("format=csv", ignoreCase = true) ||
                    trimmed.contains("output=csv", ignoreCase = true)
                ) {
                    return trimmed
                }
                val sheetId = match.groupValues[1]
                val gidMatch = REGEX_GID.find(trimmed)
                val gidParam = gidMatch?.groupValues?.get(1)?.let { "&gid=$it" }.orEmpty()
                return "https://docs.google.com/spreadsheets/d/$sheetId/export?format=csv$gidParam"
            }

            // Any other direct CSV URL
            return trimmed
        }
    }
}
