package com.downloader.app.ui.downloads

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.common.message

@Composable
internal fun PlatformFilterRow(
    platforms: List<Platform>,
    selected: Platform?,
    onSelect: (Platform?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("Semua") },
            )
        }
        items(platforms, key = { it.name }) { platform ->
            FilterChip(
                selected = selected == platform,
                onClick = { onSelect(platform) },
                label = { Text(platform.label) },
            )
        }
    }
}

@Composable
internal fun DownloadGroupRow(
    group: DownloadListItem.Group,
    onToggleExpand: () -> Unit,
    onCancelAll: () -> Unit,
    onRetryFailed: () -> Unit,
    onDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val showProgress = group.totalCount > 0 && (group.isActive || group.doneCount < group.totalCount)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (group.expanded) "Tutup daftar episode" else "Buka daftar episode",
                    onClick = onToggleExpand,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaThumbnail(
                model = group.thumbnailModel,
                kind = group.thumbnailKind,
                modifier = Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.small),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val summary = buildString {
                    append(group.platform.label)
                    append(" · ")
                    append("${group.doneCount} dari ${group.totalCount} selesai")
                    if (group.failedCount > 0) append(" · ${group.failedCount} gagal")
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (showProgress) {
                    Spacer(Modifier.height(8.dp))
                    if (group.isIndeterminate) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { group.progress ?: 0f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (group.expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (group.expanded) "Tutup episode" else "Buka episode",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu drama")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Hapus semua") },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDeleteAll()
                        },
                    )
                }
            }
        }
        if (group.activeIds.isNotEmpty() || group.failedIds.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 68.dp, end = 12.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (group.activeIds.isNotEmpty()) {
                    TextButton(onClick = onCancelAll) { Text("Batalkan semua") }
                }
                if (group.failedIds.isNotEmpty()) {
                    TextButton(onClick = onRetryFailed) { Text("Coba lagi yang gagal") }
                }
            }
        }
    }
}

@Composable
internal fun DownloadRecordRow(
    record: DownloadRecord,
    isEpisode: Boolean,
    isMoving: Boolean,
    onOpen: (StoredMedia) -> Unit,
    onShare: (StoredMedia) -> Unit,
    onMove: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRequestDelete: () -> Unit,
    onDeleteFromHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val media = record.media
    val canOpen = record.status == DownloadStatus.DONE && media != null && !isMoving
    val thumbnailModel: Any? = if (record.status == DownloadStatus.DONE) media?.uri else record.spec.thumbnailUrl
    val startPadding = if (isEpisode) 24.dp else 16.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                enabled = canOpen,
                onClickLabel = "Buka file",
                role = Role.Button,
            ) {
                if (media != null) onOpen(media)
            }
            .padding(start = startPadding, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(
            model = thumbnailModel,
            kind = record.spec.kind,
            modifier = Modifier
                .size(56.dp)
                .clip(MaterialTheme.shapes.small),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isEpisode) episodeLabel(record.spec) else record.spec.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = recordSubtitle(record, isMoving),
                style = MaterialTheme.typography.bodySmall,
                color = if (record.status == DownloadStatus.FAILED) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (record.status == DownloadStatus.RUNNING) {
                Spacer(Modifier.height(8.dp))
                val progress = record.progress
                if (progress == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0, 100) / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        RecordTrailingActions(
            record = record,
            isMoving = isMoving,
            onShare = onShare,
            onMove = onMove,
            onCancel = onCancel,
            onRetry = onRetry,
            onRequestDelete = onRequestDelete,
            onDeleteFromHistory = onDeleteFromHistory,
        )
    }
}

@Composable
private fun RecordTrailingActions(
    record: DownloadRecord,
    isMoving: Boolean,
    onShare: (StoredMedia) -> Unit,
    onMove: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRequestDelete: () -> Unit,
    onDeleteFromHistory: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    when (record.status) {
        DownloadStatus.QUEUED, DownloadStatus.RUNNING -> {
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Batalkan")
            }
        }
        DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = "Coba lagi")
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Menu lainnya")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Hapus dari riwayat") },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDeleteFromHistory()
                            },
                        )
                    }
                }
            }
        }
        DownloadStatus.DONE -> {
            val media = record.media ?: return
            Box {
                IconButton(onClick = { menuExpanded = true }, enabled = !isMoving) {
                    if (isMoving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Default.MoreVert, contentDescription = "Menu lainnya")
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded && !isMoving,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Bagikan") },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onShare(media)
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(if (media.inGallery) "Keluarkan dari galeri" else "Pindah ke galeri")
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(
                                    if (media.inGallery) R.drawable.ic_folder_private else R.drawable.ic_photo,
                                ),
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onMove(!media.inGallery)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Hapus") },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRequestDelete()
                        },
                    )
                }
            }
        }
    }
}

private fun recordSubtitle(record: DownloadRecord, isMoving: Boolean): String {
    val platform = record.spec.platform.label
    if (isMoving) return "$platform · Memindahkan"
    val detail = when (record.status) {
        DownloadStatus.QUEUED -> "Menunggu"
        DownloadStatus.RUNNING -> {
            val progress = record.progress
            if (progress != null) "Mengunduh $progress%" else "Mengunduh"
        }
        DownloadStatus.DONE -> {
            val media = record.media
            if (media != null) {
                val place = if (media.inGallery) "Galeri" else "Pribadi"
                "${formatSize(media.sizeBytes)} · $place"
            } else {
                "Selesai"
            }
        }
        DownloadStatus.FAILED -> (record.error ?: DownloadError.UNKNOWN).message()
        DownloadStatus.CANCELED -> "Dibatalkan"
    }
    return "$platform · $detail"
}

@Composable
internal fun DeleteConfirmDialog(
    confirmation: DeleteConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title: String
    val body: String
    val confirmLabel: String

    when (confirmation) {
        is DeleteConfirmation.Single -> {
            title = "Hapus file ini?"
            body = "\"${confirmation.title}\" akan dihapus dari riwayat dan file di HP ikut terhapus."
            confirmLabel = "Hapus"
        }
        is DeleteConfirmation.Group -> {
            val total = confirmation.allIds.size
            val done = confirmation.doneCount
            title = "Hapus semua?"
            body = when {
                done > 0 && done < total ->
                    "$total episode \"${confirmation.title}\" akan dihapus dari riwayat, termasuk $done file di HP yang ikut terhapus."
                done > 0 ->
                    "$done file \"${confirmation.title}\" akan dihapus dari riwayat dan file di HP ikut terhapus."
                else ->
                    "$total unduhan \"${confirmation.title}\" akan dihapus dari riwayat."
            }
            confirmLabel = "Hapus semua"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
