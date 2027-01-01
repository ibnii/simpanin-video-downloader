package com.downloader.app.ui.collection

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.ui.common.BottomActions
import com.downloader.app.ui.common.DestructiveButton
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.SelectionBar
import com.downloader.app.ui.common.formatSize

/** The entries of a list that are selected. */
internal class EntrySelection(
    val isOn: Boolean,
    val chosen: List<CollectionEntry>,
    /** What can be done is done to these. A drama stands for all its episodes, but not for those that are being moved. */
    val files: List<DownloadRecord>,
    private val selectable: List<CollectionEntry>,
    private val onChange: (keys: Set<String>, isOn: Boolean) -> Unit,
) {
    private val keys = chosen.mapTo(mutableSetOf()) { it.key }
    val isAll = chosen.size == selectable.size

    /** Chosen dramas of which every episode is in [files]. */
    val dramas: Int

    /** Episodes of chosen dramas that are not in [files]. */
    val moving: Int

    init {
        val ids = files.mapTo(mutableSetOf()) { it.id }
        dramas = chosen.count { entry -> entry is CollectionEntry.Drama && entry.episodes.all { it.id in ids } }
        moving = chosen.sumOf { it.records.size } - files.size
    }

    fun isSelected(entry: CollectionEntry): Boolean? = if (isOn) entry.key in keys else null
    fun canSelect(entry: CollectionEntry) = selectable.any { it.key == entry.key }

    /** Starts selecting with nothing selected yet. */
    fun start() = onChange(emptySet(), true)

    /** Ends selecting along with the last entry. */
    fun toggle(entry: CollectionEntry) {
        val changed = if (entry.key in keys) keys - entry.key else keys + entry.key
        onChange(changed, changed.isNotEmpty())
    }

    fun selectAll() = onChange(selectable.mapTo(mutableSetOf()) { it.key }, true)
    fun close() = onChange(emptySet(), false)
}

/** Selecting from [entries], the ones that are listed now. Back ends it. [onFocusChange] hears when it starts and ends. */
@Composable
internal fun rememberEntrySelection(
    entries: List<CollectionEntry>,
    movingIds: Set<Long>,
    onFocusChange: (Boolean) -> Unit,
): EntrySelection {
    var keys by rememberSaveable(stateSaver = KeysSaver) { mutableStateOf(emptySet()) }
    var isOn by rememberSaveable { mutableStateOf(false) }
    // What a filter hides or a deletion takes away is let go, so nothing unseen is shared or deleted.
    LaunchedEffect(entries) {
        if (keys.isNotEmpty()) {
            val listed = entries.mapTo(mutableSetOf()) { it.key }
            keys = keys.filterTo(mutableSetOf()) { it in listed }
            if (keys.isEmpty()) isOn = false
        }
        if (entries.isEmpty()) isOn = false
    }
    val focus = LocalFocusManager.current
    // The keyboard of the search field would cover the actions.
    LaunchedEffect(isOn) { if (isOn) focus.clearFocus() }
    FocusWhileSelecting(isOn, onFocusChange)
    BackHandler(isOn) {
        keys = emptySet()
        isOn = false
    }
    return remember(entries, movingIds, keys, isOn) {
        val selectable = entries.filter { entry -> entry.records.any { it.id !in movingIds } }
        val chosen = selectable.filter { it.key in keys }
        EntrySelection(
            isOn = isOn,
            chosen = chosen,
            files = chosen.flatMap { it.records }.filter { it.id !in movingIds },
            selectable = selectable,
            onChange = { changed, on ->
                keys = changed
                isOn = on
            },
        )
    }
}

@Composable
internal fun FocusWhileSelecting(isSelecting: Boolean, onFocusChange: (Boolean) -> Unit) {
    DisposableEffect(isSelecting) {
        onFocusChange(isSelecting)
        onDispose { onFocusChange(false) }
    }
}

@Composable
internal fun EntrySelectionBar(selection: EntrySelection) = SelectionBar(
    count = selection.chosen.size,
    onClose = selection::close,
    onSelectAll = if (selection.isAll) null else selection::selectAll,
)

@Composable
internal fun EntrySelectionActions(selection: EntrySelection, actions: CollectionActions) = ChosenActions(
    files = selection.files,
    onShare = { actions.shareAll(selection.files.mapNotNull { it.media }) },
    onMove = { ids, toGallery ->
        actions.moveAll(ids, toGallery)
        selection.close()
    },
    onDelete = { actions.deleteFiles(selection.files, selection.dramas, selection.moving) },
)

/** What can be done with the selected [files], below the list they are in. */
@Composable
internal fun ChosenActions(
    files: List<DownloadRecord>,
    onShare: () -> Unit,
    onMove: (ids: List<Long>, toGallery: Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val (inGallery, hidden) = files.partition { it.media?.inGallery == true }
    val isAny = files.isNotEmpty()
    var isMoveOpen by remember { mutableStateOf(false) }

    @Composable
    fun Place(text: String, icon: Int, moved: List<DownloadRecord>, toGallery: Boolean) = DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        onClick = {
            isMoveOpen = false
            onMove(moved.map { it.id }, toGallery)
        },
    )

    @Composable
    fun Summary() = Text(
        if (isAny) "${files.size} file · ${formatSize(files.sumOf { it.media?.sizeBytes ?: 0L })}" else "Ketuk yang ingin dipilih",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    @Composable
    fun Buttons() {
        OutlinedButton(onShare, Modifier.heightIn(min = 48.dp), enabled = isAny) { Text("Bagikan") }
        Box {
            OutlinedButton({ isMoveOpen = true }, Modifier.heightIn(min = 48.dp), enabled = isAny) { Text("Pindahkan") }
            DropdownMenu(isMoveOpen && isAny, onDismissRequest = { isMoveOpen = false }) {
                if (hidden.isNotEmpty()) Place("Pindah ke galeri", R.drawable.ic_photo, hidden, toGallery = true)
                if (inGallery.isNotEmpty()) Place("Keluarkan dari galeri", R.drawable.ic_folder_private, inGallery, toGallery = false)
            }
        }
        DestructiveButton("Hapus", onDelete, enabled = isAny)
    }

    if (LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP) {
        Surface {
            Column {
                HorizontalDivider()
                // One line at any text size, so the list keeps its room. The buttons come first, to stay in view.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = LocalBottomBarSpace.current)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Buttons()
                    Summary()
                }
            }
        }
        return
    }
    BottomActions {
        Summary()
        // Wraps when large text needs the room.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { Buttons() }
    }
}

private const val COMPACT_HEIGHT_DP = 480

private val KeysSaver = listSaver<Set<String>, String>({ it.toList() }, { it.toSet() })
