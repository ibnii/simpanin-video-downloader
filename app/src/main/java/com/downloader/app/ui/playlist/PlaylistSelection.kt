package com.downloader.app.ui.playlist

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.PlaylistVideo

/** YouTube turns away addresses that ask for too much at once. */
const val MAX_SELECTED = 50

/** Videos are told apart by their address. */
object PlaylistSelection {
    /** Leaves the selection as it is when the video is unavailable or there is no room for it. */
    fun toggle(selected: Set<String>, video: PlaylistVideo): Set<String> = when {
        video.url in selected -> selected - video.url
        !video.isAvailable || selected.size >= MAX_SELECTED -> selected
        else -> selected + video.url
    }

    /** The first [MAX_SELECTED] videos that can be downloaded and are neither saved nor on their way. */
    fun missing(videos: List<PlaylistVideo>, progress: PlaylistProgress): Set<String> =
        videos.asSequence()
            .filter { it.isAvailable && it.url !in progress.saved && it.url !in progress.queued }
            .take(MAX_SELECTED)
            .mapTo(mutableSetOf(), PlaylistVideo::url)

    /** In the order of the list. */
    fun selectedVideos(videos: List<PlaylistVideo>, selected: Set<String>): List<PlaylistVideo> =
        videos.filter { it.isAvailable && it.url in selected }
}

/** Addresses of videos that Simpanin already has or is fetching. */
data class PlaylistProgress(val saved: Set<String> = emptySet(), val queued: Set<String> = emptySet())

/** By kind, because having the audio of a video does not mean having the video. */
fun playlistProgress(records: List<DownloadRecord>): Map<MediaKind, PlaylistProgress> =
    records.groupBy { it.spec.kind }.mapValues { (_, own) -> progressOf(own) }

private fun progressOf(records: List<DownloadRecord>): PlaylistProgress {
    fun urls(vararg statuses: DownloadStatus) =
        records.filter { it.status in statuses }.mapTo(mutableSetOf()) { it.spec.sourceUrl }
    val saved = urls(DownloadStatus.DONE)
    return PlaylistProgress(saved, urls(DownloadStatus.QUEUED, DownloadStatus.RUNNING) - saved)
}
