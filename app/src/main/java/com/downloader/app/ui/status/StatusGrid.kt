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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.downloader.app.core.MediaKind
import com.downloader.app.core.StatusItem
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.SelectionBadge
import com.downloader.app.ui.common.VideoBadge

@Composable
internal fun StatusGrid(
    items: List<StatusItem>,
    selectedUris: Set<String>,
    saveStateOf: (StatusItem) -> SaveState,
    isSelectionMode: Boolean,
    onItemClick: (StatusItem) -> Unit,
    onItemLongClick: (StatusItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(100.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 8.dp + LocalBottomBarSpace.current),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(items, key = { _, item -> item.uri }) { index, item ->
            val saveState = saveStateOf(item)
            StatusGridTile(
                item = item,
                label = statusLabel(item, index + 1, saveState),
                isSelected = item.uri in selectedUris,
                saveState = saveState,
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
    label: String,
    isSelected: Boolean,
    saveState: SaveState,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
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
            .aspectRatio(9f / 14f)
            .clip(MaterialTheme.shapes.small)
            .then(borderModifier)
            .then(interactionModifier)
            .semantics {
                contentDescription = label
                if (isSelectionMode) stateDescription = if (isSelected) "Terpilih" else "Tidak terpilih"
            },
    ) {
        MediaThumbnail(
            model = item.uri.toUri(),
            kind = item.kind,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isSelectionMode && isSelected) 4.dp else 0.dp)
                .clip(MaterialTheme.shapes.small),
        )
        if (item.kind == MediaKind.VIDEO) {
            VideoBadge(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
            )
        }
        if (saveState != SaveState.NONE) {
            SaveBadge(
                isSaved = saveState == SaveState.SAVED,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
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

/** Dark like the video badge, so it does not look like a selected [SelectionBadge]. */
@Composable
private fun SaveBadge(isSaved: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(24.dp).background(Color.Black.copy(alpha = 0.62f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (isSaved) {
            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        } else {
            CircularProgressIndicator(Modifier.size(14.dp).clearAndSetSemantics {}, color = Color.White, strokeWidth = 2.dp)
        }
    }
}
