package com.downloader.app.ui.episodes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.downloader.app.R
import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.BottomActions
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.dragToSelect

private val StringSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

@Composable
fun EpisodePicker(
    series: ResolvedMedia.Series,
    progress: EpisodeProgress,
    saveToGallery: Boolean,
    privateHint: String,
    onSaveToGalleryChange: (Boolean) -> Unit,
    onDownload: (List<Episode>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var selectedIds by rememberSaveable(series.collectionId, stateSaver = StringSetSaver) {
        mutableStateOf(emptySet())
    }
    var lastTappedId by rememberSaveable(series.collectionId) { mutableStateOf<String?>(null) }
    var showRangeDialog by rememberSaveable(series.collectionId) { mutableStateOf(false) }

    val episodes = series.episodes
    val downloadableIds = remember(episodes) { EpisodeSelection.downloadableIds(episodes) }
    val summary = remember(episodes, downloadableIds, progress) {
        val savedCount = episodes.count { it.videoId in progress.saved }
        val lockedCount = episodes.size - downloadableIds.size
        listOfNotNull(
            "${episodes.size} episode",
            "$savedCount sudah ada".takeIf { savedCount > 0 },
            "$lockedCount terkunci".takeIf { lockedCount > 0 },
        ).joinToString(" · ") { it.replace(' ', NO_BREAK_SPACE) }
    }
    val numberBounds = remember(episodes) {
        if (episodes.isEmpty()) 0 to 0 else episodes.minOf(Episode::number) to episodes.maxOf(Episode::number)
    }
    val selectedCount = remember(downloadableIds, selectedIds) {
        EpisodeSelection.countSelected(downloadableIds, selectedIds)
    }
    val allLocked = episodes.isNotEmpty() && downloadableIds.isEmpty()

    // Keep grid item callbacks stable across selections so toggling one tile skips untouched items.
    val currentSelectedIds by rememberUpdatedState(selectedIds)
    val currentLastTappedId by rememberUpdatedState(lastTappedId)
    val currentTaken by rememberUpdatedState(progress.taken)
    val onEpisodeClick = remember(episodes, downloadableIds) {
        { videoId: String ->
            if (videoId in downloadableIds) {
                selectedIds = EpisodeSelection.toggle(episodes, currentSelectedIds, videoId)
                lastTappedId = videoId
            }
        }
    }
    fun selectUpTo(videoId: String) = EpisodeSelection.selectBetween(
        episodes = episodes,
        selectedIds = currentSelectedIds,
        anchorVideoId = currentLastTappedId,
        targetVideoId = videoId,
        taken = currentTaken,
    )
    val onEpisodeLongClick = remember(episodes, downloadableIds) {
        { videoId: String ->
            if (videoId in downloadableIds) {
                selectedIds = selectUpTo(videoId)
                lastTappedId = videoId
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        EpisodeHeader(
            title = series.title,
            coverUrl = series.thumbnailUrl,
            summary = summary,
            onClose = onClose,
        )

        if (allLocked) {
            EmptyState(
                icon = R.drawable.ic_download,
                title = "Semua episode terkunci",
                body = "Semua episode sedang terkunci di ${series.platform.label}, jadi belum ada yang bisa diunduh.",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else if (episodes.isEmpty()) {
            EmptyState(
                icon = R.drawable.ic_download,
                title = "Belum ada episode",
                body = "Daftar episode untuk drama ini belum tersedia.",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            val missingIds = remember(episodes, progress) { EpisodeSelection.missing(episodes, progress.taken) }
            // In landscape with large text, these would leave no room for the episodes if they stayed in place.
            val isCompact = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP
            val selectionRow: @Composable (Modifier) -> Unit = { rowModifier ->
                SelectionRow(
                    selectedCount = selectedCount,
                    canSelectMore = missingIds.isNotEmpty(),
                    allSelected = selectedIds.containsAll(missingIds),
                    onSelectNext = {
                        selectedIds = EpisodeSelection.addNext(episodes, selectedIds, progress.taken, NEXT_COUNT)
                        lastTappedId = null
                    },
                    onSelectMissing = {
                        selectedIds = missingIds
                        lastTappedId = null
                    },
                    onOpenRange = { showRangeDialog = true },
                    onClear = {
                        selectedIds = emptySet()
                        lastTappedId = null
                    },
                    modifier = rowModifier,
                )
            }
            if (!isCompact) selectionRow(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp))
            // Three digits have to fit the circle at every font size.
            val tileSize = 50.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
            val grid = rememberLazyGridState()
            var beforeDrag by remember { mutableStateOf(emptySet<String>()) }
            var dragFrom by remember { mutableStateOf("") }
            // Null until the finger leaves the held episode.
            var dragTo by remember { mutableStateOf<String?>(null) }
            LazyVerticalGrid(
                state = grid,
                columns = GridCells.Adaptive(tileSize),
                contentPadding = PaddingValues(start = GridSidePadding, end = GridSidePadding, bottom = 16.dp),
                modifier = Modifier.weight(1f).fillMaxWidth().dragToSelect(
                    grid = grid,
                    sidePadding = GridSidePadding,
                    onStart = { videoId ->
                        (videoId in downloadableIds).also { canSelect ->
                            if (canSelect) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                beforeDrag = selectedIds
                                dragFrom = videoId
                                dragTo = null
                                selectedIds = selectedIds + videoId
                            }
                        }
                    },
                    onReach = { videoId ->
                        if (videoId != (dragTo ?: dragFrom)) {
                            dragTo = videoId
                            val reached = EpisodeSelection.selectDragged(episodes, beforeDrag, dragFrom, videoId, progress.taken)
                            if (reached != selectedIds) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIds = reached
                            }
                        }
                    },
                    onEnd = {
                        // Held without moving: everything since the episode that was tapped before.
                        if (dragTo == null) selectedIds = selectUpTo(dragFrom)
                        lastTappedId = dragTo ?: dragFrom
                    },
                ),
            ) {
                if (isCompact) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = CONTROLS) {
                        Column {
                            selectionRow(Modifier.padding(start = 6.dp))
                            if (!saveToGallery) PrivateHint(privateHint, Modifier.padding(start = 6.dp, end = 6.dp, bottom = 8.dp))
                        }
                    }
                }
                items(
                    items = episodes,
                    key = { it.videoId },
                    contentType = { if (it.isDownloadable) "episode" else "locked" },
                ) { episode ->
                    EpisodeTile(
                        videoId = episode.videoId,
                        number = episode.number,
                        locked = !episode.isDownloadable,
                        selected = episode.isDownloadable && episode.videoId in selectedIds,
                        saved = episode.videoId in progress.saved,
                        queued = episode.videoId in progress.queued,
                        onClick = onEpisodeClick,
                        onLongClick = onEpisodeLongClick,
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }, contentType = HINT) {
                    Text(
                        "Tahan satu episode lalu geser untuk memilih beberapa sekaligus. Bisa juga tekan satu episode, " +
                            "lalu tekan lama episode lain untuk memilih semua di antaranya.",
                        Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            EpisodeDownloadBar(
                saveToGallery = saveToGallery,
                privateHint = privateHint.takeUnless { isCompact },
                onSaveToGalleryChange = onSaveToGalleryChange,
                selectedCount = selectedCount,
                onDownload = { onDownload(EpisodeSelection.selectedEpisodes(episodes, selectedIds)) },
            )
        }
    }

    if (showRangeDialog) {
        EpisodeRangeDialog(
            episodes = episodes,
            minNumber = numberBounds.first,
            maxNumber = numberBounds.second,
            taken = progress.taken,
            onApply = { newIds ->
                selectedIds = newIds
                lastTappedId = null
                showRangeDialog = false
            },
            onDismiss = { showRangeDialog = false },
        )
    }
}

@Composable
private fun Modifier.dragToSelect(
    grid: LazyGridState,
    sidePadding: Dp,
    onStart: (String) -> Boolean,
    onReach: (String) -> Unit,
    onEnd: () -> Unit,
): Modifier {
    val side = with(LocalDensity.current) { sidePadding.toPx() }

    // Items are placed relative to the padding, the finger relative to the grid. Only episodes can be selected.
    fun nearest(finger: Offset, within: Float): String? = grid.layoutInfo.visibleItemsInfo
        .filter { it.contentType != HINT && it.contentType != CONTROLS }
        .map { item ->
            val left = item.offset.x + side
            val top = item.offset.y.toFloat()
            val dx = maxOf(left - finger.x, finger.x - (left + item.size.width), 0f)
            val dy = maxOf(top - finger.y, finger.y - (top + item.size.height), 0f)
            item.key as String to dx * dx + dy * dy
        }
        .minByOrNull { it.second }
        ?.takeIf { it.second <= within }
        ?.first

    return dragToSelect(
        scroll = grid,
        viewportHeight = { grid.layoutInfo.viewportSize.height },
        itemAt = { nearest(it, within = 0f) },
        nearest = { nearest(it, within = Float.MAX_VALUE) },
        topEdge = 48.dp,
        bottomEdge = 48.dp,
        onStart = onStart,
        onReach = onReach,
        onEnd = onEnd,
    )
}

@Composable
private fun SelectionRow(
    selectedCount: Int,
    canSelectMore: Boolean,
    allSelected: Boolean,
    onSelectNext: () -> Unit,
    onSelectMissing: () -> Unit,
    onOpenRange: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Wraps instead of scrolling sideways, so large text never hides an action past the edge.
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (selectedCount > 0) "$selectedCount dipilih" else "Pilih episode",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
            )
            if (selectedCount > 0) {
                IconButton(onClear) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Batal memilih",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        FlowRow {
            ShortcutButton("$NEXT_COUNT berikutnya", canSelectMore && !allSelected, onSelectNext)
            ShortcutButton("Rentang", canSelectMore, onOpenRange)
            ShortcutButton("Semua", canSelectMore && !allSelected, onSelectMissing)
        }
    }
}

@Composable
private fun ShortcutButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(label, maxLines = 1) }
}

@Composable
private fun EpisodeTile(
    videoId: String,
    number: Int,
    locked: Boolean,
    selected: Boolean,
    saved: Boolean,
    queued: Boolean,
    onClick: (String) -> Unit,
    onLongClick: (String) -> Unit,
) {
    val appColors = LocalAppColors.current
    val taken = saved || queued
    val contentColor = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        taken || locked -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    // Only episodes that are still to be chosen get a filled circle; the others are a number with a status icon.
    val fill = when {
        selected -> Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
        taken || locked -> Modifier
        else -> Modifier.background(appColors.control, CircleShape).border(1.dp, appColors.controlBorder, CircleShape)
    }
    val note = when {
        saved -> ", sudah diunduh"
        queued -> ", sedang diunduh"
        else -> ""
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .then(
                if (locked) {
                    Modifier.clearAndSetSemantics {
                        contentDescription = "Episode $number$note, terkunci"
                        disabled()
                    }
                } else {
                    Modifier
                        .clickable(role = Role.Checkbox) { onClick(videoId) }
                        .semantics {
                            contentDescription = "Episode $number$note"
                            toggleableState = if (selected) ToggleableState.On else ToggleableState.Off
                            // The grid itself notices the finger that is held down; this is for screen readers.
                            onLongClick("Pilih sampai episode ini") { onLongClick(videoId); true }
                        }
                },
            )
            .padding(3.dp)
            .then(fill),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = number.toString(),
                color = contentColor,
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 1.2.em),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clearAndSetSemantics {},
            )
            val status = when {
                saved -> rememberVectorPainter(Icons.Default.Check)
                queued -> painterResource(R.drawable.ic_download)
                locked -> rememberVectorPainter(Icons.Default.Lock)
                else -> null
            }
            if (status != null) {
                Icon(
                    painter = status,
                    contentDescription = null,
                    tint = if (taken && !selected) MaterialTheme.colorScheme.primary else contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun EpisodeDownloadBar(
    saveToGallery: Boolean,
    /** Null when it is shown elsewhere. */
    privateHint: String?,
    onSaveToGalleryChange: (Boolean) -> Unit,
    selectedCount: Int,
    onDownload: () -> Unit,
) {
    BottomActions {
        if (!saveToGallery && privateHint != null) PrivateHint(privateHint)
        Row(
            Modifier.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GalleryToggle(saveToGallery, onSaveToGalleryChange, Modifier.fillMaxHeight())
            ActionButton(
                text = if (selectedCount > 0) "Unduh $selectedCount episode" else "Pilih episode",
                onClick = onDownload,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                enabled = selectedCount > 0,
            )
        }
    }
}

@Composable
private fun PrivateHint(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun GalleryToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val appColors = LocalAppColors.current
    val container = if (checked) MaterialTheme.colorScheme.primaryContainer else appColors.control
    val content = if (checked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier
            .heightIn(min = 52.dp)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, if (checked) Color.Transparent else appColors.controlBorder, CircleShape)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics { contentDescription = "Simpan ke galeri" }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            if (checked) painterResource(R.drawable.ic_photo) else rememberVectorPainter(Icons.Default.Lock),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(20.dp),
        )
        Text(
            if (checked) "Galeri" else "Pribadi",
            Modifier.clearAndSetSemantics {},
            color = content,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private val GridSidePadding = 14.dp
private const val HINT = "hint"
private const val CONTROLS = "controls"
private const val COMPACT_HEIGHT_DP = 480
private const val NEXT_COUNT = 6
private const val NO_BREAK_SPACE = '\u00A0'

@Preview(showBackground = true)
@Composable
private fun EpisodePickerPreview() {
    val episodes = List(24) { index ->
        val number = index + 1
        val access = when {
            number in listOf(12, 13, 19) -> EpisodeAccess.LOCKED
            number > 15 -> EpisodeAccess.LIMITED_FREE
            else -> EpisodeAccess.FREE
        }
        Episode(videoId = "ep-$number", number = number, access = access)
    }
    DownloaderTheme(ThemeMode.LIGHT) {
        EpisodePicker(
            series = ResolvedMedia.Series(
                platform = Platform.PINEDRAMA,
                sourceUrl = "https://pinedrama.example/series/1",
                title = "Judul Drama Panjang yang Maksimal Dua Baris Saja",
                thumbnailUrl = null,
                collectionId = "series-1",
                episodes = episodes,
            ),
            progress = EpisodeProgress(saved = setOf("ep-1", "ep-2"), queued = setOf("ep-3")),
            saveToGallery = true,
            privateHint = "Masuk ke Simpanin/Pribadi, tidak muncul di galeri",
            onSaveToGalleryChange = {},
            onDownload = {},
            onClose = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EpisodePickerAllLockedPreview() {
    val episodes = List(12) { index ->
        val number = index + 1
        Episode(videoId = "ep-$number", number = number, access = EpisodeAccess.LOCKED)
    }
    DownloaderTheme(ThemeMode.LIGHT) {
        EpisodePicker(
            series = ResolvedMedia.Series(
                platform = Platform.PINEDRAMA,
                sourceUrl = "https://pinedrama.example/series/2",
                title = "Drama Terkunci",
                thumbnailUrl = null,
                collectionId = "series-2",
                episodes = episodes,
            ),
            progress = EpisodeProgress(),
            saveToGallery = false,
            privateHint = "Masuk ke Simpanin/Pribadi, tidak muncul di galeri",
            onSaveToGalleryChange = {},
            onDownload = {},
            onClose = {},
        )
    }
}
