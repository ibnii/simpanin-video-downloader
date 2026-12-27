package com.downloader.app.ui.player

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DramaPagesTest {
    private fun episode(
        number: Int,
        status: DownloadStatus = DownloadStatus.DONE,
        id: Long = number.toLong(),
        folder: String = "Drama",
        platform: Platform = Platform.PINEDRAMA,
        fileName: String = "$folder - E${number.toString().padStart(3, '0')}",
    ) = DownloadRecord(
        id = id,
        spec = DownloadSpec(platform, "link", "1:$number", MediaKind.VIDEO, fileName, folder, fileName, null, true),
        status = status,
        progress = null,
        error = null,
        media = if (status == DownloadStatus.DONE) {
            StoredMedia("content://$id", true, 1, "video/mp4", MediaMeta(platform, MediaKind.VIDEO, folder, fileName, "mp4"))
        } else {
            null
        },
        createdAt = id,
    )

    private fun keys(vararg records: DownloadRecord) = buildDramaPages(records.toList(), Platform.PINEDRAMA, "Drama").map { it.key }

    @Test
    fun `episodes are in order and end with the next missing one`() =
        assertEquals(listOf("watch:1", "watch:2", "gap:3", "watch:10", "gap:11"), keys(episode(10), episode(2), episode(1)))

    @Test
    fun `missing neighbours share one page`() {
        val pages = buildDramaPages(listOf(episode(1), episode(5)), Platform.PINEDRAMA, "Drama")
        assertEquals(listOf("watch:1", "gap:2", "watch:5", "gap:6"), pages.map { it.key })
        assertEquals(4, (pages[1] as DramaPage.Gap).last)
        assertNull((pages[3] as DramaPage.Gap).last)
    }

    @Test
    fun `missing first episodes come first`() = assertEquals(listOf("gap:1", "watch:3", "gap:4"), keys(episode(3)))

    @Test
    fun `a waiting download belongs to its gap`() {
        val gap = buildDramaPages(listOf(episode(1), episode(2, DownloadStatus.RUNNING)), Platform.PINEDRAMA, "Drama").last() as DramaPage.Gap
        assertEquals(DownloadStatus.RUNNING, gap.record?.status)
    }

    @Test
    fun `an episode downloaded twice is shown once`() =
        assertEquals(listOf("watch:9", "gap:2"), keys(episode(1), episode(1, id = 9)))

    @Test
    fun `a repeated download that failed does not hide the file`() =
        assertEquals(listOf("watch:1", "gap:2"), keys(episode(1), episode(1, DownloadStatus.FAILED, id = 9)))

    @Test
    fun `other dramas are left out`() = assertEquals(listOf("watch:1", "gap:2"), keys(episode(1), episode(2, folder = "Lain")))

    @Test
    fun `a drama with the same title on another platform is left out`() =
        assertEquals(listOf("watch:1", "gap:2"), keys(episode(1), episode(2, platform = Platform.FREEREELS)))

    @Test
    fun `continues with the first episode on the phone that is not watched yet`() {
        val episodes = listOf(episode(1), episode(2), episode(6))
        assertEquals(1L, episodeToContinue(episodes, null)?.id)
        assertEquals(2L, episodeToContinue(episodes, 2)?.id)
        assertEquals(6L, episodeToContinue(episodes, 3)?.id)
        assertEquals(6L, episodeToContinue(listOf(episode(6)), 2)?.id)
    }

    @Test
    fun `starts over once every episode on the phone is watched`() =
        assertEquals(1L, episodeToContinue(listOf(episode(1), episode(2)), 3)?.id)

    @Test
    fun `continues with the newest file of an episode, like the player`() =
        assertEquals(9L, episodeToContinue(listOf(episode(1), episode(1, id = 9)), 1)?.id)

    @Test
    fun `the edges of a video are not worth remembering`() {
        assertEquals(0, positionToKeep(2_000, 60_000))
        assertEquals(30_000, positionToKeep(30_000, 60_000))
        assertEquals(0, positionToKeep(58_000, 60_000))
    }
}
