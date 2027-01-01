package com.downloader.app.ui.playlist

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.PlaylistVideo
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistSelectionTest {
    private fun video(number: Int, isAvailable: Boolean = true) =
        PlaylistVideo("url-$number", "Video $number", null, 60, isAvailable)

    private fun record(url: String, status: DownloadStatus, kind: MediaKind = MediaKind.VIDEO) = DownloadRecord(
        id = 1,
        spec = DownloadSpec(Platform.YOUTUBE, url, "video:1080", kind, "Judul", null, "Judul", null, true),
        status = status, progress = null, error = null, media = null, createdAt = 1,
    )

    @Test
    fun `a tap selects and a second tap takes it back`() {
        val once = PlaylistSelection.toggle(emptySet(), video(1))
        assertEquals(setOf("url-1"), once)
        assertEquals(emptySet<String>(), PlaylistSelection.toggle(once, video(1)))
    }

    @Test
    fun `an unavailable video cannot be selected`() =
        assertEquals(emptySet<String>(), PlaylistSelection.toggle(emptySet(), video(1, isAvailable = false)))

    @Test
    fun `a full selection takes nothing more but can be made smaller`() {
        val full = (1..MAX_SELECTED).mapTo(mutableSetOf()) { "url-$it" }
        assertEquals(full, PlaylistSelection.toggle(full, video(MAX_SELECTED + 1)))
        assertEquals(full - "url-1", PlaylistSelection.toggle(full, video(1)))
    }

    @Test
    fun `missing videos leave out saved, queued and unavailable ones`() {
        val videos = listOf(video(1), video(2), video(3, isAvailable = false), video(4), video(5))
        val progress = PlaylistProgress(saved = setOf("url-1"), queued = setOf("url-4"))
        assertEquals(setOf("url-2", "url-5"), PlaylistSelection.missing(videos, progress))
    }

    @Test
    fun `missing videos stop at the limit and go on after what was taken`() {
        val videos = (1..120).map { video(it) }
        val first = PlaylistSelection.missing(videos, PlaylistProgress())
        assertEquals((1..MAX_SELECTED).map { "url-$it" }, first.toList())
        val second = PlaylistSelection.missing(videos, PlaylistProgress(queued = first))
        assertEquals((MAX_SELECTED + 1..2 * MAX_SELECTED).map { "url-$it" }, second.toList())
    }

    @Test
    fun `selected videos keep the order of the list`() {
        val videos = listOf(video(1), video(2), video(3))
        assertEquals(listOf(video(1), video(3)), PlaylistSelection.selectedVideos(videos, setOf("url-3", "url-1")))
    }

    @Test
    fun `progress comes from the address and ignores what failed`() {
        val progress = playlistProgress(
            listOf(
                record("done", DownloadStatus.DONE),
                record("done", DownloadStatus.QUEUED),
                record("waiting", DownloadStatus.QUEUED),
                record("running", DownloadStatus.RUNNING),
                record("failed", DownloadStatus.FAILED),
                record("canceled", DownloadStatus.CANCELED),
            ),
        )
        assertEquals(mapOf(MediaKind.VIDEO to PlaylistProgress(saved = setOf("done"), queued = setOf("waiting", "running"))), progress)
    }

    @Test
    fun `having the audio does not count as having the video`() {
        val progress = playlistProgress(
            listOf(
                record("both", DownloadStatus.DONE),
                record("both", DownloadStatus.DONE, MediaKind.AUDIO),
                record("audio", DownloadStatus.DONE, MediaKind.AUDIO),
                record("video", DownloadStatus.QUEUED),
            ),
        )
        assertEquals(PlaylistProgress(saved = setOf("both"), queued = setOf("video")), progress[MediaKind.VIDEO])
        assertEquals(PlaylistProgress(saved = setOf("both", "audio")), progress[MediaKind.AUDIO])
    }
}
