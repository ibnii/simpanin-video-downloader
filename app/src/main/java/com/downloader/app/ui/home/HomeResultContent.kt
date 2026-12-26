package com.downloader.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.downloader.app.ui.common.DownloadBar
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.SelectionBadge
import com.downloader.app.ui.common.VideoBadge
import com.downloader.app.ui.common.formatDuration
import com.downloader.app.ui.common.formatSize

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
                    label = "Audio saja",
                    options = audioOptions,
                    selectedOption = selectedOption,
                    onSelectOption = onSelectOption,
                )
            }
        }
        DownloadBar(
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
        DownloadBar(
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
        options.chunked(TILES_PER_ROW).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { option ->
                    QualityTile(
                        option = option,
                        selected = option.selector == selectedOption?.selector,
                        onClick = { onSelectOption(option) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                repeat(TILES_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun QualityTile(option: QualityOption, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val appColors = LocalAppColors.current
    val shape = MaterialTheme.shapes.small
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (selected) colors.primary else appColors.control)
            .border(1.dp, if (selected) colors.primary else appColors.controlBorder, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            option.label.removePrefix("Audio "),
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
        if (option.sizeBytes != null) {
            Text(
                "± ${formatSize(option.sizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            )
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

private fun singleDownloadLabel(option: QualityOption?): String = when {
    option == null -> "Pilih kualitas"
    option.kind == MediaKind.AUDIO -> "Unduh ${option.label.replaceFirstChar { it.lowercase() }}"
    else -> "Unduh ${option.label}"
}

private const val TILES_PER_ROW = 3
