package com.downloader.app.download

import com.downloader.app.core.DownloadError
import com.downloader.app.core.Platform
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadRoundTest {
    private val downloads = FakeDownloads()
    private val round = DownloadRound()
    private val tiktok = setOf(Platform.TIKTOK)

    private suspend fun finish(platforms: Set<Platform> = tiktok) = round.finish(platforms, downloads).map { it.id }

    @Test
    fun `counts what was saved or failed once, without older, canceled and deleted downloads`() = runTest {
        downloads.addDone(1, "old")
        round.add(downloads.enqueue(List(4) { spec() }))
        repeat(2) { downloads.claimNext(tiktok) }
        downloads.markDone(2, stored("new"))
        downloads.markFailed(3, DownloadError.PRIVATE)
        downloads.cancel(listOf(4))
        downloads.delete(5)

        assertEquals(listOf(2L, 3L), finish())
        assertEquals(emptyList<Long>(), finish())
    }

    @Test
    fun `what still waits is counted once it has ended`() = runTest {
        round.add(downloads.enqueue(listOf(spec(), spec(Platform.WHATSAPP))))
        assertEquals(emptyList<Long>(), finish())

        downloads.claimNext(tiktok)
        downloads.markDone(1, stored("a"))
        downloads.claimNext(setOf(Platform.WHATSAPP))
        downloads.markDone(2, stored("b"))
        assertEquals(listOf(1L), finish())
        assertEquals(listOf(2L), finish(setOf(Platform.WHATSAPP)))
    }
}
