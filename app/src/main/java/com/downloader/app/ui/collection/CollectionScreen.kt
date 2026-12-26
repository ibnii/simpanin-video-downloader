package com.downloader.app.ui.collection

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.common.label
import com.downloader.app.ui.downloads.DeleteConfirmDialog
import com.downloader.app.ui.downloads.DownloadRecordRow
import com.downloader.app.ui.downloads.DownloadsViewModel
import com.downloader.app.ui.downloads.RecordActions
import com.downloader.app.ui.downloads.rememberDownloadsViewModel

/** Finished downloads by platform. Shares its view model, and so its file actions, with Riwayat. */
@Composable
fun CollectionScreen(
    container: AppContainer,
    platform: Platform?,
    onPlatformChange: (Platform?) -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = rememberDownloadsViewModel(container, showMessage)
    val loaded by viewModel.collection.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var folder by rememberSaveable(platform) { mutableStateOf<String?>(null) }
    val collections = loaded ?: return

    // Either disappears once its last file is deleted.
    val open = collections.firstOrNull { it.platform == platform }
    val drama = open?.entries?.firstOrNull { it is CollectionEntry.Drama && it.folder == folder } as? CollectionEntry.Drama

    BackHandler(enabled = open != null) { if (drama != null) folder = null else onPlatformChange(null) }

    when {
        drama != null -> DramaContent(drama, state.movingIds, viewModel, { folder = null }, modifier)
        open != null -> PlatformContent(
            collection = open,
            movingIds = state.movingIds,
            viewModel = viewModel,
            onOpenDrama = { folder = it },
            onBack = { onPlatformChange(null) },
            modifier = modifier,
        )
        else -> OverviewContent(collections, onPlatformChange, modifier)
    }

    state.confirmDelete?.let {
        DeleteConfirmDialog(it, onConfirm = viewModel::confirmDelete, onDismiss = viewModel::dismissDeleteDialog)
    }
}

@Composable
private fun OverviewContent(collections: List<PlatformCollection>, onOpen: (Platform) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        ScreenTitle("Koleksi")
        if (collections.isEmpty()) {
            EmptyState(
                icon = R.drawable.ic_collection,
                title = "Koleksi masih kosong",
                body = "Unduhan yang selesai akan terkumpul di sini per platform.",
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarSpace.current)) {
                items(collections, key = { it.platform.name }) { PlatformRow(it) { onOpen(it.platform) } }
            }
        }
    }
}

@Composable
private fun PlatformRow(collection: PlatformCollection, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Buka ${collection.platform.label}", onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    collection.platform.label,
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    collection.summary(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val shown = collection.entries.take(PREVIEWS)
            shown.forEach {
                MediaThumbnail(it.thumbnail, it.kind, Modifier.weight(1f).height(96.dp).clip(MaterialTheme.shapes.small))
            }
            repeat(PREVIEWS - shown.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PlatformContent(
    collection: PlatformCollection,
    movingIds: Set<Long>,
    viewModel: DownloadsViewModel,
    onOpenDrama: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    var chosenKind by rememberSaveable(collection.platform) { mutableStateOf<MediaKind?>(null) }
    val kind = chosenKind?.takeIf { it in collection.kinds }
    Column(modifier.fillMaxSize()) {
        BackTitle(collection.platform.label, onBack)
        Text(
            collection.summary(),
            Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (collection.kinds.size > 1) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChoiceChip("Semua", selected = kind == null, onClick = { chosenKind = null })
                collection.kinds.forEach { ChoiceChip(it.label(), selected = kind == it, onClick = { chosenKind = it }) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + LocalBottomBarSpace.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(collection.entries.filter { kind == null || it.kind == kind }, key = { it.key }) { entry ->
                when (entry) {
                    is CollectionEntry.Drama -> EntryTile(
                        entry = entry,
                        detail = "${entry.episodes.size} episode · ${formatSize(entry.sizeBytes)}",
                        clickLabel = "Buka daftar episode",
                        aspectRatio = 3f / 4f,
                        onClick = { onOpenDrama(entry.folder) },
                    )
                    is CollectionEntry.File -> EntryTile(
                        entry = entry,
                        detail = formatSize(entry.sizeBytes),
                        clickLabel = "Buka file",
                        aspectRatio = 4f / 3f,
                        onClick = { entry.record.media?.let(viewModel::openMedia) },
                    ) { FileActions(entry.record, entry.record.id in movingIds, viewModel) }
                }
            }
        }
    }
}

@Composable
private fun EntryTile(
    entry: CollectionEntry,
    detail: String,
    clickLabel: String,
    aspectRatio: Float,
    onClick: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    Column(
        Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = clickLabel, onClick = onClick),
    ) {
        MediaThumbnail(
            entry.thumbnail, entry.kind,
            Modifier.fillMaxWidth().aspectRatio(aspectRatio).clip(MaterialTheme.shapes.small),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(entry.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            actions()
        }
    }
}

@Composable
private fun FileActions(record: DownloadRecord, isMoving: Boolean, viewModel: DownloadsViewModel) {
    RecordActions(
        record = record,
        isMoving = isMoving,
        onShare = viewModel::shareMedia,
        onMove = { viewModel.move(record.id, it) },
        onCancel = {},
        onRetry = {},
        onRequestDelete = { viewModel.requestDeleteRecord(record) },
        onDeleteFromHistory = {},
    )
}

@Composable
private fun DramaContent(
    drama: CollectionEntry.Drama,
    movingIds: Set<Long>,
    viewModel: DownloadsViewModel,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier.fillMaxSize()) {
        BackTitle(drama.title, onBack)
        Text(
            "${drama.episodes.size} episode · ${formatSize(drama.sizeBytes)}",
            Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarSpace.current)) {
            items(drama.episodes, key = { it.id }) { record ->
                DownloadRecordRow(
                    record = record,
                    isEpisode = true,
                    isMoving = record.id in movingIds,
                    onOpen = viewModel::openMedia,
                    onShare = viewModel::shareMedia,
                    onMove = { viewModel.move(record.id, it) },
                    onCancel = {},
                    onRetry = {},
                    onRequestDelete = { viewModel.requestDeleteRecord(record) },
                    onDeleteFromHistory = {},
                )
            }
        }
    }
}

private const val PREVIEWS = 4
