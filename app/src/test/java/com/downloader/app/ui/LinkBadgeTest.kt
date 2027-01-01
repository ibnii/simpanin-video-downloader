package com.downloader.app.ui

import com.downloader.app.core.DownloadError
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.download.LinkState
import com.downloader.app.download.PendingLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkBadgeTest {
    private val choosing = link(LinkState.Choosing(ResolvedMedia.Gallery(Platform.INSTAGRAM, "u", "Album", null, emptyList())))
    private val failed = link(LinkState.Failed(DownloadError.PRIVATE))
    private val reading = link(LinkState.Reading)

    private fun link(state: LinkState) = PendingLink(1, ParsedLink("u", Platform.INSTAGRAM), state)

    @Test
    fun `counts the links that need the user`() {
        assertNull(linkBadge(listOf(reading)))
        assertEquals(TabBadge(1, "1 link gagal dibaca"), linkBadge(listOf(failed, reading)))
        assertEquals(TabBadge(3, "2 link menunggu pilihan, 1 link gagal dibaca"), linkBadge(listOf(choosing, failed, choosing)))
    }
}
