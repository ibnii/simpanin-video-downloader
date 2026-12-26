package com.downloader.app.ui.home

import com.downloader.app.core.DownloadRecord
import com.downloader.app.ui.collection.CollectionEntry
import com.downloader.app.ui.collection.buildCollection
import com.downloader.app.ui.downloads.DownloadListItem
import com.downloader.app.ui.downloads.DownloadSection
import com.downloader.app.ui.downloads.buildDownloadsFeed

/** The downloads Home shows. */
data class HomeOverview(
    val running: List<DownloadListItem> = emptyList(),
    val failed: List<DownloadListItem> = emptyList(),
    /** Running and failed ones that did not fit here. */
    val hiddenCount: Int = 0,
    val recent: List<CollectionEntry> = emptyList(),
) {
    val isEmpty: Boolean get() = running.isEmpty() && failed.isEmpty() && recent.isEmpty()
}

fun homeOverview(records: List<DownloadRecord>): HomeOverview {
    val feed = buildDownloadsFeed(records, selectedPlatform = null, expandedGroups = emptySet()).items
    fun section(section: DownloadSection) = feed
        .dropWhile { it != DownloadListItem.Header(section) }.drop(1)
        .takeWhile { it !is DownloadListItem.Header }

    val running = section(DownloadSection.ACTIVE)
    val failed = section(DownloadSection.ATTENTION)
    return HomeOverview(
        running = running.take(MAX_ROWS),
        failed = failed.take(MAX_ROWS),
        hiddenCount = (running.size - MAX_ROWS).coerceAtLeast(0) + (failed.size - MAX_ROWS).coerceAtLeast(0),
        recent = buildCollection(records).flatMap { it.entries }.sortedByDescending { it.newestAt }.take(MAX_RECENT),
    )
}

private const val MAX_ROWS = 3
private const val MAX_RECENT = 10
