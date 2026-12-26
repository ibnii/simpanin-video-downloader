package com.downloader.app.ui.downloads

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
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
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SectionTitle

/** One instance serves Riwayat and Koleksi. Only the visible one collects its events. */
@Composable
fun rememberDownloadsViewModel(container: AppContainer, showMessage: (String) -> Unit): DownloadsViewModel {
    val context = LocalContext.current
    val viewModel: DownloadsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                DownloadsViewModel(
                    repository = container.downloads,
                    storage = container.storage,
                    appScope = container.scope,
                    onCancel = container.manager::cancel,
                    onRetry = container.manager::retry,
                    onDelete = container.manager::delete,
                    onMove = container.manager::move,
                )
            }
        },
    )
    val currentShowMessage by rememberUpdatedState(showMessage)

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is DownloadsEvent.Message -> currentShowMessage(event.text)
                is DownloadsEvent.Open -> openMediaIntent(context, event.media, currentShowMessage)
                is DownloadsEvent.Share -> shareMediaIntent(context, event.media, currentShowMessage)
            }
        }
    }
    return viewModel
}

@Composable
fun DownloadsScreen(
    container: AppContainer,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = rememberDownloadsViewModel(container, showMessage)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = state.query != null) { viewModel.search(null) }

    DownloadsContent(
        state = state,
        onSelectPlatform = viewModel::selectPlatform,
        onSearch = viewModel::search,
        onToggleGroup = viewModel::toggleGroup,
        onOpen = viewModel::openMedia,
        onShare = viewModel::shareMedia,
        onMove = viewModel::move,
        onCancel = viewModel::cancel,
        onRetry = viewModel::retry,
        onRequestDeleteRecord = viewModel::requestDeleteRecord,
        onRequestDeleteGroup = viewModel::requestDeleteGroup,
        onDeleteFromHistory = viewModel::deleteFromHistory,
        onConfirmDelete = viewModel::confirmDelete,
        onDismissDelete = viewModel::dismissDeleteDialog,
        modifier = modifier,
    )
}

@Composable
private fun DownloadsContent(
    state: DownloadsUiState,
    onSelectPlatform: (Platform?) -> Unit,
    onSearch: (String?) -> Unit,
    onToggleGroup: (String) -> Unit,
    onOpen: (StoredMedia) -> Unit,
    onShare: (StoredMedia) -> Unit,
    onMove: (Long, Boolean) -> Unit,
    onCancel: (List<Long>) -> Unit,
    onRetry: (List<Long>) -> Unit,
    onRequestDeleteRecord: (DownloadRecord) -> Unit,
    onRequestDeleteGroup: (DownloadListItem.Group) -> Unit,
    onDeleteFromHistory: (Long) -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                when (item) {
                    is DownloadListItem.Header -> {
                        SectionTitle(item.section.title)
                    }
                    is DownloadListItem.Group -> {
                        DownloadGroupRow(
                            group = item,
                            onToggleExpand = { onToggleGroup(item.groupKey) },
                            onCancelAll = { onCancel(item.activeIds) },
                            onRetryFailed = { onRetry(item.failedIds) },
                            onDeleteAll = { onRequestDeleteGroup(item) },
                        )
                    }
                    is DownloadListItem.Record -> {
                        val record = item.record
                        DownloadRecordRow(
                            record = record,
                            isEpisode = item.isEpisode,
                            isMoving = record.id in state.movingIds,
                            onOpen = onOpen,
                            onShare = onShare,
                            onMove = { toGallery -> onMove(record.id, toGallery) },
                            onCancel = { onCancel(listOf(record.id)) },
                            onRetry = { onRetry(listOf(record.id)) },
                            onRequestDelete = { onRequestDeleteRecord(record) },
                            onDeleteFromHistory = { onDeleteFromHistory(record.id) },
                        )
                    }
                }
            }
        }
    }

    state.confirmDelete?.let { confirmation ->
        DeleteConfirmDialog(
            confirmation = confirmation,
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete,
        )
    }
}

@Composable
private fun SearchField(query: String, onSearch: (String?) -> Unit) {
    // The view model answers through a flow, too late for a text field that is being typed in.
    var text by rememberSaveable { mutableStateOf(query) }
    val focus = remember { FocusRequester() }
    val colors = LocalAppColors.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onSearch(it)
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).focusRequester(focus),
        placeholder = { Text("Cari judul") },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.control,
            unfocusedContainerColor = colors.control,
            unfocusedBorderColor = colors.controlBorder,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
}

private fun openMediaIntent(
    context: Context,
    media: StoredMedia,
    showMessage: (String) -> Unit,
) {
    val uri = Uri.parse(media.uri)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, media.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        showMessage("Tidak ada aplikasi untuk membuka file ini")
    }
}

private fun shareMediaIntent(
    context: Context,
    media: StoredMedia,
    showMessage: (String) -> Unit,
) {
    val uri = Uri.parse(media.uri)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = media.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(media.meta.fileName, uri)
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
                onOpen = {},
                onShare = {},
                onMove = { _, _ -> },
                onCancel = {},
                onRetry = {},
                onRequestDeleteRecord = {},
                onRequestDeleteGroup = {},
                onDeleteFromHistory = {},
                onConfirmDelete = {},
                onDismissDelete = {},
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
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
                onOpen = {},
                onShare = {},
                onMove = { _, _ -> },
                onCancel = {},
                onRetry = {},
                onRequestDeleteRecord = {},
                onRequestDeleteGroup = {},
                onDeleteFromHistory = {},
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
