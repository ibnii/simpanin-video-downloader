package com.downloader.app.ui.home

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.core.GalleryItem
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.ui.common.DownloadBar
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.SelectionBadge
import com.downloader.app.ui.common.VideoBadge

/** Photos and videos of one post, to pick which ones to download. */
@Composable
internal fun GalleryPicker(
    media: ResolvedMedia.Gallery,
    selectedIndices: Set<Int>,
    saveToGallery: Boolean,
    privateHint: String,
    isEnqueuing: Boolean,
    onToggleItem: (Int) -> Unit,
    onToggleAll: () -> Unit,
    onSaveToGalleryChange: (Boolean) -> Unit,
    onDownload: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Default.Close, contentDescription = "Tutup") }
            Text(
                media.platform.label,
                Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onToggleAll, Modifier.heightIn(min = 48.dp)) {
                Text(if (selectedIndices.size == media.items.size) "Kosongkan" else "Pilih semua")
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Scrolls along, so a long caption does not take room from the pictures in landscape.
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    media.title,
                    Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            itemsIndexed(media.items, key = { index, item -> "$index:${item.selector}" }) { index, item ->
                GalleryCell(item, index + 1, index in selectedIndices) { onToggleItem(index) }
            }
        }
        DownloadBar(
            saveToGallery = saveToGallery,
            privateHint = privateHint,
            onSaveToGalleryChange = onSaveToGalleryChange,
            buttonLabel = if (selectedIndices.isEmpty()) "Pilih item" else "Unduh ${selectedIndices.size} item",
            enabled = selectedIndices.isNotEmpty() && !isEnqueuing,
            onDownload = onDownload,
        )
    }
}

@Composable
private fun GalleryCell(item: GalleryItem, position: Int, selected: Boolean, onClick: () -> Unit) {
    val description = if (item.kind == MediaKind.VIDEO) "Video $position" else "Foto $position"
    val shape = MaterialTheme.shapes.small
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .semantics { contentDescription = description }
            .selectable(selected = selected, role = Role.Checkbox, onClick = onClick)
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
    ) {
        MediaThumbnail(item.thumbnailUrl, item.kind, Modifier.fillMaxSize())
        if (item.kind == MediaKind.VIDEO) VideoBadge(Modifier.align(Alignment.BottomStart).padding(4.dp))
        SelectionBadge(selected, Modifier.align(Alignment.TopEnd).padding(4.dp))
    }
}
