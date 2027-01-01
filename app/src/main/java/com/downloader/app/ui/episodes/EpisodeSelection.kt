package com.downloader.app.ui.episodes

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Episode
import com.downloader.app.core.NO_SUBTITLES
import com.downloader.app.core.Platform

sealed interface RangeSelectionResult {
    data class Selected(val videoIds: Set<String>) : RangeSelectionResult
    data class OutOfBounds(val minNumber: Int, val maxNumber: Int) : RangeSelectionResult
    data object NoMatchingEpisodes : RangeSelectionResult
    data object NothingToDownload : RangeSelectionResult
    data object EmptyList : RangeSelectionResult
}

object EpisodeSelection {
    fun downloadableIds(episodes: List<Episode>): Set<String> =
        episodes.asSequence()
            .filter(Episode::isDownloadable)
            .map(Episode::videoId)
            .toSet()

    fun countSelected(downloadableIds: Set<String>, selectedIds: Set<String>): Int =
        selectedIds.count { it in downloadableIds }

    fun toggle(episodes: List<Episode>, selectedIds: Set<String>, videoId: String): Set<String> {
        val episode = episodes.firstOrNull { it.videoId == videoId } ?: return selectedIds
        if (!episode.isDownloadable) return selectedIds
        return if (videoId in selectedIds) selectedIds - videoId else selectedIds + videoId
    }

    /** Every episode between the two numbers that can be downloaded and is not [taken] yet. */
    fun selectRange(
        episodes: List<Episode>,
        fromNumber: Int,
        toNumber: Int,
        taken: Set<String> = emptySet(),
    ): RangeSelectionResult {
        if (episodes.isEmpty()) return RangeSelectionResult.EmptyList
        val min = episodes.minOf(Episode::number)
        val max = episodes.maxOf(Episode::number)
        if (fromNumber !in min..max || toNumber !in min..max) {
            return RangeSelectionResult.OutOfBounds(min, max)
        }
        val low = minOf(fromNumber, toNumber)
        val high = maxOf(fromNumber, toNumber)
        val inRange = episodes.filter { it.number in low..high }
        if (inRange.isEmpty()) return RangeSelectionResult.NoMatchingEpisodes
        val ids = missing(inRange, taken)
        return if (ids.isEmpty()) RangeSelectionResult.NothingToDownload else RangeSelectionResult.Selected(ids)
    }

    /** Adds the episodes up to [targetVideoId], leaving out [taken] ones unless it is the target itself. */
    fun selectBetween(
        episodes: List<Episode>,
        selectedIds: Set<String>,
        anchorVideoId: String?,
        targetVideoId: String,
        taken: Set<String> = emptySet(),
    ): Set<String> {
        val targetIndex = episodes.indexOfFirst { it.videoId == targetVideoId }
        if (targetIndex == -1 || !episodes[targetIndex].isDownloadable) return selectedIds
        val anchorIndex = anchorVideoId?.let { id -> episodes.indexOfFirst { it.videoId == id } } ?: -1
        if (anchorIndex == -1) return selectedIds + targetVideoId
        val low = minOf(anchorIndex, targetIndex)
        val high = maxOf(anchorIndex, targetIndex)
        return selectedIds + missing(episodes.subList(low, high + 1), taken) + targetVideoId
    }

    /** [before] and everything from the held episode to [toVideoId]. Only the held one may be [taken] already. */
    fun selectDragged(
        episodes: List<Episode>,
        before: Set<String>,
        fromVideoId: String,
        toVideoId: String,
        taken: Set<String>,
    ): Set<String> {
        val from = episodes.indexOfFirst { it.videoId == fromVideoId }
        val to = episodes.indexOfFirst { it.videoId == toVideoId }
        if (from == -1 || to == -1) return before
        return before + missing(episodes.subList(minOf(from, to), maxOf(from, to) + 1), taken) + fromVideoId
    }

    fun selectedEpisodes(episodes: List<Episode>, selectedIds: Set<String>): List<Episode> =
        episodes.filter { it.isDownloadable && it.videoId in selectedIds }

    /** The first [count] episodes after the last one already taken that can still be downloaded. */
    fun next(episodes: List<Episode>, taken: Set<String>, count: Int): Set<String> {
        val lastTaken = episodes.indexOfLast { it.videoId in taken }
        return episodes.drop(lastTaken + 1).filter(Episode::isDownloadable).take(count).mapTo(mutableSetOf(), Episode::videoId)
    }

    /**
     * [selectedIds] and the [count] episodes that follow the last one selected or [taken]. Gaps left behind are filled
     * once nothing remains after it.
     */
    fun addNext(episodes: List<Episode>, selectedIds: Set<String>, taken: Set<String>, count: Int): Set<String> {
        val known = taken + selectedIds
        return selectedIds + next(episodes, known, count).ifEmpty { missing(episodes, known).take(count).toSet() }
    }

    fun missing(episodes: List<Episode>, taken: Set<String>): Set<String> =
        episodes.filter { it.isDownloadable && it.videoId !in taken }.mapTo(mutableSetOf(), Episode::videoId)
}

/** Episodes of one drama that Simpanin already has or is fetching, by video id. */
data class EpisodeProgress(val saved: Set<String> = emptySet(), val queued: Set<String> = emptySet()) {
    val taken: Set<String> get() = saved + queued
}

fun episodeProgress(records: List<DownloadRecord>, platform: Platform, collectionId: String): EpisodeProgress {
    val prefix = "$collectionId:"
    val own = records.filter { it.spec.platform == platform && it.spec.selector.startsWith(prefix) }
    fun ids(vararg statuses: DownloadStatus) =
        own.filter { it.status in statuses }.mapTo(mutableSetOf()) { it.spec.selector.removePrefix(prefix).removeSuffix(NO_SUBTITLES) }
    val saved = ids(DownloadStatus.DONE)
    return EpisodeProgress(saved, ids(DownloadStatus.QUEUED, DownloadStatus.RUNNING) - saved)
}
