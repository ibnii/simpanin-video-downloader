package com.downloader.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import kotlinx.coroutines.launch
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
            footer = {
                EngineSection(
                    version = state.engineVersion,
                    isUpdating = state.isUpdatingEngine,
                    onUpdate = viewModel::onUpdateEngineClick,
                    modifier = Modifier.padding(top = 24.dp),
                )
            },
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
        modifier = modifier,
    )
}

private enum class SettingsSheet { GALLERY, QUALITY, THEME }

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
    modifier: Modifier = Modifier,
) {
    var sheet by rememberSaveable { mutableStateOf<SettingsSheet?>(null) }
    val settings = state.settings

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp + LocalBottomBarSpace.current),
    ) {
        ScreenTitle("Pengaturan")
        if (settings == null) return@Column

        SettingsGroup("Unduhan") {
            LinkRow("Simpan ke galeri", gallerySummary(settings.galleryPlatforms), { sheet = SettingsSheet.GALLERY })
            HorizontalDivider()
            LinkRow("Kualitas video utama", "${settings.preferredHeight}p", { sheet = SettingsSheet.QUALITY })
            HorizontalDivider()
            SwitchRow(
                label = "Hanya lewat Wi-Fi",
                detail = "Unduhan menunggu sampai ada Wi-Fi",
                checked = settings.wifiOnly,
                onCheckedChange = onWifiOnlyChange,
            )
        }
        SettingsGroup("Tampilan") {
            LinkRow("Tema", settings.theme.label, { sheet = SettingsSheet.THEME })
        }
        SettingsGroup("Aplikasi") {
            LinkRow(
                label = "Pembaruan",
                detail = if (updateAvailable) "Versi baru tersedia" else "Simpanin $appVersion dan mesin unduh",
                onClick = onOpenUpdate,
                highlighted = updateAvailable,
            )
        }
    }

    if (settings == null) return
    val close = { sheet = null }
    when (sheet) {
        SettingsSheet.GALLERY -> GallerySheet(settings.galleryPlatforms, onSaveToGalleryChange, close)
        SettingsSheet.QUALITY -> OptionSheet(
            title = "Kualitas video utama",
            options = QUALITY_OPTIONS,
            selected = settings.preferredHeight,
            label = { "${it}p" },
            detail = ::qualityDetail,
            onSelect = onPreferredHeightChange,
            onDismiss = close,
        )
        SettingsSheet.THEME -> OptionSheet(
            title = "Tema",
            options = ThemeMode.entries,
            selected = settings.theme,
            label = { it.label },
            detail = { if (it == ThemeMode.SYSTEM) "Mengikuti HP" else null },
            onSelect = onThemeChange,
            onDismiss = close,
        )
        null -> Unit
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionTitle(title, Modifier.padding(start = 4.dp, top = 8.dp))
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(content = content)
    }
}

@Composable
private fun RowText(label: String, detail: String, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LinkRow(label: String, detail: String, onClick: () -> Unit, highlighted: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowText(label, detail, Modifier.weight(1f), highlighted)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    detail: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (detail == null) 56.dp else 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = if (detail == null) 4.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (detail == null) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        } else {
            RowText(label, detail, Modifier.weight(1f))
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Scrolls, so every choice stays reachable in landscape and with large fonts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                title,
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            content(close)
        }
    }
}

@Composable
private fun GallerySheet(selected: Set<Platform>, onChange: (Platform, Boolean) -> Unit, onDismiss: () -> Unit) {
    SettingsBottomSheet("Simpan ke galeri", onDismiss) {
        Text(
            "Jika dimatikan, file hanya terlihat di Riwayat dan ikut terhapus saat aplikasi dihapus. Berlaku untuk unduhan berikutnya.",
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Platform.entries.forEach { platform ->
            SwitchRow(platform.label, platform in selected, { onChange(platform, it) })
        }
    }
}

@Composable
private fun <T> OptionSheet(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    detail: (T) -> String?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    SettingsBottomSheet(title, onDismiss) { close ->
        Column(Modifier.selectableGroup()) {
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(
                            selected = option == selected,
                            role = Role.RadioButton,
                            onClick = {
                                onSelect(option)
                                close()
                            },
                        )
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    RadioButton(selected = option == selected, onClick = null)
                    Text(label(option), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    detail(option)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** The part that reads links. It is updated apart from the app, so it sits below the app's own update. */
@Composable
private fun EngineSection(version: String?, isUpdating: Boolean, onUpdate: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Mesin unduh",
            Modifier.padding(horizontal = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RowText(
                    label = "Pembaca link",
                    detail = listOfNotNull(
                        version?.let { "Versi $it." },
                        "Dicek otomatis tiap 2 hari. Perbarui jika link gagal dibaca.",
                    ).joinToString(" "),
                    modifier = Modifier.weight(1f),
                )
                // Stays in place while it works, so a screen reader keeps its position.
                OutlinedButton(
                    onClick = onUpdate,
                    enabled = !isUpdating,
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = if (isUpdating) "Mengecek mesin unduh" else "Perbarui mesin unduh"
                        liveRegion = LiveRegionMode.Polite
                    },
                ) {
                    Text(if (isUpdating) "Mengecek" else "Perbarui", Modifier.clearAndSetSemantics {})
                }
            }
        }
    }
}

internal fun gallerySummary(selected: Set<Platform>): String {
    val (on, off) = Platform.entries.partition { it in selected }
    fun List<Platform>.names() = joinToString(" dan ") { it.label }
    return when {
        off.isEmpty() -> "Semua platform"
        on.isEmpty() -> "Tidak ada, hanya di Riwayat"
        off.size <= 2 -> "Semua kecuali ${off.names()}"
        else -> "Hanya ${on.names()}"
    }
}

private val ThemeMode.label: String
    get() = when (this) {
        ThemeMode.SYSTEM -> "Ikuti sistem"
        ThemeMode.LIGHT -> "Terang"
        ThemeMode.DARK -> "Gelap"
    }

private val QUALITY_OPTIONS = listOf(2160, 1440, 1080, 720, 480, 360)

private fun qualityDetail(height: Int): String? = when (height) {
    2160 -> "4K"
    1440 -> "Sangat tajam"
    1080 -> "Tajam"
    720 -> "Cukup untuk HP"
    480 -> "Hemat kuota"
    360 -> "Paling kecil"
    else -> null
}

@Composable
private fun PreviewSettings(mode: ThemeMode) = DownloaderTheme(mode) {
    Surface {
        SettingsContent(
            state = SettingsUiState(settings = AppSettings(galleryPlatforms = Platform.entries.toSet() - Platform.PINEDRAMA)),
            appVersion = "1.2.0",
            updateAvailable = false,
            onOpenUpdate = {},
            onSaveToGalleryChange = { _, _ -> },
            onPreferredHeightChange = {},
            onWifiOnlyChange = {},
            onThemeChange = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun LightPreview() = PreviewSettings(ThemeMode.LIGHT)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DarkPreview() = PreviewSettings(ThemeMode.DARK)
