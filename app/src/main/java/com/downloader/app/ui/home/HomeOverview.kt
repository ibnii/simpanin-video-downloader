package com.downloader.app.ui.home

import com.downloader.app.core.DownloadRecord
import com.downloader.app.ui.collection.CollectionEntry
import com.downloader.app.ui.collection.buildCollection
import com.downloader.app.ui.downloads.DownloadListItem
import com.downloader.app.ui.downloads.DownloadSection
import com.downloader.app.ui.downloads.buildDownloadsFeed

/** What Home shows below the link field. */
data class HomeOverview(
    val running: List<DownloadListItem> = emptyList(),
    val recent: List<CollectionEntry> = emptyList(),
)

fun homeOverview(records: List<DownloadRecord>): HomeOverview {
    val feed = buildDownloadsFeed(records, selectedPlatform = null, expandedGroups = emptySet()).items
    val running = if (feed.firstOrNull() == DownloadListItem.Header(DownloadSection.ACTIVE)) {
        feed.drop(1).takeWhile { it !is DownloadListItem.Header }
    } else {
        emptyList()
    }
    return HomeOverview(
        running = running.take(MAX_RUNNING),
        recent = buildCollection(records).flatMap { it.entries }.sortedByDescending { it.newestAt }.take(MAX_RECENT),
    )
}

private const val MAX_RUNNING = 3
private const val MAX_RECENT = 10
