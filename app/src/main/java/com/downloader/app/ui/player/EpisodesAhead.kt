package com.downloader.app.ui.player

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Episode
import com.downloader.app.core.Platform
import com.downloader.app.ui.downloads.canRetry
import com.downloader.app.ui.downloads.extractEpisodeNumber

/** On the phone, or on its way there. */
val DownloadRecord.isComing: Boolean
    get() = when (status) {
        DownloadStatus.DONE -> media != null
        DownloadStatus.QUEUED, DownloadStatus.RUNNING -> true
        DownloadStatus.FAILED, DownloadStatus.CANCELED -> false
    }

/** One download per episode of the drama [folder]: one that is coming if there is any, otherwise the newest. */
fun newestByEpisode(records: List<DownloadRecord>, platform: Platform, folder: String): Map<Int, DownloadRecord> =
    records.filter { it.spec.platform == platform && it.spec.folder?.trim() == folder }
        .sortedWith(compareBy({ it.isComing }, { it.createdAt }))
        .mapNotNull { record -> extractEpisodeNumber(record.spec)?.let { it to record } }
        .toMap()

/** How many episodes can be watched after [current] without missing one. */
fun episodesReady(downloads: Map<Int, DownloadRecord>, current: Int): Int =
    generateSequence(current + 1) { it + 1 }.takeWhile { downloads[it]?.isComing == true }.count()

/**
 * The next [count] missing episodes once fewer than [count] are left after [current]. Ends at an episode that
 * cannot be downloaded, and at one the user canceled, because fetching the ones behind it would undo that.
 */
fun episodesToAdd(downloads: Map<Int, DownloadRecord>, episodes: List<Episode>, current: Int, count: Int): List<Episode> {
    if (episodesReady(downloads, current) >= count) return emptyList()
    return episodes.filter { it.number > current }.sortedBy { it.number }
        .filter { downloads[it.number]?.isComing != true }
        .takeWhile { episode ->
            val previous = downloads[episode.number]
            episode.isDownloadable && (previous == null || previous.status == DownloadStatus.FAILED && previous.canRetry())
        }
        .take(count)
}
