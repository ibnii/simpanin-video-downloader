package com.downloader.app.ui.settings

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.WatchHistory
import com.downloader.app.core.hasEpisodes
import com.downloader.app.ui.collection.CollectionEntry
import com.downloader.app.ui.collection.PlatformCollection
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.downloads.extractEpisodeNumber

/** Downloads that can be deleted together. */
internal data class StorageBatch(val ids: List<Long> = emptyList(), val sizeBytes: Long = 0) {
    val count: Int get() = ids.size
}

/**
 * [watched] is the part of [all] that the user has seen. Always empty for a single file. [opens] is the file itself, or the
 * episode a drama was left at.
 */
internal data class StorageEntry(
    val entry: CollectionEntry,
    val all: StorageBatch,
    val watched: StorageBatch,
    val opens: StoredMedia?,
) {
    /** An audio file has no picture of its own, only the cover from where it was downloaded. */
    val picture: Any?
        get() = if (entry is CollectionEntry.File && entry.kind == MediaKind.AUDIO) entry.record.spec.thumbnailUrl else entry.thumbnail
}

/** [entries] is biggest first and never empty. */
internal data class PlatformStorage(val platform: Platform, val entries: List<StorageEntry>) {
    val sizeBytes: Long = entries.sumOf { it.all.sizeBytes }
    val fileCount: Int = entries.sumOf { it.all.count }

    val countLabel: String
        get() {
            val episodes = entries.filter { it.entry is CollectionEntry.Drama }.sumOf { it.all.count }
            val files = fileCount - episodes
            return listOfNotNull("$episodes episode".takeIf { episodes > 0 }, "$files file".takeIf { files > 0 }).joinToString(" · ")
        }
}

/** How much of all downloads belongs to [platform], from 0 to 1. */
internal data class StorageShare(val platform: Platform, val fraction: Float)

/** [platforms] is biggest first. */
internal data class StorageOverview(val platforms: List<PlatformStorage> = emptyList()) {
    val sizeBytes: Long = platforms.sumOf { it.sizeBytes }
    val fileCount: Int = platforms.sumOf { it.fileCount }

    /** Every watched episode of every drama. */
    val watched: StorageBatch = platforms.flatMap { it.entries }.map { it.watched }.let { parts ->
        StorageBatch(parts.flatMap { it.ids }, parts.sumOf { it.sizeBytes })
    }

    /** In the order of [Platform], because only the colors of neighbors in that order are easy to tell apart. */
    val shares: List<StorageShare>
        get() = if (sizeBytes <= 0) {
            emptyList()
        } else {
            platforms.sortedBy { it.platform }.map { StorageShare(it.platform, (it.sizeBytes.toDouble() / sizeBytes).toFloat()) }
        }
}

internal fun storageOverview(collections: List<PlatformCollection>, history: WatchHistory) = StorageOverview(
    collections.map { collection ->
        PlatformStorage(collection.platform, collection.entries.map { it.toStorage(history) }.sortedByDescending { it.all.sizeBytes })
    }.sortedByDescending { it.sizeBytes },
)

private fun CollectionEntry.toStorage(history: WatchHistory): StorageEntry = when (this) {
    is CollectionEntry.File -> StorageEntry(this, listOf(record).toBatch(), StorageBatch(), record.media)
    is CollectionEntry.Drama -> StorageEntry(this, episodes.toBatch(), watchedEpisodes(history).toBatch(), leftAt(history).media)
}

private fun CollectionEntry.Drama.leftAt(history: WatchHistory): DownloadRecord {
    val last = history.of(platform, folder).last
    return episodes.find { record -> extractEpisodeNumber(record.spec)?.let { it == last } == true } ?: episodes.first()
}

private fun CollectionEntry.Drama.watchedEpisodes(history: WatchHistory): List<DownloadRecord> {
    if (!platform.hasEpisodes) return emptyList()
    val watched = history.of(platform, folder).watched
    return episodes.filter { record -> extractEpisodeNumber(record.spec)?.let { it in watched } == true }
}

private fun List<DownloadRecord>.toBatch() = StorageBatch(map { it.id }, sumOf { it.media?.sizeBytes ?: 0L })

internal enum class StorageScope { FILE, DRAMA, WATCHED_IN_DRAMA, ALL_WATCHED, SELECTED }

/** What the user is asked to confirm. [batch] is exactly what is deleted, whatever changes in the meantime. */
internal data class StorageDeletion(val scope: StorageScope, val title: String, val batch: StorageBatch) {
    val question: String
        get() = when (scope) {
            StorageScope.FILE -> "Hapus file ini?"
            StorageScope.DRAMA -> "Hapus semua episode?"
            StorageScope.WATCHED_IN_DRAMA -> "Hapus yang sudah ditonton?"
            StorageScope.ALL_WATCHED -> "Hapus semua yang sudah ditonton?"
            StorageScope.SELECTED -> "Hapus yang dipilih?"
        }

    val explanation: String
        get() {
            val size = formatSize(batch.sizeBytes)
            val what = when (scope) {
                StorageScope.FILE -> "1 file ($size), \"$title\","
                StorageScope.DRAMA -> "${batch.count} episode \"$title\" ($size)"
                StorageScope.WATCHED_IN_DRAMA -> "${batch.count} episode \"$title\" yang sudah ditonton ($size)"
                StorageScope.ALL_WATCHED -> "${batch.count} episode yang sudah ditonton dari semua drama ($size)"
                StorageScope.SELECTED -> "${batch.count} file yang dipilih ($size)"
            }
            return "$what akan dihapus dari HP dan dari Riwayat. Tindakan ini tidak bisa dibatalkan."
        }
}

internal fun StorageOverview.deleteWatched() = StorageDeletion(StorageScope.ALL_WATCHED, "", watched)

internal fun StorageEntry.deleteAll() =
    StorageDeletion(if (entry is CollectionEntry.Drama) StorageScope.DRAMA else StorageScope.FILE, entry.title, all)

internal fun StorageEntry.deleteWatched() = StorageDeletion(StorageScope.WATCHED_IN_DRAMA, entry.title, watched)

/** The entries a user sees while only the platforms in [expanded] are open. */
internal fun StorageOverview.visibleEntries(expanded: Set<Platform>): List<StorageEntry> =
    platforms.filter { it.platform in expanded }.flatMap { it.entries }

internal fun List<StorageEntry>.total() = StorageBatch(flatMap { it.all.ids }, sumOf { it.all.sizeBytes })

/** A single entry is asked about by its name. */
internal fun List<StorageEntry>.deleteSelected(): StorageDeletion =
    singleOrNull()?.deleteAll() ?: StorageDeletion(StorageScope.SELECTED, "", total())
