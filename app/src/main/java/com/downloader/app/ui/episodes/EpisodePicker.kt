package com.downloader.app.ui.episodes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.DownloadBar
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.MediaThumbnail

private val StringSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

@Composable
fun EpisodePicker(
    series: ResolvedMedia.Series,
    progress: EpisodeProgress,
    saveToGallery: Boolean,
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
    val lockedCount = remember(episodes, downloadableIds) { episodes.size - downloadableIds.size }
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
    val onEpisodeClick = remember(episodes, downloadableIds) {
        { videoId: String ->
            if (videoId in downloadableIds) {
                selectedIds = EpisodeSelection.toggle(episodes, currentSelectedIds, videoId)
                lastTappedId = videoId
            }
        }
    }
    val onEpisodeLongClick = remember(episodes, downloadableIds) {
        { videoId: String ->
            if (videoId in downloadableIds) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                selectedIds = EpisodeSelection.selectBetween(
                    episodes = episodes,
                    selectedIds = currentSelectedIds,
                    anchorVideoId = currentLastTappedId,
                    targetVideoId = videoId,
                )
                lastTappedId = videoId
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        EpisodeHeader(
            title = series.title,
            coverUrl = series.thumbnailUrl,
            totalCount = episodes.size,
            savedCount = remember(episodes, progress) { episodes.count { it.videoId in progress.saved } },
            lockedCount = lockedCount,
            onClose = onClose,
        )

        if (allLocked) {
            EmptyState(
                icon = R.drawable.ic_download,
                title = "Semua episode terkunci",
                body = "Semua episode sedang terkunci di PineDrama, jadi belum ada yang bisa diunduh.",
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
            EpisodeActionRow(
                canSelectMore = remember(episodes, progress) { EpisodeSelection.missing(episodes, progress.taken).isNotEmpty() },
                hasSelection = selectedIds.isNotEmpty(),
                onSelectNext = {
                    // Gaps left behind are filled once nothing remains after the last saved episode.
                    selectedIds = EpisodeSelection.next(episodes, progress.taken, NEXT_COUNT)
                        .ifEmpty { EpisodeSelection.next(episodes.filter { it.videoId !in progress.taken }, emptySet(), NEXT_COUNT) }
                    lastTappedId = null
                },
                onSelectMissing = {
                    selectedIds = EpisodeSelection.missing(episodes, progress.taken)
                    lastTappedId = null
                },
                onOpenRange = { showRangeDialog = true },
                onClear = {
                    selectedIds = emptySet()
                    lastTappedId = null
                },
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(56.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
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
            }
            DownloadBar(
                saveToGallery = saveToGallery,
                onSaveToGalleryChange = onSaveToGalleryChange,
                buttonLabel = if (selectedCount > 0) "Unduh $selectedCount episode" else "Pilih episode",
                enabled = selectedCount > 0,
                onDownload = { onDownload(EpisodeSelection.selectedEpisodes(episodes, selectedIds)) },
            )
        }
    }

    if (showRangeDialog) {
        EpisodeRangeDialog(
            episodes = episodes,
            minNumber = numberBounds.first,
            maxNumber = numberBounds.second,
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
private fun EpisodeHeader(
    title: String,
    coverUrl: String?,
    totalCount: Int,
    savedCount: Int,
    lockedCount: Int,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
        }
        MediaThumbnail(
            model = coverUrl,
            kind = MediaKind.VIDEO,
            modifier = Modifier
                .width(72.dp)
                .aspectRatio(3f / 4f)
                .clip(MaterialTheme.shapes.small),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val summary = listOfNotNull(
                "$totalCount episode",
                "$savedCount sudah ada".takeIf { savedCount > 0 },
                "$lockedCount terkunci".takeIf { lockedCount > 0 },
            ).joinToString(" · ")
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EpisodeActionRow(
    canSelectMore: Boolean,
    hasSelection: Boolean,
    onSelectNext: () -> Unit,
    onSelectMissing: () -> Unit,
    onOpenRange: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChoiceChip("$NEXT_COUNT berikutnya", selected = false, onClick = onSelectNext, enabled = canSelectMore)
        ChoiceChip("Semua yang belum", selected = false, onClick = onSelectMissing, enabled = canSelectMore)
        ChoiceChip("Pilih rentang", selected = false, onClick = onOpenRange)
        if (hasSelection) ChoiceChip("Kosongkan", selected = false, onClick = onClear)
    }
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
    val background = when {
        selected -> MaterialTheme.colorScheme.primary
        saved || queued -> MaterialTheme.colorScheme.primaryContainer
        locked -> appColors.lockedControl
        else -> appColors.control
    }
    val contentColor = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        saved || queued -> MaterialTheme.colorScheme.onPrimaryContainer
        locked -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    val shape = MaterialTheme.shapes.small
    val note = when {
        saved -> ", sudah diunduh"
        queued -> ", sedang diunduh"
        else -> ""
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(background)
            .then(
                if (!locked && !selected && !saved && !queued) {
                    Modifier.border(1.dp, appColors.controlBorder, shape)
                } else {
                    Modifier
                },
            )
            .then(
                if (locked) {
                    Modifier.clearAndSetSemantics {
                        contentDescription = "Episode $number$note, terkunci"
                    }
                } else {
                    Modifier
                        .combinedClickable(
                            onClick = { onClick(videoId) },
                            onLongClick = { onLongClick(videoId) },
                            onLongClickLabel = "Pilih sampai episode ini",
                            role = Role.Checkbox,
                        )
                        .semantics {
                            contentDescription = "Episode $number$note"
                            toggleableState = if (selected) ToggleableState.On else ToggleableState.Off
                        }
                },
            ),
    ) {
        // Reserve top clearance so the corner status icon never collides with three-digit numbers.
        Text(
            text = number.toString(),
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 10.dp)
                .clearAndSetSemantics {},
        )
        val status = when {
            selected || saved -> rememberVectorPainter(Icons.Default.Check)
            queued -> painterResource(R.drawable.ic_download)
            locked -> rememberVectorPainter(Icons.Default.Lock)
            else -> null
        }
        if (status != null) {
            Icon(
                painter = status,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(12.dp),
            )
        }
    }
}

private const val NEXT_COUNT = 6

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
            onSaveToGalleryChange = {},
            onDownload = {},
            onClose = {},
        )
    }
}
