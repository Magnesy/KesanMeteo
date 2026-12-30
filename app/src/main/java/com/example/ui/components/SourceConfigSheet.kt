package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.repository.SheetSourceConfig
import com.example.data.repository.WeatherRepository
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.MeteoI18n
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoIcons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceConfigBottomSheet(
    config: SheetSourceConfig,
    isRefreshing: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConnectUrl: (String) -> Unit,
    onPickLocalCsv: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    onSelectAutoRefreshMinutes: (Int) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val lang = LocalAppLanguage.current
    var urlInput by rememberSaveable(config.sheetUrl) { mutableStateOf(config.sheetUrl) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact sheet title
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = MeteoIcons.TableChart,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = MeteoI18n.text(lang, "Ayarlar & E-Tablo Kaynağı", "Settings & Sheet Source"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface
                )
            }

            // 1. Theme toggle at the top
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
                        imageVector = if (config.isDarkTheme) MeteoIcons.DarkMode else MeteoIcons.LightMode,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = MeteoI18n.text(lang, "Gece Teması", "Dark Theme"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = config.isDarkTheme,
                    onCheckedChange = { onToggleDarkTheme() },
                    modifier = Modifier.testTag("theme_toggle_switch")
                )
            }

            // 2. Language selector (compact row, no technical blurb)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = MeteoI18n.text(lang, "Dil / Language", "Language / Dil"),
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    CompactSelectChip(
                        selected = config.language == AppLanguage.TR,
                        onClick = { onSelectLanguage(AppLanguage.TR) },
                        label = "Türkçe",
                        useMonoFont = false,
                        modifier = Modifier.testTag("lang_chip_tr")
                    )
                    CompactSelectChip(
                        selected = config.language == AppLanguage.EN,
                        onClick = { onSelectLanguage(AppLanguage.EN) },
                        label = "English",
                        useMonoFont = false,
                        modifier = Modifier.testTag("lang_chip_en")
                    )
                }
            }

            // 3. Auto-refresh interval selector (compact row)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = MeteoI18n.text(lang, "Oto. Güncelleme", "Auto Refresh"),
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    val options = listOf(
                        10 to MeteoI18n.text(lang, "10 dk", "10 min"),
                        30 to MeteoI18n.text(lang, "30 dk", "30 min"),
                        0 to MeteoI18n.text(lang, "Kapalı", "Off")
                    )
                    options.forEach { (minutes, label) ->
                        CompactSelectChip(
                            selected = config.autoRefreshMinutes == minutes,
                            onClick = { onSelectAutoRefreshMinutes(minutes) },
                            label = label,
                            useMonoFont = false,
                            modifier = Modifier.testTag("auto_refresh_chip_$minutes")
                        )
                    }
                }
            }

            HorizontalDivider(color = meteoColors.cardBorder)

            // Active source compact summary
            Surface(
                color = colorScheme.surfaceVariant.copy(alpha = if (meteoColors.isDark) 0.55f else 0.85f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, meteoColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = MeteoI18n.text(lang, "AKTİF KAYNAK", "ACTIVE SOURCE"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary
                        )
                        if (config.lastSyncedAt.isNotBlank()) {
                            Text(
                                text = MeteoI18n.timestamp(config.lastSyncedAt, lang),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = MeteoI18n.sourceLabel(config.sourceLabel, config.sourceType, lang),
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Google Sheets / CSV URL input with inline reset icon when edited
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text(MeteoI18n.text(lang, "E-Tablo veya CSV Bağlantısı", "Sheet or CSV URL")) },
                placeholder = { Text("https://docs.google.com/spreadsheets/d/...") },
                leadingIcon = {
                    Icon(
                        imageVector = MeteoIcons.Link,
                        contentDescription = null
                    )
                },
                trailingIcon = if (urlInput.trim() != WeatherRepository.DEFAULT_SHEET_URL) {
                    {
                        IconButton(
                            onClick = { urlInput = WeatherRepository.DEFAULT_SHEET_URL },
                            modifier = Modifier.testTag("sheet_url_reset_inline_button")
                        ) {
                            Icon(
                                imageVector = MeteoIcons.RestartAlt,
                                contentDescription = MeteoI18n.text(
                                    lang,
                                    "Varsayılan linke sıfırla",
                                    "Reset to default link"
                                )
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_url_input")
            )

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    color = meteoColors.hazardContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, meteoColors.hazard.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = meteoColors.hazard,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            Button(
                onClick = { onConnectUrl(urlInput) },
                enabled = urlInput.isNotBlank() && !isRefreshing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("connect_sheet_button")
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(MeteoI18n.text(lang, "E-Tablo Çekiliyor...", "Fetching Sheet..."))
                } else {
                    Icon(
                        imageVector = MeteoIcons.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(MeteoI18n.text(lang, "Canlı E-Tabloyu Bağla ve Çek", "Connect & Fetch Live Sheet"))
                }
            }

            OutlinedButton(
                onClick = onPickLocalCsv,
                enabled = !isRefreshing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("import_csv_button")
            ) {
                Icon(
                    imageVector = MeteoIcons.FileUpload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(MeteoI18n.text(lang, "Cihazdan CSV İçe Aktar", "Import CSV from Device"))
            }
        }
    }
}
