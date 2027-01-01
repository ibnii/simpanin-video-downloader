package com.downloader.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.ThemeMode
import com.downloader.app.core.WatchHistory
import com.downloader.app.core.dramaKey
import com.downloader.app.ui.collection.CollectionEntry
import com.downloader.app.ui.collection.buildCollection
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.TitledSheet
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.common.label

@Composable
internal fun StorageScreen(
    container: AppContainer,
    onBack: () -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: StorageViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                StorageViewModel(
                    records = container.library.records,
                    history = container.playback.history,
                    appScope = container.scope,
                    onDelete = container.manager::delete,
                    freeBytes = { container.freeBytes() },
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentShowMessage by rememberUpdatedState(showMessage)

    LaunchedEffect(viewModel) { viewModel.messages.collect { currentShowMessage(it) } }
    // Other apps fill and free the phone as well.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshFreeSpace()
        onPauseOrDispose {}
    }
    BackHandler(onBack = onBack)
    StorageContent(state, onBack, viewModel::ask, modifier)
    state.confirmation?.let { ConfirmDialog(it, viewModel::confirm, viewModel::dismiss) }
}

@Composable
private fun ConfirmDialog(deletion: StorageDeletion, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(deletion.question) },
        text = { Text(deletion.explanation, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onConfirm) { Text("Hapus") } },
        dismissButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun StorageContent(
    state: StorageUiState,
    onBack: () -> Unit,
    onAsk: (StorageDeletion) -> Unit,
    modifier: Modifier = Modifier,
    initiallyExpanded: Set<Platform> = emptySet(),
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    var choosingKey by rememberSaveable { mutableStateOf<String?>(null) }
    val overview = state.overview
    val canDelete = state.deleting == null

    Column(modifier.fillMaxSize()) {
        BackTitle("Penyimpanan", onBack)
        // Above the list, because deleting may have been started from far down in it.
        state.deleting?.let { DeletingBar(it) }
        when {
            overview == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.semantics { contentDescription = "Menghitung penyimpanan" })
            }
            overview.platforms.isEmpty() -> EmptyState(
                icon = R.drawable.ic_download,
                title = "Belum ada unduhan di HP ini",
                body = listOfNotNull(
                    "Ukuran video, foto, dan audio yang Anda unduh akan tampil di sini.",
                    state.freeBytes?.let { "Ruang kosong di HP: ${formatSize(it)}." },
                ).joinToString(" "),
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            )
            else -> LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp + LocalBottomBarSpace.current),
            ) {
                item("total") { TotalCard(overview, state.freeBytes) }
                item("watched") {
                    WatchedCard(overview.watched, canDelete, { onAsk(overview.deleteWatched()) }, Modifier.padding(top = 12.dp))
                }
                overview.platforms.forEach { platform ->
                    platformItems(
                        platform = platform,
                        isExpanded = platform.platform in expanded,
                        canDelete = canDelete,
                        onToggle = {
                            expanded = if (platform.platform in expanded) expanded - platform.platform else expanded + platform.platform
                        },
                        onDelete = { if (it.watched.count > 0) choosingKey = it.entry.key else onAsk(it.deleteAll()) },
                    )
                }
            }
        }
    }

    val choosing = choosingKey?.let { key -> overview?.platforms?.flatMap { it.entries }?.find { it.entry.key == key } }
    if (choosing != null) DramaChoice(choosing, onAsk, { choosingKey = null })
}

@Composable
private fun DeletingBar(progress: DeleteProgress) {
    Column(
        Modifier
            .fillMaxWidth()
            // Without the running count, which would be read out again for every file.
            .clearAndSetSemantics {
                contentDescription = "Menghapus ${progress.total} file"
                liveRegion = LiveRegionMode.Polite
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Menghapus, ${progress.done} dari ${progress.total} selesai", style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator({ progress.done.toFloat() / progress.total }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun TotalCard(overview: StorageOverview, freeBytes: Long?) {
    SettingsCard {
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Dipakai unduhan Simpanin", style = MaterialTheme.typography.bodyMedium)
            Text(formatSize(overview.sizeBytes), style = MaterialTheme.typography.headlineSmall)
            ShareBar(overview.shares, Modifier.padding(vertical = 8.dp))
            Text(
                listOfNotNull("${overview.fileCount} file", freeBytes?.let { "${formatSize(it)} kosong di HP" }).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Silent for screen readers, because every platform has its size in the list below. */
@Composable
private fun ShareBar(shares: List<StorageShare>, modifier: Modifier = Modifier) {
    if (shares.isEmpty()) return
    Row(
        modifier.fillMaxWidth().height(12.dp).clip(MaterialTheme.shapes.small),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        shares.forEach { share ->
            Box(Modifier.weight(share.fraction.coerceAtLeast(SMALLEST_SHARE)).fillMaxHeight().background(share.platform.chartColor))
        }
    }
}

/** Chosen so that neighbors in the order of [Platform] also differ for people who are color blind. */
private val Platform.chartColor: Color
    @Composable get() {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        return when (this) {
            Platform.YOUTUBE -> if (isDark) Color(0xFF338CED) else Color(0xFF257DE0)
            Platform.TIKTOK -> if (isDark) Color(0xFFE76624) else Color(0xFFF47230)
            Platform.PINEDRAMA -> if (isDark) Color(0xFF00A888) else Color(0xFF00B894)
            Platform.FREEREELS -> if (isDark) Color(0xFFD28E05) else Color(0xFFF2A600)
            Platform.INSTAGRAM -> if (isDark) Color(0xFFE24D8B) else Color(0xFFEE7FAC)
            Platform.WHATSAPP -> if (isDark) Color(0xFF0AAC23) else Color(0xFF008A17)
        }
    }

@Composable
private fun WatchedCard(watched: StorageBatch, canDelete: Boolean, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        SettingsCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Hapus semua yang sudah ditonton",
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (watched.count > 0) {
                        "${watched.count} episode · ${formatSize(watched.sizeBytes)}"
                    } else {
                        "Belum ada yang bisa dihapus. Episode PineDrama dan FreeReels masuk ke sini setelah ditonton sampai hampir habis."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (watched.count > 0) {
                    ActionButton(
                        "Hapus ${watched.count} episode", onDelete, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = canDelete,
                    )
                }
            }
        }
    }
}

/** One card, but with every row as its own item: a platform can have hundreds of files. */
private fun LazyListScope.platformItems(
    platform: PlatformStorage,
    isExpanded: Boolean,
    canDelete: Boolean,
    onToggle: () -> Unit,
    onDelete: (StorageEntry) -> Unit,
) {
    item("platform:${platform.platform.name}", contentType = "platform") {
        CardPart(isFirst = true, isLast = !isExpanded, Modifier.padding(top = 12.dp)) {
            PlatformHeader(platform, isExpanded, onToggle)
        }
    }
    if (!isExpanded) return
    itemsIndexed(platform.entries, key = { _, it -> it.entry.key }, contentType = { _, _ -> "entry" }) { index, entry ->
        CardPart(isFirst = false, isLast = index == platform.entries.lastIndex) {
            HorizontalDivider()
            EntryRow(entry, canDelete) { onDelete(entry) }
        }
    }
}

@Composable
private fun CardPart(isFirst: Boolean, isLast: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val whole = MaterialTheme.shapes.medium
    val square = CornerSize(0.dp)
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        shape = whole.copy(
            topStart = if (isFirst) whole.topStart else square,
            topEnd = if (isFirst) whole.topEnd else square,
            bottomEnd = if (isLast) whole.bottomEnd else square,
            bottomStart = if (isLast) whole.bottomStart else square,
        ),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column { content() }
    }
}

@Composable
private fun PlatformHeader(platform: PlatformStorage, isExpanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = if (isExpanded) "Tutup daftar file" else "Buka daftar file",
                onClick = onToggle,
            )
            .semantics { stateDescription = if (isExpanded) "Terbuka" else "Tertutup" }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlatformLogo(platform.platform, 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(platform.platform.label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge)
                Box(Modifier.size(10.dp).background(platform.platform.chartColor, CircleShape))
            }
            Text(
                "${formatSize(platform.sizeBytes)} · ${platform.countLabel}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EntryRow(item: StorageEntry, canDelete: Boolean, onDelete: () -> Unit) {
    val entry = item.entry
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(entry.thumbnail, entry.kind, Modifier.size(56.dp).clip(MaterialTheme.shapes.small), fallback = entry.frame)
        Column(
            Modifier.weight(1f).semantics(mergeDescendants = true) {}.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(entry.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val count = if (entry is CollectionEntry.Drama) "${item.all.count} episode" else entry.kind.label()
            Text(
                "${formatSize(item.all.sizeBytes)} · $count",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (item.watched.count > 0) {
                Text(
                    "${item.watched.count} episode sudah ditonton",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onDelete, enabled = canDelete) { Icon(Icons.Default.Delete, contentDescription = "Hapus ${entry.title}") }
    }
}

@Composable
private fun DramaChoice(item: StorageEntry, onAsk: (StorageDeletion) -> Unit, onDismiss: () -> Unit) {
    TitledSheet("Hapus dari ${item.entry.title}", onDismiss) { close ->
        fun choose(deletion: StorageDeletion) {
            onAsk(deletion)
            close()
        }
        LinkRow("Hanya yang sudah ditonton", item.watched.summary(), { choose(item.deleteWatched()) })
        LinkRow("Semua episode", item.all.summary(), { choose(item.deleteAll()) })
    }
}

private fun StorageBatch.summary() = "$count episode · ${formatSize(sizeBytes)}"

private const val SMALLEST_SHARE = 0.01f

private fun previewRecord(id: Long, platform: Platform, title: String, sizeBytes: Long, folder: String? = null) = DownloadRecord(
    id = id,
    spec = DownloadSpec(platform, "https://x/$id", "s", MediaKind.VIDEO, title, folder, title, null, true),
    status = DownloadStatus.DONE,
    progress = null,
    error = null,
    media = StoredMedia("", true, sizeBytes, "video/mp4", MediaMeta(platform, MediaKind.VIDEO, folder, title, "mp4")),
    createdAt = id,
)

private fun previewState(): StorageUiState {
    val drama = "Cinta di Ujung Senja yang Tidak Pernah Usai"
    val records = (1L..12L).map { previewRecord(it, Platform.PINEDRAMA, "$drama - Episode $it", 42_000_000, drama) } + listOf(
        previewRecord(20, Platform.YOUTUBE, "Resep nasi goreng kampung", 310_000_000),
        previewRecord(21, Platform.TIKTOK, "Kucing lucu", 8_000_000),
    )
    val history = WatchHistory(mapOf(dramaKey(Platform.PINEDRAMA, drama) to DramaWatch(last = 5, watched = setOf(1, 2, 3, 4))))
    return StorageUiState(storageOverview(buildCollection(records), history), freeBytes = 12_400_000_000)
}

@Composable
private fun PreviewStorage(mode: ThemeMode, state: StorageUiState = previewState()) = DownloaderTheme(mode) {
    Surface { StorageContent(state, {}, {}, initiallyExpanded = setOf(Platform.PINEDRAMA)) }
}

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Preview(widthDp = 720, heightDp = 360)
@Composable
private fun LightPreview() = PreviewStorage(ThemeMode.LIGHT)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DarkPreview() = PreviewStorage(ThemeMode.DARK, previewState().copy(deleting = DeleteProgress(3, 12)))

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun EmptyPreview() = PreviewStorage(ThemeMode.LIGHT, StorageUiState(StorageOverview(), freeBytes = 12_400_000_000))
