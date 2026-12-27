package com.downloader.app.ui.collection

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.ui.home.homeOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionTest {
    private val records = listOf(
        record(1, Platform.TIKTOK, sizeBytes = 2_000_000),
        record(2, Platform.YOUTUBE, sizeBytes = 5_000_000),
        record(3, Platform.YOUTUBE, kind = MediaKind.AUDIO, sizeBytes = 1_000_000),
        record(4, Platform.PINEDRAMA, folder = "Drama", fileName = "Drama - E002", sizeBytes = 3_000_000),
        record(5, Platform.PINEDRAMA, folder = "Drama", fileName = "Drama - E001", sizeBytes = 4_000_000),
        record(6, Platform.PINEDRAMA, folder = "Drama", fileName = "Drama - E003", status = DownloadStatus.RUNNING),
        record(7, Platform.INSTAGRAM, status = DownloadStatus.FAILED),
    )

    @Test
    fun onlyFinishedFilesAreGroupedByPlatform() {
        val collection = buildCollection(records)

        assertEquals(listOf(Platform.YOUTUBE, Platform.TIKTOK, Platform.PINEDRAMA), collection.map { it.platform })
        assertEquals(listOf("file:3", "file:2"), collection[0].entries.map { it.key })
        assertEquals(listOf(MediaKind.VIDEO, MediaKind.AUDIO), collection[0].kinds)
        assertEquals("2 file · 6,0 MB", collection[0].summary())
    }

    @Test
    fun dramaIsOneEntryWithEpisodesInOrder() {
        val pineDrama = buildCollection(records).last()
        val drama = pineDrama.entries.single() as CollectionEntry.Drama

        assertEquals(listOf(5L, 4L), drama.episodes.map { it.id })
        assertEquals("1 drama · 7,0 MB", pineDrama.summary())
    }

    @Test
    fun homeShowsRunningDownloadsAndNewestFinishedOnes() {
        val overview = homeOverview(records)

        assertEquals(listOf("group:PINEDRAMA:Drama"), overview.running.map { it.key })
        assertEquals(listOf("drama:PINEDRAMA:Drama", "file:3", "file:2", "file:1"), overview.recent.map { it.key })

        val onlyFailed = homeOverview(records.filter { it.status == DownloadStatus.FAILED })
        assertTrue(onlyFailed.running.isEmpty())
        assertTrue(onlyFailed.failed.isNotEmpty())
    }

    @Test
    fun searchMatchesTitleAndPlatformNewestFirst() {
        val collections = buildCollection(records)

        assertEquals(listOf("drama:PINEDRAMA:Drama"), searchCollection(collections, " drama ").map { it.key })
        assertEquals(listOf("file:3", "file:2"), searchCollection(collections, "youtube").map { it.key })
        assertEquals(listOf("drama:PINEDRAMA:Drama", "file:3", "file:2", "file:1"), searchCollection(collections, "").map { it.key })
        assertTrue(searchCollection(collections, "tidak ada").isEmpty())
    }

    @Test
    fun dramasWithTheSameTitleOnTwoPlatformsStayApart() {
        val collections = buildCollection(
            listOf(record(1, Platform.PINEDRAMA, folder = "Drama"), record(2, Platform.FREEREELS, folder = "Drama")),
        )

        assertEquals(
            listOf("drama:FREEREELS:Drama", "drama:PINEDRAMA:Drama"),
            searchCollection(collections, "").map { it.key },
        )
    }

    @Test
    fun dramaShowsItsNewestPosterAndKeepsAFrameInReserve() {
        fun drama(vararg posters: String?) = buildCollection(
            posters.mapIndexed { index, poster ->
                val episode = record(index + 1L, Platform.PINEDRAMA, folder = "Drama", fileName = "E${index + 1}")
                episode.copy(spec = episode.spec.copy(thumbnailUrl = poster))
            },
        ).single().entries.single()

        val withPosters = drama("https://old", "https://new", null)
        assertEquals("https://new", withPosters.thumbnail)
        assertEquals("content://1", withPosters.frame)
        assertEquals("content://1", drama(null).thumbnail)
    }

    @Test
    fun dramaIsPrivateWhenAnyEpisodeIs() {
        fun drama(vararg inGallery: Boolean) = buildCollection(
            inGallery.mapIndexed { index, gallery ->
                val episode = record(index + 1L, Platform.PINEDRAMA, folder = "Drama")
                episode.copy(media = episode.media?.copy(inGallery = gallery))
            },
        ).single().entries.single()

        assertTrue(drama(true, false).isPrivate)
        assertFalse(drama(true, true).isPrivate)
    }

    private fun record(
        id: Long,
        platform: Platform,
        kind: MediaKind = MediaKind.VIDEO,
        folder: String? = null,
        fileName: String = "file",
        status: DownloadStatus = DownloadStatus.DONE,
        sizeBytes: Long = 0,
    ) = DownloadRecord(
        id = id,
        spec = DownloadSpec(platform, "https://x/$id", "s", kind, "Judul $id", folder, fileName, null, true),
        status = status,
        progress = null,
        error = null,
        media = if (status == DownloadStatus.DONE) {
            StoredMedia("content://$id", true, sizeBytes, "video/mp4", MediaMeta(platform, kind, folder, fileName, "mp4"))
        } else {
            null
        },
        createdAt = id,
    )
}
