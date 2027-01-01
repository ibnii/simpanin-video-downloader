package com.downloader.app.download

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoticesTest {
    private fun ended(status: DownloadStatus, folder: String? = null) =
        DownloadRecord(1, spec().copy(title = "Judul", folder = folder), status, null, null, null, 1)

    private val drama = ResolvedMedia.Series(Platform.PINEDRAMA, "u", "Drama", null, "1", emptyList())
    private val album = ResolvedMedia.Gallery(Platform.INSTAGRAM, "u", "Album", null, emptyList())

    private fun link(id: Long, state: LinkState) = PendingLink(id, ParsedLink("https://www.instagram.com/p/$id/", Platform.INSTAGRAM), state)

    @Test
    fun `one download is named and more are counted`() {
        val done = ended(DownloadStatus.DONE)
        val failed = ended(DownloadStatus.FAILED)
        assertNull(resultNotice(emptyList()))
        assertEquals(Notice("Tersimpan", "Judul"), resultNotice(listOf(done)))
        assertEquals(Notice("Gagal diunduh", "Judul"), resultNotice(listOf(failed)))
        assertEquals(Notice("3 tersimpan", null), resultNotice(listOf(done, done, done)))
        assertEquals(Notice("2 tersimpan, 1 gagal", null), resultNotice(listOf(done, failed, done)))
        assertEquals(Notice("2 gagal", null), resultNotice(listOf(failed, failed)))
    }

    @Test
    fun `episodes of one drama are counted under its title`() {
        val episode = ended(DownloadStatus.DONE, "Drama")
        assertEquals(Notice("2 tersimpan", "Drama"), resultNotice(listOf(episode, episode)))
        assertEquals(Notice("2 tersimpan", null), resultNotice(listOf(episode, ended(DownloadStatus.DONE))))
    }

    @Test
    fun `a waiting link says what there is to choose and brings its address`() {
        val first = link(1, LinkState.Choosing(drama))
        assertNull(choiceNotice(emptyList()))
        assertEquals(Notice("Pilih episode", "Drama", "https://www.instagram.com/p/1/"), choiceNotice(listOf(first)))

        val several = choiceNotice(listOf(first, link(2, LinkState.Choosing(album))))
        assertEquals("2 link selesai dibaca", several?.title)
        assertNull(several?.link)
    }

    @Test
    fun `an address that cannot be pasted is replaced by the one of the post, or left out`() {
        val unreadable = ParsedLink("https://www.tiktok.com/@/video/1", Platform.TIKTOK)
        fun linkOf(sourceUrl: String) =
            choiceNotice(listOf(PendingLink(1, unreadable, LinkState.Choosing(album.copy(sourceUrl = sourceUrl)))))?.link

        assertEquals("https://www.tiktok.com/@a/video/1", linkOf("https://www.tiktok.com/@a/video/1"))
        assertNull(linkOf(unreadable.url))
    }

    @Test
    fun `only links that began to wait out of sight are unseen`() {
        val unseen = UnseenChoices()
        val first = link(1, LinkState.Choosing(drama))
        val reading = link(2, LinkState.Reading)
        val second = link(2, LinkState.Choosing(album))
        val none = emptyList<PendingLink>()

        assertEquals(none, unseen.update(listOf(first, reading), isAppVisible = true))
        assertEquals(none, unseen.update(listOf(first, reading), isAppVisible = false))
        assertEquals(listOf(second), unseen.update(listOf(first, second), isAppVisible = false))
        assertEquals(none, unseen.update(listOf(first), isAppVisible = false))
        assertEquals(none, unseen.update(listOf(first, second), isAppVisible = true))
        assertEquals(none, unseen.update(listOf(first, second), isAppVisible = false))
    }
}
