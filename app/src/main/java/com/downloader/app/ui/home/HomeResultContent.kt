package com.downloader.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.core.GalleryItem
import com.downloader.app.core.MediaKind
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.formatDuration

@Composable
internal fun SingleResultContent(
    media: ResolvedMedia.Single,
    selectedOption: QualityOption?,
    saveToGallery: Boolean,
    isEnqueuing: Boolean,
    onSelectOption: (QualityOption) -> Unit,
    onSaveToGalleryChange: (Boolean) -> Unit,
    onDownload: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val videoOptions = media.options.filter { it.kind == MediaKind.VIDEO }
    val audioOptions = media.options.filter { it.kind == MediaKind.AUDIO }
    val meta = listOfNotNull(
        media.author?.takeIf(String::isNotBlank),
        media.durationSeconds?.let(::formatDuration),
    ).joinToString(" · ")

    Column(modifier) {
        ResultHeader(title = media.platform.label, onClose = onClose)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MediaThumbnail(
                model = media.thumbnailUrl,
                kind = MediaKind.VIDEO,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.medium),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (videoOptions.isNotEmpty()) {
                QualityGroup(
                    label = "Video",
                    options = videoOptions,
                    selectedOption = selectedOption,
                    onSelectOption = onSelectOption,
                )
            }
            if (audioOptions.isNotEmpty()) {
                QualityGroup(
                    label = "Audio",
                    options = audioOptions,
                    selectedOption = selectedOption,
                    onSelectOption = onSelectOption,
                )
            }
        }
        DownloadBottomBar(
            saveToGallery = saveToGallery,
            onSaveToGalleryChange = onSaveToGalleryChange,
            buttonLabel = singleDownloadLabel(selectedOption),
            enabled = selectedOption != null && !isEnqueuing,
            onDownload = onDownload,
        )
    }
}

@Composable
internal fun GalleryResultContent(
    media: ResolvedMedia.Gallery,
    selectedIndices: Set<Int>,
    saveToGallery: Boolean,
    isEnqueuing: Boolean,
    onToggleItem: (Int) -> Unit,
    onToggleAll: () -> Unit,
    onSaveToGalleryChange: (Boolean) -> Unit,
    onDownload: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSingle = media.items.size == 1
    val allSelected = selectedIndices.size == media.items.size
    val selectedCount = if (isSingle) 1 else selectedIndices.size

    Column(modifier) {
        ResultHeader(
            title = media.platform.label,
            onClose = onClose,
            trailingAction = if (!isSingle) {
                {
                    TextButton(
                        onClick = onToggleAll,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(if (allSelected) "Kosongkan" else "Pilih semua")
                    }
                }
            } else {
                null
            },
        )
        if (isSingle) {
            val item = media.items.first()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 5f)
                        .clip(MaterialTheme.shapes.medium),
                ) {
                    MediaThumbnail(
                        model = item.thumbnailUrl ?: media.thumbnailUrl,
                        kind = item.kind,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (item.kind == MediaKind.VIDEO) {
                        VideoBadge(Modifier.align(Alignment.BottomStart).padding(12.dp))
                    }
                }
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = media.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(media.items, key = { index, item -> "$index:${item.selector}" }) { index, item ->
                    GalleryGridCell(
                        item = item,
                        position = index + 1,
                        selected = index in selectedIndices,
                        onClick = { onToggleItem(index) },
                    )
                }
            }
        }
        DownloadBottomBar(
            saveToGallery = saveToGallery,
            onSaveToGalleryChange = onSaveToGalleryChange,
            buttonLabel = if (selectedCount > 0) "Unduh $selectedCount item" else "Pilih item",
            enabled = selectedCount > 0 && !isEnqueuing,
            onDownload = onDownload,
        )
    }
}

@Composable
private fun ResultHeader(
    title: String,
    onClose: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = "Tutup")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailingAction?.invoke()
    }
}

@Composable
private fun QualityGroup(
    label: String,
    options: List<QualityOption>,
    selectedOption: QualityOption?,
    onSelectOption: (QualityOption) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = label, style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                val selected = option.selector == selectedOption?.selector
                FilterChip(
                    selected = selected,
                    onClick = { onSelectOption(option) },
                    label = { Text(option.label) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

@Composable
private fun GalleryGridCell(
    item: GalleryItem,
    position: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val description = if (item.kind == MediaKind.VIDEO) "Video $position" else "Foto $position"
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .semantics { contentDescription = description }
            .selectable(selected = selected, role = Role.Checkbox, onClick = onClick)
            .then(
                if (selected) {
                    Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary), MaterialTheme.shapes.small)
                } else {
                    Modifier
                },
            ),
    ) {
        MediaThumbnail(
            model = item.thumbnailUrl,
            kind = item.kind,
            modifier = Modifier.fillMaxSize(),
        )
        if (item.kind == MediaKind.VIDEO) {
            VideoBadge(Modifier.align(Alignment.BottomStart).padding(4.dp))
        }
        SelectionBadge(
            selected = selected,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
        )
    }
}

@Composable
private fun VideoBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.PlayArrow,
            contentDescription = "Video",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    if (selected) {
        Box(
            modifier = modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
                .border(2.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f), CircleShape),
        )
    }
}

@Composable
private fun DownloadBottomBar(
    saveToGallery: Boolean,
    onSaveToGalleryChange: (Boolean) -> Unit,
    buttonLabel: String,
    enabled: Boolean,
    onDownload: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            HorizontalDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = saveToGallery,
                            role = Role.Switch,
                            onValueChange = onSaveToGalleryChange,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Simpan ke galeri",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    Switch(checked = saveToGallery, onCheckedChange = null)
                }
                Button(
                    onClick = onDownload,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}

private fun singleDownloadLabel(option: QualityOption?): String = when {
    option == null -> "Pilih kualitas"
    option.kind == MediaKind.AUDIO -> "Unduh ${option.label.replaceFirstChar { it.lowercase() }}"
    else -> "Unduh ${option.label}"
}
