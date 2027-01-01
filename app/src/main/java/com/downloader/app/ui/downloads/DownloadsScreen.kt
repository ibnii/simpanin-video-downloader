package com.downloader.app.ui.downloads

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.WatchHistory
import com.downloader.app.ui.audio.AudioActivity
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SearchField
import com.downloader.app.ui.player.PlayerActivity
import com.downloader.app.ui.report.ReportDialog
import com.downloader.app.ui.report.reportSubject

/** One instance serves Riwayat and Koleksi. Only the visible one collects its events. */
@Composable
fun rememberDownloadsViewModel(container: AppContainer, showMessage: (String) -> Unit): DownloadsViewModel {
    val context = LocalContext.current
    val viewModel: DownloadsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                DownloadsViewModel(
                    repository = container.downloads,
                    present = container.library.records,
                    history = container.library.history,
                    storage = container.storage,
                    appScope = container.scope,
                    onCancel = container.manager::cancel,
                    onRetry = container.manager::retry,
                    onDelete = container.manager::delete,
                    onMove = container.manager::move,
                    onFileMissing = container.library::check,
                )
            }
        },
    )
    val currentShowMessage by rememberUpdatedState(showMessage)

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is DownloadsEvent.Message -> currentShowMessage(event.text)
                is DownloadsEvent.Open -> when (event.media.meta.kind) {
                    MediaKind.VIDEO -> PlayerActivity.open(context, event.media)
                    MediaKind.AUDIO -> AudioActivity.open(context, event.media)
                    MediaKind.IMAGE -> openInOtherApp(context, event.media.uri, event.media.mimeType, currentShowMessage)
                }
                is DownloadsEvent.Share -> shareMediaIntent(
                    context, event.media.uri, event.media.mimeType, event.media.meta.fileName, currentShowMessage,
                )
            }
        }
    }
    return viewModel
}

@Composable
fun DownloadsScreen(
    container: AppContainer,
    onOpenHome: () -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = rememberDownloadsViewModel(container, showMessage)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val history by container.playback.history.collectAsStateWithLifecycle(WatchHistory())
    var reported by rememberSaveable { mutableStateOf<Long?>(null) }
    BackHandler(enabled = state.query != null) { viewModel.search(null) }

    DownloadsContent(
        state = state,
        onSelectPlatform = viewModel::selectPlatform,
        onSearch = viewModel::search,
        onToggleGroup = viewModel::toggleGroup,
        onToggleShowAll = viewModel::toggleShowAllFinished,
        onOpenHome = onOpenHome,
        onOpen = viewModel::openMedia,
        onShare = viewModel::shareMedia,
        onMove = viewModel::move,
        onCancel = viewModel::cancel,
        onRetry = viewModel::retry,
        onRequestDeleteRecord = viewModel::requestDeleteRecord,
        onRequestDeleteGroup = viewModel::requestDeleteGroup,
        onRequestClearSection = viewModel::requestClearSection,
        onDeleteFromHistory = viewModel::deleteFromHistory,
        onReport = { reported = it },
        onConfirmDelete = viewModel::confirmDelete,
        onDismissDelete = viewModel::dismissDeleteDialog,
        modifier = modifier,
        history = history,
    )
    val record = state.feed.items.firstNotNullOfOrNull { it.recordOf(reported) }
    if (record != null) {
        ReportDialog(container, reportSubject(record), { container.failures.read(record.id) }, { reported = null }, showMessage)
    }
}

private fun DownloadListItem.recordOf(id: Long?): DownloadRecord? = when (this) {
    is DownloadListItem.Header -> null
    is DownloadListItem.Group -> episodes.firstOrNull { it.id == id }
    is DownloadListItem.Record -> record.takeIf { it.id == id }
}

@Composable
internal fun DownloadsContent(
    state: DownloadsUiState,
    onSelectPlatform: (Platform?) -> Unit,
    onSearch: (String?) -> Unit,
    onToggleGroup: (String) -> Unit,
    onToggleShowAll: () -> Unit,
    onOpenHome: () -> Unit,
    onOpen: (StoredMedia) -> Unit,
    onShare: (StoredMedia) -> Unit,
    onMove: (Long, Boolean) -> Unit,
    onCancel: (List<Long>) -> Unit,
    onRetry: (List<Long>) -> Unit,
    onRequestDeleteRecord: (DownloadRecord) -> Unit,
    onRequestDeleteGroup: (DownloadListItem.Group) -> Unit,
    onRequestClearSection: (DownloadSection, List<Long>) -> Unit,
    onDeleteFromHistory: (Long) -> Unit,
    onReport: (Long) -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    modifier: Modifier = Modifier,
    history: WatchHistory = WatchHistory(),
) {
    var openEpisodeId by rememberSaveable { mutableStateOf<Long?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle("Riwayat") {
            if (!state.feed.isEmpty) {
                IconButton({ onSearch(if (state.query == null) "" else null) }) {
                    Icon(
                        if (state.query == null) Icons.Default.Search else Icons.Default.Close,
                        contentDescription = if (state.query == null) "Cari di riwayat" else "Tutup pencarian",
                    )
                }
            }
        }
        if (state.query != null) SearchField(state.query, onSearch)

        if (!state.isLoading && state.feed.isEmpty) {
            EmptyState(
                icon = R.drawable.ic_history,
                title = "Belum ada unduhan",
                body = "Unduhan yang berjalan dan selesai akan muncul di sini.",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                actionLabel = "Unduh sesuatu",
                onAction = onOpenHome,
            )
            return@Column
        }

        if (state.feed.availablePlatforms.size > 1) {
            PlatformFilterRow(
                platforms = state.feed.availablePlatforms,
                selected = state.feed.activePlatform,
                onSelect = onSelectPlatform,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        if (!state.isLoading && state.feed.items.isEmpty()) {
            EmptyState(
                icon = R.drawable.ic_history,
                title = "Tidak ditemukan",
                body = "Tidak ada judul yang cocok. Coba kata lain atau pilih platform Semua.",
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarSpace.current),
        ) {
            items(
                items = state.feed.items,
                key = { it.key },
                contentType = { it.contentType },
            ) { item ->
                val rowModifier = Modifier.animateItem()
                when (item) {
                    is DownloadListItem.Header -> {
                        DownloadSectionHeader(
                            section = item.section,
                            summary = state.feed.sections.getValue(item.section),
                            onRetry = onRetry,
                            onClear = { onRequestClearSection(item.section, it) },
                            modifier = rowModifier,
                        )
                    }
                    is DownloadListItem.Group -> {
                        DownloadGroupRow(
                            group = item,
                            watch = history.of(item.platform, item.title),
                            onToggleExpand = { onToggleGroup(item.groupKey) },
                            onOpenEpisode = { openEpisodeId = it },
                            onCancelAll = { onCancel(item.activeIds) },
                            onRetry = onRetry,
                            onDeleteAll = { onRequestDeleteGroup(item) },
                            modifier = rowModifier,
                        )
                    }
                    is DownloadListItem.Record -> {
                        val record = item.record
                        DownloadRecordRow(
                            record = record,
                            isEpisode = false,
                            isMoving = record.id in state.movingIds,
                            onOpen = onOpen,
                            onShare = onShare,
                            onMove = { toGallery -> onMove(record.id, toGallery) },
                            onCancel = { onCancel(listOf(record.id)) },
                            onRetry = { onRetry(listOf(record.id)) },
                            onRequestDelete = { onRequestDeleteRecord(record) },
                            onDeleteFromHistory = { onDeleteFromHistory(record.id) },
                            onReport = { onReport(record.id) },
                            modifier = rowModifier,
                            showDay = true,
                        )
                    }
                }
            }
            if (state.feed.hiddenFinished > 0 || state.showAllFinished && state.query.isNullOrBlank()) {
                item(key = "more", contentType = "more") {
                    TextButton(onToggleShowAll, Modifier.padding(start = 4.dp).heightIn(min = 48.dp).animateItem()) {
                        Text(
                            if (state.feed.hiddenFinished > 0) {
                                "Tampilkan ${state.feed.hiddenFinished} lainnya"
                            } else {
                                "Tampilkan lebih sedikit"
                            },
                        )
                    }
                }
            }
        }
    }

    val openGroup = state.feed.items.firstNotNullOfOrNull { item ->
        (item as? DownloadListItem.Group)?.takeIf { group -> group.episodes.any { it.id == openEpisodeId } }
    }
    val openEpisode = openGroup?.episodes?.firstOrNull { it.id == openEpisodeId }
    if (openGroup != null && openEpisode != null) {
        EpisodeSheet(
            record = openEpisode,
            watch = history.of(openGroup.platform, openGroup.title),
            isMoving = openEpisode.id in state.movingIds,
            onDismiss = { openEpisodeId = null },
            onOpen = onOpen,
            onShare = onShare,
            onMove = { toGallery -> onMove(openEpisode.id, toGallery) },
            onCancel = { onCancel(listOf(openEpisode.id)) },
            onRetry = { onRetry(listOf(openEpisode.id)) },
            onRequestDelete = { onRequestDeleteRecord(openEpisode) },
            onDeleteFromHistory = { onDeleteFromHistory(openEpisode.id) },
            onReport = { onReport(openEpisode.id) },
        )
    }

    state.confirmDelete?.let { confirmation ->
        DeleteConfirmDialog(
            confirmation = confirmation,
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete,
        )
    }
}

internal fun openInOtherApp(
    context: Context,
    uri: String,
    mimeType: String,
    showMessage: (String) -> Unit,
) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(uri), mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(if (mimeType.startsWith("video/")) otherPlayers(context, intent) else intent)
    } catch (_: ActivityNotFoundException) {
        showMessage("Tidak ada aplikasi untuk membuka file ini")
    } catch (_: SecurityException) {
        // The app this file came from does not allow it to be passed on.
        showMessage("File ini tidak bisa dibuka di aplikasi lain")
    }
}

/** Simpanin plays videos from other apps too, and may be the default, so it has to be left out. */
private fun otherPlayers(context: Context, intent: Intent): Intent =
    Intent.createChooser(intent, null)
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, PlayerActivity::class.java)))

internal fun shareMediaIntent(
    context: Context,
    address: String,
    mimeType: String,
    name: String,
    showMessage: (String) -> Unit,
) {
    val uri = Uri.parse(address)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(sendIntent, "Bagikan").apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(chooser)
    } catch (_: ActivityNotFoundException) {
        showMessage("Tidak ada aplikasi untuk membagikan file ini")
    }
}

@Preview(showBackground = true)
@Composable
private fun DownloadsEmptyPreview() {
    MaterialTheme {
        Surface {
            DownloadsContent(
                state = DownloadsUiState(isLoading = false, feed = DownloadsFeed()),
                onSelectPlatform = {},
                onSearch = {},
                onToggleGroup = {},
                onToggleShowAll = {},
                onOpenHome = {},
                onOpen = {},
                onShare = {},
                onMove = { _, _ -> },
                onCancel = {},
                onRetry = {},
                onRequestDeleteRecord = {},
                onRequestDeleteGroup = {},
                onRequestClearSection = { _, _ -> },
                onDeleteFromHistory = {},
                onReport = {},
                onConfirmDelete = {},
                onDismissDelete = {},
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 360, fontScale = 2f)
@Composable
private fun DownloadsPopulatedPreview() {
    val records = listOf(
        previewRecord(1, Platform.YOUTUBE, "Cara membuat kopi susu di rumah", DownloadStatus.RUNNING, 45),
        previewRecord(2, Platform.TIKTOK, "Tutorial masak mie goreng tek-tek", DownloadStatus.QUEUED, null),
        previewRecord(
            id = 3,
            platform = Platform.PINEDRAMA,
            title = "Episode 1",
            status = DownloadStatus.DONE,
            progress = 100,
            folder = "Cinta di Musim Hujan",
            fileName = "Cinta di Musim Hujan - E001",
            media = StoredMedia(
                uri = "content://media/external/video/media/1",
                inGallery = true,
                sizeBytes = 24_500_000L,
                mimeType = "video/mp4",
                meta = MediaMeta(Platform.PINEDRAMA, MediaKind.VIDEO, "Cinta di Musim Hujan", "E001", "mp4"),
            ),
        ),
        previewRecord(
            id = 4,
            platform = Platform.PINEDRAMA,
            title = "Episode 2",
            status = DownloadStatus.RUNNING,
            progress = 60,
            folder = "Cinta di Musim Hujan",
            fileName = "Cinta di Musim Hujan - E002",
        ),
        previewRecord(
            id = 5,
            platform = Platform.PINEDRAMA,
            title = "Episode 3",
            status = DownloadStatus.FAILED,
            progress = null,
            folder = "Cinta di Musim Hujan",
            fileName = "Cinta di Musim Hujan - E003",
            error = DownloadError.NO_INTERNET,
        ),
        previewRecord(
            id = 6,
            platform = Platform.INSTAGRAM,
            title = "Foto liburan di Bandung",
            status = DownloadStatus.DONE,
            progress = 100,
            kind = MediaKind.IMAGE,
            media = StoredMedia(
                uri = "content://media/external/images/media/2",
                inGallery = false,
                sizeBytes = 1_850_000L,
                mimeType = "image/jpeg",
                meta = MediaMeta(Platform.INSTAGRAM, MediaKind.IMAGE, null, "bandung", "jpg"),
            ),
        ),
        previewRecord(
            id = 7,
            platform = Platform.YOUTUBE,
            title = "Resep sambal matah",
            status = DownloadStatus.FAILED,
            progress = null,
            error = DownloadError.NO_INTERNET,
        ),
    )
    MaterialTheme {
        Surface {
            DownloadsContent(
                state = DownloadsUiState(
                    isLoading = false,
                    feed = buildDownloadsFeed(records, null, setOf("Cinta di Musim Hujan")),
                ),
                onSelectPlatform = {},
                onSearch = {},
                onToggleGroup = {},
                onToggleShowAll = {},
                onOpenHome = {},
                onOpen = {},
                onShare = {},
                onMove = { _, _ -> },
                onCancel = {},
                onRetry = {},
                onRequestDeleteRecord = {},
                onRequestDeleteGroup = {},
                onRequestClearSection = { _, _ -> },
                onDeleteFromHistory = {},
                onReport = {},
                onConfirmDelete = {},
                onDismissDelete = {},
            )
        }
    }
}

private fun previewRecord(
    id: Long,
    platform: Platform,
    title: String,
    status: DownloadStatus,
    progress: Int?,
    kind: MediaKind = MediaKind.VIDEO,
    folder: String? = null,
    fileName: String = title,
    error: DownloadError? = null,
    media: StoredMedia? = null,
): DownloadRecord = DownloadRecord(
    id = id,
    spec = DownloadSpec(
        platform = platform,
        sourceUrl = "https://example.com/$id",
        selector = "default",
        kind = kind,
        title = title,
        folder = folder,
        fileName = fileName,
        thumbnailUrl = null,
        toGallery = true,
    ),
    status = status,
    progress = progress,
    error = error,
    media = media,
    createdAt = id * 1_000L,
)
