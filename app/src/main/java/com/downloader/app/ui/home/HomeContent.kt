package com.downloader.app.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.downloader.app.R
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.ThemeMode
import com.downloader.app.core.isIn
import com.downloader.app.download.LinkState
import com.downloader.app.download.PendingLink
import com.downloader.app.ui.collection.CollectionEntry
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SectionTitle
import com.downloader.app.ui.downloads.DownloadListItem

/** What the buttons of [HomeContent] do. */
internal class HomeActions(
    val onPaste: () -> Unit = {},
    val onToggleTyping: () -> Unit = {},
    val onLinkInputChange: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onChoose: (Long) -> Unit = {},
    val onRetryLink: (Long) -> Unit = {},
    val onRemoveLink: (Long) -> Unit = {},
    val onReport: (Long) -> Unit = {},
    val onChangeQuality: (Long) -> Unit = {},
    val onCancel: (Long) -> Unit = {},
    val onRetry: (List<Long>) -> Unit = {},
    val onDelete: (Long) -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onOpenCollection: (Platform?) -> Unit = {},
    val onOpenEntry: (CollectionEntry) -> Unit = {},
)

/** [overview] is null until the stored downloads are loaded. */
@Composable
internal fun HomeContent(
    state: HomeUiState,
    pending: List<PendingLink>,
    overview: HomeOverview?,
    videos: Map<Long, ResolvedMedia.Single>,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val grid = rememberLazyGridState()
    var dockHeight by remember { mutableIntStateOf(0) }
    // Across the whole width, the button would cover most of what a phone in landscape has room for.
    val isCompact = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP
    val newest = pending.firstOrNull()?.id
    // Every percent brings new but equal entries, which alone would draw all tiles again.
    val saved = remember(overview?.recent) { overview?.recent.orEmpty() }
    // The answer to pasting appears at the top.
    LaunchedEffect(newest, state.isTyping) { if (newest != null || state.isTyping) grid.animateScrollToItem(0) }

    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(140.dp),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 8.dp, end = 8.dp, bottom = with(LocalDensity.current) { dockHeight.toDp() },
            ),
        ) {
            wide("title") {
                ScreenTitle("Unduh") {
                    IconButton(actions.onToggleTyping) {
                        if (state.isTyping) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup kolom link")
                        } else {
                            Icon(painterResource(R.drawable.ic_keyboard), contentDescription = "Ketik link")
                        }
                    }
                }
            }
            if (state.isTyping) {
                wide("field") {
                    LinkField(
                        state.linkInput, state.inputError, actions.onLinkInputChange, actions.onSubmit,
                        Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            queue(pending, overview ?: HomeOverview(), videos, actions)
            if (overview != null && overview.isEmpty && pending.isEmpty()) {
                wide("start") { GettingStarted(Modifier.padding(16.dp)) }
            }
            recent(saved, actions)
        }
        PasteDock(
            actions.onPaste,
            isCompact,
            Modifier
                .align(if (isCompact) Alignment.BottomEnd else Alignment.BottomCenter)
                .onSizeChanged { dockHeight = it.height },
        )
    }
}

private fun LazyGridScope.wide(key: String, contentType: String = key, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = contentType) { Box(Modifier.edgeToEdge()) { content() } }

/** Undoes the side padding that the grid keeps for the tiles, so rows and their ripple reach the screen edge. */
private fun Modifier.edgeToEdge() = layout { measurable, constraints ->
    val side = 8.dp.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = side * 2))
    layout(placeable.width - side * 2, placeable.height) { placeable.place(-side, 0) }
}

private fun LazyGridScope.queue(
    pending: List<PendingLink>,
    overview: HomeOverview,
    videos: Map<Long, ResolvedMedia.Single>,
    actions: HomeActions,
) {
    if (pending.isEmpty() && overview.running.isEmpty() && overview.failed.isEmpty()) return
    wide("queue") { SectionTitle("Antrean", actionLabel = "Riwayat", onAction = actions.onOpenDownloads) }
    pending.forEach { item ->
        wide("link:${item.id}", "link") {
            PendingRow(
                item,
                onChoose = { actions.onChoose(item.id) },
                onRetry = { actions.onRetryLink(item.id) },
                onRemove = { actions.onRemoveLink(item.id) },
                onReport = { actions.onReport(item.id) },
            )
        }
    }
    overview.running.forEach { item ->
        wide(item.key, "running") {
            RunningRow(item, videos.currentQuality(item), actions.onOpenDownloads, actions.onChangeQuality, actions.onCancel)
        }
    }
    overview.failed.forEach { item ->
        wide(item.key, "failed") { FailedRow(item, actions.onOpenDownloads, actions.onRetry, actions.onDelete) }
    }
    if (overview.hiddenCount > 0) {
        wide("more") {
            TextButton(actions.onOpenDownloads, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("${overview.hiddenCount} lainnya di Riwayat")
            }
        }
    }
}

private fun LazyGridScope.recent(entries: List<CollectionEntry>, actions: HomeActions) {
    if (entries.isEmpty()) return
    wide("recent") {
        SectionTitle(
            "Terakhir disimpan",
            Modifier.padding(top = 8.dp),
            actionLabel = "Lihat semua",
            onAction = { actions.onOpenCollection(null) },
        )
    }
    items(entries, key = { it.key }, contentType = { "tile" }) { entry ->
        RecentTile(entry, { actions.onOpenEntry(entry) }, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp))
    }
}

private fun Map<Long, ResolvedMedia.Single>.currentQuality(item: DownloadListItem): String? {
    val record = (item as? DownloadListItem.Record)?.record ?: return null
    return this[record.id]?.options?.firstOrNull { it.isIn(record.spec.selector) }?.shortLabel
}

private const val COMPACT_HEIGHT_DP = 480

private fun previewRecord(id: Long, status: DownloadStatus, progress: Int? = null, error: DownloadError? = null) = DownloadRecord(
    id = id,
    spec = DownloadSpec(
        Platform.YOUTUBE, "https://youtu.be/$id", "video:1080", MediaKind.VIDEO,
        "Cara membuat kopi tubruk yang pas di rumah", null, "kopi", null, true,
    ),
    status = status, progress = progress, error = error, media = null, createdAt = id,
)

@Composable
internal fun HomePreview(mode: ThemeMode, filled: Boolean) = DownloaderTheme(mode) {
    Surface {
        val video = ResolvedMedia.Single(
            Platform.YOUTUBE, "", "", null, null, null, listOf(QualityOption("video:1080", "1080p", MediaKind.VIDEO, 1080)),
        )
        val link = ParsedLink("https://www.instagram.com/p/abc", Platform.INSTAGRAM)
        HomeContent(
            state = HomeUiState(),
            pending = if (!filled) emptyList() else listOf(
                PendingLink(1, link, LinkState.Reading),
                PendingLink(2, link, LinkState.Failed(DownloadError.NO_INTERNET)),
            ),
            overview = if (!filled) HomeOverview() else homeOverview(
                listOf(
                    previewRecord(1, DownloadStatus.RUNNING, 42),
                    previewRecord(2, DownloadStatus.FAILED, error = DownloadError.STORAGE_FULL),
                ),
            ),
            videos = mapOf(1L to video),
            actions = HomeActions(),
        )
    }
}

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Preview(widthDp = 720, heightDp = 360)
@Composable
private fun LightPreview() = HomePreview(ThemeMode.LIGHT, filled = true)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DarkEmptyPreview() = HomePreview(ThemeMode.DARK, filled = false)
