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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.SectionTitle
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
            ChoiceChip("Semua", selected = selected == null, onClick = { onSelect(null) })
        }
        items(platforms, key = { it.name }) { platform ->
            ChoiceChip(platform.label, selected = selected == platform, onClick = { onSelect(platform) })
        }
    }
}

@Composable
internal fun DownloadSectionHeader(
    section: DownloadSection,
    summary: SectionSummary,
    onRetry: (List<Long>) -> Unit,
    onClear: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = if (section == DownloadSection.ACTIVE) section.title else "${section.title} · ${summary.count}"
    when {
        // Whatever can be retried can also be cleared.
        summary.retryIds.isNotEmpty() ->
            TwoActionTitle(title, { onRetry(summary.retryIds) }, { onClear(summary.clearIds) }, modifier)
        summary.clearIds.isNotEmpty() ->
            SectionTitle(title, modifier, actionLabel = "Bersihkan", onAction = { onClear(summary.clearIds) })
        else -> SectionTitle(title, modifier)
    }
}

/** A [SectionTitle] whose buttons move below the title, and then below each other, when large text needs the room. */
@Composable
private fun TwoActionTitle(title: String, onRetry: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            modifier = Modifier.align(Alignment.CenterVertically).padding(vertical = 12.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onRetry) { Text("Coba lagi semua") }
            TextButton(
                onClick = onClear,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            ) {
                Text("Bersihkan")
            }
        }
    }
}

@Composable
internal fun DownloadGroupRow(
    group: DownloadListItem.Group,
    watch: DramaWatch,
    onToggleExpand: () -> Unit,
    onOpenEpisode: (Long) -> Unit,
    onCancelAll: () -> Unit,
    onRetry: (List<Long>) -> Unit,
    onDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (group.expanded) "Tutup daftar episode" else "Buka daftar episode",
                    onClick = onToggleExpand,
                )
                .semantics { stateDescription = if (group.expanded) "Terbuka" else "Tertutup" }
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                    if (group.goneCount > 0) append(" · ${group.goneCount}\u00A0file tidak ada")
                    if (group.failedCount > 0) append(" · ${group.failedCount}\u00A0gagal")
                    if (!group.isActive) append(" · ${dayLabel(group.newestAt)}")
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (group.isActive) {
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
                contentDescription = null,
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
        if (group.expanded) EpisodeGrid(group.episodes, watch, onOpenEpisode)
        val canContinue = !group.isActive && group.canceledIds.isNotEmpty()
        if (group.isActive || group.retryIds.isNotEmpty() || canContinue) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            ) {
                if (group.isActive) {
                    TextButton(onClick = onCancelAll) { Text("Batalkan semua") }
                }
                if (group.retryIds.isNotEmpty()) {
                    TextButton(onClick = { onRetry(group.retryIds) }) { Text("Coba lagi yang gagal") }
                }
                if (canContinue) {
                    TextButton(onClick = { onRetry(group.canceledIds) }) { Text("Unduh yang dibatalkan") }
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
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
    showDay: Boolean = false,
) {
    val media = record.media
    val canOpen = record.status == DownloadStatus.DONE && media != null && !isMoving
    val thumbnailModel: Any? = media?.uri ?: record.spec.thumbnailUrl
    val startPadding = if (isEpisode) 24.dp else 16.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                // A disabled button would make TalkBack call a running download unavailable.
                if (canOpen) {
                    Modifier.clickable(onClickLabel = "Buka file", role = Role.Button) { onOpen(media) }
                } else {
                    Modifier.semantics(mergeDescendants = true) {}
                },
            )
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
                text = recordSubtitle(record, isMoving, showDay),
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
        RecordActions(
            record = record,
            isMoving = isMoving,
            onShare = onShare,
            onMove = onMove,
            onCancel = onCancel,
            onRetry = onRetry,
            onRequestDelete = onRequestDelete,
            onDeleteFromHistory = onDeleteFromHistory,
            onReport = onReport,
        )
    }
}

@Composable
internal fun RecordActions(
    record: DownloadRecord,
    isMoving: Boolean,
    onShare: (StoredMedia) -> Unit,
    onMove: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRequestDelete: () -> Unit,
    onDeleteFromHistory: () -> Unit,
    onReport: () -> Unit,
    menuLabel: String = "Menu lainnya",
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
                if (record.canRetry()) {
                    IconButton(onClick = onRetry) {
                        Icon(Icons.Default.Refresh, contentDescription = "Coba lagi")
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = menuLabel)
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        if (record.status == DownloadStatus.FAILED) {
                            DropdownMenuItem(
                                text = { Text("Salin laporan") },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onReport()
                                },
                            )
                        }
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
            val media = record.media
            Box {
                IconButton(onClick = { menuExpanded = true }, enabled = !isMoving) {
                    if (isMoving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Default.MoreVert, contentDescription = menuLabel)
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded && !isMoving,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    if (media == null) {
                        DropdownMenuItem(
                            text = { Text("Hapus dari riwayat") },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDeleteFromHistory()
                            },
                        )
                        return@DropdownMenu
                    }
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

private fun recordSubtitle(record: DownloadRecord, isMoving: Boolean, showDay: Boolean): String {
    val day = if (showDay && !isMoving && record.status == DownloadStatus.DONE) " · ${dayLabel(record.createdAt)}" else ""
    return "${record.spec.platform.label} · ${recordDetail(record, isMoving)}$day"
}

internal fun recordDetail(record: DownloadRecord, isMoving: Boolean): String {
    if (isMoving) return "Memindahkan"
    return when (record.status) {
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
                "File sudah tidak ada"
            }
        }
        DownloadStatus.FAILED -> (record.error ?: DownloadError.UNKNOWN).message()
        DownloadStatus.CANCELED -> "Dibatalkan"
    }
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
            title = when (confirmation.scope) {
                DeleteScope.ALL -> "Hapus semua?"
                DeleteScope.WATCHED -> "Hapus yang sudah ditonton?"
                DeleteScope.CHOSEN -> "Hapus $total episode?"
            }
            body = when {
                done > 0 && done < total ->
                    "$total episode \"${confirmation.title}\" akan dihapus dari riwayat, termasuk $done file di HP yang ikut terhapus."
                done > 0 ->
                    "$done file \"${confirmation.title}\" akan dihapus dari riwayat dan file di HP ikut terhapus."
                else ->
                    "$total unduhan \"${confirmation.title}\" akan dihapus dari riwayat."
            }
            confirmLabel = if (confirmation.scope == DeleteScope.ALL) "Hapus semua" else "Hapus"
        }
        is DeleteConfirmation.Section -> {
            val state = if (confirmation.section == DownloadSection.CANCELED) "dibatalkan" else "gagal"
            title = "Bersihkan yang $state?"
            body = "${confirmation.ids.size} unduhan yang $state akan dihapus dari riwayat. File yang sudah selesai tetap ada."
            confirmLabel = "Bersihkan"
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
