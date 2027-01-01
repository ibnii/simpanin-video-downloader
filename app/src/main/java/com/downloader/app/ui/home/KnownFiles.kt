package com.downloader.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.GalleryItem
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.StoredMedia
import com.downloader.app.download.sameSource
import com.downloader.app.ui.common.label

/** A file of a post that is on this phone, or still on its way while [media] is null. */
data class KnownFile(val selector: String, val kind: MediaKind, val media: StoredMedia?)

/** What Simpanin already has or is fetching of [media], each part once. What is saved comes first. */
fun knownFiles(records: List<DownloadRecord>, media: ResolvedMedia): List<KnownFile> = records
    .filter { it.spec.platform == media.platform && sameSource(media.platform, it.spec.sourceUrl, media.sourceUrl) }
    .mapNotNull { record ->
        when (record.status) {
            DownloadStatus.DONE -> record.media?.let { KnownFile(record.spec.selector, record.spec.kind, it) }
            DownloadStatus.QUEUED, DownloadStatus.RUNNING -> KnownFile(record.spec.selector, record.spec.kind, null)
            DownloadStatus.FAILED, DownloadStatus.CANCELED -> null
        }
    }
    .sortedBy { it.media == null }
    .distinctBy { it.selector }

/** What is chosen when an album opens: the part that is not [known] yet, or all of it once nothing is missing. */
internal fun itemsToOffer(album: ResolvedMedia.Gallery, known: List<KnownFile>): Set<Int> {
    val all = album.items.indices.toSet()
    return all.filterTo(mutableSetOf()) { index -> known.none { it.selector == album.items[index].selector } }.ifEmpty { all }
}

/** Names the kind only when it is not the [chosen] one: having the audio does not mean having the video. */
internal fun KnownFile.note(chosen: MediaKind): String {
    val state = if (media == null) DOWNLOADING else SAVED
    return if (kind == chosen) state else "${kind.label()} ${state.replaceFirstChar(Char::lowercase)}"
}

/** Null when none of [items] is known. */
internal fun albumNote(items: List<GalleryItem>, known: List<KnownFile>): String? {
    val (saved, active) = known.partition { it.media != null }
    val savedCount = items.count { item -> saved.any { it.selector == item.selector } }
    val activeCount = items.count { item -> active.any { it.selector == item.selector } }
    return when {
        savedCount == items.size && savedCount > 0 -> SAVED
        savedCount > 0 -> "$savedCount dari ${items.size} ${SAVED.replaceFirstChar(Char::lowercase)}"
        activeCount == items.size && activeCount > 0 -> DOWNLOADING
        activeCount > 0 -> "$activeCount dari ${items.size} ${DOWNLOADING.replaceFirstChar(Char::lowercase)}"
        else -> null
    }
}

/** [onOpen] is null while there is nothing to open yet. */
@Composable
internal fun KnownNotice(text: String, onOpen: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            if (onOpen == null) painterResource(R.drawable.ic_download) else rememberVectorPainter(Icons.Default.Check),
            contentDescription = null,
            Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        if (onOpen != null) TextButton(onOpen, Modifier.heightIn(min = 48.dp)) { Text("Buka") }
    }
}

private const val SAVED = "Sudah ada di Koleksi"
private const val DOWNLOADING = "Sedang diunduh"
