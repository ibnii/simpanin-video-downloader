package com.downloader.app.ui.settings

import androidx.compose.foundation.ScrollState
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.downloader.app.core.hasEpisodes
import com.downloader.app.core.hasQuality
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SectionTitle
import com.downloader.app.ui.common.TitledSheet
import com.downloader.app.ui.common.VIDEO_HEIGHTS
import com.downloader.app.ui.folder.FolderInfo
import com.downloader.app.ui.folder.FolderSheet
import com.downloader.app.ui.folder.privateFilesHint
import com.downloader.app.ui.folder.rememberFolderInfo
import com.downloader.app.ui.update.UpdateScreen
import com.downloader.app.ui.update.UpdateStatus
import com.downloader.app.ui.update.rememberUpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Screens opened from Pengaturan that take its place. */
enum class SettingsPage { FREEREELS, SUBTITLES, STORAGE, PLATFORMS, UPDATE }

@Composable
fun SettingsScreen(
    container: AppContainer,
    page: SettingsPage?,
    onPageChange: (SettingsPage?) -> Unit,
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
    // Kept here, so coming back from a page does not start at the top again.
    val scroll = rememberScrollState()
    // The page about subtitles can be opened from two places.
    var cameFromFreeReels by rememberSaveable { mutableStateOf(false) }
    if (page == SettingsPage.FREEREELS) {
        state.settings?.let { settings ->
            FreeReelsScreen(
                settings = settings,
                onPreferredHeightChange = { viewModel.setPreferredHeight(Platform.FREEREELS, it) },
                onUseHeightEverywhere = viewModel::setPreferredHeightEverywhere,
                onSubtitlesWithDubChange = viewModel::setSubtitlesWithDub,
                onOpenSubtitles = {
                    cameFromFreeReels = true
                    onPageChange(SettingsPage.SUBTITLES)
                },
                onBack = { onPageChange(null) },
                modifier = modifier,
            )
        }
        return
    }
    if (page == SettingsPage.SUBTITLES) {
        val back = { onPageChange(SettingsPage.FREEREELS.takeIf { cameFromFreeReels }) }
        state.settings?.let { SubtitleScreen(it.subtitleStyle, viewModel::setSubtitleStyle, back, modifier) }
        return
    }
    if (page == SettingsPage.STORAGE) {
        StorageScreen(container, { onPageChange(null) }, showMessage, modifier)
        return
    }
    if (page == SettingsPage.PLATFORMS) {
        PlatformsScreen({ onPageChange(null) }, modifier)
        return
    }
    if (page == SettingsPage.UPDATE) {
        UpdateScreen(
            state = updateState,
            onCheck = updates::check,
            onDownload = updates::download,
            onCancelDownload = updates::cancelDownload,
            onInstallerOpened = updates::onInstallerOpened,
            onBack = { onPageChange(null) },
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

    val folder = rememberFolderInfo(state.settings)
    var folderOpen by rememberSaveable { mutableStateOf(false) }
    if (folderOpen && folder != null) FolderSheet(container, folder, showMessage, { folderOpen = false })
    SettingsContent(
        state = state,
        folder = folder,
        onOpenFolder = { folderOpen = true },
        appVersion = container.versionName,
        updateAvailable = updateState.status == UpdateStatus.AVAILABLE,
        scroll = scroll,
        onOpenPage = {
            cameFromFreeReels = false
            onPageChange(it)
        },
        onAskQualityChange = viewModel::setAskQuality,
        onPreferredHeightChange = viewModel::setPreferredHeight,
        onUseHeightEverywhere = viewModel::setPreferredHeightEverywhere,
        onEpisodesAheadChange = viewModel::setEpisodesAhead,
        onSaveToGalleryChange = viewModel::setSaveToGallery,
        onWifiOnlyChange = viewModel::setWifiOnly,
        onThemeChange = viewModel::setTheme,
        modifier = modifier,
    )
}

private enum class SettingsSheet { EPISODES_AHEAD, GALLERY, THEME }

@Composable
private fun SettingsContent(
    state: SettingsUiState,
    folder: FolderInfo?,
    onOpenFolder: () -> Unit,
    appVersion: String,
    updateAvailable: Boolean,
    scroll: ScrollState,
    onOpenPage: (SettingsPage) -> Unit,
    onAskQualityChange: (Boolean) -> Unit,
    onPreferredHeightChange: (Platform, Int) -> Unit,
    onUseHeightEverywhere: (Int) -> Unit,
    onEpisodesAheadChange: (Int) -> Unit,
    onSaveToGalleryChange: (Platform, Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sheet by rememberSaveable { mutableStateOf<SettingsSheet?>(null) }
    var qualityOf by rememberSaveable { mutableStateOf<Platform?>(null) }
    val settings = state.settings

    Column(
        modifier = modifier
            .verticalScroll(scroll)
            .padding(bottom = 24.dp + LocalBottomBarSpace.current),
    ) {
        ScreenTitle("Pengaturan")
        if (settings == null) return@Column

        SettingsGroup("Kualitas video") {
            SwitchRow(
                label = "Tanya setiap kali unduh",
                detail = if (settings.askQuality) "Pilihan resolusi muncul setelah link dibaca" else "Link langsung diunduh dengan kualitas di bawah",
                checked = settings.askQuality,
                onCheckedChange = onAskQualityChange,
            )
            if (!settings.askQuality) {
                Platform.entries.filter { it.hasQuality && !it.hasEpisodes }.forEach { platform ->
                    HorizontalDivider()
                    LinkRow(platform.label, "${settings.preferredHeight(platform)}p", { qualityOf = platform }) { PlatformLogo(platform, 40.dp) }
                }
            }
        }
        // Episodes are picked by number, so their quality is never asked and has to be set here.
        SettingsGroup("Drama") {
            val pineDrama = Platform.PINEDRAMA
            LinkRow(pineDrama.label, "${settings.preferredHeight(pineDrama)}p", { qualityOf = pineDrama }) { PlatformLogo(pineDrama, 40.dp) }
            HorizontalDivider()
            val freeReels = Platform.FREEREELS
            val subtitles = if (settings.subtitlesWithDub == null) "Selalu tanya subtitle" else subtitleLabel(settings.subtitlesWithDub)
            LinkRow(
                freeReels.label, "${settings.preferredHeight(freeReels)}p · $subtitles", { onOpenPage(SettingsPage.FREEREELS) },
            ) { PlatformLogo(freeReels, 40.dp) }
            HorizontalDivider()
            LinkRow(
                "Unduh otomatis saat menonton", episodesAheadSummary(settings.episodesAhead), { sheet = SettingsSheet.EPISODES_AHEAD },
            )
        }
        Text(
            "Kualitas berlaku untuk semua episode yang dipilih.",
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingsGroup("Semua unduhan") {
            LinkRow("Folder unduhan", folder?.summary.orEmpty(), onOpenFolder, highlighted = folder?.isMissing == true)
            HorizontalDivider()
            LinkRow("Penyimpanan", "Ukuran unduhan, dan hapus yang sudah ditonton", { onOpenPage(SettingsPage.STORAGE) })
            HorizontalDivider()
            LinkRow("Simpan ke galeri", gallerySummary(settings.galleryPlatforms), { sheet = SettingsSheet.GALLERY })
            HorizontalDivider()
            SwitchRow(
                label = "Hanya lewat Wi-Fi",
                detail = "Unduhan dan pembaruan menunggu Wi-Fi. Membaca link tetap bisa lewat data seluler.",
                checked = settings.wifiOnly,
                onCheckedChange = onWifiOnlyChange,
            )
        }
        SettingsGroup("Aplikasi") {
            LinkRow("Tema", settings.theme.label, { sheet = SettingsSheet.THEME })
            HorizontalDivider()
            LinkRow("Tampilan subtitle", "Ukuran, warna, dan posisi di pemutar", { onOpenPage(SettingsPage.SUBTITLES) })
            HorizontalDivider()
            LinkRow("Platform yang didukung", "Apa saja yang bisa diunduh", { onOpenPage(SettingsPage.PLATFORMS) })
            HorizontalDivider()
            LinkRow(
                label = "Pembaruan",
                detail = if (updateAvailable) "Versi baru tersedia" else "Simpanin $appVersion dan mesin unduh",
                onClick = { onOpenPage(SettingsPage.UPDATE) },
                highlighted = updateAvailable,
            )
        }
    }

    if (settings == null) return
    qualityOf?.let { platform ->
        QualitySettingSheet(
            platform, settings, { onPreferredHeightChange(platform, it) }, onUseHeightEverywhere, { qualityOf = null },
        )
    }
    val close = { sheet = null }
    when (sheet) {
        SettingsSheet.EPISODES_AHEAD -> EpisodesAheadSheet(settings.episodesAhead, onEpisodesAheadChange, close)
        SettingsSheet.GALLERY -> GallerySheet(settings, onSaveToGalleryChange, close)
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
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionTitle(title, Modifier.padding(start = 4.dp, top = 8.dp))
    SettingsCard(content)
}

@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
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
internal fun LinkRow(
    label: String,
    detail: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    leading: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading()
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
    leading: @Composable () -> Unit = {},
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
        leading()
        if (detail == null) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        } else {
            RowText(label, detail, Modifier.weight(1f))
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun EpisodesAheadSheet(count: Int, onChange: (Int) -> Unit, onDismiss: () -> Unit) {
    OptionSheet(
        title = "Unduh otomatis saat menonton",
        options = EPISODES_AHEAD,
        selected = count,
        label = { if (it == 0) "Mati" else "$it episode" },
        detail = { null },
        onSelect = onChange,
        onDismiss = onDismiss,
    ) {
        Text(
            "Contoh dengan 3 episode: saat Anda menonton Episode 5 dan yang tersimpan baru sampai Episode 6, " +
                "Episode 7 sampai 9 diunduh di latar belakang. Berlaku untuk PineDrama dan FreeReels.",
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val EPISODES_AHEAD = listOf(0, 3, 5, 10)

private fun episodesAheadSummary(count: Int): String =
    if (count == 0) "Mati" else "Jika sisa kurang dari $count episode, tambah $count lagi"

@Composable
private fun GallerySheet(settings: AppSettings, onChange: (Platform, Boolean) -> Unit, onDismiss: () -> Unit) {
    TitledSheet("Simpan ke galeri", onDismiss) {
        Text(
            "Jika dimatikan: ${privateFilesHint(settings.downloadFolder).replaceFirstChar(Char::lowercase)}. Berlaku untuk unduhan berikutnya.",
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Platform.entries.forEach { platform ->
            SwitchRow(platform.label, platform in settings.galleryPlatforms, { onChange(platform, it) }) { PlatformLogo(platform, 40.dp) }
        }
    }
}

@Composable
internal fun QualitySettingSheet(
    platform: Platform,
    settings: AppSettings,
    onChange: (Int) -> Unit,
    onUseEverywhere: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val height = settings.preferredHeight(platform)
    val isEverywhere = Platform.entries.all { !it.hasQuality || settings.preferredHeight(it) == height }
    OptionSheet(
        title = "Kualitas video ${platform.label}",
        options = VIDEO_HEIGHTS,
        selected = height,
        label = { "${it}p" },
        detail = ::qualityDetail,
        onSelect = onChange,
        onDismiss = onDismiss,
    ) { close ->
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        TextButton(
            onClick = {
                onUseEverywhere(height)
                close()
            },
            modifier = Modifier.padding(horizontal = 4.dp).heightIn(min = 48.dp),
            enabled = !isEverywhere,
        ) {
            Text(if (isEverywhere) "Semua platform sudah ${height}p" else "Pakai ${height}p untuk semua platform")
        }
    }
}

private fun qualityDetail(height: Int): String? = when (height) {
    2160 -> "4K"
    1440 -> "Sangat tajam"
    1080 -> "Tajam"
    720 -> "Cukup untuk HP"
    480 -> "Hemat kuota"
    360 -> "Paling kecil"
    else -> null
}

/** [footer] stands below the options. */
@Composable
internal fun <T> OptionSheet(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    detail: (T) -> String?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    footer: @Composable (close: () -> Unit) -> Unit = {},
) {
    TitledSheet(title, onDismiss) { close ->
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
        footer(close)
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
        on.isEmpty() -> "Tidak ada platform"
        off.size <= 2 -> "Semua kecuali ${off.names()}"
        else -> "Hanya ${on.names()}"
    }
}

private val FolderInfo.summary: String
    get() = if (isMissing) "$label tidak bisa dibuka" else label

private val ThemeMode.label: String
    get() = when (this) {
        ThemeMode.SYSTEM -> "Ikuti sistem"
        ThemeMode.LIGHT -> "Terang"
        ThemeMode.DARK -> "Gelap"
    }

@Composable
private fun PreviewSettings(mode: ThemeMode) = DownloaderTheme(mode) {
    Surface {
        SettingsContent(
            state = SettingsUiState(settings = AppSettings(galleryPlatforms = Platform.entries.toSet() - Platform.PINEDRAMA)),
            folder = FolderInfo("Simpanin", isPicked = true, isMissing = false),
            onOpenFolder = {},
            appVersion = "1.2.0",
            updateAvailable = false,
            scroll = rememberScrollState(),
            onOpenPage = {},
            onAskQualityChange = {},
            onPreferredHeightChange = { _, _ -> },
            onUseHeightEverywhere = {},
            onEpisodesAheadChange = {},
            onSaveToGalleryChange = { _, _ -> },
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
