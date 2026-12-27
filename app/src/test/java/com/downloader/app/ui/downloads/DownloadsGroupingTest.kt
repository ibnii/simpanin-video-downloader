package com.downloader.app.ui.downloads

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsGroupingTest {

    @Test
    fun emptyRecordsProduceEmptyFeed() {
        val feed = buildDownloadsFeed(emptyList(), selectedPlatform = null, expandedGroups = emptySet())
        assertTrue(feed.isEmpty)
        assertTrue(feed.items.isEmpty())
        assertTrue(feed.availablePlatforms.isEmpty())
        assertNull(feed.activePlatform)
    }

    @Test
    fun activeSectionOrdersRunningBeforeQueuedAndOldestFirst() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.QUEUED, createdAt = 100),
            record(id = 2, status = DownloadStatus.RUNNING, createdAt = 300),
            record(id = 3, status = DownloadStatus.QUEUED, createdAt = 50),
            record(id = 4, status = DownloadStatus.RUNNING, createdAt = 200),
        )

        val feed = buildDownloadsFeed(records, null, emptySet())
        assertEquals(DownloadListItem.Header(DownloadSection.ACTIVE), feed.items.first())
        val ids = feed.items.filterIsInstance<DownloadListItem.Record>().map { it.record.id }
        assertEquals(listOf(4L, 2L, 3L, 1L), ids)
    }

    @Test
    fun finishedSectionOrdersNewestFirst() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.DONE, createdAt = 100),
            record(id = 2, status = DownloadStatus.DONE, createdAt = 300),
            record(id = 3, status = DownloadStatus.DONE, createdAt = 200),
        )

        val feed = buildDownloadsFeed(records, null, emptySet())
        assertEquals(DownloadListItem.Header(DownloadSection.FINISHED), feed.items.first())
        val ids = feed.items.filterIsInstance<DownloadListItem.Record>().map { it.record.id }
        assertEquals(listOf(2L, 3L, 1L), ids)
    }

    @Test
    fun dramaGroupStaysActiveWhileAnyEpisodeIsActiveAndSortsEpisodesByNumberWhenExpanded() {
        val records = listOf(
            record(
                id = 1,
                platform = Platform.PINEDRAMA,
                status = DownloadStatus.DONE,
                createdAt = 100,
                folder = "Drama A",
                fileName = "Drama A - E010",
                title = "Episode 10",
                media = storedMedia("content://media/1"),
            ),
            record(
                id = 2,
                platform = Platform.PINEDRAMA,
                status = DownloadStatus.RUNNING,
                progress = 50,
                createdAt = 200,
                folder = "Drama A",
                fileName = "Drama A - E002",
                title = "Episode 2",
            ),
            record(
                id = 3,
                platform = Platform.PINEDRAMA,
                status = DownloadStatus.FAILED,
                createdAt = 300,
                folder = "Drama A",
                fileName = "Drama A - E001",
                title = "Episode 1",
                error = DownloadError.RATE_LIMITED,
            ),
            record(
                id = 4,
                platform = Platform.PINEDRAMA,
                status = DownloadStatus.CANCELED,
                createdAt = 400,
                folder = "Drama A",
                fileName = "Drama A - E003",
                title = "Episode 3",
            ),
        )

        val collapsed = buildDownloadsFeed(records, null, emptySet())
        assertEquals(2, collapsed.items.size)
        assertEquals(DownloadListItem.Header(DownloadSection.ACTIVE), collapsed.items[0])
        val group = collapsed.items[1] as DownloadListItem.Group
        assertEquals("Drama A", group.title)
        assertEquals(4, group.totalCount)
        assertEquals(1, group.doneCount)
        assertEquals(1, group.activeCount)
        assertEquals(1, group.failedCount)
        assertEquals(listOf(2L), group.activeIds)
        assertEquals(listOf(3L), group.failedIds)
        assertEquals(listOf(3L, 2L, 4L, 1L), group.allIds)
        assertEquals("content://media/1", group.thumbnailModel)
        assertFalse(group.isIndeterminate)
        assertEquals(1.5f / 4f, group.progress!!, 0.001f)

        val expanded = buildDownloadsFeed(records, null, setOf("PINEDRAMA:Drama A"))
        assertEquals(2, expanded.items.size)
        assertEquals(listOf(3L, 2L, 4L, 1L), (expanded.items[1] as DownloadListItem.Group).episodes.map { it.id })
    }

    @Test
    fun dramasWithTheSameTitleOnTwoPlatformsAreTwoGroups() {
        val records = listOf(Platform.PINEDRAMA, Platform.FREEREELS).mapIndexed { index, platform ->
            record(id = index + 1L, platform = platform, status = DownloadStatus.DONE, createdAt = index + 1L, folder = "Drama")
        }

        val groups = buildDownloadsFeed(records, null, emptySet()).items.filterIsInstance<DownloadListItem.Group>()
        assertEquals(listOf("group:FREEREELS:Drama", "group:PINEDRAMA:Drama"), groups.map { it.key })
        assertEquals(listOf("Drama", "Drama"), groups.map { it.title })
    }

    @Test
    fun finishedDramaGroupMovesToFinishedSection() {
        val records = listOf(
            record(id = 1, platform = Platform.PINEDRAMA, status = DownloadStatus.DONE, createdAt = 100, folder = "Selesai"),
            record(id = 2, platform = Platform.PINEDRAMA, status = DownloadStatus.DONE, createdAt = 250, folder = "Selesai"),
            record(id = 3, platform = Platform.YOUTUBE, status = DownloadStatus.DONE, createdAt = 200),
            record(id = 4, platform = Platform.TIKTOK, status = DownloadStatus.DONE, createdAt = 400),
        )

        val feed = buildDownloadsFeed(records, null, emptySet())
        assertEquals(DownloadListItem.Header(DownloadSection.FINISHED), feed.items.first())
        val keys = feed.items.drop(1).map { it.key }
        assertEquals(listOf("record:4", "group:PINEDRAMA:Selesai", "record:3"), keys)
    }

    @Test
    fun failedDownloadsAndDramasWithFailuresAreListedBeforeFinishedOnes() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.DONE, createdAt = 500),
            record(id = 2, status = DownloadStatus.FAILED, createdAt = 100, error = DownloadError.NO_INTERNET),
            record(id = 3, platform = Platform.PINEDRAMA, status = DownloadStatus.DONE, createdAt = 200, folder = "Drama"),
            record(id = 4, platform = Platform.PINEDRAMA, status = DownloadStatus.FAILED, createdAt = 201, folder = "Drama"),
        )

        val keys = buildDownloadsFeed(records, null, emptySet()).items.map { it.key }
        assertEquals(listOf("section:ATTENTION", "group:PINEDRAMA:Drama", "record:2", "section:FINISHED", "record:1"), keys)
    }

    @Test
    fun canceledDownloadsAreListedBetweenFailedAndFinishedOnes() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.DONE, createdAt = 500),
            record(id = 2, status = DownloadStatus.CANCELED, createdAt = 400),
            record(id = 3, status = DownloadStatus.FAILED, createdAt = 100),
            record(id = 4, status = DownloadStatus.DONE, createdAt = 200, folder = "Drama"),
            record(id = 5, status = DownloadStatus.CANCELED, createdAt = 201, folder = "Drama"),
        )

        val keys = buildDownloadsFeed(records, null, emptySet()).items.map { it.key }
        assertEquals(
            listOf(
                "section:ATTENTION", "record:3",
                "section:CANCELED", "record:2", "group:YOUTUBE:Drama",
                "section:FINISHED", "record:1",
            ),
            keys,
        )
    }

    @Test
    fun clearingASectionNeverTouchesFinishedFiles() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.CANCELED, createdAt = 1),
            record(id = 2, status = DownloadStatus.DONE, createdAt = 2, folder = "Batal"),
            record(id = 3, status = DownloadStatus.CANCELED, createdAt = 3, folder = "Batal"),
            record(id = 4, status = DownloadStatus.DONE, createdAt = 4, folder = "Gagal"),
            record(id = 5, status = DownloadStatus.FAILED, createdAt = 5, folder = "Gagal", error = DownloadError.PRIVATE),
            record(id = 6, status = DownloadStatus.CANCELED, createdAt = 6, folder = "Gagal"),
        )

        val feed = buildDownloadsFeed(records, null, emptySet())
        assertEquals(SectionSummary(count = 2, clearIds = listOf(3, 1)), feed.sections[DownloadSection.CANCELED])
        assertEquals(SectionSummary(count = 1, clearIds = listOf(5)), feed.sections[DownloadSection.ATTENTION])
    }

    @Test
    fun onlyFailuresThatCanSucceedAreRetried() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.FAILED, createdAt = 1, error = DownloadError.PRIVATE),
            record(id = 2, status = DownloadStatus.FAILED, createdAt = 2, error = DownloadError.NO_INTERNET),
            record(id = 3, status = DownloadStatus.FAILED, createdAt = 3, error = null),
            record(id = 4, status = DownloadStatus.FAILED, createdAt = 4, folder = "Drama", error = DownloadError.EPISODE_LOCKED),
            record(id = 5, status = DownloadStatus.FAILED, createdAt = 5, folder = "Drama", error = DownloadError.RATE_LIMITED),
        )

        val feed = buildDownloadsFeed(records, null, emptySet())
        val failed = feed.sections.getValue(DownloadSection.ATTENTION)
        assertEquals(listOf(5L, 3L, 2L), failed.retryIds)
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), failed.clearIds.toSet())
        val group = feed.items.filterIsInstance<DownloadListItem.Group>().single()
        assertEquals(listOf(5L), group.retryIds)
        assertEquals(2, group.failedCount)
    }

    @Test
    fun finishedSectionIsShortenedOnlyWhenAsked() {
        val records = (1L..5L).map { record(id = it, status = DownloadStatus.DONE, createdAt = it) }

        val short = buildDownloadsFeed(records, null, emptySet(), finishedLimit = 3)
        assertEquals(listOf(5L, 4L, 3L), short.items.filterIsInstance<DownloadListItem.Record>().map { it.record.id })
        assertEquals(2, short.hiddenFinished)
        assertEquals(5, short.sections.getValue(DownloadSection.FINISHED).count)

        val full = buildDownloadsFeed(records, null, emptySet())
        assertEquals(6, full.items.size)
        assertEquals(0, full.hiddenFinished)
    }

    @Test
    fun daysAreNamedRelativeToToday() {
        val zone = ZoneId.of("Asia/Jakarta")
        fun at(year: Int, month: Int, day: Int, hour: Int) =
            LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()
        val today = LocalDate.of(2027, 1, 2)

        assertEquals("Hari ini", dayLabel(at(2027, 1, 2, 0), today, zone))
        assertEquals("Kemarin", dayLabel(at(2027, 1, 1, 23), today, zone))
        assertEquals("24 Des 2026", dayLabel(at(2026, 12, 24, 9), today, zone))
        assertEquals("1 Mei", dayLabel(at(2027, 5, 1, 9), LocalDate.of(2027, 8, 1), zone))
    }

    @Test
    fun searchMatchesTitleOrDramaNameWithoutCase() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.DONE, createdAt = 1, title = "Kopi Susu"),
            record(id = 2, status = DownloadStatus.DONE, createdAt = 2, title = "Episode 1", folder = "Rahasia Kopi"),
            record(id = 3, status = DownloadStatus.DONE, createdAt = 3, title = "Pantai"),
        )

        val keys = buildDownloadsFeed(records, null, emptySet(), query = " kopi ").items.drop(1).map { it.key }
        assertEquals(listOf("group:YOUTUBE:Rahasia Kopi", "record:1"), keys)
        val nothing = buildDownloadsFeed(records, null, emptySet(), query = "zzz")
        assertTrue(nothing.items.isEmpty())
        assertFalse(nothing.isEmpty)
    }

    @Test
    fun platformFilterListsOnlyPresentPlatformsAndClearsWhenStale() {
        val records = listOf(
            record(id = 1, platform = Platform.INSTAGRAM, status = DownloadStatus.DONE, createdAt = 100),
            record(id = 2, platform = Platform.YOUTUBE, status = DownloadStatus.DONE, createdAt = 200),
        )

        val filtered = buildDownloadsFeed(records, Platform.INSTAGRAM, emptySet())
        assertEquals(listOf(Platform.YOUTUBE, Platform.INSTAGRAM), filtered.availablePlatforms)
        assertEquals(Platform.INSTAGRAM, filtered.activePlatform)
        val ids = filtered.items.filterIsInstance<DownloadListItem.Record>().map { it.record.id }
        assertEquals(listOf(1L), ids)

        val stale = buildDownloadsFeed(records, Platform.TIKTOK, emptySet())
        assertNull(stale.activePlatform)
        assertEquals(2, stale.items.filterIsInstance<DownloadListItem.Record>().size)
    }

    @Test
    fun blankFolderIsTreatedAsStandaloneRecord() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.DONE, createdAt = 100, folder = "   "),
            record(id = 2, status = DownloadStatus.DONE, createdAt = 200, folder = ""),
        )

        val feed = buildDownloadsFeed(records, null, emptySet())
        assertEquals(2, feed.items.filterIsInstance<DownloadListItem.Record>().size)
        assertTrue(feed.items.filterIsInstance<DownloadListItem.Group>().isEmpty())
    }

    @Test
    fun groupProgressIsIndeterminateWhileRunningWithoutKnownProgress() {
        val records = listOf(
            record(id = 1, status = DownloadStatus.RUNNING, progress = null, createdAt = 100, folder = "Drama"),
            record(id = 2, status = DownloadStatus.QUEUED, progress = null, createdAt = 200, folder = "Drama"),
        )

        val (progress, indeterminate) = computeGroupProgress(records)
        assertNull(progress)
        assertTrue(indeterminate)
    }

    @Test
    fun extractEpisodeNumberPrefersExplicitMarkerOverYearInTitle() {
        val spec = DownloadSpec(
            platform = Platform.PINEDRAMA,
            sourceUrl = "https://example.com",
            selector = "1:2",
            kind = MediaKind.VIDEO,
            title = "Drama 2026 - Episode 12",
            folder = "Drama 2026",
            fileName = "Drama 2026",
            thumbnailUrl = null,
            toGallery = true,
        )
        assertEquals(12, extractEpisodeNumber(spec))
    }

    private fun record(
        id: Long,
        platform: Platform = Platform.YOUTUBE,
        status: DownloadStatus,
        createdAt: Long,
        progress: Int? = null,
        folder: String? = null,
        fileName: String = "video-$id",
        title: String = "Title $id",
        error: DownloadError? = null,
        media: StoredMedia? = null,
    ): DownloadRecord = DownloadRecord(
        id = id,
        spec = DownloadSpec(
            platform = platform,
            sourceUrl = "https://example.com/$id",
            selector = "default",
            kind = MediaKind.VIDEO,
            title = title,
            folder = folder,
            fileName = fileName,
            thumbnailUrl = null,
            toGallery = true,
        ),
        status = status,
        progress = progress,
        error = error,
        media = media,
        createdAt = createdAt,
    )

    private fun storedMedia(uri: String): StoredMedia = StoredMedia(
        uri = uri,
        inGallery = true,
        sizeBytes = 10_000L,
        mimeType = "video/mp4",
        meta = MediaMeta(Platform.PINEDRAMA, MediaKind.VIDEO, "Drama A", "ep", "mp4"),
    )
}
