package com.downloader.app.ui.home

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.GalleryItem
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.StoredMedia
import com.downloader.app.sampleVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KnownFilesTest {
    private val video = sampleVideo(ParsedLink(URL, Platform.YOUTUBE))

    private fun stored(id: Long) = StoredMedia(
        "content://$id", true, 1, "video/mp4", MediaMeta(Platform.YOUTUBE, MediaKind.VIDEO, null, "a", "mp4"),
    )

    private fun record(
        id: Long, status: DownloadStatus, selector: String = "video:1080", kind: MediaKind = MediaKind.VIDEO, url: String = URL,
    ) = DownloadRecord(
        id = id,
        spec = DownloadSpec(Platform.YOUTUBE, url, selector, kind, "Judul", null, "Judul", null, true),
        status = status, progress = null, error = null,
        media = if (status == DownloadStatus.DONE) stored(id) else null, createdAt = id,
    )

    @Test
    fun `saved files come before running ones and failed ones do not count`() {
        val records = listOf(
            record(6, DownloadStatus.DONE, url = "other"),
            record(5, DownloadStatus.RUNNING, "video:720"),
            record(4, DownloadStatus.QUEUED),
            record(3, DownloadStatus.DONE),
            record(2, DownloadStatus.FAILED, "video:480"),
            record(1, DownloadStatus.CANCELED, "video:360"),
        )
        assertEquals(
            listOf(KnownFile("video:1080", MediaKind.VIDEO, stored(3)), KnownFile("video:720", MediaKind.VIDEO, null)),
            knownFiles(records, video),
        )
    }

    @Test
    fun `the note names the kind when another one was chosen`() {
        val saved = KnownFile("audio:mp3", MediaKind.AUDIO, stored(1))
        assertEquals("Sudah ada di Koleksi", saved.note(MediaKind.AUDIO))
        assertEquals("Audio sudah ada di Koleksi", saved.note(MediaKind.VIDEO))
        assertEquals("Sedang diunduh", KnownFile("video:720", MediaKind.VIDEO, null).note(MediaKind.VIDEO))
    }

    @Test
    fun `an album opens with what is missing, or with everything`() {
        val album = ResolvedMedia.Gallery(Platform.INSTAGRAM, URL, "Album", null, List(3) { GalleryItem("image:$it", MediaKind.IMAGE, null) })
        fun known(vararg parts: Int) = parts.map { KnownFile("image:$it", MediaKind.IMAGE, stored(it.toLong())) }
        assertEquals(setOf(0, 1, 2), itemsToOffer(album, known()))
        assertEquals(setOf(0, 2), itemsToOffer(album, known(1)))
        assertEquals(setOf(0, 1, 2), itemsToOffer(album, known(0, 1, 2)))
    }

    @Test
    fun `an album counts the parts that are known`() {
        val items = List(3) { GalleryItem("image:$it", MediaKind.IMAGE, null) }
        fun known(vararg saved: Boolean) =
            saved.mapIndexed { index, isSaved -> KnownFile("image:$index", MediaKind.IMAGE, if (isSaved) stored(index.toLong()) else null) }

        assertNull(albumNote(items, emptyList()))
        assertEquals("Sudah ada di Koleksi", albumNote(items, known(true, true, true)))
        assertEquals("1 dari 3 sudah ada di Koleksi", albumNote(items, known(true, false)))
        assertEquals("2 dari 3 sedang diunduh", albumNote(items, known(false, false)))
        assertEquals("Sedang diunduh", albumNote(items, known(false, false, false)))
    }

    private companion object {
        const val URL = "https://www.youtube.com/watch?v=abc"
    }
}
