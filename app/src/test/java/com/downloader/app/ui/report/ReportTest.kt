package com.downloader.app.ui.report

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportTest {
    private val record = DownloadRecord(
        id = 1,
        spec = DownloadSpec(
            Platform.YOUTUBE, "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "video:720:sub:en", MediaKind.VIDEO,
            title = "Lagu Rahasia", folder = null, fileName = "Lagu Rahasia", thumbnailUrl = null, toGallery = true,
        ),
        status = DownloadStatus.FAILED, progress = null, error = DownloadError.UNKNOWN, media = null, createdAt = 0,
    )
    private val detail = """
        WARNING: [youtube] dQw4w9WgXcQ: something about https://rr1.googlevideo.com/videoplayback?ip=1.2.3.4&id=9
        ERROR: [youtube] dQw4w9WgXcQ: Lagu Rahasia cannot be joined
    """.trimIndent()

    private fun report(withLink: Boolean, detail: String? = this.detail) =
        buildReport(reportSubject(record), detail, "1.7.0", "2026.12.12", "Xiaomi", withLink)

    @Test
    fun `without permission nothing says what was downloaded`() {
        val report = report(withLink = false)
        listOf("dQw4w9WgXcQ", "Rahasia", "http", "1.2.3.4").forEach { assertFalse(it, it in report) }
        listOf("1.7.0", "2026.12.12", "YouTube", "UNKNOWN", "Mengunduh video 720p", "cannot be joined").forEach { assertTrue(it, it in report) }
    }

    @Test
    fun `with permission the link and the whole message are there`() {
        val report = report(withLink = true)
        assertTrue("Link: https://www.youtube.com/watch?v=dQw4w9WgXcQ" in report)
        assertTrue(detail in report)
    }

    @Test
    fun `a failure from an older version has no message`() {
        assertTrue(report(withLink = false, detail = null).endsWith("Kesalahan: UNKNOWN"))
    }

    @Test
    fun `ids of dramas and posts are taken out as well`() {
        val drama = record.copy(
            spec = record.spec.copy(platform = Platform.PINEDRAMA, sourceUrl = "https://www.tiktok.com/t/ZT12345678/", selector = "7412345678901234567:7498765432109876543"),
        )
        assertEquals("Episode <id> of <id> is gone", withoutContent("Episode 7498765432109876543 of 7412345678901234567 is gone", reportSubject(drama)))
        val post = reportSubject(ParsedLink("https://www.instagram.com/p/DAbc123xyz_/", Platform.INSTAGRAM), DownloadError.PRIVATE)
        assertEquals("[Instagram] <id>: private", withoutContent("[Instagram] DAbc123xyz_: private", post))
    }
}
