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

    private fun pages(vararg numbers: Int) = buildDramaPages(numbers.map { episode(it) }, Platform.PINEDRAMA, "Drama")

    @Test
    fun `opens the page of the chosen download`() =
        assertEquals("watch:2", pageToOpen(pages(1, 2, 3), id = 2, number = 2)?.key)

    @Test
    fun `opens the newer copy of an episode downloaded twice`() {
        val pages = buildDramaPages(listOf(episode(1), episode(2), episode(2, id = 9)), Platform.PINEDRAMA, "Drama")
        assertEquals("watch:9", pageToOpen(pages, id = 2, number = 2)?.key)
    }

    @Test
    fun `an episode whose file is gone opens where it can be downloaded again`() {
        assertEquals("gap:2", pageToOpen(pages(1, 3), id = 2, number = 2)?.key)
        assertEquals("gap:2", pageToOpen(pages(1, 5), id = 4, number = 4)?.key)
        assertEquals("gap:3", pageToOpen(pages(1, 2), id = 8, number = 8)?.key)
    }

    @Test
    fun `nothing opens without the episode`() {
        assertNull(pageToOpen(pages(), id = 1, number = 1))
        assertNull(pageToOpen(pages(1, 2), id = 7, number = null))
    }

    @Test
    fun `a page that is still there keeps its place`() =
        assertNull(indexInstead(pages(1, 3, 4), DramaPage.Watch(episode(3), 3)))

    @Test
    fun `an episode deleted next to missing ones stays on its own page`() {
        // Was 1, 2 to 4 missing, 5, 6. The index of episode 5 now belongs to episode 6.
        assertEquals(1, indexInstead(pages(1, 6), DramaPage.Watch(episode(5), 5)))
        assertEquals(1, indexInstead(pages(1), DramaPage.Watch(episode(5), 5)))
    }

    @Test
    fun `a missing page follows its episode into the page before it`() =
        assertEquals(1, indexInstead(pages(1, 6), DramaPage.Gap(3, 5, null)))

    @Test
    fun `a finished download takes the place of its missing page`() =
        assertEquals(1, indexInstead(pages(1, 2, 6), DramaPage.Gap(2, 5, null)))

    @Test
    fun `a deleted file without a number has no page instead`() =
        assertNull(indexInstead(pages(1, 2), DramaPage.Watch(episode(7), null)))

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

    private fun neighboursOf(id: Long, vararg records: DownloadRecord) =
        neighbours(buildDramaPages(records.toList(), Platform.PINEDRAMA, "Drama"), id).map { it.id }

    @Test
    fun `the next episode is the first neighbour, then the previous one`() {
        assertEquals(listOf(3L, 1L), neighboursOf(2, episode(1), episode(2), episode(3), episode(4)))
        assertEquals(listOf(2L), neighboursOf(1, episode(1), episode(2)))
        assertEquals(listOf(1L), neighboursOf(2, episode(1), episode(2)))
    }

    @Test
    fun `neighbours are found across missing episodes`() =
        assertEquals(listOf(9L, 1L), neighboursOf(5, episode(1), episode(4, DownloadStatus.RUNNING), episode(5), episode(9)))

    @Test
    fun `an episode without a page has no neighbours`() = assertEquals(emptyList<Long>(), neighboursOf(7, episode(1), episode(2)))
}
