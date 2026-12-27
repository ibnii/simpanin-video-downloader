package com.downloader.app.ui.player

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaitStageTest {
    private fun stage(status: DownloadStatus, progress: Int? = null) = waitStage(
        DownloadRecord(
            1, DownloadSpec(Platform.FREEREELS, "link", "s", MediaKind.VIDEO, "Judul", "Drama", "Drama - E001", null, true),
            status, progress, error = null, media = null, createdAt = 1,
        ),
        isRequested = false,
    )

    @Test
    fun `the page follows the download`() {
        assertEquals(WaitStage.PREPARING, waitStage(null, isRequested = true))
        assertEquals(WaitStage.QUEUED, stage(DownloadStatus.QUEUED))
        assertEquals(WaitStage.PREPARING, stage(DownloadStatus.RUNNING))
        assertEquals(WaitStage.PREPARING, stage(DownloadStatus.RUNNING, 0))
        assertEquals(WaitStage.DOWNLOADING, stage(DownloadStatus.RUNNING, 40))
        assertEquals(WaitStage.FINISHING, stage(DownloadStatus.RUNNING, 99))
    }

    @Test
    fun `nothing is shown without a download`() {
        assertNull(waitStage(null, isRequested = false))
        assertNull(stage(DownloadStatus.FAILED))
        assertNull(stage(DownloadStatus.CANCELED, 40))
    }

    @Test
    fun `the preparation counts for the first part`() {
        assertEquals(0.3f, overallProgress(0), 0.001f)
        assertEquals(0.65f, overallProgress(50), 0.001f)
        assertEquals(1f, overallProgress(100), 0.001f)
    }
}
