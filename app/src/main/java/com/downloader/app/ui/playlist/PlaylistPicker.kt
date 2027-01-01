package com.downloader.app.ui.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.PlaylistVideo
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.DownloadBar
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.formatDuration
import com.downloader.app.ui.settings.OptionSheet

private val StringSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

/** Videos of one list, to pick which ones to download and in which quality. */
@Composable
fun PlaylistPicker(
    playlist: ResolvedMedia.Playlist,
    progress: Map<MediaKind, PlaylistProgress>,
    suggested: QualityOption,
    saveToGallery: Boolean,
    privateHint: String,
    isEnqueuing: Boolean,
    onSaveToGalleryChange: (Boolean) -> Unit,
    onDownload: (List<PlaylistVideo>, QualityOption) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val videos = playlist.videos
    var selected by rememberSaveable(playlist.sourceUrl, stateSaver = StringSetSaver) { mutableStateOf(emptySet()) }
    var selector by rememberSaveable(playlist.sourceUrl) { mutableStateOf(suggested.selector) }
    var showQualities by rememberSaveable(playlist.sourceUrl) { mutableStateOf(false) }
    val quality = playlist.options.firstOrNull { it.selector == selector } ?: suggested
    val known = progress[quality.kind] ?: PlaylistProgress()
    val missing = remember(videos, known) { PlaylistSelection.missing(videos, known) }
    val isFull = selected.size >= MAX_SELECTED

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Default.Close, contentDescription = "Tutup") }
            Text(
                if (selected.isEmpty()) "Playlist ${playlist.platform.label}" else "${selected.size} dipilih",
                Modifier.weight(1f).padding(start = 4.dp).semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (selected.isNotEmpty()) {
                TextButton({ selected = emptySet() }, Modifier.heightIn(min = 48.dp)) { Text("Batal memilih") }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 8.dp)) {
            // Scrolls along, so large text and landscape leave room for the videos.
            item(contentType = "header") {
                PlaylistHeader(playlist)
                QualityRow(quality) { showQualities = true }
                TextButton(
                    onClick = { selected = missing },
                    modifier = Modifier.padding(horizontal = 4.dp).heightIn(min = 48.dp),
                    enabled = missing.isNotEmpty() && selected != missing,
                ) { Text("Pilih yang belum ada") }
            }
            itemsIndexed(videos, key = { _, video -> video.url }, contentType = { _, _ -> "video" }) { index, video ->
                val isSelected = video.url in selected
                VideoRow(
                    video = video,
                    number = index + 1,
                    selected = isSelected,
                    enabled = video.isAvailable && (isSelected || !isFull),
                    saved = video.url in known.saved,
                    queued = video.url in known.queued,
                    onClick = { selected = PlaylistSelection.toggle(selected, video) },
                )
            }
        }
        // Outside the list, because it explains why the rows stopped reacting wherever the list is scrolled to.
        if (isFull) {
            Text(
                "Paling banyak $MAX_SELECTED video sekali unduh, supaya YouTube tidak menolak",
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DownloadBar(
            saveToGallery = saveToGallery,
            privateHint = privateHint,
            onSaveToGalleryChange = onSaveToGalleryChange,
            buttonLabel = if (selected.isEmpty()) "Pilih video" else "Unduh ${selected.size} video",
            enabled = selected.isNotEmpty() && !isEnqueuing,
            onDownload = { onDownload(PlaylistSelection.selectedVideos(videos, selected), quality) },
        )
    }

    if (showQualities) {
        OptionSheet(
            title = "Kualitas untuk semua video",
            options = playlist.options,
            selected = quality,
            label = { it.label },
            detail = { null },
            onSelect = { selector = it.selector },
            onDismiss = { showQualities = false },
        ) {
            Text(
                "Video tanpa kualitas ini diunduh dalam kualitas terdekat di bawahnya.",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaylistHeader(playlist: ResolvedMedia.Playlist) {
    val count = playlist.videos.size
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            playlist.title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOfNotNull(playlist.author?.takeIf(String::isNotBlank), "$count video").joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (playlist.isCut) {
            Text(
                "Hanya $count video pertama yang ditampilkan",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QualityRow(quality: QualityOption, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Kualitas untuk semua video", style = MaterialTheme.typography.bodyLarge)
            Text(
                quality.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("Ubah", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun VideoRow(
    video: PlaylistVideo,
    number: Int,
    selected: Boolean,
    enabled: Boolean,
    saved: Boolean,
    queued: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Large text needs the width more than the picture does.
    val pictureWidth = if (LocalDensity.current.fontScale > 1.3f) 72.dp else 112.dp
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MediaThumbnail(
            video.thumbnailUrl, MediaKind.VIDEO,
            Modifier
                .width(pictureWidth)
                .aspectRatio(16f / 9f)
                .alpha(if (video.isAvailable) 1f else 0.5f)
                .clip(MaterialTheme.shapes.small),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                video.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (video.isAvailable) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull("Video $number", video.durationSeconds?.let(::formatDuration)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            when {
                saved -> Mark("Sudah ada", rememberVectorPainter(Icons.Default.Check))
                queued -> Mark("Sedang diunduh", painterResource(R.drawable.ic_download))
                !video.isAvailable -> Text(
                    "Tidak bisa diunduh: privat, dihapus, terbatas, atau siarannya belum selesai",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Checkbox(checked = selected, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun Mark(text: String, icon: Painter) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun PreviewPlaylist(mode: ThemeMode) {
    val videos = List(12) { index ->
        PlaylistVideo(
            url = "video-$index",
            title = if (index == 3) "Video privat" else "Judul video yang cukup panjang untuk mengisi dua baris",
            thumbnailUrl = null,
            durationSeconds = if (index == 3) null else 95 * (index + 1),
            isAvailable = index != 3,
        )
    }
    val option = QualityOption("video:1080", "1080p", MediaKind.VIDEO, 1080)
    DownloaderTheme(mode) {
        Surface {
            PlaylistPicker(
                playlist = ResolvedMedia.Playlist(
                    platform = Platform.YOUTUBE,
                    sourceUrl = "https://www.youtube.com/playlist?list=PL1",
                    title = "Belajar memasak dari awal",
                    thumbnailUrl = null,
                    author = "Dapur Rumah",
                    videos = videos,
                    options = listOf(option),
                    isCut = true,
                ),
                progress = mapOf(MediaKind.VIDEO to PlaylistProgress(saved = setOf("video-0"), queued = setOf("video-1"))),
                suggested = option,
                saveToGallery = true,
                privateHint = "Masuk ke Simpanin/Pribadi, tidak muncul di galeri",
                isEnqueuing = false,
                onSaveToGalleryChange = {},
                onDownload = { _, _ -> },
                onClose = {},
            )
        }
    }
}

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Preview(widthDp = 720, heightDp = 360)
@Composable
private fun LightPreview() = PreviewPlaylist(ThemeMode.LIGHT)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DarkPreview() = PreviewPlaylist(ThemeMode.DARK)
