package com.downloader.app.ui.collection

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.WatchHistory
import com.downloader.app.core.WatchProgress
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.SelectionBar
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.downloads.DeleteMenuItem
import com.downloader.app.ui.downloads.SelectMenuItem
import com.downloader.app.ui.downloads.SelectionMark
import com.downloader.app.ui.downloads.episodeLabel
import com.downloader.app.ui.downloads.extractEpisodeNumber
import com.downloader.app.ui.episodes.PosterHeader
import com.downloader.app.ui.episodes.fitsPoster
import com.downloader.app.ui.player.episodeToContinue

/** How far the user watched, from the player. */
internal data class WatchState(
    val history: WatchHistory = WatchHistory(),
    /** By download id. */
    val progress: Map<Long, WatchProgress> = emptyMap(),
)

/** The episodes of one drama. Draws behind the status bar, so the screen around it must not add that space itself. */
@Composable
internal fun DramaContent(
    drama: CollectionEntry.Drama,
    watch: WatchState,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onBack: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seen = watch.history.of(drama.platform, drama.folder)
    val last = seen.last
    val items = remember(drama, seen) { dramaItems(drama.episodes, seen) }
    val isMixed = remember(drama) { drama.isMixed }
    val list = rememberLazyListState()
    val hasPoster = fitsPoster()
    // The poster takes the way back along as soon as it scrolls, so the bar must not wait for the title.
    val isPastPoster by remember(list, hasPoster) {
        derivedStateOf {
            val poster = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == HEADER }
            !hasPoster || list.firstVisibleItemIndex > 0 || poster != null && -poster.offset > poster.size / 5
        }
    }
    // From there on the bar covers the large play button.
    val isPastButtons by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    // Selecting was started from the menu, and nothing is selected yet.
    var isPicking by rememberSaveable { mutableStateOf(false) }
    val menu = @Composable { DramaMenu(drama, items, movingIds, actions, onSelect = { isPicking = true }) }
    val next = remember(drama, last) { episodeToContinue(drama.episodes, last)?.let { NextEpisode(it, last) } }
    val play = { next?.record?.media?.let(actions.open); Unit }
    var cover by remember(drama.thumbnail) { mutableStateOf(drama.thumbnail) }

    val haptic = LocalHapticFeedback.current
    var selectedIds by rememberSaveable(stateSaver = IdsSaver) { mutableStateOf(emptySet()) }
    // Episodes can disappear or start moving while they are selected.
    val chosen = remember(drama, movingIds, selectedIds) { drama.episodes.filter { it.id in selectedIds && it.id !in movingIds } }
    val isSelecting = isPicking || chosen.isNotEmpty()
    val order = remember(items, movingIds) {
        items.filterIsInstance<DramaItem.Episode>().map { it.record.id }.filter { it !in movingIds }
    }
    val rowIds = remember(order) { order.associateBy<Long, Any> { episodeKey(it) } }
    var beforeDrag by remember { mutableStateOf(emptySet<Long>()) }
    var dragFrom by remember { mutableStateOf(0L) }
    fun startSelecting(id: Long) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        beforeDrag = chosen.mapTo(mutableSetOf()) { it.id }
        dragFrom = id
        selectedIds = beforeDrag + id
        isPicking = false
    }
    fun stopSelecting() {
        selectedIds = emptySet()
        isPicking = false
    }
    FocusWhileSelecting(isSelecting, onFocusChange)
    BackHandler(isSelecting) { stopSelecting() }

    Column(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Column {
                if (!hasPoster) BackTitle(drama.title, onBack, Modifier.statusBarsPadding(), menu)
                LazyColumn(
                    state = list,
                    modifier = Modifier.dragToSelect(
                        list,
                        ids = rowIds,
                        topEdge = 128.dp,
                        // The tabs at the bottom make way as soon as an episode is held.
                        bottomEdge = 128.dp,
                        onStart = { id -> startSelecting(id); true },
                        onReach = { id ->
                            val reached = selectAcross(order, beforeDrag, dragFrom, id)
                            if (reached != selectedIds) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIds = reached
                            }
                        },
                    ),
                    contentPadding = PaddingValues(bottom = LocalBottomBarSpace.current + 16.dp),
                ) {
                    item(key = HEADER, contentType = HEADER) {
                        if (hasPoster) {
                            PosterHeader(
                                title = drama.title,
                                cover = cover,
                                summary = drama.placeSummary(),
                                onClose = onBack,
                                coverWidth = 112.dp,
                                lightStatusBarIcons = !isPastPoster && !isSelecting,
                                textAlignment = Alignment.CenterVertically,
                                onCoverMissing = { cover = drama.frame },
                                action = menu,
                            )
                        } else {
                            Text(
                                drama.placeSummary(),
                                Modifier.padding(horizontal = 16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item(key = "actions", contentType = "actions") {
                        // How many episodes there are is only known after reading the link again.
                        val canAdd = drama.episodes.any { extractEpisodeNumber(it.spec) != null }
                        DramaButtons(next, play, onAdd = { actions.openLink(drama.link) }.takeIf { canAdd })
                    }
                    items(items, key = { it.key }, contentType = { it::class }) { item ->
                        when (item) {
                            is DramaItem.Episode -> EpisodeRow(
                                item = item,
                                // What is left of a watched episode is only its ending, unless it is being watched again.
                                progress = watch.progress[item.record.id]
                                    ?.takeIf { item.isCurrent && !(item.isWatched && it.isNearEnd) },
                                showPlace = isMixed,
                                isMoving = item.record.id in movingIds,
                                isSelected = (item.record.id in selectedIds).takeIf { isSelecting },
                                onSelect = { on ->
                                    if (isSelecting) {
                                        selectedIds = if (on) selectedIds + item.record.id else selectedIds - item.record.id
                                        isPicking = false
                                    } else {
                                        startSelecting(item.record.id)
                                    }
                                },
                                actions = actions,
                            )
                            is DramaItem.Missing -> LinkRow(item.label(), "Unduh") { actions.openLink(drama.link) }
                        }
                    }
                }
            }
            if (hasPoster) {
                // The one for columns would be taken otherwise.
                androidx.compose.animation.AnimatedVisibility(isPastPoster, enter = fadeIn(), exit = fadeOut()) {
                    Surface {
                        Column {
                            BackTitle(drama.title, onBack, Modifier.statusBarsPadding()) {
                                if (next != null && isPastButtons) {
                                    IconButton(play) { Icon(Icons.Default.PlayArrow, contentDescription = next.label) }
                                }
                                menu()
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            if (isSelecting) {
                SelectionBar(
                    count = chosen.size,
                    onClose = ::stopSelecting,
                    modifier = Modifier.statusBarsPadding(),
                    onSelectAll = {
                        selectedIds = order.toSet()
                        isPicking = false
                    }.takeIf { chosen.size < order.size },
                )
            }
        }
        if (isSelecting) {
            ChosenActions(
                files = chosen,
                onShare = { actions.shareAll(chosen.mapNotNull { it.media }) },
                onMove = { ids, toGallery ->
                    actions.moveAll(ids, toGallery)
                    stopSelecting()
                },
                onDelete = { actions.deleteChosen(drama, chosen) },
            )
        }
    }
}

/** What the play button does. [last] is the episode the user was at. */
private class NextEpisode(val record: DownloadRecord, last: Int?) {
    val label: String = run {
        val number = extractEpisodeNumber(record.spec)
        when {
            number == null -> "Putar"
            last == null -> "Putar ${episodeLabel(record.spec)}"
            // Only when everything here is watched does playing go back to an earlier episode.
            number < last -> "Putar dari awal"
            else -> "Lanjutkan ${episodeLabel(record.spec)}"
        }
    }
}

@Composable
private fun DramaButtons(next: NextEpisode?, onPlay: () -> Unit, onAdd: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (next != null) ActionButton(next.label, onPlay, Modifier.weight(1f), icon = R.drawable.ic_play)
        if (onAdd != null) {
            OutlinedButton(
                onAdd,
                Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Cari dan unduh episode lainnya" },
            ) { Text("Tambah", Modifier.clearAndSetSemantics {}) }
        }
    }
}

@Composable
private fun EpisodeRow(
    item: DramaItem.Episode,
    progress: WatchProgress?,
    showPlace: Boolean,
    isMoving: Boolean,
    /** Null while no episodes are being selected. */
    isSelected: Boolean?,
    onSelect: (Boolean) -> Unit,
    actions: CollectionActions,
) {
    val record = item.record
    val media = record.media ?: return
    val scheme = MaterialTheme.colorScheme
    val detail = if (isMoving) {
        "Memindahkan"
    } else {
        listOfNotNull(
            "Ditonton".takeIf { item.isWatched },
            formatSize(media.sizeBytes),
            progress?.let(::timeLeft),
            (if (media.inGallery) "Galeri" else "Pribadi").takeIf { showPlace },
        ).joinToString(" · ")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isSelected == true) scheme.secondaryContainer else Color.Transparent)
            .then(
                if (isSelected == null) {
                    // The list itself notices the finger that is held down; this is for screen readers.
                    Modifier
                        .clickable(enabled = !isMoving, onClickLabel = "Putar", role = Role.Button) { actions.open(media) }
                        .semantics { if (!isMoving) onLongClick("Pilih") { onSelect(true); true } }
                } else {
                    Modifier.toggleable(isSelected, enabled = !isMoving, role = Role.Checkbox, onValueChange = onSelect)
                },
            )
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(media.uri, record.spec.kind, Modifier.size(48.dp, 64.dp).clip(MaterialTheme.shapes.small))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                episodeLabel(record.spec),
                style = MaterialTheme.typography.bodyLarge,
                color = if (item.isCurrent) scheme.primary else scheme.onSurface,
                fontWeight = if (item.isCurrent) FontWeight.SemiBold else null,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.isWatched && !isMoving) {
                    Icon(
                        painterResource(R.drawable.ic_watched), null, Modifier.padding(end = 4.dp).size(16.dp),
                        tint = scheme.onSurfaceVariant,
                    )
                }
                Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    // The time left already says it.
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {},
                    drawStopIndicator = {},
                )
            }
        }
        if (isSelected == null) {
            FileActions(record, isMoving, actions, name = episodeLabel(record.spec))
        } else {
            SelectionMark(isSelected, isEnabled = !isMoving)
        }
    }
}

/** Something that is not on the phone yet, and the way to get it. */
@Composable
private fun LinkRow(text: String, actionLabel: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onAction) { Text(actionLabel) }
    }
}

@Composable
private fun DramaMenu(
    drama: CollectionEntry.Drama,
    items: List<DramaItem>,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onSelect: () -> Unit,
) {
    val watched = items.filterIsInstance<DramaItem.Episode>().filter { it.isWatched }.map { it.record }
    val private = drama.episodes.filter { it.media?.inGallery == false }.map { it.id }
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton({ expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Menu ${drama.title}", tint = LocalContentColor.current)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            SelectMenuItem {
                expanded = false
                onSelect()
            }
            if (private.isNotEmpty()) {
                DropdownMenuItem(
                    text = { Text("Pindahkan semua ke galeri") },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_photo), contentDescription = null) },
                    enabled = private.none { it in movingIds },
                    onClick = {
                        expanded = false
                        actions.moveAll(private, true)
                    },
                )
            }
            if (watched.isNotEmpty()) {
                DeleteMenuItem("Hapus yang sudah ditonton") {
                    expanded = false
                    actions.deleteWatched(drama, watched)
                }
            }
            DeleteMenuItem("Hapus semua episode") {
                expanded = false
                actions.deleteDrama(drama)
            }
        }
    }
}

private val IdsSaver = listSaver<Set<Long>, Long>({ it.toList() }, { it.toSet() })

private fun episodeKey(id: Long) = "episode:$id"

private val DramaItem.key: String
    get() = when (this) {
        is DramaItem.Episode -> episodeKey(record.id)
        is DramaItem.Missing -> "missing:$first"
    }

private fun DramaItem.Missing.label() =
    if (first == last) "Episode $first belum diunduh" else "Episode $first–$last belum diunduh"

/** Some episodes are in the gallery and others are not. */
private val CollectionEntry.Drama.isMixed: Boolean
    get() = episodes.distinctBy { it.media?.inGallery }.size > 1

private fun CollectionEntry.Drama.placeSummary() = when {
    isMixed -> detail()
    isPrivate -> "${detail()} · Pribadi"
    else -> "${detail()} · Galeri"
}

private val CollectionEntry.Drama.link: String
    get() = episodes.maxBy { it.createdAt }.spec.sourceUrl

private const val HEADER = "header"
