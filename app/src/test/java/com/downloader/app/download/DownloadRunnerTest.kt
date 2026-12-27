package com.downloader.app.download

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadRunnerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val downloads = FakeDownloads()
    private val attempts = mutableListOf<String>()
    private var error: DownloadError? = null

    private val extractor = object : MediaExtractor {
        override val platforms = setOf(Platform.TIKTOK)
        override suspend fun resolve(link: ParsedLink) = error("Unused")
        override suspend fun download(spec: DownloadSpec, workDir: File, onProgress: (Int?) -> Unit): File {
            attempts += spec.sourceUrl
            assertEquals("each attempt starts in an empty folder", 0, workDir.list()?.size)
            val file = File(workDir, "media.mp4").apply { writeText("x") }
            error?.let { throw DownloadException(it, "test") }
            return file
        }
    }
    private val storage = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(MediaStorage::class.java)) { _, method, _ ->
        if (method.name == "save") stored("saved") else error(method.name)
    } as MediaStorage

    private fun runner() = DownloadRunner(downloads, storage, listOf(extractor), folder.root)
    private fun TestScope.runQueue(runner: DownloadRunner = runner()) = launch { runner.runQueue(setOf(Platform.TIKTOK), parallelism = 1) }

    @Test
    fun `a lost connection is tried again until it works`() = runTest {
        downloads.enqueue(listOf(spec(url = "a"), spec(url = "b")))
        error = DownloadError.NO_INTERNET
        val job = runQueue()
        runCurrent()
        assertEquals(listOf(DownloadStatus.RUNNING, DownloadStatus.QUEUED), downloads.statuses())

        error = null
        job.join()
        assertEquals(listOf("a", "a", "b"), attempts)
        assertEquals(listOf(DownloadStatus.DONE, DownloadStatus.DONE), downloads.statuses())
    }

    @Test
    fun `a connection that never works fails in the end`() = runTest {
        downloads.enqueue(listOf(spec()))
        error = DownloadError.NO_INTERNET
        runQueue().join()

        assertEquals(DownloadError.NO_INTERNET, downloads.get(1)?.error)
        assertEquals(5, attempts.size)
    }

    @Test
    fun `other errors are not tried again`() = runTest {
        downloads.enqueue(listOf(spec()))
        error = DownloadError.PRIVATE
        runQueue().join()

        assertEquals(DownloadError.PRIVATE, downloads.get(1)?.error)
        assertEquals(1, attempts.size)
    }

    @Test
    fun `work stopped by the system while waiting goes back to the queue`() = runTest {
        downloads.enqueue(listOf(spec()))
        error = DownloadError.NO_INTERNET
        val job = runQueue()
        advanceTimeBy(1_000)
        job.cancelAndJoin()

        assertEquals(listOf(DownloadStatus.QUEUED), downloads.statuses())
    }

    @Test
    fun `the user can cancel while it waits`() = runTest {
        downloads.enqueue(listOf(spec(url = "a"), spec(url = "b")))
        error = DownloadError.NO_INTERNET
        val runner = runner()
        val job = runQueue(runner)
        advanceTimeBy(1_000)
        error = null
        downloads.cancel(listOf(1))
        runner.stop(listOf(1))
        job.join()

        assertEquals(listOf(DownloadStatus.CANCELED, DownloadStatus.DONE), downloads.statuses())
        assertEquals(listOf("a", "b"), attempts)
        assertTrue(folder.root.list().isNullOrEmpty())
    }
}
