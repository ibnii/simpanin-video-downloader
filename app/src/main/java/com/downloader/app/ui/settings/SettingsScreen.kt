package com.downloader.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.AppContainer
import com.downloader.app.core.AppSettings
import com.downloader.app.core.Platform
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SectionTitle
import com.downloader.app.ui.update.UpdateScreen
import com.downloader.app.ui.update.UpdateStatus
import com.downloader.app.ui.update.rememberUpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    container: AppContainer,
    updateOpen: Boolean,
    onUpdateOpenChange: (Boolean) -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    settingsRepository = container.settings,
                    applyNetworkSetting = { container.manager.applyNetworkSetting() },
                    readEngineVersion = { withContext(Dispatchers.IO) { container.engine.installedVersion() } },
                    updateEngine = { container.engine.update() },
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.pendingMessage) {
        val message = state.pendingMessage ?: return@LaunchedEffect
        viewModel.onMessageConsumed()
        showMessage(message)
    }

    val updates = rememberUpdateViewModel(container)
    val updateState by updates.state.collectAsStateWithLifecycle()
    if (updateOpen) {
        UpdateScreen(
            state = updateState,
            onCheck = updates::check,
            onDownload = updates::download,
            onCancelDownload = updates::cancelDownload,
            onInstallerOpened = updates::onInstallerOpened,
            onBack = { onUpdateOpenChange(false) },
            showMessage = showMessage,
            modifier = modifier,
        )
        return
    }

    SettingsContent(
        state = state,
        appVersion = container.versionName,
        updateAvailable = updateState.status == UpdateStatus.AVAILABLE,
        onOpenUpdate = { onUpdateOpenChange(true) },
        onSaveToGalleryChange = viewModel::setSaveToGallery,
        onPreferredHeightChange = viewModel::setPreferredHeight,
        onWifiOnlyChange = viewModel::setWifiOnly,
        onThemeChange = viewModel::setTheme,
        onUpdateEngineClick = viewModel::onUpdateEngineClick,
        modifier = modifier,
    )
}

@Composable
private fun SettingsContent(
    state: SettingsUiState,
    appVersion: String,
    updateAvailable: Boolean,
    onOpenUpdate: () -> Unit,
    onSaveToGalleryChange: (Platform, Boolean) -> Unit,
    onPreferredHeightChange: (Int) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onUpdateEngineClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showQualityDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp + LocalBottomBarSpace.current),
    ) {
        ScreenTitle("Pengaturan")

        SectionTitle("Simpan ke galeri")
        Platform.entries.forEach { platform ->
            SwitchRow(
                label = platform.label,
                checked = platform in state.settings.galleryPlatforms,
                onCheckedChange = { enabled -> onSaveToGalleryChange(platform, enabled) },
            )
        }
        Text(
            text = "Jika dimatikan, file hanya terlihat di Riwayat dan ikut terhapus saat aplikasi dihapus. Berlaku untuk unduhan berikutnya.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        HorizontalDivider(Modifier.padding(top = 8.dp))
        SectionTitle("Unduhan")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable { showQualityDialog = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Kualitas video utama",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Text(
                text = "${state.settings.preferredHeight}p",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SwitchRow(
            label = "Hanya lewat Wi-Fi",
            checked = state.settings.wifiOnly,
            onCheckedChange = onWifiOnlyChange,
        )

        HorizontalDivider(Modifier.padding(top = 8.dp))
        SectionTitle("Tampilan")
        ThemeSelector(
            selected = state.settings.theme,
            onSelect = onThemeChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )

        HorizontalDivider(Modifier.padding(top = 8.dp))
        SectionTitle("Aplikasi")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onOpenUpdate)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Pembaruan Simpanin", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = if (updateAvailable) "Versi baru tersedia" else "Versi $appVersion",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (updateAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HorizontalDivider(Modifier.padding(top = 8.dp))
        SectionTitle("Mesin unduh")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("Versi", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = state.engineVersion ?: "Bawaan aplikasi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isUpdatingEngine) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(end = 12.dp).size(24.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                OutlinedButton(
                    onClick = onUpdateEngineClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Perbarui")
                }
            }
        }
    }

    if (showQualityDialog) {
        QualityDialog(
            selectedHeight = state.settings.preferredHeight,
            onSelect = { height ->
                onPreferredHeightChange(height)
                showQualityDialog = false
            },
            onDismiss = { showQualityDialog = false },
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ThemeSelector(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        ThemeMode.SYSTEM to "Ikuti sistem",
        ThemeMode.LIGHT to "Terang",
        ThemeMode.DARK to "Gelap",
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        options.forEachIndexed { index, (mode, label) ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                label = {
                    Text(
                        text = label,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                    )
                },
            )
        }
    }
}

@Composable
private fun QualityDialog(
    selectedHeight: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kualitas video utama") },
        text = {
            Column {
                QUALITY_OPTIONS.forEach { height ->
                    val selected = height == selectedHeight
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(height) },
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Text("${height}p", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}

private val QUALITY_OPTIONS = listOf(2160, 1440, 1080, 720, 480, 360)

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    DownloaderTheme(ThemeMode.LIGHT) {
        SettingsContent(
            appVersion = "1.2.0",
            updateAvailable = false,
            onOpenUpdate = {},
            state = SettingsUiState(
                settings = AppSettings(
                    galleryPlatforms = setOf(Platform.YOUTUBE, Platform.TIKTOK),
                    preferredHeight = 1080,
                    wifiOnly = true,
                    theme = ThemeMode.SYSTEM,
                ),
                engineVersion = "2026.12.12",
            ),
            onSaveToGalleryChange = { _, _ -> },
            onPreferredHeightChange = {},
            onWifiOnlyChange = {},
            onThemeChange = {},
            onUpdateEngineClick = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}
