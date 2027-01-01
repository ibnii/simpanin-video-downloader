package com.downloader.app.ui.collection

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.WatchProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DramaListTest {
    private fun episode(number: Int?, id: Long = number?.toLong() ?: 100) = DownloadRecord(
        id = id,
        spec = DownloadSpec(
            Platform.PINEDRAMA, "link", "s", MediaKind.VIDEO, "Judul", "Drama",
            if (number == null) "Cuplikan" else "Drama - E${number.toString().padStart(3, '0')}", null, true,
        ),
        status = DownloadStatus.DONE,
        progress = null,
        error = null,
        media = StoredMedia("content://$id", true, 1, "video/mp4", MediaMeta(Platform.PINEDRAMA, MediaKind.VIDEO, "Drama", "x", "mp4")),
        createdAt = id,
    )

    private fun describe(watch: DramaWatch, vararg episodes: DownloadRecord) = dramaItems(episodes.toList(), watch).map {
        when (it) {
            is DramaItem.Episode -> "${it.record.id}" + (if (it.isWatched) " ditonton" else "") + (if (it.isCurrent) " sekarang" else "")
            is DramaItem.Missing -> "kosong ${it.first}-${it.last}"
        }
    }

    @Test
    fun `only episodes that were watched are marked, not all before the last one`() =
        assertEquals(listOf("1 ditonton", "2", "3 sekarang"), describe(DramaWatch(3, setOf(1)), episode(1), episode(2), episode(3)))

    @Test
    fun `nothing is marked before the first time`() = assertEquals(listOf("1", "2"), describe(DramaWatch(), episode(1), episode(2)))

    @Test
    fun `missing episodes are shown where they belong`() =
        assertEquals(listOf("kosong 1-1", "2", "kosong 3-5", "6"), describe(DramaWatch(), episode(2), episode(6)))

    @Test
    fun `an episode can be watched and the last one at once`() =
        assertEquals(listOf("1", "2 ditonton sekarang"), describe(DramaWatch(2, setOf(2)), episode(1), episode(2)))

    @Test
    fun `both files of an episode downloaded twice stay in the list`() =
        assertEquals(listOf("1", "9", "2"), describe(DramaWatch(), episode(1), episode(1, id = 9), episode(2)))

    @Test
    fun `a file without a number is listed but never watched`() =
        assertEquals(listOf("1 ditonton", "100"), describe(DramaWatch(5, setOf(1)), episode(1), episode(null)))

    @Test
    fun `the time left is rounded up to minutes until the last one`() {
        assertEquals("sisa 2 menit", timeLeft(WatchProgress(30_000, 91_000)))
        assertEquals("sisa 1 menit", timeLeft(WatchProgress(30_000, 90_000)))
        assertEquals("sisa 45 detik", timeLeft(WatchProgress(15_000, 60_000)))
        assertTrue(WatchProgress(15_000, 60_000).fraction == 0.25f)
    }
}
