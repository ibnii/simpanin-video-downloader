package com.downloader.app.ui.downloads

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform

enum class DownloadSection(val title: String) {
    ACTIVE("Berjalan"),
    ATTENTION("Perlu dicek"),
    FINISHED("Selesai"),
}

sealed interface DownloadListItem {
    val key: String
    val contentType: String

    data class Header(val section: DownloadSection) : DownloadListItem {
        override val key: String = "section:${section.name}"
        override val contentType: String = "section"
    }

    data class Group(
        val groupKey: String,
        val title: String,
        val platform: Platform,
        val thumbnailModel: Any?,
        val thumbnailKind: MediaKind,
        val totalCount: Int,
        val doneCount: Int,
        val activeCount: Int,
        val failedCount: Int,
        /** 0f..1f when determinate, or null when [isIndeterminate] is true. */
        val progress: Float?,
        val isIndeterminate: Boolean,
        val expanded: Boolean,
        val activeIds: List<Long>,
        val failedIds: List<Long>,
        val allIds: List<Long>,
    ) : DownloadListItem {
        val isActive: Boolean get() = activeCount > 0
        override val key: String = "group:$groupKey"
        override val contentType: String = "group"
    }

    data class Record(
        val record: DownloadRecord,
        val isEpisode: Boolean,
    ) : DownloadListItem {
        override val key: String = "record:${record.id}"
        override val contentType: String = "record"
    }
}

data class DownloadsFeed(
    val availablePlatforms: List<Platform> = emptyList(),
    val activePlatform: Platform? = null,
    val items: List<DownloadListItem> = emptyList(),
    val isEmpty: Boolean = true,
)

fun DownloadStatus.isActive(): Boolean = this == DownloadStatus.RUNNING || this == DownloadStatus.QUEUED

private val EPISODE_MARKER_REGEX = Regex("""(?i)\b(?:episode|ep\.?|e)\s*0*(\d+)\b""")
private val NUMBER_REGEX = Regex("""(\d+)""")

/**
 * Extracts an episode number from a download spec, preferring explicit markers (E/Ep/Episode)
 * before falling back to the last number in the file name or title.
 */
fun extractEpisodeNumber(spec: DownloadSpec): Int? =
    EPISODE_MARKER_REGEX.findAll(spec.fileName).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()
        ?: EPISODE_MARKER_REGEX.findAll(spec.title).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()
        ?: NUMBER_REGEX.findAll(spec.fileName).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()
        ?: NUMBER_REGEX.findAll(spec.title).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()

/** Short name inside a drama group, whose row already shows the drama title. */
fun episodeLabel(spec: DownloadSpec): String = extractEpisodeNumber(spec)?.let { "Episode $it" } ?: spec.title

/** Returns `(progressFraction, isIndeterminate)` for a drama group. */
fun computeGroupProgress(records: List<DownloadRecord>): Pair<Float?, Boolean> {
    if (records.isEmpty()) return 0f to false
    val total = records.size
    var completedUnits = 0f
    var hasKnownRunningProgress = false
    var hasActive = false

    for (record in records) {
        when (record.status) {
            DownloadStatus.DONE -> completedUnits += 1f
            DownloadStatus.RUNNING -> {
                hasActive = true
                val p = record.progress
                if (p != null) {
                    hasKnownRunningProgress = true
                    completedUnits += p.coerceIn(0, 100) / 100f
                }
            }
            DownloadStatus.QUEUED -> hasActive = true
            DownloadStatus.FAILED, DownloadStatus.CANCELED -> Unit
        }
    }

    if (hasActive && completedUnits == 0f && !hasKnownRunningProgress) {
        return null to true
    }
    return (completedUnits / total).coerceIn(0f, 1f) to false
}

private sealed class Entry {
    abstract val hasRunning: Boolean
    abstract val isActive: Boolean
    abstract val hasFailed: Boolean
    abstract val oldestActiveAt: Long
    abstract val oldestActiveId: Long
    abstract val newestAt: Long
    abstract val newestId: Long

    class Single(val record: DownloadRecord) : Entry() {
        override val hasRunning: Boolean = record.status == DownloadStatus.RUNNING
        override val isActive: Boolean = record.status.isActive()
        override val hasFailed: Boolean = record.status == DownloadStatus.FAILED
        override val oldestActiveAt: Long = record.createdAt
        override val oldestActiveId: Long = record.id
        override val newestAt: Long = record.createdAt
        override val newestId: Long = record.id
    }

    class Folder(val key: String, val records: List<DownloadRecord>) : Entry() {
        private val active = records.filter { it.status.isActive() }
        override val hasRunning: Boolean = active.any { it.status == DownloadStatus.RUNNING }
        override val isActive: Boolean = active.isNotEmpty()
        override val hasFailed: Boolean = records.any { it.status == DownloadStatus.FAILED }
        private val oldestActive = active.minWithOrNull(compareBy<DownloadRecord> { it.createdAt }.thenBy { it.id })
        override val oldestActiveAt: Long = oldestActive?.createdAt ?: Long.MAX_VALUE
        override val oldestActiveId: Long = oldestActive?.id ?: Long.MAX_VALUE
        private val newest = records.maxWith(compareBy<DownloadRecord> { it.createdAt }.thenBy { it.id })
        override val newestAt: Long = newest.createdAt
        override val newestId: Long = newest.id
    }
}

private val ACTIVE_ORDER = compareBy<Entry>(
    { if (it.hasRunning) 0 else 1 },
    { it.oldestActiveAt },
    { it.oldestActiveId },
)

private val FINISHED_ORDER = compareByDescending<Entry> { it.newestAt }
    .thenByDescending { it.newestId }

private val EPISODE_ORDER = compareBy<DownloadRecord, Int?>(nullsLast()) { extractEpisodeNumber(it.spec) }
    .thenBy { it.createdAt }
    .thenBy { it.id }

fun buildDownloadsFeed(
    records: List<DownloadRecord>,
    selectedPlatform: Platform?,
    expandedGroups: Set<String>,
    query: String = "",
): DownloadsFeed {
    if (records.isEmpty()) return DownloadsFeed()

    val presentPlatforms = records.mapTo(mutableSetOf()) { it.spec.platform }
    val availablePlatforms = Platform.entries.filter { it in presentPlatforms }
    val activePlatform = selectedPlatform?.takeIf { it in presentPlatforms }
    val words = query.trim()
    val filtered = records.filter { record ->
        (activePlatform == null || record.spec.platform == activePlatform) &&
            (words.isEmpty() || record.spec.title.contains(words, ignoreCase = true) ||
                record.spec.folder.orEmpty().contains(words, ignoreCase = true))
    }

    val grouped = linkedMapOf<String, MutableList<DownloadRecord>>()
    val singles = mutableListOf<Entry.Single>()

    for (record in filtered) {
        val folder = record.spec.folder?.trim()?.takeIf { it.isNotEmpty() }
        if (folder == null) {
            singles += Entry.Single(record)
        } else {
            grouped.getOrPut(folder) { mutableListOf() } += record
        }
    }

    val entries = singles + grouped.map { (folder, groupRecords) ->
        Entry.Folder(folder, groupRecords.sortedWith(EPISODE_ORDER))
    }

    val activeEntries = entries.filter { it.isActive }.sortedWith(ACTIVE_ORDER)
    val (attentionEntries, finishedEntries) = entries.filterNot { it.isActive }.sortedWith(FINISHED_ORDER)
        .partition { it.hasFailed }

    val items = buildList {
        if (activeEntries.isNotEmpty()) {
            add(DownloadListItem.Header(DownloadSection.ACTIVE))
            appendEntries(activeEntries, expandedGroups)
        }
        if (attentionEntries.isNotEmpty()) {
            add(DownloadListItem.Header(DownloadSection.ATTENTION))
            appendEntries(attentionEntries, expandedGroups)
        }
        if (finishedEntries.isNotEmpty()) {
            add(DownloadListItem.Header(DownloadSection.FINISHED))
            appendEntries(finishedEntries, expandedGroups)
        }
    }

    return DownloadsFeed(
        availablePlatforms = availablePlatforms,
        activePlatform = activePlatform,
        items = items,
        isEmpty = false,
    )
}

private fun MutableList<DownloadListItem>.appendEntries(
    entries: List<Entry>,
    expandedGroups: Set<String>,
) {
    for (entry in entries) {
        when (entry) {
            is Entry.Single -> add(DownloadListItem.Record(entry.record, isEpisode = false))
            is Entry.Folder -> {
                val expanded = entry.key in expandedGroups
                val group = toGroupItem(entry.key, entry.records, expanded)
                add(group)
                if (expanded) {
                    entry.records.forEach { add(DownloadListItem.Record(it, isEpisode = true)) }
                }
            }
        }
    }
}

private fun toGroupItem(
    key: String,
    sortedEpisodes: List<DownloadRecord>,
    expanded: Boolean,
): DownloadListItem.Group {
    val first = sortedEpisodes.first()
    val doneWithMedia = sortedEpisodes.firstOrNull { it.status == DownloadStatus.DONE && it.media != null }
    val thumbnailModel: Any? = doneWithMedia?.media?.uri
        ?: sortedEpisodes.firstNotNullOfOrNull { it.spec.thumbnailUrl }
    val (progress, isIndeterminate) = computeGroupProgress(sortedEpisodes)
    val activeIds = sortedEpisodes.filter { it.status.isActive() }.map { it.id }
    val failedIds = sortedEpisodes.filter { it.status == DownloadStatus.FAILED }.map { it.id }
    val doneCount = sortedEpisodes.count { it.status == DownloadStatus.DONE }

    return DownloadListItem.Group(
        groupKey = key,
        title = key,
        platform = first.spec.platform,
        thumbnailModel = thumbnailModel,
        thumbnailKind = doneWithMedia?.spec?.kind ?: first.spec.kind,
        totalCount = sortedEpisodes.size,
        doneCount = doneCount,
        activeCount = activeIds.size,
        failedCount = failedIds.size,
        progress = progress,
        isIndeterminate = isIndeterminate,
        expanded = expanded,
        activeIds = activeIds,
        failedIds = failedIds,
        allIds = sortedEpisodes.map { it.id },
    )
}
