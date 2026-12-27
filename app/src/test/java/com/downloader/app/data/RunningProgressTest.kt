package com.downloader.app.data

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RunningProgressTest {
    private val progress = RunningProgress()

    private fun shown(id: Long, status: DownloadStatus = DownloadStatus.RUNNING): Int? =
        progress.applyTo(record(id, status)).progress

    @Test
    fun `a running download shows its latest progress`() {
        progress.start(1, listOf(1))
        assertNull(shown(1))

        progress.set(1, 40)
        assertEquals(40, shown(1))
        progress.set(1, null)
        assertNull(shown(1))
        progress.set(1, 130)
        assertEquals(100, shown(1))
    }

    @Test
    fun `progress is ignored for a download that was never started`() {
        progress.set(1, 40)

        assertNull(shown(1))
    }

    @Test
    fun `a record that is not running keeps its own progress`() {
        progress.start(1, listOf(1))
        progress.set(1, 40)

        DownloadStatus.entries.filter { it != DownloadStatus.RUNNING }.forEach { status ->
            val stored = record(1, status, progress = if (status == DownloadStatus.DONE) 100 else null)
            assertEquals(stored, progress.applyTo(stored))
        }
    }

    @Test
    fun `starting again begins without progress`() {
        progress.start(1, listOf(1))
        progress.set(1, 40)

        progress.start(1, listOf(1))

        assertNull(shown(1))
    }

    @Test
    fun `starting a download keeps the running ones and forgets the rest`() {
        progress.start(1, listOf(1))
        progress.start(2, listOf(1, 2))
        progress.set(1, 40)
        progress.set(2, 70)

        progress.start(3, listOf(1, 3))

        assertEquals(40, shown(1))
        assertNull(shown(2))
        progress.set(2, 80)
        assertNull(shown(2))
    }

    @Test
    fun `observers see progress without the records being read again`() = runTest {
        val table = MutableStateFlow(listOf(DownloadStatus.RUNNING, DownloadStatus.QUEUED))
        var reads = 0
        val seen = mutableListOf<List<Int?>>()
        progress.start(1, listOf(1))
        val records = table.map { statuses ->
            reads++
            statuses.mapIndexed { index, status -> record(index + 1L, status) }
        }
        backgroundScope.launch { progress.applyTo(records).collect { all -> seen.add(all.map { it.progress }) } }
        runCurrent()

        progress.set(1, 40)
        runCurrent()
        progress.set(1, 41)
        runCurrent()

        assertEquals(listOf(listOf(null, null), listOf(40, null), listOf(41, null)), seen)
        assertEquals(1, reads)

        table.value = listOf(DownloadStatus.FAILED, DownloadStatus.QUEUED)
        runCurrent()
        assertEquals(listOf(null, null), seen.last())
    }

    private fun record(id: Long, status: DownloadStatus, progress: Int? = null) = DownloadRecord(
        id = id,
        spec = DownloadSpec(
            platform = Platform.YOUTUBE,
            sourceUrl = "https://example.com/$id",
            selector = "best",
            kind = MediaKind.VIDEO,
            title = "Video $id",
            folder = null,
            fileName = "video-$id",
            thumbnailUrl = null,
            toGallery = true,
        ),
        status = status,
        progress = progress,
        error = null,
        media = null,
        createdAt = id,
    )
}
