package com.downloader.app.ui.downloads

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeMarksTest {
    private val watch = DramaWatch(last = 3, watched = setOf(1, 3))

    private fun marks(number: Int, status: DownloadStatus = DownloadStatus.DONE) = episodeMarks(
        DownloadRecord(
            id = 1,
            spec = DownloadSpec(Platform.PINEDRAMA, "link", "s", MediaKind.VIDEO, "Judul", "Drama", "Drama - E00$number", null, true),
            status = status, progress = null, error = null, media = null, createdAt = 1,
        ),
        watch,
    )

    @Test
    fun `watched and last opened episodes are marked`() {
        assertEquals(setOf(EpisodeMark.WATCHED), marks(1))
        assertEquals(emptySet<EpisodeMark>(), marks(2))
        assertEquals(setOf(EpisodeMark.WATCHED, EpisodeMark.CURRENT), marks(3))
    }

    @Test
    fun `an episode that is not on the phone keeps its download state only`() =
        assertEquals(emptySet<EpisodeMark>(), marks(1, DownloadStatus.FAILED))
}
