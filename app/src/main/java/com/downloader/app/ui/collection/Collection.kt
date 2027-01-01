package com.downloader.app.ui.collection

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.WatchHistory
import com.downloader.app.core.dramaKey
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.downloads.extractEpisodeNumber
import com.downloader.app.ui.player.episodeToContinue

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

    /** All the files it stands for. */
    val records: List<DownloadRecord>

    data class File(val record: DownloadRecord) : CollectionEntry {
        override val key = "file:${record.id}"
        override val title = record.spec.title
        override val platform = record.spec.platform
        override val kind = record.spec.kind
        override val frame = record.media?.uri

        /** Audio has no picture in its file, only the cover from where it was downloaded. */
        override val thumbnail = record.spec.thumbnailUrl.takeIf { kind == MediaKind.AUDIO } ?: frame
        override val sizeBytes = record.media?.sizeBytes ?: 0L
        override val newestAt = record.createdAt
        override val isPrivate = record.media?.inGallery == false
        override val records get() = listOf(record)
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
        override val records get() = episodes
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

/** Whether [text] contains every word of [query], in any order. */
internal fun matchesWords(text: String, query: String): Boolean =
    query.split(' ').all { text.contains(it, ignoreCase = true) }

/** Entries whose title and platform together contain every word of [query], newest first. */
fun searchCollection(collections: List<PlatformCollection>, query: String): List<CollectionEntry> =
    collections.flatMap { it.entries }
        .filter { matchesWords("${it.title} ${it.platform.label}", query) }
        .sortedByDescending { it.newestAt }

enum class CollectionSort(val label: String) { NEWEST("Terbaru"), OLDEST("Terlama"), LARGEST("Terbesar"), NAME("Nama") }

/** Entries that are equal in this order keep the one they had. */
fun List<CollectionEntry>.inOrder(sort: CollectionSort): List<CollectionEntry> = when (sort) {
    CollectionSort.NEWEST -> sortedByDescending { it.newestAt }
    CollectionSort.OLDEST -> sortedBy { it.newestAt }
    CollectionSort.LARGEST -> sortedByDescending { it.sizeBytes }
    CollectionSort.NAME -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
}

/** A drama the user is in the middle of, and the [episode] its page would continue with. */
data class ContinueEntry(val drama: CollectionEntry.Drama, val episode: DownloadRecord)

/** Dramas that were opened before and have something left to watch on this phone, last opened first. */
fun dramasToContinue(collections: List<PlatformCollection>, history: WatchHistory): List<ContinueEntry> =
    collections.flatMap { it.entries }.filterIsInstance<CollectionEntry.Drama>()
        .mapNotNull { drama ->
            val seen = history.of(drama.platform, drama.folder)
            val last = seen.last ?: return@mapNotNull null
            val numbers = drama.episodes.mapNotNull { extractEpisodeNumber(it.spec) }
            val isLeft = numbers.any { it > last || it == last && it !in seen.watched }
            if (isLeft) episodeToContinue(drama.episodes, last)?.let { ContinueEntry(drama, it) } else null
        }
        .sortedWith(
            compareByDescending<ContinueEntry> { history.openedAt(it.drama.platform, it.drama.folder) }
                .thenByDescending { it.drama.newestAt },
        )
        .take(MAX_CONTINUE)

private const val MAX_CONTINUE = 10
