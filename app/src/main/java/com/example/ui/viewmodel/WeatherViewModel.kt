package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AltitudeBand
import com.example.data.model.AppLanguage
import com.example.data.model.CorridorWindowMode
import com.example.data.model.DataSourceType
import com.example.data.model.KesanWeatherReport
import com.example.data.repository.SheetSourceConfig
import com.example.data.repository.WeatherRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val report: KesanWeatherReport) : WeatherUiState
    data class Error(val message: String, val previousReport: KesanWeatherReport? = null) : WeatherUiState
}

enum class MainDestination(val route: String, val label: String) {
    OVERVIEW("overview", "Özet"),
    HOURLY_CLOUD("hourly_cloud", "Saatlik & Bulut"),
    ALTITUDE_WIND("altitude_wind", "İrtifa & Rüzgar")
}

@Immutable
data class MeteoScreenState(
    val uiState: WeatherUiState = WeatherUiState.Loading,
    val selectedTab: MainDestination = MainDestination.OVERVIEW,
    val config: SheetSourceConfig = SheetSourceConfig(),
    val isRefreshing: Boolean = false,
    val showSourceSheet: Boolean = false,
    val statusBannerMessage: String? = null,
    val statusBannerIsError: Boolean = false,
    val selectedBand: AltitudeBand = AltitudeBand.ALL,
    val selectedAltitudeIndex: Int = 0,
    val expandedAltitudeIndex: Int? = null,
    val altitudeFocusNonce: Int = 0,
    val selectedHourlyIndex: Int = 0,
    val targetCruiseAltitudeFt: Int? = null,
    val filterAlertsToSelectedHour: Boolean = false
)

class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WeatherRepository(application.applicationContext)

    private val _state = MutableStateFlow(MeteoScreenState())
    val state: StateFlow<MeteoScreenState> = _state.asStateFlow()

    private var autoRefreshJob: Job? = null
    private var lastLiveFetchEpochMs: Long = 0L
    private var isAppInForeground: Boolean = true

    init {
        viewModelScope.launch {
            repository.configFlow.collect { config ->
                _state.update { it.copy(config = config) }
                restartAutoRefreshLoop(config)
            }
        }
        loadInitial()
    }

    private fun restartAutoRefreshLoop(config: SheetSourceConfig) {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
        if (!isAppInForeground ||
            config.sourceType != DataSourceType.LIVE_GOOGLE_SHEET ||
            config.sheetUrl.isBlank() ||
            config.autoRefreshMinutes <= 0
        ) {
            return
        }
        val intervalMs = config.autoRefreshMinutes * 60_000L
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(intervalMs)
                silentRefreshFromLiveSheet(config.sheetUrl)
            }
        }
    }

    fun onAppStarted() {
        if (!isAppInForeground) {
            isAppInForeground = true
            restartAutoRefreshLoop(_state.value.config)
        }
    }

    fun onAppStopped() {
        isAppInForeground = false
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    fun onAppResumed() {
        val cfg = _state.value.config
        if (cfg.sourceType != DataSourceType.LIVE_GOOGLE_SHEET || cfg.sheetUrl.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - lastLiveFetchEpochMs < 30_000L) return
        viewModelScope.launch {
            silentRefreshFromLiveSheet(cfg.sheetUrl)
        }
    }

    private suspend fun silentRefreshFromLiveSheet(sheetUrl: String) {
        if (_state.value.isRefreshing) return
        lastLiveFetchEpochMs = System.currentTimeMillis()
        val prevUpdated = (_state.value.uiState as? WeatherUiState.Success)?.report?.lastUpdated
        val result = repository.fetchFromSpreadsheetUrl(sheetUrl, persistConfig = true)
        result.onSuccess { report ->
            val changed = prevUpdated != null && prevUpdated != report.lastUpdated
            _state.update {
                it.copy(
                    uiState = WeatherUiState.Success(report),
                    selectedAltitudeIndex = it.selectedAltitudeIndex.coerceIn(0, (report.altitudeLayers.size - 1).coerceAtLeast(0)),
                    expandedAltitudeIndex = it.expandedAltitudeIndex?.takeIf { idx -> idx in report.altitudeLayers.indices },
                    selectedHourlyIndex = it.selectedHourlyIndex.coerceIn(0, (report.hourlyFlightSlots.size - 1).coerceAtLeast(0)),
                    statusBannerMessage = if (changed) {
                        "E-tablo yeni veriyle güncellendi (${report.lastUpdated})"
                    } else {
                        it.statusBannerMessage
                    },
                    statusBannerIsError = if (changed) false else it.statusBannerIsError
                )
            }
        }
    }

    private fun loadInitial() {
        viewModelScope.launch {
            // Instant start: display locally cached sheet immediately while refreshing live in background
            val cached = repository.loadCachedReportFast()
            if (cached != null) {
                val interestingCachedIdx = cached.hourlyFlightSlots.indexOfFirst {
                    it.worstSuitability != com.example.data.model.FlightSuitability.SUITABLE
                }.takeIf { it >= 0 } ?: 0
                val needsLiveSync = cached.sourceType == DataSourceType.LIVE_GOOGLE_SHEET
                _state.update {
                    it.copy(
                        uiState = WeatherUiState.Success(cached),
                        isRefreshing = needsLiveSync,
                        selectedAltitudeIndex = 0,
                        selectedHourlyIndex = interestingCachedIdx
                    )
                }
                if (!needsLiveSync) return@launch
            } else {
                _state.update { it.copy(uiState = WeatherUiState.Loading) }
            }

            val result = repository.loadInitialReport(skipCacheFallback = cached != null)
            result.fold(
                onSuccess = { report ->
                    if (report.sourceType == DataSourceType.LIVE_GOOGLE_SHEET) {
                        lastLiveFetchEpochMs = System.currentTimeMillis()
                    }
                    // Pre-select the first restricted hour if any, else index 0 (current hour)
                    val interestingHourIdx = report.hourlyFlightSlots.indexOfFirst {
                        it.worstSuitability != com.example.data.model.FlightSuitability.SUITABLE
                    }.takeIf { it >= 0 } ?: 0
                    _state.update {
                        it.copy(
                            uiState = WeatherUiState.Success(report),
                            isRefreshing = false,
                            selectedAltitudeIndex = it.selectedAltitudeIndex.coerceIn(0, (report.altitudeLayers.size - 1).coerceAtLeast(0)),
                            expandedAltitudeIndex = it.expandedAltitudeIndex?.takeIf { idx -> idx in report.altitudeLayers.indices },
                            selectedHourlyIndex = if (cached == null) interestingHourIdx else it.selectedHourlyIndex.coerceIn(0, (report.hourlyFlightSlots.size - 1).coerceAtLeast(0))
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        if (it.uiState is WeatherUiState.Success) {
                            it.copy(
                                isRefreshing = false,
                                statusBannerMessage = "Canlı bağlantı kurulamadı, önbellek gösteriliyor.",
                                statusBannerIsError = true
                            )
                        } else {
                            it.copy(
                                isRefreshing = false,
                                uiState = WeatherUiState.Error(
                                    err.message ?: "E-tablo verileri yüklenemedi."
                                )
                            )
                        }
                    }
                }
            )
        }
    }

    fun selectTab(tab: MainDestination) {
        _state.update { it.copy(selectedTab = tab) }
    }

    fun openHourInCloudTab(index: Int) {
        _state.update {
            it.copy(
                selectedTab = MainDestination.HOURLY_CLOUD,
                selectedHourlyIndex = index
            )
        }
    }

    fun openCorridorBand(band: AltitudeBand, mode: CorridorWindowMode) {
        val report = (_state.value.uiState as? WeatherUiState.Success)?.report
        if (mode == CorridorWindowMode.TEN_HOUR && report != null) {
            val summary = report.evaluateCorridorBand(band, CorridorWindowMode.TEN_HOUR)
            if (summary.worstSuitability != com.example.data.model.FlightSuitability.SUITABLE &&
                report.hourlyFlightSlots.isNotEmpty()
            ) {
                val targetHourIdx = (summary.firstRestrictedHourIndex
                    ?: report.hourlyFlightSlots.indexOfFirst {
                        it.worstSuitability != com.example.data.model.FlightSuitability.SUITABLE
                    }.takeIf { it >= 0 }
                    ?: 0).coerceIn(0, report.hourlyFlightSlots.lastIndex)
                val targetSlot = report.hourlyFlightSlots.getOrNull(targetHourIdx)
                _state.update { current ->
                    val hiddenByCruise = current.targetCruiseAltitudeFt?.let { cruiseFt ->
                        targetSlot?.alerts?.any { alert ->
                            band.matches(alert.altitudeFeet) &&
                                alert.suitability != com.example.data.model.FlightSuitability.SUITABLE &&
                                !report.isAlertRelevantToCruise(alert, cruiseFt)
                        } == true
                    } ?: false
                    current.copy(
                        selectedTab = MainDestination.HOURLY_CLOUD,
                        selectedHourlyIndex = targetHourIdx,
                        filterAlertsToSelectedHour = false,
                        targetCruiseAltitudeFt = if (hiddenByCruise) null else current.targetCruiseAltitudeFt
                    )
                }
                return
            }
        }
        openBandInAltitudeTab(band)
    }

    fun openBandInAltitudeTab(band: AltitudeBand) {
        val layers = (_state.value.uiState as? WeatherUiState.Success)?.report?.altitudeLayers.orEmpty()
        val matchingIndexed = layers.mapIndexedNotNull { idx, layer ->
            if (band.matches(layer)) idx to layer else null
        }
        val focusIdx = matchingIndexed
            .maxByOrNull { it.second.suitability.severityRank }?.first
            ?: matchingIndexed.firstOrNull()?.first
            ?: 0
        _state.update {
            it.copy(
                selectedTab = MainDestination.ALTITUDE_WIND,
                selectedBand = AltitudeBand.ALL,
                selectedAltitudeIndex = focusIdx,
                expandedAltitudeIndex = focusIdx,
                altitudeFocusNonce = it.altitudeFocusNonce + 1
            )
        }
    }

    fun openAllAltitudesTab() {
        _state.update {
            it.copy(
                selectedTab = MainDestination.ALTITUDE_WIND,
                selectedBand = AltitudeBand.ALL
            )
        }
    }

    fun selectAltitudeBand(band: AltitudeBand) {
        val report = (_state.value.uiState as? WeatherUiState.Success)?.report
        val firstMatchIdx = report?.altitudeLayers?.indexOfFirst { band.matches(it) }
            ?.takeIf { it >= 0 } ?: _state.value.selectedAltitudeIndex
        _state.update {
            it.copy(
                selectedBand = band,
                selectedAltitudeIndex = firstMatchIdx,
                expandedAltitudeIndex = it.expandedAltitudeIndex?.takeIf { expIdx ->
                    report?.altitudeLayers?.getOrNull(expIdx)?.let { layer -> band.matches(layer) } == true
                }
            )
        }
    }

    fun selectAltitude(index: Int) {
        val report = (_state.value.uiState as? WeatherUiState.Success)?.report
        val targetLayer = report?.altitudeLayers?.getOrNull(index)
        _state.update { current ->
            val nextBand = if (targetLayer != null && !current.selectedBand.matches(targetLayer)) {
                AltitudeBand.ALL
            } else {
                current.selectedBand
            }
            current.copy(
                selectedBand = nextBand,
                selectedAltitudeIndex = index,
                expandedAltitudeIndex = index
            )
        }
    }

    fun toggleAltitudeRow(index: Int) {
        _state.update { current ->
            if (current.expandedAltitudeIndex == index) {
                current.copy(expandedAltitudeIndex = null)
            } else {
                current.copy(
                    selectedAltitudeIndex = index,
                    expandedAltitudeIndex = index
                )
            }
        }
    }

    fun selectHourly(index: Int) {
        _state.update { it.copy(selectedHourlyIndex = index) }
    }

    fun selectTargetCruiseAltitude(altitudeFt: Int?) {
        val layers = (_state.value.uiState as? WeatherUiState.Success)?.report?.altitudeLayers.orEmpty()
        _state.update { current ->
            val next = if (current.targetCruiseAltitudeFt == altitudeFt) null else altitudeFt
            if (next != null) {
                val idx = layers.indexOfFirst { it.altitudeFeet == next }
                if (idx >= 0) {
                    val targetLayer = layers[idx]
                    val nextBand = if (!current.selectedBand.matches(targetLayer)) {
                        AltitudeBand.ALL
                    } else {
                        current.selectedBand
                    }
                    current.copy(
                        targetCruiseAltitudeFt = next,
                        selectedBand = nextBand,
                        selectedAltitudeIndex = idx,
                        expandedAltitudeIndex = idx
                    )
                } else {
                    current.copy(targetCruiseAltitudeFt = next)
                }
            } else {
                val prevTargetFt = current.targetCruiseAltitudeFt
                val shouldCollapse = prevTargetFt != null &&
                    current.expandedAltitudeIndex?.let { layers.getOrNull(it)?.altitudeFeet == prevTargetFt } == true
                current.copy(
                    targetCruiseAltitudeFt = null,
                    expandedAltitudeIndex = if (shouldCollapse) null else current.expandedAltitudeIndex
                )
            }
        }
    }

    fun toggleFilterAlertsToSelectedHour() {
        _state.update { it.copy(filterAlertsToSelectedHour = !it.filterAlertsToSelectedHour) }
    }

    fun openSourceSheet() {
        _state.update { it.copy(showSourceSheet = true) }
    }

    fun closeSourceSheet() {
        _state.update { it.copy(showSourceSheet = false) }
    }

    fun clearBanner() {
        _state.update { it.copy(statusBannerMessage = null) }
    }

    fun toggleDarkTheme() {
        val next = !_state.value.config.isDarkTheme
        viewModelScope.launch {
            repository.setDarkTheme(next)
        }
    }

    fun setAutoRefreshMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setAutoRefreshMinutes(minutes)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.setLanguage(language)
        }
    }

    fun setCorridorWindowMode(mode: CorridorWindowMode) {
        viewModelScope.launch {
            repository.setCorridorWindowMode(mode)
        }
    }

    fun refreshFromCurrentSource() {
        val currentConfig = _state.value.config
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, statusBannerMessage = null) }
            val result = when {
                currentConfig.sheetUrl.isNotBlank() &&
                    currentConfig.sourceType == DataSourceType.LIVE_GOOGLE_SHEET -> {
                    lastLiveFetchEpochMs = System.currentTimeMillis()
                    repository.fetchFromSpreadsheetUrl(currentConfig.sheetUrl, persistConfig = true)
                }
                else -> repository.loadInitialReport()
            }

            result.fold(
                onSuccess = { report ->
                    _state.update {
                        it.copy(
                            uiState = WeatherUiState.Success(report),
                            isRefreshing = false,
                            selectedAltitudeIndex = it.selectedAltitudeIndex.coerceIn(0, (report.altitudeLayers.size - 1).coerceAtLeast(0)),
                            expandedAltitudeIndex = it.expandedAltitudeIndex?.takeIf { idx -> idx in report.altitudeLayers.indices },
                            selectedHourlyIndex = it.selectedHourlyIndex.coerceIn(0, (report.hourlyFlightSlots.size - 1).coerceAtLeast(0)),
                            statusBannerMessage = "Güncellendi (${report.lastUpdated})",
                            statusBannerIsError = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isRefreshing = false,
                            statusBannerMessage = err.message ?: "E-tablo yenilenemedi.",
                            statusBannerIsError = true
                        )
                    }
                }
            )
        }
    }

    fun connectSpreadsheetUrl(url: String) {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, statusBannerMessage = null) }
            val result = repository.fetchFromSpreadsheetUrl(url, persistConfig = true)
            result.fold(
                onSuccess = { report ->
                    lastLiveFetchEpochMs = System.currentTimeMillis()
                    _state.update {
                        it.copy(
                            uiState = WeatherUiState.Success(report),
                            isRefreshing = false,
                            showSourceSheet = false,
                            selectedBand = AltitudeBand.ALL,
                            selectedAltitudeIndex = 0,
                            expandedAltitudeIndex = null,
                            selectedHourlyIndex = 0,
                            statusBannerMessage = "Canlı e-tablo bağlandı (${report.lastUpdated})",
                            statusBannerIsError = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isRefreshing = false,
                            statusBannerMessage = err.message ?: "E-tablo bağlantısı başarısız.",
                            statusBannerIsError = true
                        )
                    }
                }
            )
        }
    }

    fun importLocalCsv(uri: Uri, fileName: String?) {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, statusBannerMessage = null) }
            val result = repository.importLocalCsv(uri, fileName)
            result.fold(
                onSuccess = { report ->
                    _state.update {
                        it.copy(
                            uiState = WeatherUiState.Success(report),
                            isRefreshing = false,
                            showSourceSheet = false,
                            selectedBand = AltitudeBand.ALL,
                            selectedAltitudeIndex = 0,
                            expandedAltitudeIndex = null,
                            selectedHourlyIndex = 0,
                            statusBannerMessage = "CSV e-tablosu yüklendi (${report.lastUpdated})",
                            statusBannerIsError = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isRefreshing = false,
                            statusBannerMessage = err.message ?: "CSV dosyası ayrıştırılamadı.",
                            statusBannerIsError = true
                        )
                    }
                }
            )
        }
    }

    fun resetToBundledSnapshot() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            val result = repository.resetToBundledSnapshot()
            result.fold(
                onSuccess = { report ->
                    _state.update {
                        it.copy(
                            uiState = WeatherUiState.Success(report),
                            isRefreshing = false,
                            showSourceSheet = false,
                            selectedBand = AltitudeBand.ALL,
                            selectedAltitudeIndex = 0,
                            expandedAltitudeIndex = null,
                            selectedHourlyIndex = 0,
                            statusBannerMessage = if (report.sourceType == DataSourceType.LIVE_GOOGLE_SHEET) {
                                "Varsayılan canlı Keşan e-tablosu bağlandı (${report.lastUpdated})"
                            } else {
                                "Çevrimdışı yerleşik Keşan e-tablo kaydına dönüldü"
                            },
                            statusBannerIsError = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isRefreshing = false,
                            statusBannerMessage = err.message ?: "Sıfırlama başarısız.",
                            statusBannerIsError = true
                        )
                    }
                }
            )
        }
    }
}
