package com.downloader.app.ui.downloads

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.dramaKey
import com.downloader.app.ui.common.canRetry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DownloadSection(val title: String) {
    ACTIVE("Berjalan"),
    ATTENTION("Gagal"),
    CANCELED("Dibatalkan"),
    FINISHED("Selesai"),
}

/** What a section holds, and what its header can do for all of it at once. */
data class SectionSummary(
    val count: Int,
    val retryIds: List<Long> = emptyList(),
    /** Failed or canceled downloads only, never the finished episodes of a drama listed with them. */
    val clearIds: List<Long> = emptyList(),
)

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
        /** Only those whose file is still there. */
        val doneCount: Int,
        val goneCount: Int,
        val activeCount: Int,
        val failedCount: Int,
        /** 0f..1f when determinate, or null when [isIndeterminate] is true. */
        val progress: Float?,
        val isIndeterminate: Boolean,
        val expanded: Boolean,
        val activeIds: List<Long>,
        val failedIds: List<Long>,
        /** The failed ones that may succeed when tried again. */
        val retryIds: List<Long>,
        val canceledIds: List<Long>,
        val allIds: List<Long>,
        val newestAt: Long,
        /** Filled only while [expanded]. */
        val episodes: List<DownloadRecord>,
    ) : DownloadListItem {
        val isActive: Boolean get() = activeCount > 0
        override val key: String = "group:$groupKey"
        override val contentType: String = "group"
    }

    data class Record(val record: DownloadRecord) : DownloadListItem {
        override val key: String = "record:${record.id}"
        override val contentType: String = "record"
    }
}

data class DownloadsFeed(
    val availablePlatforms: List<Platform> = emptyList(),
    val activePlatform: Platform? = null,
    val items: List<DownloadListItem> = emptyList(),
    val sections: Map<DownloadSection, SectionSummary> = emptyMap(),
    /** Finished entries left out of [items] because of the limit. */
    val hiddenFinished: Int = 0,
    val isEmpty: Boolean = true,
)

fun DownloadStatus.isActive(): Boolean = this == DownloadStatus.RUNNING || this == DownloadStatus.QUEUED

/** Downloaded, but the file was deleted outside the app. It may still come back from the trash. */
val DownloadRecord.isFileGone: Boolean get() = status == DownloadStatus.DONE && media == null

/** False for finished ones, and for failures that would only repeat themselves. */
fun DownloadRecord.canRetry(): Boolean = when (status) {
    DownloadStatus.CANCELED -> true
    DownloadStatus.FAILED -> (error ?: DownloadError.UNKNOWN).canRetry()
    DownloadStatus.QUEUED, DownloadStatus.RUNNING, DownloadStatus.DONE -> false
}

private val INDONESIAN = Locale.forLanguageTag("id")
private val DAY = DateTimeFormatter.ofPattern("d MMM", INDONESIAN)
private val DAY_AND_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", INDONESIAN)

fun dayLabel(time: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    return when {
        day == today -> "Hari ini"
        day == today.minusDays(1) -> "Kemarin"
        day.year == today.year -> day.format(DAY)
        else -> day.format(DAY_AND_YEAR)
    }
}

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
    abstract val all: List<DownloadRecord>
    abstract val hasRunning: Boolean
    abstract val isActive: Boolean
    abstract val hasFailed: Boolean
    abstract val oldestActiveAt: Long
    abstract val oldestActiveId: Long
    abstract val newestAt: Long
    abstract val newestId: Long
    val hasCanceled: Boolean get() = all.any { it.status == DownloadStatus.CANCELED }

    class Single(val record: DownloadRecord) : Entry() {
        override val all: List<DownloadRecord> = listOf(record)
        override val hasRunning: Boolean = record.status == DownloadStatus.RUNNING
        override val isActive: Boolean = record.status.isActive()
        override val hasFailed: Boolean = record.status == DownloadStatus.FAILED
        override val oldestActiveAt: Long = record.createdAt
        override val oldestActiveId: Long = record.id
        override val newestAt: Long = record.createdAt
        override val newestId: Long = record.id
    }

    class Folder(val title: String, val records: List<DownloadRecord>) : Entry() {
        val key = dramaKey(records.first().spec.platform, title)
        override val all: List<DownloadRecord> get() = records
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
    finishedLimit: Int = Int.MAX_VALUE,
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

    val grouped = linkedMapOf<Pair<Platform, String>, MutableList<DownloadRecord>>()
    val singles = mutableListOf<Entry.Single>()

    for (record in filtered) {
        val folder = record.spec.folder?.trim()?.takeIf { it.isNotEmpty() }
        if (folder == null) {
            singles += Entry.Single(record)
        } else {
            grouped.getOrPut(record.spec.platform to folder) { mutableListOf() } += record
        }
    }

    val entries = singles + grouped.map { (group, groupRecords) ->
        Entry.Folder(group.second, groupRecords.sortedWith(EPISODE_ORDER))
    }

    val sections = entries.groupBy {
        when {
            it.isActive -> DownloadSection.ACTIVE
            it.hasFailed -> DownloadSection.ATTENTION
            it.hasCanceled -> DownloadSection.CANCELED
            else -> DownloadSection.FINISHED
        }
    }.mapValues { (section, found) ->
        found.sortedWith(if (section == DownloadSection.ACTIVE) ACTIVE_ORDER else FINISHED_ORDER)
    }

    val items = buildList {
        for (section in DownloadSection.entries) {
            val found = sections[section] ?: continue
            add(DownloadListItem.Header(section))
            appendEntries(if (section == DownloadSection.FINISHED) found.take(finishedLimit) else found, expandedGroups)
        }
    }

    return DownloadsFeed(
        availablePlatforms = availablePlatforms,
        activePlatform = activePlatform,
        items = items,
        sections = sections.mapValues { (section, found) -> summarize(section, found) },
        hiddenFinished = (sections[DownloadSection.FINISHED].orEmpty().size - finishedLimit).coerceAtLeast(0),
        isEmpty = false,
    )
}

private fun summarize(section: DownloadSection, entries: List<Entry>): SectionSummary {
    val clearable = when (section) {
        DownloadSection.ATTENTION -> DownloadStatus.FAILED
        DownloadSection.CANCELED -> DownloadStatus.CANCELED
        DownloadSection.ACTIVE, DownloadSection.FINISHED -> return SectionSummary(entries.size)
    }
    val records = entries.flatMap { it.all }.filter { it.status == clearable }
    return SectionSummary(
        count = entries.size,
        retryIds = if (section == DownloadSection.ATTENTION) records.filter { it.canRetry() }.map { it.id } else emptyList(),
        clearIds = records.map { it.id },
    )
}

private fun MutableList<DownloadListItem>.appendEntries(
    entries: List<Entry>,
    expandedGroups: Set<String>,
) {
    for (entry in entries) {
        when (entry) {
            is Entry.Single -> add(DownloadListItem.Record(entry.record))
            is Entry.Folder -> add(toGroupItem(entry, expanded = entry.key in expandedGroups))
        }
    }
}

private fun toGroupItem(entry: Entry.Folder, expanded: Boolean): DownloadListItem.Group {
    val sortedEpisodes = entry.records
    val first = sortedEpisodes.first()
    val doneWithMedia = sortedEpisodes.firstOrNull { it.status == DownloadStatus.DONE && it.media != null }
    val thumbnailModel: Any? = doneWithMedia?.media?.uri
        ?: sortedEpisodes.firstNotNullOfOrNull { it.spec.thumbnailUrl }
    val (progress, isIndeterminate) = computeGroupProgress(sortedEpisodes)
    val activeIds = sortedEpisodes.filter { it.status.isActive() }.map { it.id }
    val failed = sortedEpisodes.filter { it.status == DownloadStatus.FAILED }
    val goneCount = sortedEpisodes.count { it.isFileGone }
    val doneCount = sortedEpisodes.count { it.status == DownloadStatus.DONE } - goneCount

    return DownloadListItem.Group(
        groupKey = entry.key,
        title = entry.title,
        platform = first.spec.platform,
        thumbnailModel = thumbnailModel,
        thumbnailKind = doneWithMedia?.spec?.kind ?: first.spec.kind,
        totalCount = sortedEpisodes.size,
        doneCount = doneCount,
        goneCount = goneCount,
        activeCount = activeIds.size,
        failedCount = failed.size,
        progress = progress,
        isIndeterminate = isIndeterminate,
        expanded = expanded,
        activeIds = activeIds,
        failedIds = failed.map { it.id },
        retryIds = failed.filter { it.canRetry() }.map { it.id },
        canceledIds = sortedEpisodes.filter { it.status == DownloadStatus.CANCELED }.map { it.id },
        allIds = sortedEpisodes.map { it.id },
        newestAt = entry.newestAt,
        episodes = if (expanded) sortedEpisodes else emptyList(),
    )
}
