package com.downloader.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.WaitReason
import com.downloader.app.download.LinkState
import com.downloader.app.download.PendingLink
import com.downloader.app.ui.collection.CollectionEntry
import com.downloader.app.ui.common.LocalNetworkWait
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.canRetry
import com.downloader.app.ui.common.label
import com.downloader.app.ui.common.message
import com.downloader.app.ui.downloads.DownloadListItem

/** One line of the queue. With long or large text the [button] moves below it instead of squeezing it. */
@Composable
private fun QueueRow(
    title: String,
    subtitle: String,
    picture: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    subtitleLines: Int = 2,
    below: @Composable () -> Unit = {},
    button: (@Composable () -> Unit)? = null,
    close: @Composable () -> Unit = {},
) {
    val isLargeText = LocalDensity.current.fontScale > 1.3f
    val isTall = subtitleLines > 2 || isLargeText
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = if (isTall) Alignment.Top else Alignment.CenterVertically,
    ) {
        picture(Modifier.size(56.dp).clip(MaterialTheme.shapes.small))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (isLargeText) subtitleLines * 2 else subtitleLines,
                overflow = TextOverflow.Ellipsis,
            )
            below()
            if (isTall && button != null) Box(Modifier.padding(top = 8.dp)) { button() }
        }
        if (!isTall) button?.invoke()
        close()
    }
}

@Composable
private fun CloseButton(description: String, onClick: () -> Unit) =
    IconButton(onClick) { Icon(Icons.Default.Close, contentDescription = description) }

@Composable
private fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    FilledTonalButton(
        onClick, modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) { Text(text, maxLines = 1) }

@Composable
private fun Progress(value: Float?) {
    val modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
    if (value == null) LinearProgressIndicator(modifier) else LinearProgressIndicator({ value }, modifier)
}

@Composable
private fun FailurePicture(modifier: Modifier) =
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
    }

/** A link on its way to becoming a download. */
@Composable
internal fun PendingRow(
    item: PendingLink,
    onChoose: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val platform = item.link.platform
    val live = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when (val state = item.state) {
        LinkState.Reading -> QueueRow(
            title = "Membaca link",
            subtitle = if (platform == Platform.YOUTUBE) "YouTube · bisa sampai 30 detik" else platform.label,
            picture = { Box(it.background(MaterialTheme.colorScheme.surfaceVariant)) },
            modifier = live,
            below = { Progress(null) },
        ) { CloseButton("Batalkan", onRemove) }

        is LinkState.Failed -> QueueRow(
            title = "Link gagal dibaca",
            subtitle = "${state.error.message()}\n${item.link.url.substringAfter("://")}",
            picture = { FailurePicture(it) },
            modifier = live,
            subtitleLines = 4,
            button = if (state.error.canRetry()) ({ SmallButton("Coba lagi", onRetry) }) else null,
            below = {
                TextButton(onReport, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text("Salin laporan") }
            },
        ) { CloseButton("Hapus dari antrean", onRemove) }

        is LinkState.Choosing -> {
            val media = state.media
            val content = when (media) {
                is ResolvedMedia.Series -> "${media.episodes.size} episode"
                is ResolvedMedia.Gallery -> "${media.items.size} foto dan video"
                    .takeIf { media.items.distinctBy { it.kind }.size > 1 }
                    ?: "${media.items.size} ${if (media.items.first().kind == MediaKind.VIDEO) "video" else "foto"}"
                is ResolvedMedia.Playlist -> "${media.videos.size} video"
                is ResolvedMedia.Single -> "Pilih kualitas dulu"
            }
            QueueRow(
                title = media.title,
                subtitle = "${platform.label} · $content",
                picture = { MediaThumbnail(media.thumbnailUrl, MediaKind.IMAGE, it) },
                modifier = live,
                button = { SmallButton("Pilih", onChoose) },
            ) { CloseButton("Hapus dari antrean", onRemove) }
        }
    }
}

/** [quality] is set while the video can still be switched to another one. */
@Composable
internal fun RunningRow(
    item: DownloadListItem,
    quality: String?,
    onOpen: () -> Unit,
    onChangeQuality: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val open = modifier.clickable(role = Role.Button, onClickLabel = "Buka Riwayat", onClick = onOpen)
    val network = LocalNetworkWait.current
    when (item) {
        is DownloadListItem.Header -> Unit
        // A whole drama is only cancelled from Riwayat, where the button says so.
        is DownloadListItem.Group -> QueueRow(
            title = item.title,
            subtitle = listOfNotNull(
                item.platform.label,
                // Waiting for a turn is no news here, because another episode is usually running.
                network.of(item.platform).takeIf { it != WaitReason.TURN }?.label(),
                "${item.doneCount} dari ${item.totalCount} episode",
            ).joinToString(" · "),
            picture = { MediaThumbnail(item.thumbnailModel, item.thumbnailKind, it) },
            modifier = open.padding(end = 12.dp),
            below = { Progress(item.progress) },
        )
        is DownloadListItem.Record -> {
            val record = item.record
            val wait = network.of(record.spec.platform)
            val isQueued = record.status == DownloadStatus.QUEUED
            val state = when {
                isQueued -> wait.label()
                record.progress == null -> "Mengunduh"
                else -> "${record.progress}%"
            }
            QueueRow(
                title = record.spec.title,
                subtitle = "${record.spec.platform.label} · $state",
                picture = { MediaThumbnail(record.spec.thumbnailUrl, record.spec.kind, it) },
                modifier = open,
                below = { Progress(if (isQueued) 0f else record.progress?.let { it / 100f }) },
                button = quality?.let {
                    {
                        SmallButton(
                            it, { onChangeQuality(record.id) },
                            Modifier.semantics { contentDescription = "Kualitas $it, ganti" },
                        )
                    }
                },
            ) { CloseButton("Batalkan") { onCancel(record.id) } }
        }
    }
}

@Composable
internal fun FailedRow(
    item: DownloadListItem,
    onOpen: () -> Unit,
    onRetry: (List<Long>) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val open = modifier.clickable(role = Role.Button, onClickLabel = "Buka Riwayat", onClick = onOpen)
    when (item) {
        is DownloadListItem.Header -> Unit
        is DownloadListItem.Group -> QueueRow(
            title = item.title,
            subtitle = "${item.platform.label} · ${item.failedCount} episode gagal",
            picture = { FailurePicture(it) },
            modifier = open.padding(end = 12.dp),
            button = if (item.retryIds.isNotEmpty()) ({ SmallButton("Coba lagi", { onRetry(item.retryIds) }) }) else null,
        )
        is DownloadListItem.Record -> {
            val error = item.record.error ?: DownloadError.UNKNOWN
            QueueRow(
                title = item.record.spec.title,
                subtitle = "Gagal diunduh. ${error.message()}",
                picture = { FailurePicture(it) },
                modifier = open,
                subtitleLines = 4,
                button = if (error.canRetry()) ({ SmallButton("Coba lagi", { onRetry(listOf(item.record.id)) }) }) else null,
            ) { CloseButton("Hapus dari riwayat") { onDelete(item.record.id) } }
        }
    }
}

@Composable
internal fun RecentTile(entry: CollectionEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isDrama = entry is CollectionEntry.Drama
    val description = when (entry) {
        is CollectionEntry.Drama -> "${entry.title}, drama, ${entry.episodes.size} episode"
        is CollectionEntry.File -> "${entry.title}, ${entry.kind.label().lowercase()}"
    }
    val action = when {
        isDrama -> "Buka drama"
        entry.kind == MediaKind.IMAGE -> "Buka"
        else -> "Putar"
    }
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val picture = Modifier.fillMaxWidth().height(104.dp).clip(MaterialTheme.shapes.small)
        if (isDrama) {
            Poster(entry, picture)
        } else {
            // An audio file has no picture inside, only the cover from where it was downloaded.
            val cover = (entry as? CollectionEntry.File)?.takeIf { it.kind == MediaKind.AUDIO }?.record?.spec?.thumbnailUrl
            MediaThumbnail(cover ?: entry.thumbnail, entry.kind, picture, fallback = entry.frame)
        }
        Text(entry.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The whole poster, title included, over a dark enlargement of itself. Before Android 12 that one stays sharp. */
@Composable
private fun Poster(entry: CollectionEntry, modifier: Modifier) {
    var ratio by rememberSaveable(entry.key) { mutableFloatStateOf(3f / 4f) }
    Box(modifier, contentAlignment = Alignment.Center) {
        MediaThumbnail(entry.thumbnail, entry.kind, Modifier.fillMaxSize().blur(12.dp), fallback = entry.frame)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
        MediaThumbnail(
            entry.thumbnail, entry.kind, Modifier.aspectRatio(ratio),
            fallback = entry.frame, onAspectRatio = { ratio = it },
        )
    }
}
