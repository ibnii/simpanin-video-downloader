package com.downloader.app.ui.downloads

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import com.downloader.app.ui.common.EmptyState

@Composable
fun DownloadsScreen(
    container: AppContainer,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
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
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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

    DownloadsContent(
        state = state,
        onSelectPlatform = viewModel::selectPlatform,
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
        Text(
            text = "Riwayat",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
        )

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

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(
                items = state.feed.items,
                key = { it.key },
                contentType = { it.contentType },
            ) { item ->
                when (item) {
                    is DownloadListItem.Header -> {
                        Text(
                            text = item.section.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                        )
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
