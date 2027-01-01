package com.downloader.app.ui.collection

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.WatchProgress
import com.downloader.app.ui.downloads.extractEpisodeNumber

/** One line in the list of a drama. */
sealed interface DramaItem {
    data class Episode(
        val record: DownloadRecord,
        val isWatched: Boolean,
        /** The episode the user is at. */
        val isCurrent: Boolean,
    ) : DramaItem

    /** Neighbouring episodes that are not on this phone. */
    data class Missing(val first: Int, val last: Int) : DramaItem
}

/** [episodes] in episode order with the missing ones between them. */
fun dramaItems(episodes: List<DownloadRecord>, watch: DramaWatch): List<DramaItem> = buildList {
    var next = 1
    for (record in episodes) {
        val number = extractEpisodeNumber(record.spec)
        if (number != null) {
            if (number > next) add(DramaItem.Missing(next, number - 1))
            next = maxOf(next, number + 1)
        }
        add(
            DramaItem.Episode(
                record,
                isWatched = number in watch.watched,
                isCurrent = number != null && number == watch.last,
            ),
        )
    }
}

internal fun timeLeft(progress: WatchProgress): String {
    val seconds = ((progress.durationMs - progress.positionMs).coerceAtLeast(0) + 999) / 1_000
    return if (seconds < 60) "sisa $seconds detik" else "sisa ${(seconds + 59) / 60} menit"
}
