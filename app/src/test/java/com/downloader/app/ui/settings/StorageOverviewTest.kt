package com.downloader.app.ui.settings

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.WatchHistory
import com.downloader.app.core.dramaKey
import com.downloader.app.ui.collection.buildCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageOverviewTest {
    private val records = listOf(
        record(1, Platform.TIKTOK, 2_000_000),
        record(2, Platform.YOUTUBE, 1_000_000),
        record(3, Platform.YOUTUBE, 5_000_000),
        record(4, Platform.PINEDRAMA, 3_000_000, "Drama", "Drama - E001"),
        record(5, Platform.PINEDRAMA, 4_000_000, "Drama", "Drama - E002"),
        record(6, Platform.PINEDRAMA, 1_000_000, "Lain", "Lain - E001"),
        record(7, Platform.FREEREELS, 1_000_000, "Drama", "Drama - E001"),
    )

    private fun overview(records: List<DownloadRecord> = this.records, vararg watched: Pair<String, Set<Int>>) =
        storageOverview(buildCollection(records), WatchHistory(watched.associate { (key, numbers) -> key to DramaWatch(watched = numbers) }))

    @Test
    fun biggestPlatformsAndEntriesComeFirst() {
        val overview = overview()

        assertEquals(
            listOf(Platform.PINEDRAMA, Platform.YOUTUBE, Platform.TIKTOK, Platform.FREEREELS),
            overview.platforms.map { it.platform },
        )
        assertEquals(listOf(8_000_000L, 6_000_000L, 2_000_000L, 1_000_000L), overview.platforms.map { it.sizeBytes })
        assertEquals(listOf("drama:PINEDRAMA:Drama", "drama:PINEDRAMA:Lain"), overview.platforms[0].entries.map { it.entry.key })
        assertEquals(listOf("file:3", "file:2"), overview.platforms[1].entries.map { it.entry.key })
        assertEquals(17_000_000L, overview.sizeBytes)
        assertEquals(7, overview.fileCount)
    }

    @Test
    fun watchedEpisodesAreCountedPerDramaAndInTotal() {
        val overview = overview(
            records,
            dramaKey(Platform.PINEDRAMA, "Drama") to setOf(2, 3),
            dramaKey(Platform.PINEDRAMA, "Lain") to setOf(1),
        )

        assertEquals(
            listOf(StorageBatch(listOf(5), 4_000_000), StorageBatch(listOf(6), 1_000_000)),
            overview.platforms[0].entries.map { it.watched },
        )
        assertEquals(StorageBatch(listOf(5, 6), 5_000_000), overview.watched)
    }

    @Test
    fun foldersOfPlatformsWithoutEpisodesAreNeverWatched() {
        val overview = overview(
            listOf(record(1, Platform.YOUTUBE, 1_000_000, "Folder", "Video 1")),
            dramaKey(Platform.YOUTUBE, "Folder") to setOf(1),
        )

        assertEquals(StorageBatch(), overview.watched)
    }

    @Test
    fun sharesAddUpInTheOrderOfThePlatforms() {
        val shares = overview().shares

        assertEquals(listOf(Platform.YOUTUBE, Platform.TIKTOK, Platform.PINEDRAMA, Platform.FREEREELS), shares.map { it.platform })
        assertEquals(1f, shares.map { it.fraction }.sum(), 0.001f)
        assertTrue(overview(listOf(record(1, Platform.TIKTOK, 0))).shares.isEmpty())
    }

    @Test
    fun countsTellEpisodesFromFiles() {
        val overview = overview(records + record(8, Platform.PINEDRAMA, 1_000))

        assertEquals("3 episode · 1 file", overview.platforms[0].countLabel)
        assertEquals("2 file", overview.platforms[1].countLabel)
    }

    @Test
    fun questionNamesCountAndSizeAndThatItIsFinal() {
        val overview = overview(records, dramaKey(Platform.PINEDRAMA, "Drama") to setOf(1))
        val drama = overview.platforms[0].entries[0]

        assertEquals(StorageDeletion(StorageScope.DRAMA, "Drama", StorageBatch(listOf(4, 5), 7_000_000)), drama.deleteAll())
        assertEquals(listOf(4L), drama.deleteWatched().batch.ids)
        assertEquals(StorageScope.FILE, overview.platforms[1].entries[0].deleteAll().scope)
        assertEquals(
            "2 episode \"Drama\" (7,0 MB) akan dihapus dari HP dan dari Riwayat. Tindakan ini tidak bisa dibatalkan.",
            drama.deleteAll().explanation,
        )
        assertTrue(overview.deleteWatched().explanation.startsWith("1 episode yang sudah ditonton dari semua drama (3,0 MB)"))
    }

    private fun record(id: Long, platform: Platform, sizeBytes: Long, folder: String? = null, fileName: String = "file") = DownloadRecord(
        id = id,
        spec = DownloadSpec(platform, "https://x/$id", "s", MediaKind.VIDEO, "Judul", folder, fileName, null, true),
        status = DownloadStatus.DONE,
        progress = null,
        error = null,
        media = StoredMedia("content://$id", true, sizeBytes, "video/mp4", MediaMeta(platform, MediaKind.VIDEO, folder, fileName, "mp4")),
        createdAt = id,
    )
}
