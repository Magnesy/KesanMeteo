package com.example

import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.theme.MeteoIcons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.DataSourceType
import com.example.ui.components.SourceConfigBottomSheet
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.screens.AltitudeScreen
import com.example.ui.screens.HourlyAlertsScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.theme.KesanMeteoTheme
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.viewmodel.MainDestination
import com.example.ui.viewmodel.MeteoScreenState
import com.example.ui.viewmodel.WeatherUiState
import com.example.ui.viewmodel.WeatherViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: WeatherViewModel = viewModel()
            val screenState by viewModel.state.collectAsStateWithLifecycle()

            KesanMeteoTheme(darkTheme = screenState.config.isDarkTheme) {
                CompositionLocalProvider(LocalAppLanguage provides screenState.config.language) {
                    KesanMeteoApp(
                        state = screenState,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KesanMeteoApp(
    state: MeteoScreenState,
    viewModel: WeatherViewModel
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current

    BackHandler(enabled = state.selectedTab != MainDestination.OVERVIEW) {
        viewModel.selectTab(MainDestination.OVERVIEW)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppStarted()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                Lifecycle.Event.ON_STOP -> viewModel.onAppStopped()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            }.getOrNull()
            viewModel.importLocalCsv(uri, fileName)
        }
    }

    LaunchedEffect(state.statusBannerMessage, lang) {
        val msg = state.statusBannerMessage
        if (!msg.isNullOrBlank() && !state.showSourceSheet) {
            snackbarHostState.showSnackbar(MeteoI18n.statusOrErrorMessage(msg, lang))
            viewModel.clearBanner()
        }
    }

    val navItems = remember {
        listOf(
            NavTabItem(
                destination = MainDestination.OVERVIEW,
                selectedIcon = MeteoIcons.Dashboard,
                unselectedIcon = MeteoIcons.OutlinedDashboard
            ),
            NavTabItem(
                destination = MainDestination.HOURLY_CLOUD,
                selectedIcon = MeteoIcons.CloudQueue,
                unselectedIcon = MeteoIcons.OutlinedCloudQueue
            ),
            NavTabItem(
                destination = MainDestination.ALTITUDE_WIND,
                selectedIcon = MeteoIcons.Layers,
                unselectedIcon = MeteoIcons.OutlinedLayers
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (meteoColors.isDark) colorScheme.background else meteoColors.chromeSurface
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                                .padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Keşan Meteo",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val localizedSource = MeteoI18n.sourceLabel(
                                state.config.sourceLabel,
                                state.config.sourceType,
                                lang
                            )
                            val subtitle = if (
                                state.config.sourceType == DataSourceType.LIVE_GOOGLE_SHEET &&
                                state.config.autoRefreshMinutes > 0
                            ) {
                                val autoLabel = MeteoI18n.text(
                                    lang,
                                    "Oto: ${state.config.autoRefreshMinutes} dk",
                                    "Auto: ${state.config.autoRefreshMinutes} min"
                                )
                                "$localizedSource • $autoLabel"
                            } else {
                                localizedSource
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.refreshFromCurrentSource() },
                                enabled = !state.isRefreshing,
                                modifier = Modifier.testTag("top_refresh_button")
                            ) {
                                if (state.isRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = MeteoIcons.Refresh,
                                        contentDescription = MeteoI18n.text(lang, "E-tabloyu yenile", "Refresh spreadsheet"),
                                        tint = colorScheme.onSurface
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.openSourceSheet() },
                                modifier = Modifier.testTag("top_source_button")
                            ) {
                                Icon(
                                    imageVector = MeteoIcons.TableChart,
                                    contentDescription = MeteoI18n.text(lang, "E-tablo ve dil ayarları", "Spreadsheet & language settings"),
                                    tint = colorScheme.primary
                                )
                            }
                        }
                        }
                        if (!meteoColors.isDark) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = meteoColors.cardBorder.copy(alpha = 0.70f)
                            )
                        }
                    }
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (!meteoColors.isDark) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = meteoColors.cardBorder.copy(alpha = 0.70f)
                            )
                        }
                        NavigationBar(
                            containerColor = if (meteoColors.isDark) colorScheme.surface else meteoColors.chromeSurface,
                            tonalElevation = 0.dp
                        ) {
                            navItems.forEach { item ->
                                val selected = state.selectedTab == item.destination
                                val tabLabel = MeteoI18n.destinationLabel(item.destination, lang)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.destination) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = tabLabel
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tabLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colorScheme.onPrimaryContainer,
                                        selectedTextColor = colorScheme.onPrimaryContainer,
                                        indicatorColor = colorScheme.primaryContainer,
                                        unselectedIconColor = colorScheme.onSurfaceVariant,
                                        unselectedTextColor = colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${item.destination.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = if (meteoColors.isDark) colorScheme.surface else meteoColors.chromeSurface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        navItems.forEach { item ->
                            val selected = state.selectedTab == item.destination
                            val tabLabel = MeteoI18n.destinationLabel(item.destination, lang)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = tabLabel
                                    )
                                },
                                label = {
                                    Text(
                                        text = tabLabel,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colorScheme.onPrimaryContainer,
                                    selectedTextColor = colorScheme.onPrimaryContainer,
                                    indicatorColor = colorScheme.primaryContainer,
                                    unselectedIconColor = colorScheme.onSurfaceVariant,
                                    unselectedTextColor = colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_${item.destination.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (val ui = state.uiState) {
                        is WeatherUiState.Loading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = colorScheme.primary)
                                Text(
                                    text = MeteoI18n.text(
                                        lang,
                                        "Keşan e-tablo verileri yükleniyor...",
                                        "Loading Keşan spreadsheet data..."
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is WeatherUiState.Error -> {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                shape = RoundedCornerShape(24.dp),
                                color = colorScheme.surface
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = MeteoIcons.ErrorOutline,
                                        contentDescription = null,
                                        tint = meteoColors.hazard,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = MeteoI18n.text(lang, "E-Tablo Okunamadı", "Spreadsheet Load Failed"),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colorScheme.onSurface
                                    )
                                    Text(
                                        text = MeteoI18n.statusOrErrorMessage(ui.message, lang),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = { viewModel.openSourceSheet() },
                                            modifier = Modifier.testTag("error_open_source_button")
                                        ) {
                                            Text(MeteoI18n.text(lang, "E-Tablo Seç", "Select Sheet"))
                                        }
                                        Button(
                                            onClick = { viewModel.resetToBundledSnapshot() },
                                            modifier = Modifier.testTag("error_reset_button")
                                        ) {
                                            Text(MeteoI18n.text(lang, "Varsayılan", "Default"))
                                        }
                                    }
                                }
                            }
                        }

                        is WeatherUiState.Success -> {
                            Crossfade(
                                targetState = state.selectedTab,
                                animationSpec = tween(durationMillis = 200),
                                label = "tab_transition"
                            ) { tab ->
                                when (tab) {
                                    MainDestination.OVERVIEW -> OverviewScreen(
                                        report = ui.report,
                                        targetCruiseAltitudeFt = state.targetCruiseAltitudeFt,
                                        corridorWindowMode = state.config.corridorWindowMode,
                                        onSelectCorridorWindowMode = viewModel::setCorridorWindowMode,
                                        onSelectTargetCruiseAltitude = viewModel::selectTargetCruiseAltitude,
                                        onSelectHour = viewModel::openHourInCloudTab,
                                        onOpenHourlyTab = { viewModel.selectTab(MainDestination.HOURLY_CLOUD) },
                                        onSelectCorridorBand = viewModel::openCorridorBand
                                    )

                                    MainDestination.HOURLY_CLOUD -> HourlyAlertsScreen(
                                        report = ui.report,
                                        selectedHourlyIndex = state.selectedHourlyIndex,
                                        onSelectHourlyIndex = viewModel::selectHourly,
                                        targetCruiseAltitudeFt = state.targetCruiseAltitudeFt,
                                        onSelectTargetCruiseAltitude = viewModel::selectTargetCruiseAltitude,
                                        filterAlertsToSelectedHour = state.filterAlertsToSelectedHour,
                                        onToggleFilterAlertsToSelectedHour = viewModel::toggleFilterAlertsToSelectedHour
                                    )

                                    MainDestination.ALTITUDE_WIND -> AltitudeScreen(
                                        report = ui.report,
                                        selectedBand = state.selectedBand,
                                        selectedIndex = state.selectedAltitudeIndex,
                                        expandedIndex = state.expandedAltitudeIndex,
                                        focusNonce = state.altitudeFocusNonce,
                                        targetCruiseAltitudeFt = state.targetCruiseAltitudeFt,
                                        onSelectTargetCruiseAltitude = viewModel::selectTargetCruiseAltitude,
                                        onSelectBand = viewModel::selectAltitudeBand,
                                        onSelectIndex = viewModel::selectAltitude,
                                        onToggleRow = viewModel::toggleAltitudeRow
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showSourceSheet) {
        SourceConfigBottomSheet(
            config = state.config,
            isRefreshing = state.isRefreshing,
            errorMessage = if (state.statusBannerIsError) {
                state.statusBannerMessage?.let { MeteoI18n.statusOrErrorMessage(it, lang) }
            } else {
                null
            },
            onDismiss = {
                viewModel.clearBanner()
                viewModel.closeSourceSheet()
            },
            onConnectUrl = viewModel::connectSpreadsheetUrl,
            onPickLocalCsv = {
                csvPickerLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
            },
            onToggleDarkTheme = viewModel::toggleDarkTheme,
            onSelectAutoRefreshMinutes = viewModel::setAutoRefreshMinutes,
            onSelectLanguage = viewModel::setLanguage
        )
    }
}

private data class NavTabItem(
    val destination: MainDestination,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)
