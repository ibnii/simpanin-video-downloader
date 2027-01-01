package com.downloader.app.ui.collection

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.WatchHistory
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SearchField
import com.downloader.app.ui.common.SectionTitle
import com.downloader.app.ui.common.VideoBadge
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.common.label
import com.downloader.app.ui.downloads.DeleteConfirmDialog
import com.downloader.app.ui.downloads.DeleteMenuItem
import com.downloader.app.ui.downloads.DeleteScope
import com.downloader.app.ui.downloads.DownloadRecordRow
import com.downloader.app.ui.downloads.DownloadsViewModel
import com.downloader.app.ui.downloads.RecordActions
import com.downloader.app.ui.downloads.SelectMenuItem
import com.downloader.app.ui.downloads.SelectionMark
import com.downloader.app.ui.downloads.dayLabel
import com.downloader.app.ui.downloads.episodeLabel
import com.downloader.app.ui.downloads.openOrSelect
import com.downloader.app.ui.downloads.rememberDownloadsViewModel

/**
 * Finished downloads by platform. Starts on the page of the drama with the key [openDrama], if it is there. While files
 * are being selected [onFocusChange] holds true. Shares its view model, and so its file actions, with Riwayat.
 */
@Composable
fun CollectionScreen(
    container: AppContainer,
    platform: Platform?,
    openDrama: String?,
    onPlatformChange: (Platform?) -> Unit,
    onOpenHome: () -> Unit,
    onOpenLink: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = rememberDownloadsViewModel(container, showMessage)
    val loaded by viewModel.collection.collectAsStateWithLifecycle()
    val movingIds by viewModel.movingIds.collectAsStateWithLifecycle()
    val deleteConfirmation by viewModel.deleteConfirmation.collectAsStateWithLifecycle()
    val history by container.playback.history.collectAsStateWithLifecycle(WatchHistory())
    val progress by container.playback.progress.collectAsStateWithLifecycle(emptyMap())
    val actions = remember(viewModel, onOpenLink) { viewModel.collectionActions(onOpenLink) }
    val watch = remember(history, progress) { WatchState(history, progress) }
    CollectionContent(
        collections = loaded ?: return,
        platform = platform,
        movingIds = movingIds,
        actions = actions,
        onPlatformChange = onPlatformChange,
        onOpenHome = onOpenHome,
        onFocusChange = onFocusChange,
        modifier = modifier,
        openDrama = openDrama,
        watch = watch,
        ratios = viewModel.ratios,
    )
    deleteConfirmation?.let {
        DeleteConfirmDialog(it, onConfirm = viewModel::confirmDelete, onDismiss = viewModel::dismissDeleteDialog)
    }
}

internal class CollectionActions(
    val open: (StoredMedia) -> Unit,
    val share: (StoredMedia) -> Unit,
    val shareAll: (List<StoredMedia>) -> Unit,
    val move: (Long, Boolean) -> Unit,
    val moveAll: (List<Long>, Boolean) -> Unit,
    val delete: (DownloadRecord) -> Unit,
    val deleteDrama: (CollectionEntry.Drama) -> Unit,
    val deleteWatched: (CollectionEntry.Drama, List<DownloadRecord>) -> Unit,
    val deleteChosen: (CollectionEntry.Drama, List<DownloadRecord>) -> Unit,
    /** With how many whole dramas are among them, and how many episodes stay because they are being moved. */
    val deleteFiles: (files: List<DownloadRecord>, dramas: Int, moving: Int) -> Unit,
    /** Reads a link again to choose more from it. */
    val openLink: (String) -> Unit,
)

private fun DownloadsViewModel.collectionActions(onOpenLink: (String) -> Unit) = CollectionActions(
    open = ::openMedia,
    share = ::shareMedia,
    shareAll = ::shareAll,
    move = ::move,
    moveAll = ::moveAll,
    delete = ::requestDeleteRecord,
    deleteDrama = { requestDeleteEpisodes(it.title, it.episodes) },
    deleteWatched = { drama, watched -> requestDeleteEpisodes(drama.title, watched, DeleteScope.WATCHED) },
    deleteChosen = { drama, chosen -> requestDeleteEpisodes(drama.title, chosen, DeleteScope.CHOSEN) },
    deleteFiles = ::requestDeleteFiles,
    openLink = onOpenLink,
)

@Composable
private fun ForgetWhenGone(isOpen: Boolean, forget: () -> Unit) {
    var wasOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isOpen) {
        if (wasOpen && !isOpen) forget()
        wasOpen = isOpen
    }
}

/** Reaches up behind the status bar, where the poster of a drama is drawn. */
@Composable
internal fun CollectionContent(
    collections: List<PlatformCollection>,
    platform: Platform?,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onPlatformChange: (Platform?) -> Unit,
    onOpenHome: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    openDrama: String? = null,
    watch: WatchState = WatchState(),
    ratios: PictureRatios = remember { PictureRatios() },
) {
    var dramaKey by rememberSaveable { mutableStateOf(openDrama) }
    var sort by rememberSaveable { mutableStateOf(CollectionSort.NEWEST) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    // Keeps the scroll position and filter of a screen while a drama opened from it is showing.
    val levels = rememberSaveableStateHolder()

    // Either disappears once its last file is deleted.
    val open = collections.firstOrNull { it.platform == platform }
    val drama = collections.firstNotNullOfOrNull { collection ->
        collection.entries.firstOrNull { it is CollectionEntry.Drama && it.key == dramaKey } as? CollectionEntry.Drama
    }
    // Otherwise the page would open by itself once something new is downloaded for it.
    ForgetWhenGone(drama != null) { dramaKey = null }
    ForgetWhenGone(open != null) { onPlatformChange(null) }
    val openEntry: (CollectionEntry) -> Unit = { entry ->
        when (entry) {
            is CollectionEntry.Drama -> dramaKey = entry.key
            is CollectionEntry.File -> entry.record.media?.let(actions.open)
        }
    }
    val back = {
        when {
            drama != null -> {
                levels.removeState(drama.key)
                dramaKey = null
            }
            open != null -> {
                levels.removeState(open.platform.name)
                onPlatformChange(null)
            }
            else -> query = null
        }
    }
    BackHandler(enabled = drama != null || open != null || query != null, onBack = back)

    val belowStatusBar = modifier.statusBarsPadding()
    levels.SaveableStateProvider(drama?.key ?: open?.platform?.name ?: OVERVIEW) {
        when {
            drama != null -> DramaContent(drama, watch, movingIds, actions, back, onFocusChange, modifier)
            open != null -> PlatformContent(
                open, ratios, movingIds, sort, actions, { sort = it }, openEntry, back, onFocusChange, belowStatusBar,
            )
            else -> OverviewContent(
                collections = collections,
                query = query,
                history = watch.history,
                ratios = ratios,
                movingIds = movingIds,
                actions = actions,
                onSearch = { query = it },
                onOpenPlatform = onPlatformChange,
                onOpenEntry = openEntry,
                onOpenHome = onOpenHome,
                onFocusChange = onFocusChange,
                modifier = belowStatusBar,
            )
        }
    }
}

@Composable
private fun OverviewContent(
    collections: List<PlatformCollection>,
    query: String?,
    history: WatchHistory,
    ratios: PictureRatios,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onSearch: (String?) -> Unit,
    onOpenPlatform: (Platform) -> Unit,
    onOpenEntry: (CollectionEntry) -> Unit,
    onOpenHome: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val shelves = rememberLazyListState()
    val found = remember(collections, query) { if (query.isNullOrBlank()) emptyList() else searchCollection(collections, query) }
    val selection = rememberEntrySelection(found, movingIds, onFocusChange)
    Column(modifier.fillMaxSize()) {
        if (selection.isOn) {
            EntrySelectionBar(selection)
        } else {
            ScreenTitle("Koleksi") {
                if (found.isNotEmpty()) TextButton(selection::start) { Text("Pilih") }
                if (collections.isNotEmpty()) {
                    SearchButton(isOpen = query != null, "Cari di koleksi") { onSearch(if (query == null) "" else null) }
                }
            }
        }
        if (collections.isEmpty()) {
            EmptyState(
                icon = R.drawable.ic_collection,
                title = "Koleksi masih kosong",
                body = "Unduhan yang selesai akan terkumpul di sini per platform.",
                modifier = Modifier.fillMaxWidth().weight(1f),
                actionLabel = "Unduh sesuatu",
                onAction = onOpenHome,
            )
            return@Column
        }
        if (query != null) KeptSearchField(query, isShown = !selection.isOn, onSearch)
        if (query.isNullOrBlank()) {
            val toContinue = remember(collections, history) { dramasToContinue(collections, history) }
            LazyColumn(state = shelves, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarSpace.current)) {
                item(key = "continue", contentType = "continue") {
                    // Holds its place while it is empty. A shelf that is added later would stay hidden above the first one.
                    if (toContinue.isEmpty()) Spacer(Modifier.height(1.dp)) else ContinueShelf(toContinue, actions.open)
                }
                items(collections, key = { it.platform.name }) {
                    PlatformShelf(it, ratios, onOpenAll = { onOpenPlatform(it.platform) }, onOpenEntry = onOpenEntry)
                }
            }
        } else {
            SearchResults(found, selection, movingIds, actions, onOpenEntry, Modifier.weight(1f))
            if (selection.isOn) EntrySelectionActions(selection, actions)
        }
    }
}

@Composable
private fun SearchButton(isOpen: Boolean, label: String, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            if (isOpen) Icons.Default.Close else Icons.Default.Search,
            contentDescription = if (isOpen) "Tutup pencarian" else label,
        )
    }
}

/**
 * Makes room while files are being selected. Its state is kept meanwhile: a new field would take the focus and bring the
 * keyboard back.
 */
@Composable
private fun KeptSearchField(query: String, isShown: Boolean, onSearch: (String) -> Unit) {
    val kept = rememberSaveableStateHolder()
    if (isShown) kept.SaveableStateProvider("search") { SearchField(query, onSearch) }
}

/** Dramas the user is in the middle of. Pressing one plays it right away. */
@Composable
private fun ContinueShelf(entries: List<ContinueEntry>, onPlay: (StoredMedia) -> Unit) {
    Column(Modifier.padding(bottom = 16.dp)) {
        SectionTitle("Lanjutkan menonton")
        // The drama watched last moves to the front, and the row has to go back there with it.
        val row = key(entries.first().drama.key) { rememberLazyListState() }
        LazyRow(
            state = row,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(entries, key = { it.drama.key }) { (drama, episode) ->
                Column(
                    Modifier
                        .width(SHELF_HEIGHT * DRAMA_RATIO)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button, onClickLabel = "Lanjutkan") { episode.media?.let(onPlay) },
                ) {
                    MediaThumbnail(
                        drama.thumbnail,
                        drama.kind,
                        Modifier.fillMaxWidth().height(SHELF_HEIGHT).clip(MaterialTheme.shapes.small),
                        fallback = drama.frame,
                    )
                    Text(
                        drama.title,
                        Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        episodeLabel(episode.spec),
                        Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun NothingFound(body: String, modifier: Modifier) =
    EmptyState(icon = R.drawable.ic_collection, title = "Tidak ditemukan", body = body, modifier = modifier.fillMaxWidth())

@Composable
private fun SearchResults(
    entries: List<CollectionEntry>,
    selection: EntrySelection,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onOpenEntry: (CollectionEntry) -> Unit,
    modifier: Modifier,
) {
    if (entries.isEmpty()) {
        NothingFound("Tidak ada judul atau platform yang cocok. Coba kata lain.", modifier)
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarSpace.current)) {
        items(entries, key = { it.key }, contentType = { it::class }) { entry ->
            when (entry) {
                is CollectionEntry.Drama -> DramaRow(
                    drama = entry,
                    isSelected = selection.isSelected(entry),
                    canSelect = selection.canSelect(entry),
                    onSelect = { selection.toggle(entry) },
                    onOpen = { onOpenEntry(entry) },
                    onDelete = { actions.deleteDrama(entry) },
                )
                is CollectionEntry.File -> FileRow(
                    entry.record, movingIds, actions, selection.isSelected(entry), onSelect = { selection.toggle(entry) },
                )
            }
        }
    }
}

@Composable
private fun PlatformShelf(
    collection: PlatformCollection,
    ratios: PictureRatios,
    onOpenAll: () -> Unit,
    onOpenEntry: (CollectionEntry) -> Unit,
) {
    Column(Modifier.padding(bottom = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Buka semua ${collection.platform.label}", onClick = onOpenAll)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    collection.platform.label,
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    collection.summary(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(collection.entries, key = { it.key }) { entry ->
                Column(
                    Modifier
                        .width(SHELF_HEIGHT * entry.aspectRatio(ratios))
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button, onClickLabel = entry.openLabel) { onOpenEntry(entry) },
                ) {
                    EntryPicture(entry, ratios, Modifier.fillMaxWidth().height(SHELF_HEIGHT))
                    Text(
                        entry.title,
                        Modifier.padding(top = 6.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlatformContent(
    collection: PlatformCollection,
    ratios: PictureRatios,
    movingIds: Set<Long>,
    sort: CollectionSort,
    actions: CollectionActions,
    onSort: (CollectionSort) -> Unit,
    onOpenEntry: (CollectionEntry) -> Unit,
    onBack: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier,
) {
    var chosenKind by rememberSaveable { mutableStateOf<MediaKind?>(null) }
    val kind = chosenKind?.takeIf { it in collection.kinds }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val entries = remember(collection, kind, query, sort) {
        collection.entries
            .filter { (kind == null || it.kind == kind) && matchesWords(it.title, query.orEmpty()) }
            .inOrder(sort)
    }
    val grid = rememberLazyStaggeredGridState()
    BackHandler(query != null) { query = null }
    val selection = rememberEntrySelection(entries, movingIds, onFocusChange)
    Column(modifier.fillMaxSize()) {
        if (selection.isOn) {
            EntrySelectionBar(selection)
        } else {
            BackTitle(collection.platform.label, onBack) {
                if (entries.isNotEmpty()) TextButton(selection::start) { Text("Pilih") }
                SearchButton(isOpen = query != null, "Cari di ${collection.platform.label}") { query = if (query == null) "" else null }
            }
            // The button moves below the summary when large text needs the room.
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    collection.summary(),
                    Modifier.align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SortMenu(sort) {
                    onSort(it)
                    // Otherwise the grid follows the entry that was at the top to its new place.
                    grid.requestScrollToItem(0)
                }
            }
        }
        query?.let { text -> KeptSearchField(text, isShown = !selection.isOn) { query = it } }
        if (collection.kinds.size > 1 && !selection.isOn) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChoiceChip("Semua", selected = kind == null, onClick = { chosenKind = null })
                collection.kinds.forEach { ChoiceChip(it.label(), selected = kind == it, onClick = { chosenKind = it }) }
            }
        }
        if (entries.isEmpty()) {
            NothingFound("Tidak ada judul yang cocok. Coba kata lain.", Modifier.weight(1f))
            return@Column
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(150.dp),
            modifier = Modifier.weight(1f),
            state = grid,
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp + LocalBottomBarSpace.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
        ) {
            items(entries, key = { it.key }) { entry ->
                val select = { selection.toggle(entry) }
                EntryTile(
                    entry = entry,
                    ratios = ratios,
                    isSelected = selection.isSelected(entry),
                    canSelect = selection.canSelect(entry),
                    onSelect = select,
                    onClick = { onOpenEntry(entry) },
                ) {
                    when (entry) {
                        is CollectionEntry.Drama -> DramaMenu(entry.title, select.takeIf { selection.canSelect(entry) }) {
                            actions.deleteDrama(entry)
                        }
                        is CollectionEntry.File ->
                            FileActions(entry.record, entry.record.id in movingIds, actions, onSelect = select)
                    }
                }
            }
        }
        if (selection.isOn) EntrySelectionActions(selection, actions)
    }
}

@Composable
private fun SortMenu(sort: CollectionSort, onSort: (CollectionSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton({ expanded = true }) {
            Text("Urutkan: ${sort.label}")
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, Modifier.padding(start = 4.dp).size(20.dp))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            CollectionSort.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label) },
                    trailingIcon = { if (choice == sort) Icon(Icons.Default.Check, contentDescription = "Dipilih") },
                    onClick = {
                        expanded = false
                        onSort(choice)
                    },
                )
            }
        }
    }
}

@Composable
private fun EntryTile(
    entry: CollectionEntry,
    ratios: PictureRatios,
    /** Null while nothing is being selected. */
    isSelected: Boolean?,
    canSelect: Boolean,
    onSelect: () -> Unit,
    onClick: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.small
    Column(
        Modifier
            .clip(shape)
            .then(if (isSelected == true) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .openOrSelect(entry.openLabel, isSelected, canSelect, onSelect, onClick),
    ) {
        EntryPicture(entry, ratios, Modifier.fillMaxWidth().aspectRatio(entry.aspectRatio(ratios)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = if (isSelected == true) 8.dp else 0.dp).padding(vertical = 6.dp)) {
                Text(entry.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${formatSize(entry.sizeBytes)} · ${dayLabel(entry.newestAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isSelected == null) menu() else SelectionMark(isSelected, canSelect)
        }
    }
}

/** Picture of an entry, marked with what it is and whether it goes away with the app. */
@Composable
private fun EntryPicture(entry: CollectionEntry, ratios: PictureRatios, modifier: Modifier) {
    Box(modifier.clip(MaterialTheme.shapes.small)) {
        MediaThumbnail(
            entry.thumbnail,
            entry.kind,
            Modifier.fillMaxSize(),
            fallback = entry.frame,
            onAspectRatio = { ratios.of(entry.key).value = it },
        )
        val corner = Modifier.align(Alignment.BottomStart).padding(6.dp)
        when {
            entry is CollectionEntry.Drama -> Text(
                "${entry.episodes.size} episode",
                corner.background(Color.Black.copy(alpha = 0.7f), CircleShape).padding(horizontal = 8.dp, vertical = 3.dp),
                color = Color.White,
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
                maxLines = 1,
                style = MaterialTheme.typography.labelMedium,
            )
            entry.kind == MediaKind.VIDEO -> VideoBadge(corner)
        }
        if (entry.isPrivate) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .background(Color.Black.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Lock, contentDescription = "Pribadi", Modifier.size(14.dp), tint = Color.White)
            }
        }
    }
}

private val CollectionEntry.openLabel: String
    get() = if (this is CollectionEntry.Drama) "Buka daftar episode" else "Buka file"

/** Width over height. Until the picture of a file has loaded this is the usual shape on its platform. */
private fun CollectionEntry.aspectRatio(known: PictureRatios): Float = when {
    this is CollectionEntry.Drama -> DRAMA_RATIO
    kind == MediaKind.AUDIO -> 1f
    else -> (known.of(key).value ?: if (platform == Platform.YOUTUBE) WIDEST else TALLEST).coerceIn(TALLEST, WIDEST)
}

@Composable
private fun DramaRow(
    drama: CollectionEntry.Drama,
    /** Null while nothing is being selected. */
    isSelected: Boolean?,
    canSelect: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .openOrSelect(drama.openLabel, isSelected, canSelect, onSelect, onOpen)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(drama.thumbnail, drama.kind, Modifier.size(56.dp).clip(MaterialTheme.shapes.small), fallback = drama.frame)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(drama.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${drama.platform.label} · ${drama.detail()} · ${dayLabel(drama.newestAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isSelected == null) {
            DramaMenu(drama.title, onSelect.takeIf { canSelect }, onDelete)
        } else {
            SelectionMark(isSelected, canSelect)
        }
    }
}

internal fun CollectionEntry.Drama.detail() = "${episodes.size} episode · ${formatSize(sizeBytes)}"

@Composable
private fun DramaMenu(title: String, onSelect: (() -> Unit)?, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton({ expanded = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu $title") }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            if (onSelect != null) {
                SelectMenuItem {
                    expanded = false
                    onSelect()
                }
            }
            DeleteMenuItem("Hapus semua episode") {
                expanded = false
                onDelete()
            }
        }
    }
}

@Composable
internal fun FileActions(
    record: DownloadRecord,
    isMoving: Boolean,
    actions: CollectionActions,
    name: String = record.spec.title,
    onSelect: (() -> Unit)? = null,
) {
    RecordActions(
        record = record,
        isMoving = isMoving,
        onShare = actions.share,
        onMove = { actions.move(record.id, it) },
        onCancel = {},
        onRetry = {},
        onRequestDelete = { actions.delete(record) },
        onDeleteFromHistory = {},
        onReport = {},
        name = name,
        onSelect = onSelect,
    )
}

@Composable
private fun FileRow(
    record: DownloadRecord,
    movingIds: Set<Long>,
    actions: CollectionActions,
    isSelected: Boolean?,
    onSelect: () -> Unit,
) {
    DownloadRecordRow(
        record = record,
        isEpisode = false,
        isMoving = record.id in movingIds,
        onOpen = actions.open,
        onShare = actions.share,
        onMove = { actions.move(record.id, it) },
        onCancel = {},
        onRetry = {},
        onRequestDelete = { actions.delete(record) },
        onDeleteFromHistory = {},
        onReport = {},
        showDay = true,
        isSelected = isSelected,
        onSelect = onSelect,
    )
}

private const val OVERVIEW = "overview"
private const val DRAMA_RATIO = 3f / 4f
private const val TALLEST = 9f / 16f
private const val WIDEST = 16f / 9f
private val SHELF_HEIGHT = 168.dp
