package com.downloader.app.ui.collection

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SearchField
import com.downloader.app.ui.common.VideoBadge
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.common.label
import com.downloader.app.ui.downloads.DeleteConfirmDialog
import com.downloader.app.ui.downloads.DownloadRecordRow
import com.downloader.app.ui.downloads.DownloadsViewModel
import com.downloader.app.ui.downloads.RecordActions
import com.downloader.app.ui.downloads.episodeLabel
import com.downloader.app.ui.downloads.rememberDownloadsViewModel
import com.downloader.app.ui.player.episodeToContinue

/** Finished downloads by platform. Shares its view model, and so its file actions, with Riwayat. */
@Composable
fun CollectionScreen(
    container: AppContainer,
    platform: Platform?,
    onPlatformChange: (Platform?) -> Unit,
    onOpenHome: () -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = rememberDownloadsViewModel(container, showMessage)
    val loaded by viewModel.collection.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lastEpisodes by container.playback.lastEpisodes.collectAsStateWithLifecycle(emptyMap())
    CollectionContent(
        collections = loaded ?: return,
        platform = platform,
        movingIds = state.movingIds,
        actions = viewModel.collectionActions(),
        onPlatformChange = onPlatformChange,
        onOpenHome = onOpenHome,
        modifier = modifier,
        lastEpisodes = lastEpisodes,
    )
    state.confirmDelete?.let {
        DeleteConfirmDialog(it, onConfirm = viewModel::confirmDelete, onDismiss = viewModel::dismissDeleteDialog)
    }
}

internal class CollectionActions(
    val open: (StoredMedia) -> Unit,
    val share: (StoredMedia) -> Unit,
    val move: (Long, Boolean) -> Unit,
    val delete: (DownloadRecord) -> Unit,
    val deleteDrama: (CollectionEntry.Drama) -> Unit,
)

private fun DownloadsViewModel.collectionActions() = CollectionActions(
    open = ::openMedia,
    share = ::shareMedia,
    move = ::move,
    delete = ::requestDeleteRecord,
    deleteDrama = { requestDeleteEpisodes(it.title, it.episodes) },
)

@Composable
internal fun CollectionContent(
    collections: List<PlatformCollection>,
    platform: Platform?,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onPlatformChange: (Platform?) -> Unit,
    onOpenHome: () -> Unit,
    modifier: Modifier = Modifier,
    /** Drama title to the episode it was left at. */
    lastEpisodes: Map<String, Int> = emptyMap(),
) {
    var dramaKey by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    // Learned from the pictures, because the shape of a file is not stored.
    val ratios = remember { mutableStateMapOf<String, Float>() }
    // Keeps the scroll position and filter of a screen while a drama opened from it is showing.
    val levels = rememberSaveableStateHolder()

    // Either disappears once its last file is deleted.
    val open = collections.firstOrNull { it.platform == platform }
    val drama = collections.firstNotNullOfOrNull { collection ->
        collection.entries.firstOrNull { it is CollectionEntry.Drama && it.key == dramaKey } as? CollectionEntry.Drama
    }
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

    levels.SaveableStateProvider(drama?.key ?: open?.platform?.name ?: OVERVIEW) {
        when {
            drama != null -> DramaContent(drama, lastEpisodes[drama.folder], movingIds, actions, back, modifier)
            open != null -> PlatformContent(open, ratios, movingIds, actions, openEntry, back, modifier)
            else -> OverviewContent(
                collections = collections,
                query = query,
                ratios = ratios,
                movingIds = movingIds,
                actions = actions,
                onSearch = { query = it },
                onOpenPlatform = onPlatformChange,
                onOpenEntry = openEntry,
                onOpenHome = onOpenHome,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun OverviewContent(
    collections: List<PlatformCollection>,
    query: String?,
    ratios: MutableMap<String, Float>,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onSearch: (String?) -> Unit,
    onOpenPlatform: (Platform) -> Unit,
    onOpenEntry: (CollectionEntry) -> Unit,
    onOpenHome: () -> Unit,
    modifier: Modifier,
) {
    val shelves = rememberLazyListState()
    Column(modifier.fillMaxSize()) {
        ScreenTitle("Koleksi") {
            if (collections.isNotEmpty()) {
                IconButton({ onSearch(if (query == null) "" else null) }) {
                    Icon(
                        if (query == null) Icons.Default.Search else Icons.Default.Close,
                        contentDescription = if (query == null) "Cari di koleksi" else "Tutup pencarian",
                    )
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
        if (query != null) SearchField(query, onSearch)
        if (query.isNullOrBlank()) {
            LazyColumn(state = shelves, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarSpace.current)) {
                items(collections, key = { it.platform.name }) {
                    PlatformShelf(it, ratios, onOpenAll = { onOpenPlatform(it.platform) }, onOpenEntry = onOpenEntry)
                }
            }
        } else {
            SearchResults(searchCollection(collections, query), movingIds, actions, onOpenEntry, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SearchResults(
    entries: List<CollectionEntry>,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onOpenEntry: (CollectionEntry) -> Unit,
    modifier: Modifier,
) {
    if (entries.isEmpty()) {
        EmptyState(
            icon = R.drawable.ic_collection,
            title = "Tidak ditemukan",
            body = "Tidak ada judul atau platform yang cocok. Coba kata lain.",
            modifier = modifier.fillMaxWidth(),
        )
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarSpace.current)) {
        items(entries, key = { it.key }) { entry ->
            when (entry) {
                is CollectionEntry.Drama -> DramaRow(entry, { onOpenEntry(entry) }) { actions.deleteDrama(entry) }
                is CollectionEntry.File -> FileRow(entry.record, isEpisode = false, movingIds, actions)
            }
        }
    }
}

@Composable
private fun PlatformShelf(
    collection: PlatformCollection,
    ratios: MutableMap<String, Float>,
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
    ratios: MutableMap<String, Float>,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onOpenEntry: (CollectionEntry) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    var chosenKind by rememberSaveable { mutableStateOf<MediaKind?>(null) }
    val kind = chosenKind?.takeIf { it in collection.kinds }
    Column(modifier.fillMaxSize()) {
        BackTitle(collection.platform.label, onBack)
        Text(
            collection.summary(),
            Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (collection.kinds.size > 1) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChoiceChip("Semua", selected = kind == null, onClick = { chosenKind = null })
                collection.kinds.forEach { ChoiceChip(it.label(), selected = kind == it, onClick = { chosenKind = it }) }
            }
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp + LocalBottomBarSpace.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
        ) {
            items(collection.entries.filter { kind == null || it.kind == kind }, key = { it.key }) { entry ->
                EntryTile(entry, ratios, onClick = { onOpenEntry(entry) }) {
                    when (entry) {
                        is CollectionEntry.Drama -> DramaMenu { actions.deleteDrama(entry) }
                        is CollectionEntry.File -> FileActions(entry.record, entry.record.id in movingIds, actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryTile(
    entry: CollectionEntry,
    ratios: MutableMap<String, Float>,
    onClick: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = entry.openLabel, onClick = onClick),
    ) {
        EntryPicture(entry, ratios, Modifier.fillMaxWidth().aspectRatio(entry.aspectRatio(ratios)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(entry.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    formatSize(entry.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            menu()
        }
    }
}

/** Picture of an entry, marked with what it is and whether it goes away with the app. */
@Composable
private fun EntryPicture(entry: CollectionEntry, ratios: MutableMap<String, Float>, modifier: Modifier) {
    Box(modifier.clip(MaterialTheme.shapes.small)) {
        MediaThumbnail(entry.thumbnail, entry.kind, Modifier.fillMaxSize(), onAspectRatio = { ratios[entry.key] = it })
        val corner = Modifier.align(Alignment.BottomStart).padding(6.dp)
        when {
            entry is CollectionEntry.Drama -> Text(
                "${entry.episodes.size} episode",
                corner.background(Color.Black.copy(alpha = 0.7f), CircleShape).padding(horizontal = 8.dp, vertical = 3.dp),
                color = Color.White,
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
private fun CollectionEntry.aspectRatio(known: Map<String, Float>): Float = when {
    this is CollectionEntry.Drama -> 3f / 4f
    kind == MediaKind.AUDIO -> 1f
    else -> (known[key] ?: if (platform == Platform.YOUTUBE) WIDEST else TALLEST).coerceIn(TALLEST, WIDEST)
}

@Composable
private fun DramaRow(drama: CollectionEntry.Drama, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = drama.openLabel, onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(drama.thumbnail, drama.kind, Modifier.size(56.dp).clip(MaterialTheme.shapes.small))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(drama.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${drama.platform.label} · ${drama.detail()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DramaMenu(onDelete)
    }
}

private fun CollectionEntry.Drama.detail() = "${episodes.size} episode · ${formatSize(sizeBytes)}"

@Composable
private fun DramaMenu(onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton({ expanded = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu drama") }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Hapus semua episode") },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun FileActions(record: DownloadRecord, isMoving: Boolean, actions: CollectionActions) {
    RecordActions(
        record = record,
        isMoving = isMoving,
        onShare = actions.share,
        onMove = { actions.move(record.id, it) },
        onCancel = {},
        onRetry = {},
        onRequestDelete = { actions.delete(record) },
        onDeleteFromHistory = {},
    )
}

@Composable
private fun FileRow(record: DownloadRecord, isEpisode: Boolean, movingIds: Set<Long>, actions: CollectionActions) {
    DownloadRecordRow(
        record = record,
        isEpisode = isEpisode,
        isMoving = record.id in movingIds,
        onOpen = actions.open,
        onShare = actions.share,
        onMove = { actions.move(record.id, it) },
        onCancel = {},
        onRetry = {},
        onRequestDelete = { actions.delete(record) },
        onDeleteFromHistory = {},
    )
}

@Composable
private fun DramaContent(
    drama: CollectionEntry.Drama,
    lastEpisode: Int?,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier.fillMaxSize()) {
        BackTitle(drama.title, onBack) { DramaMenu { actions.deleteDrama(drama) } }
        Text(
            drama.detail(),
            Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        episodeToContinue(drama.episodes, lastEpisode)?.let { record ->
            Button(
                { record.media?.let(actions.open) },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).heightIn(min = 48.dp),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text(
                    "${if (lastEpisode == null) "Putar" else "Lanjutkan"} ${episodeLabel(record.spec)}",
                    Modifier.padding(start = 8.dp),
                )
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarSpace.current)) {
            items(drama.episodes, key = { it.id }) { FileRow(it, isEpisode = true, movingIds, actions) }
        }
    }
}

private const val OVERVIEW = "overview"
private const val TALLEST = 9f / 16f
private const val WIDEST = 16f / 9f
private val SHELF_HEIGHT = 168.dp
