package com.downloader.app.ui.collection

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.downloads.dramaKey
import com.downloader.app.ui.downloads.extractEpisodeNumber

/** Something finished that is kept on this phone. */
sealed interface CollectionEntry {
    val key: String
    val title: String
    val platform: Platform
    val kind: MediaKind
    val thumbnail: Any?

    /** A picture out of the file itself, for when [thumbnail] cannot be loaded, for example without internet. */
    val frame: Any?
    val sizeBytes: Long
    val newestAt: Long

    /** Lost together with the app, at least in part. */
    val isPrivate: Boolean

    data class File(val record: DownloadRecord) : CollectionEntry {
        override val key = "file:${record.id}"
        override val title = record.spec.title
        override val platform = record.spec.platform
        override val kind = record.spec.kind
        override val frame = record.media?.uri
        override val thumbnail = frame
        override val sizeBytes = record.media?.sizeBytes ?: 0L
        override val newestAt = record.createdAt
        override val isPrivate = record.media?.inGallery == false
    }

    /** [episodes] is in episode order and never empty. */
    data class Drama(val folder: String, val episodes: List<DownloadRecord>) : CollectionEntry {
        override val platform = episodes.first().spec.platform
        override val key = "drama:${dramaKey(platform, folder)}"
        override val title = folder
        override val kind = episodes.first().spec.kind
        override val frame = episodes.first().media?.uri

        /** The poster of the drama. The newest address is the most likely one to still work. */
        override val thumbnail = episodes.sortedByDescending { it.createdAt }.firstNotNullOfOrNull { it.spec.thumbnailUrl } ?: frame
        override val sizeBytes = episodes.sumOf { it.media?.sizeBytes ?: 0L }
        override val newestAt = episodes.maxOf(DownloadRecord::createdAt)
        override val isPrivate = episodes.any { it.media?.inGallery == false }
    }
}

/** [entries] is newest first and never empty. */
data class PlatformCollection(val platform: Platform, val entries: List<CollectionEntry>) {
    val sizeBytes: Long = entries.sumOf(CollectionEntry::sizeBytes)
    val kinds: List<MediaKind> = MediaKind.entries.filter { kind -> entries.any { it.kind == kind } }

    fun summary(): String {
        val dramas = entries.count { it is CollectionEntry.Drama }
        val files = entries.size - dramas
        return listOfNotNull(
            "$dramas drama".takeIf { dramas > 0 },
            "$files file".takeIf { files > 0 },
            formatSize(sizeBytes),
        ).joinToString(" · ")
    }
}

fun buildCollection(records: List<DownloadRecord>): List<PlatformCollection> {
    val saved = records.filter { it.status == DownloadStatus.DONE && it.media != null }.groupBy { it.spec.platform }
    return Platform.entries.mapNotNull { platform ->
        val own = saved[platform] ?: return@mapNotNull null
        val (inFolders, files) = own.partition { !it.spec.folder.isNullOrBlank() }
        val dramas = inFolders.groupBy { checkNotNull(it.spec.folder).trim() }.map { (folder, episodes) ->
            CollectionEntry.Drama(folder, episodes.sortedWith(compareBy(nullsLast()) { extractEpisodeNumber(it.spec) }))
        }
        PlatformCollection(platform, (dramas + files.map(CollectionEntry::File)).sortedByDescending { it.newestAt })
    }
}

/** Entries whose title or platform contains [query], newest first. */
fun searchCollection(collections: List<PlatformCollection>, query: String): List<CollectionEntry> {
    val words = query.trim()
    return collections.flatMap { it.entries }
        .filter { it.title.contains(words, ignoreCase = true) || it.platform.label.contains(words, ignoreCase = true) }
        .sortedByDescending { it.newestAt }
}
