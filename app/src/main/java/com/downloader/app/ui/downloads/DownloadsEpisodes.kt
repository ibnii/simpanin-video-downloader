package com.downloader.app.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.StoredMedia
import com.downloader.app.ui.common.LocalNetworkWait
import com.downloader.app.ui.common.TitledSheet

private val TILE_WIDTH = 48.dp
private val TILE_GAP = 8.dp

/** What the user saw of a finished episode. */
internal enum class EpisodeMark(val label: String) { WATCHED("Ditonton"), CURRENT("Terakhir dibuka") }

internal fun episodeMarks(record: DownloadRecord, watch: DramaWatch): Set<EpisodeMark> {
    val number = extractEpisodeNumber(record.spec)
    if (number == null || record.status != DownloadStatus.DONE) return emptySet()
    return buildSet {
        if (number in watch.watched) add(EpisodeMark.WATCHED)
        if (number == watch.last) add(EpisodeMark.CURRENT)
    }
}

/** One numbered tile per episode, colored by how its download went. Watched ones have an eye, failed ones a warning sign. */
@Composable
internal fun EpisodeGrid(episodes: List<DownloadRecord>, watch: DramaWatch, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
        val columns = ((maxWidth + TILE_GAP) / (TILE_WIDTH + TILE_GAP)).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
            val rows = remember(episodes, columns) { episodes.chunked(columns) }
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                    row.forEach { episode ->
                        // Every percent brings new but equal objects, which alone would draw all tiles again.
                        val (record, marks) = remember(episode, watch) { episode to episodeMarks(episode, watch) }
                        EpisodeTile(record, marks, { onOpen(record.id) }, Modifier.weight(1f))
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun EpisodeTile(record: DownloadRecord, marks: Set<EpisodeMark>, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val (background, content) = when (record.status) {
        // The same color as in the episode list of the player.
        DownloadStatus.DONE -> when {
            record.isFileGone -> Color.Transparent to scheme.onSurfaceVariant
            EpisodeMark.CURRENT in marks -> scheme.primary to scheme.onPrimary
            else -> scheme.primaryContainer to scheme.onPrimaryContainer
        }
        DownloadStatus.FAILED -> scheme.errorContainer to scheme.onErrorContainer
        DownloadStatus.RUNNING -> scheme.surfaceVariant to scheme.onSurface
        DownloadStatus.QUEUED -> scheme.surfaceVariant to scheme.onSurfaceVariant
        DownloadStatus.CANCELED -> Color.Transparent to scheme.onSurfaceVariant
    }
    val border = when (record.status) {
        DownloadStatus.RUNNING -> Modifier.border(2.dp, scheme.primary, shape)
        DownloadStatus.FAILED -> Modifier.border(2.dp, scheme.error, shape)
        DownloadStatus.QUEUED, DownloadStatus.CANCELED -> Modifier.border(1.dp, scheme.outline, shape)
        DownloadStatus.DONE -> if (record.isFileGone) Modifier.border(1.dp, scheme.outline, shape) else Modifier
    }
    val number = extractEpisodeNumber(record.spec)
    val detail = recordDetail(record, isMoving = false, LocalNetworkWait.current)
    val label = (listOf(episodeLabel(record.spec)) + marks.map { it.label } + detail).joinToString()
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(background)
            .then(border)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick("Lihat pilihan") { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number?.toString() ?: "?",
            color = content,
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
            textDecoration = if (record.status == DownloadStatus.CANCELED) TextDecoration.LineThrough else null,
        )
        val corner = Modifier.align(Alignment.TopEnd).padding(3.dp).size(12.dp)
        if (EpisodeMark.WATCHED in marks) {
            Icon(painterResource(R.drawable.ic_watched), contentDescription = null, corner, tint = content)
        } else if (record.status == DownloadStatus.FAILED) {
            Icon(Icons.Default.Warning, contentDescription = null, corner, tint = scheme.error)
        }
        val progress = record.progress
        if (record.status == DownloadStatus.RUNNING && progress != null) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress.coerceIn(0, 100) / 100f)
                    .height(5.dp)
                    .background(scheme.primary),
            )
        }
    }
}

/** Everything that can be done with one episode, which its tile has no room for. */
@Composable
internal fun EpisodeSheet(
    record: DownloadRecord,
    watch: DramaWatch,
    isMoving: Boolean,
    onDismiss: () -> Unit,
    onOpen: (StoredMedia) -> Unit,
    onShare: (StoredMedia) -> Unit,
    onMove: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRequestDelete: () -> Unit,
    onDeleteFromHistory: () -> Unit,
    onReport: () -> Unit,
) {
    TitledSheet(episodeLabel(record.spec), onDismiss) { close ->
        val detail = recordDetail(record, isMoving, LocalNetworkWait.current)
        Text(
            (listOfNotNull(record.spec.folder) + episodeMarks(record, watch).map { it.label } + detail).joinToString(" · "),
            Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val media = record.media
        when (record.status) {
            DownloadStatus.QUEUED, DownloadStatus.RUNNING ->
                SheetAction("Batalkan", rememberVectorPainter(Icons.Default.Close)) { onCancel(); close() }
            DownloadStatus.DONE -> if (!isMoving) {
                if (media != null) {
                    SheetAction("Buka", rememberVectorPainter(Icons.Default.PlayArrow)) { onOpen(media); close() }
                    SheetAction("Bagikan", rememberVectorPainter(Icons.Default.Share)) { onShare(media); close() }
                    SheetAction(
                        if (media.inGallery) "Keluarkan dari galeri" else "Pindah ke galeri",
                        painterResource(if (media.inGallery) R.drawable.ic_folder_private else R.drawable.ic_photo),
                    ) { onMove(!media.inGallery); close() }
                    SheetAction("Hapus", rememberVectorPainter(Icons.Default.Delete), losesFile = true) { onRequestDelete(); close() }
                } else {
                    SheetAction("Hapus dari riwayat", rememberVectorPainter(Icons.Default.Delete)) { onDeleteFromHistory(); close() }
                }
            }
            DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                if (record.canRetry()) {
                    SheetAction("Coba lagi", rememberVectorPainter(Icons.Default.Refresh)) { onRetry(); close() }
                }
                if (record.status == DownloadStatus.FAILED) {
                    SheetAction("Salin laporan", rememberVectorPainter(Icons.Default.Info)) { onReport(); close() }
                }
                SheetAction("Hapus dari riwayat", rememberVectorPainter(Icons.Default.Delete)) { onDeleteFromHistory(); close() }
            }
        }
    }
}

@Composable
private fun SheetAction(label: String, icon: Painter, losesFile: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(24.dp), tint = if (losesFile) scheme.error else scheme.onSurfaceVariant)
        Text(label, color = if (losesFile) scheme.error else Color.Unspecified, style = MaterialTheme.typography.bodyLarge)
    }
}
