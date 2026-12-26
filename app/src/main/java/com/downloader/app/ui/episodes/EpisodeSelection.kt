package com.downloader.app.ui.episodes

import com.downloader.app.core.Episode

sealed interface RangeSelectionResult {
    data class Selected(val videoIds: Set<String>) : RangeSelectionResult
    data class OutOfBounds(val minNumber: Int, val maxNumber: Int) : RangeSelectionResult
    data object NoMatchingEpisodes : RangeSelectionResult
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

    fun allDownloadableSelected(downloadableIds: Set<String>, selectedIds: Set<String>): Boolean =
        downloadableIds.isNotEmpty() && selectedIds.containsAll(downloadableIds)

    fun toggle(episodes: List<Episode>, selectedIds: Set<String>, videoId: String): Set<String> {
        val episode = episodes.firstOrNull { it.videoId == videoId } ?: return selectedIds
        if (!episode.isDownloadable) return selectedIds
        return if (videoId in selectedIds) selectedIds - videoId else selectedIds + videoId
    }

    fun toggleAll(episodes: List<Episode>, selectedIds: Set<String>): Set<String> {
        val downloadable = downloadableIds(episodes)
        return if (allDownloadableSelected(downloadable, selectedIds)) emptySet() else downloadable
    }

    fun selectRange(episodes: List<Episode>, fromNumber: Int, toNumber: Int): RangeSelectionResult {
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
        val ids = inRange.asSequence()
            .filter(Episode::isDownloadable)
            .map(Episode::videoId)
            .toSet()
        return RangeSelectionResult.Selected(ids)
    }

    fun selectBetween(
        episodes: List<Episode>,
        selectedIds: Set<String>,
        anchorVideoId: String?,
        targetVideoId: String,
    ): Set<String> {
        val targetIndex = episodes.indexOfFirst { it.videoId == targetVideoId }
        if (targetIndex == -1 || !episodes[targetIndex].isDownloadable) return selectedIds
        val anchorIndex = anchorVideoId?.let { id -> episodes.indexOfFirst { it.videoId == id } } ?: -1
        if (anchorIndex == -1) return selectedIds + targetVideoId
        val low = minOf(anchorIndex, targetIndex)
        val high = maxOf(anchorIndex, targetIndex)
        val additions = episodes.subList(low, high + 1)
            .asSequence()
            .filter(Episode::isDownloadable)
            .map(Episode::videoId)
        return selectedIds + additions
    }

    fun selectedEpisodes(episodes: List<Episode>, selectedIds: Set<String>): List<Episode> =
        episodes.filter { it.isDownloadable && it.videoId in selectedIds }
}
