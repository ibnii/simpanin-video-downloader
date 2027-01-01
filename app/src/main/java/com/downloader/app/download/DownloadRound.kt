package com.downloader.app.download

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import java.util.concurrent.ConcurrentHashMap

internal val DownloadStatus.isActive: Boolean get() = this == DownloadStatus.QUEUED || this == DownloadStatus.RUNNING

/**
 * The downloads since the queue was last empty. Lives longer than a worker, because Android can stop one halfway and
 * let another continue.
 */
class DownloadRound {
    private val ids: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    fun add(started: Collection<Long>) {
        ids.addAll(started)
    }

    /** Ends the round for [platforms] and returns what was saved or failed in it. What still waits stays in the round. */
    internal suspend fun finish(platforms: Set<Platform>, repository: DownloadRepository): List<DownloadRecord> {
        // Before reading the records, so that one added in the meantime does not look deleted.
        val mine = ids.toSet()
        val records = repository.getAll().associateBy { it.id }
        val ended = mine.filterTo(mutableSetOf()) { id ->
            val record = records[id]
            record == null || record.spec.platform in platforms && !record.status.isActive
        }
        ids.removeAll(ended)
        return ended.mapNotNull { records[it] }.filter { it.status == DownloadStatus.DONE || it.status == DownloadStatus.FAILED }
    }
}
