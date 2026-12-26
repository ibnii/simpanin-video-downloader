package com.downloader.app.ui.status

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.downloader.app.core.MediaKind
import com.downloader.app.core.StatusItem
import com.downloader.app.ui.common.MediaThumbnail

@Composable
internal fun StatusGrid(
    items: List<StatusItem>,
    selectedUris: Set<String>,
    isSelectionMode: Boolean,
    onItemClick: (StatusItem) -> Unit,
    onItemLongClick: (StatusItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(items, key = { it.uri }) { item ->
            StatusGridTile(
                item = item,
                isSelected = item.uri in selectedUris,
                isSelectionMode = isSelectionMode,
                onClick = { onItemClick(item) },
                onLongClick = { onItemLongClick(item) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StatusGridTile(
    item: StatusItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val label = if (item.kind == MediaKind.VIDEO) "Status video" else "Status foto"
    val interactionModifier = if (isSelectionMode) {
        Modifier.toggleable(
            value = isSelected,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        )
    } else {
        Modifier.combinedClickable(
            role = Role.Button,
            onClickLabel = "Lihat pratinjau",
            onLongClickLabel = "Pilih status",
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }
    val borderModifier = if (isSelectionMode && isSelected) {
        Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .then(borderModifier)
            .then(interactionModifier),
    ) {
        MediaThumbnail(
            model = item.uri.toUri(),
            kind = item.kind,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isSelectionMode && isSelected) 4.dp else 0.dp)
                .clip(MaterialTheme.shapes.small),
            contentDescription = label,
        )
        if (item.kind == MediaKind.VIDEO) {
            VideoPlayBadge(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
            )
        }
        if (isSelectionMode) {
            SelectionBadge(
                selected = isSelected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )
        }
    }
}

@Composable
private fun VideoPlayBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(28.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    if (selected) {
        Box(
            modifier = modifier
                .size(24.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Terpilih",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(24.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
        )
    }
}
