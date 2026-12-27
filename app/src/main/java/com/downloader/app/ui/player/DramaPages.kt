package com.downloader.app.ui.player

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import com.downloader.app.ui.downloads.extractEpisodeNumber

/** One full screen in the drama player. */
sealed interface DramaPage {
    val key: String

    /** Null only for a file whose name carries no number. */
    data class Watch(val record: DownloadRecord, val number: Int?) : DramaPage {
        override val key = "watch:${record.id}"
    }

    /**
     * Episodes that are not on this phone. [last] is null after the newest download, where the length of the
     * drama is unknown. [record] is a download of [first] that is waiting, running, failed or canceled.
     */
    data class Gap(val first: Int, val last: Int?, val record: DownloadRecord?) : DramaPage {
        override val key = "gap:$first"
    }
}

/** Every episode of the drama [folder] on [platform] in order, with neighbouring missing episodes joined into one page. */
fun buildDramaPages(records: List<DownloadRecord>, platform: Platform, folder: String): List<DramaPage> {
    val (numbered, unnumbered) = records
        .filter { it.spec.platform == platform && it.spec.folder?.trim() == folder }
        .map { extractEpisodeNumber(it.spec) to it }
        .partition { it.first != null }
    val byNumber = numbered.groupBy({ checkNotNull(it.first) }, { it.second })
    val watchable = byNumber
        .mapNotNull { (number, found) -> found.filter { it.isWatchable }.maxByOrNull { it.createdAt }?.let { number to it } }
        .sortedBy { it.first }

    fun gap(first: Int, last: Int?) = DramaPage.Gap(first, last, byNumber[first]?.maxByOrNull { it.createdAt })

    return buildList {
        var next = 1
        for ((number, record) in watchable) {
            if (number > next) add(gap(next, number - 1))
            add(DramaPage.Watch(record, number))
            next = number + 1
        }
        if (watchable.isNotEmpty()) add(gap(next, null))
        unnumbered.map { it.second }.filter { it.isWatchable }.forEach { add(DramaPage.Watch(it, null)) }
    }
}

private val DownloadRecord.isWatchable get() = status == DownloadStatus.DONE && media != null

/**
 * The episode to continue with: the one the user was at, or the next one that is on the phone. Starts over with the
 * first when all of them are watched. Of an episode downloaded twice it is the newest file, as in [buildDramaPages].
 */
fun episodeToContinue(episodes: List<DownloadRecord>, last: Int?): DownloadRecord? {
    val numbered = episodes.mapNotNull { record -> extractEpisodeNumber(record.spec)?.let { it to record } }
        .sortedWith(compareBy({ it.first }, { -it.second.createdAt }))
    val next = numbered.firstOrNull { last == null || it.first >= last } ?: numbered.firstOrNull()
    return next?.second ?: episodes.firstOrNull()
}

/** Where to continue later. The first and last moments count as not started and finished. */
fun positionToKeep(positionMs: Long, durationMs: Long): Long =
    if (positionMs < EDGE_MS || durationMs - positionMs < EDGE_MS) 0 else positionMs

private const val EDGE_MS = 3_000L
