package com.downloader.app.ui.player

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodesAheadTest {
    private fun record(
        number: Int,
        status: DownloadStatus = DownloadStatus.DONE,
        id: Long = number.toLong(),
        error: DownloadError? = null,
        platform: Platform = Platform.PINEDRAMA,
    ): DownloadRecord {
        val name = "Drama - E${number.toString().padStart(3, '0')}"
        return DownloadRecord(
            id = id,
            spec = DownloadSpec(platform, "link", "1:$number", MediaKind.VIDEO, name, "Drama", name, null, true),
            status = status,
            progress = null,
            error = error,
            media = if (status == DownloadStatus.DONE) {
                StoredMedia("content://$id", true, 1, "video/mp4", MediaMeta(platform, MediaKind.VIDEO, "Drama", name, "mp4"))
            } else {
                null
            },
            createdAt = id,
        )
    }

    private fun done(numbers: IntRange) = numbers.map { record(it) }

    private fun episodes(last: Int, locked: IntRange = IntRange.EMPTY) =
        (1..last).map { Episode("v$it", it, if (it in locked) EpisodeAccess.LOCKED else EpisodeAccess.FREE) }

    private fun ahead(records: List<DownloadRecord>, current: Int, count: Int = 3, episodes: List<Episode> = episodes(50)) =
        episodesToAdd(newestByEpisode(records, Platform.PINEDRAMA, "Drama"), episodes, current, count).map { it.number }

    @Test
    fun `fewer episodes left than chosen adds that many`() = assertEquals(listOf(7, 8, 9), ahead(done(1..6), current = 5))

    @Test
    fun `enough episodes left adds nothing`() = assertEquals(emptyList<Int>(), ahead(done(1..8), current = 5))

    @Test
    fun `episodes that are still being downloaded count`() {
        val records = done(1..6) + record(7, DownloadStatus.RUNNING) + record(8, DownloadStatus.QUEUED)
        assertEquals(emptyList<Int>(), ahead(records, current = 5))
    }

    @Test
    fun `a hole is filled without fetching the episodes behind it again`() =
        assertEquals(listOf(7, 9, 10), ahead(done(1..6) + record(8), current = 5))

    @Test
    fun `stops at the end of the drama`() {
        assertEquals(listOf(7), ahead(done(1..6), current = 5, episodes = episodes(7)))
        assertEquals(emptyList<Int>(), ahead(done(1..7), current = 7, episodes = episodes(7)))
    }

    @Test
    fun `stops at a locked episode`() =
        assertEquals(listOf(7), ahead(done(1..6), current = 5, episodes = episodes(20, locked = 8..20)))

    @Test
    fun `an episode the user canceled ends it`() =
        assertEquals(emptyList<Int>(), ahead(done(1..6) + record(7, DownloadStatus.CANCELED), current = 5))

    @Test
    fun `a failed episode is tried again only if that can help`() {
        fun failed(error: DownloadError) = done(1..6) + record(7, DownloadStatus.FAILED, error = error)
        assertEquals(listOf(7, 8, 9), ahead(failed(DownloadError.NO_INTERNET), current = 5))
        assertEquals(emptyList<Int>(), ahead(failed(DownloadError.EPISODE_LOCKED), current = 5))
    }

    @Test
    fun `a file on the phone wins over a later attempt that failed`() =
        assertEquals(3, episodesReady(newestByEpisode(done(1..8) + record(7, DownloadStatus.FAILED, id = 99), Platform.PINEDRAMA, "Drama"), 5))

    @Test
    fun `the same title on another platform does not count`() =
        assertEquals(listOf(7, 8, 9), ahead(done(1..6) + record(7, id = 70, platform = Platform.FREEREELS), current = 5))
}
